package dev.xt.real;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ServiceController;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {28, 35}, qualifiers = "zh-rCN", application = ServiceFlowTest.RecordingEngine.class)
public class ServiceFlowTest {
    public static class RecordingEngine extends Engine {
        final List<String> requests = new ArrayList<>();
        final List<String> readings = new ArrayList<>();
        int stopped;
        @Override Speech.Playback speak(String text, VoicePack voice, Speech.Listener listener) {
            readings.add(text);
            return () -> stopped++;
        }
        Job mostRecent;
        String output = "test output";
        boolean success = true;
        @Override Job translate(String text, Settings settings, Listener listener) {
            requests.add(text);
            mostRecent = new Job(listener);
            mostRecent.hasTranslation = success;
            mostRecent.publish(output, true);
            return mostRecent;
        }
    }

    public static class ChatService extends TranslationService {
        volatile AccessibilityNodeInfo root;
        final AtomicInteger reads = new AtomicInteger();
        // Robolectric's API 28 node pool is single-threaded. Use the test looper for both sides.
        @Override void submitScan(Runnable task) { task.run(); }
        @Override public AccessibilityNodeInfo getRootInActiveWindow() {
            reads.incrementAndGet();
            return root == null ? null : AccessibilityNodeInfo.obtain(root);
        }
    }

    private static void idle(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private static void event(ChatService service, String pkg) {
        AccessibilityEvent event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        event.setPackageName(pkg);
        service.onAccessibilityEvent(event);
    }

    private static AccessibilityNodeInfo chat(String... messages) {
        return window("example.chat", messages);
    }

    private static AccessibilityNodeInfo window(String pkg, String... messages) {
        AccessibilityNodeInfo root = AccessibilityNodeInfo.obtain();
        AccessibilityWindowInfo window = AccessibilityWindowInfo.obtain();
        shadowOf(window).setId(42);
        shadowOf(root).setAccessibilityWindowInfo(window);
        assertEquals(42, root.getWindowId());
        root.setPackageName(pkg);
        root.setBoundsInScreen(new Rect(0, 0, 600, 1200));
        int y = 420;
        for (String message : messages) {
            AccessibilityNodeInfo node = AccessibilityNodeInfo.obtain();
            shadowOf(node).setAccessibilityWindowInfo(window);
            int x = message.startsWith(">") ? 400 : 32;
            node.setBoundsInScreen(new Rect(x, y, x + 150, y + 55));
            node.setText(message);
            node.setPackageName(pkg);
            node.setVisibleToUser(true);
            shadowOf(root).addChild(node);
            y += 90;
        }
        return root;
    }

    @Test public void switchingAppsNeverTranslatesContentAndCancelsPendingPick() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine)service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            new Settings(service).prefs.edit().putStringSet(Settings.APPS, Set.of("example.chat", "another.chat"))
                    .putInt(Settings.MODE, Settings.Mode.MANUAL.id)
                    .putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            service.root = chat("history");
            event(service, "example.chat");
            idle(800);
            service.onStartPicking();
            service.onPick(52, 440);
            service.root = window("another.chat", "history", "not new");
            event(service, "another.chat");
            idle(800);
            assertTrue(engine.requests.isEmpty());
            service.root = window("another.chat", "history", "not new", "second app");
            event(service, "another.chat");
            idle(800);
            assertTrue(engine.requests.isEmpty());
            service.root = window("unselected", "second app", "do not read");
            event(service, "unselected");
            idle(800);
            service.root = chat("history");
            event(service, "example.chat");
            idle(800);
            service.root = chat("history", "first app");
            event(service, "example.chat");
            idle(800);
            assertTrue(engine.requests.isEmpty());
            service.onStartPicking();
            service.onPick(52, 530);
            idle(160);
            assertEquals(List.of("first app"), engine.requests);
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    @Test public void selectedModeSendsOnlyLiveSelectionWhenButtonPressed() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine)service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            new Settings(service).prefs.edit().putString(Settings.APP, "example.chat")
                    .putInt(Settings.MODE, Settings.Mode.SELECTED.id).putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            AccessibilityNodeInfo root = chat();
            root.setVisibleToUser(true);
            root.setText("Please translate this phrase only.");
            root.setTextSelection(17, 28);
            service.root = root;
            event(service, "example.chat");
            idle(800);
            touch(service, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED, root, 1000);
            assertTrue(engine.requests.isEmpty());
            org.robolectric.shadows.ShadowWindowManagerImpl windows =
                    org.robolectric.shadow.api.Shadow.extract(service.getSystemService(android.view.WindowManager.class));
            android.view.View button = windows.getViews().stream()
                    .filter(v -> "点选消息翻译".contentEquals(String.valueOf(v.getContentDescription())))
                    .findFirst().orElseThrow();
            button.performClick();
            idle(200);
            assertEquals(Arrays.asList("this phrase"), engine.requests);
            root.setTextSelection(2, 2);
            button.performClick();
            idle(200);
            assertEquals(1, engine.requests.size());
            root.setTextSelection(0, 6);
            button.performClick();
            idle(200);
            assertEquals(Arrays.asList("this phrase", "Please"), engine.requests);
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    private static void touch(ChatService service, int type, AccessibilityNodeInfo target, long time) {
        AccessibilityEvent event = AccessibilityEvent.obtain(type);
        event.setPackageName("example.chat");
        event.setEventTime(time);
        shadowOf((android.view.accessibility.AccessibilityRecord) event).setSourceNode(target);
        service.onAccessibilityEvent(event);
        idle(15);
    }

    @Test public void emptyWindowRetriesOnlyWithinTheOriginalSession() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine)service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            Settings s = new Settings(service);
            s.prefs.edit().putString(Settings.APP, "example.chat").putInt(Settings.MODE, Settings.Mode.SELECTED.id)
                    .putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            service.root = chat();
            service.root.setBoundsInScreen(new Rect());
            event(service, "example.chat");
            idle(800);
            service.onStartPicking();
            idle(50);
            assertTrue(engine.requests.isEmpty());
            service.root = chat();
            service.root.setVisibleToUser(true);
            service.root.setText("fresh selection");
            service.root.setTextSelection(0, 5);
            idle(160);
            assertEquals(List.of("fresh"), engine.requests);

            service.root.setBoundsInScreen(new Rect());
            service.onStartPicking();
            idle(45);
            s.prefs.edit().putBoolean(Settings.ON, false).commit();
            service.root.setBoundsInScreen(new Rect(0, 0, 600, 1200));
            idle(200);
            assertEquals(List.of("fresh"), engine.requests);
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    private static View findText(View root, String label) {
        ArrayList<View> matches = new ArrayList<>();
        root.findViewsWithText(matches, label, View.FIND_VIEWS_WITH_TEXT);
        return matches.stream().filter(v -> v.getVisibility() == View.VISIBLE).findFirst().orElse(null);
    }

    private static void assertCapturable(View window) {
        WindowManager.LayoutParams params = (WindowManager.LayoutParams) window.getLayoutParams();
        assertEquals(0, params.flags & WindowManager.LayoutParams.FLAG_SECURE);
    }

    static void mockEnglish(android.content.Context c) throws Exception {
        java.io.File dir = VoicePack.LIGHT.dir(c);
        dir.mkdirs();
        for (String name : new String[]{"config.json", "model.q8.gguf", "tokenizer.json", "default-voice.safetensors"})
            new java.io.File(dir, name).createNewFile();
    }

    @Test public void speechWorksAloneOrAlongsideTranslationAndStopsOnExit() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine) service.getApplication();
        try {
            mockEnglish(service);
            Settings s = new Settings(service);
            s.prefs.edit().putString(Settings.APP, "example.chat").putInt(Settings.MODE, Settings.Mode.MANUAL.id)
                    .putBoolean(Settings.SPEECH_ON, true).commit();
            service.onServiceConnected();
            service.root = chat("first message", "second message");
            event(service, "example.chat");
            idle(800);
            org.robolectric.shadows.ShadowWindowManagerImpl manager =
                    org.robolectric.shadow.api.Shadow.extract(service.getSystemService(WindowManager.class));
            View speaker = manager.getViews().stream().filter(v -> "点选文字朗读".equals(v.getContentDescription()))
                    .findFirst().orElseThrow();
            assertCapturable(speaker);
            touch(service, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED, service.root.getChild(0), 1000);
            assertTrue(engine.readings.isEmpty());
            assertTrue(engine.requests.isEmpty());
            ClipboardManager clipboard = service.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("", "old clipboard"));
            speaker.performClick();
            idle(50);
            View picker = manager.getViews().stream().filter(v -> v instanceof android.widget.FrameLayout)
                    .findFirst().orElseThrow();
            picker.dispatchTouchEvent(android.view.MotionEvent.obtain(0, 10, 0, 52, 440, 0));
            picker.dispatchTouchEvent(android.view.MotionEvent.obtain(0, 70, 1, 52, 440, 0));
            idle(180);
            assertEquals(List.of("first message"), engine.readings);
            View panel = manager.getViews().stream().filter(v -> findText(v, "停止") != null).findFirst().orElseThrow();
            findText(panel, "停止").performClick();
            assertEquals(1, engine.stopped);
            speaker.performClick();
            idle(35);
            clipboard.setPrimaryClip(ClipData.newPlainText("", "read this aloud"));
            View paste = findText(panel, "粘贴");
            assertEquals("粘贴朗读", paste.getContentDescription());
            paste.performClick();
            assertFalse(manager.getViews().contains(picker));
            panel.dispatchWindowFocusChanged(true);
            idle(350);
            assertTrue(manager.getViews().contains(panel));
            assertEquals(List.of("first message", "read this aloud"), engine.readings);
            assertTrue(engine.requests.isEmpty());
            service.root = window("elsewhere", "should not speak");
            idle(700);
            assertEquals(2, engine.stopped);
            assertFalse(manager.getViews().contains(panel));
            assertTrue(ModelFile.file(service).createNewFile());
            s.prefs.edit().putBoolean(Settings.ON, true).commit();
            service.root = chat("translate this");
            event(service, "example.chat");
            idle(800);
            android.widget.LinearLayout pair = (android.widget.LinearLayout) manager.getViews().stream()
                    .filter(v -> v instanceof android.widget.LinearLayout).findFirst().orElseThrow();
            assertEquals(2, pair.getChildCount());
            assertCapturable(pair);
            assertEquals("点选文字朗读", pair.getChildAt(1).getContentDescription());
            pair.getChildAt(0).performClick();
            service.onPick(52, 440);
            idle(180);
            assertEquals(List.of("translate this"), engine.requests);
            assertEquals(2, engine.readings.size());
        } finally {
            VoicePack.LIGHT.remove(service);
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    @Test @Config(sdk = 28)
    public void runningServiceRebuildsOverlaysWhenAppLanguageChanges() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            new Settings(service).prefs.edit().putString(Settings.APP, "example.chat")
                    .putInt(Settings.MODE, Settings.Mode.COMBINED.id).putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            service.root = chat("sample");
            event(service, "example.chat");
            idle(800);
            org.robolectric.shadows.ShadowWindowManagerImpl windows =
                    org.robolectric.shadow.api.Shadow.extract(service.getSystemService(WindowManager.class));
            assertEquals("点选消息翻译", windows.getViews().get(0).getContentDescription());
            MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
            AppLanguage.choose(activity, AppLanguage.ENGLISH);
            event(service, "example.chat");
            idle(800);
            View button = windows.getViews().stream().filter(v -> "Translate a message".equals(v.getContentDescription()))
                    .findFirst().orElseThrow();
            button.performClick();
            idle(40);
            View panel = windows.getViews().stream()
                    .filter(v -> v.getLayoutParams() instanceof WindowManager.LayoutParams params
                            && params.type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
                    .filter(v -> findText(v, "Paste") != null)
                    .findFirst().orElseThrow();
            View paste = findText(panel, "Paste");
            assertEquals("Paste", ((android.widget.TextView) paste).getText().toString());
            assertEquals("Paste to translate", paste.getContentDescription());
            assertTrue(new Settings(service).enabled);
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    @Test public void independentAppsFilterButtonsAndKeepSpeechSelectionExplicit() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine) service.getApplication();
        try {
            mockEnglish(service);
            assertTrue(ModelFile.file(service).createNewFile());
            Settings s = new Settings(service);
            s.prefs.edit().putStringSet(Settings.APPS, Set.of("translate.app"))
                    .putStringSet(Settings.SPEECH_APPS, Set.of("example.chat"))
                    .putInt(Settings.MODE, Settings.Mode.MANUAL.id)
                    .putInt(Settings.SPEECH_MODE, Settings.Mode.SELECTED.id)
                    .putBoolean(Settings.ON, true).putBoolean(Settings.SPEECH_ON, true).commit();
            service.onServiceConnected();
            org.robolectric.shadows.ShadowWindowManagerImpl manager =
                    org.robolectric.shadow.api.Shadow.extract(service.getSystemService(WindowManager.class));
            service.root = chat();
            service.root.setVisibleToUser(true);
            service.root.setText("read this part");
            service.root.setTextSelection(5, 9);
            event(service, "example.chat");
            idle(800);
            assertEquals(1, manager.getViews().size());
            View speaker = manager.getViews().get(0);
            assertEquals("点选文字朗读", speaker.getContentDescription());
            touch(service, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED, service.root, 1000);
            service.onStartPicking();
            idle(160);
            assertTrue(engine.requests.isEmpty());
            assertTrue(engine.readings.isEmpty());
            speaker.performClick();
            idle(160);
            assertEquals(List.of("this"), engine.readings);

            service.root = window("translate.app", "translate this");
            event(service, "translate.app");
            idle(800);
            assertEquals(1, engine.stopped);
            assertEquals(1, manager.getViews().size());
            assertEquals("点选消息翻译", manager.getViews().get(0).getContentDescription());
            service.onStartSpeaking();
            idle(160);
            assertEquals(1, manager.getViews().size());
            service.onStartPicking();
            service.onPick(52, 440);
            idle(160);
            assertEquals(List.of("translate this"), engine.requests);
            assertEquals(1, engine.readings.size());

            s.prefs.edit().putInt(Settings.SPEECH_MODE, Settings.Mode.MANUAL.id).commit();
            service.root = chat("point here");
            event(service, "example.chat");
            idle(800);
            service.onStartSpeaking();
            assertTrue(manager.getViews().stream().anyMatch(v -> findText(v, "点一下要朗读的文字") != null));
            assertFalse(manager.getViews().stream().anyMatch(v -> findText(v, "粘贴") != null));
            service.onPick(52, 440);
            idle(160);
            assertEquals(List.of("this", "point here"), engine.readings);
        } finally {
            VoicePack.LIGHT.remove(service);
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    @Test public void combinedModeChoosesOneActionAndReleasesPicker() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine) service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            Settings s = new Settings(service);
            s.prefs.edit().putString(Settings.APP, "example.chat").putInt(Settings.MODE, Settings.Mode.COMBINED.id)
                    .putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            service.root = chat("pointed message", "another");
            event(service, "example.chat");
            idle(800);
            ClipboardManager clipboard = service.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("", "old clipboard"));
            touch(service, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED, service.root.getChild(0), 1000);
            org.robolectric.shadows.ShadowWindowManagerImpl manager =
                    org.robolectric.shadow.api.Shadow.extract(service.getSystemService(WindowManager.class));
            View button = manager.getViews().stream().filter(v -> v instanceof android.widget.ImageButton)
                    .findFirst().orElseThrow();
            assertCapturable(button);
            button.performClick();
            idle(30);
            assertTrue(engine.requests.isEmpty());
            View picker = manager.getViews().stream().filter(v -> v instanceof android.widget.FrameLayout)
                    .findFirst().orElseThrow();
            assertCapturable(picker);
            picker.dispatchTouchEvent(android.view.MotionEvent.obtain(0, 10, 0, 52, 440, 0));
            picker.dispatchTouchEvent(android.view.MotionEvent.obtain(0, 70, 1, 52, 440, 0));
            idle(160);
            assertEquals(List.of("pointed message"), engine.requests);
            assertFalse(manager.getViews().contains(picker));

            button.performClick();
            idle(30);
            assertTrue(manager.getViews().contains(picker));
            View panel = manager.getViews().stream().filter(v -> findText(v, "粘贴") != null)
                    .findFirst().orElseThrow();
            clipboard.setPrimaryClip(ClipData.newPlainText("", "explicit paste"));
            assertTrue(findText(panel, "粘贴").performClick());
            assertFalse(manager.getViews().contains(picker));
            panel.dispatchWindowFocusChanged(true);
            idle(350);
            assertEquals(List.of("pointed message", "explicit paste"), engine.requests);
            assertNotNull(findText(panel, "test output"));
            assertCapturable(panel);
            assertTrue(manager.getViews().contains(panel));
            assertNull(shadowOf(engine).getNextStartedActivity());
            button.performClick();
            findText(panel, "×").performClick();
            assertFalse(manager.getViews().contains(picker));
            button.performClick();
            idle(10100);
            assertFalse(manager.getViews().contains(picker));
            assertFalse(manager.getViews().contains(panel));
            assertEquals(View.VISIBLE, button.getVisibility());
            assertEquals(2, engine.requests.size());
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    @Test public void pasteReusesPanelReadsOnceAndReturnsFocusWithoutOpeningActivity() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine)service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            new Settings(service).prefs.edit().putString(Settings.APP, "example.chat")
                    .putInt(Settings.MODE, Settings.Mode.SELECTED.id).putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            service.root = chat();
            service.root.setBoundsInScreen(new Rect());
            event(service, "example.chat");
            idle(800);
            service.onStartPicking();
            idle(200);
            org.robolectric.shadows.ShadowWindowManagerImpl manager =
                    org.robolectric.shadow.api.Shadow.extract(service.getSystemService(WindowManager.class));
            View panel = manager.getViews().stream().filter(v -> findText(v, "粘贴") != null)
                    .findFirst().orElseThrow();
            AtomicInteger detaches = new AtomicInteger();
            panel.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) {}
                @Override public void onViewDetachedFromWindow(View v) { detaches.incrementAndGet(); }
            });
            ClipboardManager clipboard = service.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("", "  copied text  "));
            assertTrue(engine.requests.isEmpty());
            assertTrue(findText(panel, "粘贴").performClick());
            panel.dispatchWindowFocusChanged(true);
            clipboard.setPrimaryClip(ClipData.newPlainText("", "unrelated"));
            panel.dispatchWindowFocusChanged(false);
            panel.dispatchWindowFocusChanged(true);
            idle(350);
            assertEquals(List.of("copied text"), engine.requests);
            assertNotNull(findText(panel, "test output"));
            assertNull(findText(panel, "请先复制"));
            assertTrue(manager.getViews().contains(panel));
            assertEquals(0, detaches.get());
            assertNull(shadowOf(engine).getNextStartedActivity());
            WindowManager.LayoutParams params = (WindowManager.LayoutParams) panel.getLayoutParams();
            assertNotEquals(0, params.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    @Test public void longPressAndTripleTapWorkOnOldRightSideMessages() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine) service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            Settings settings = new Settings(service);
            settings.prefs.edit().putString(Settings.APP, "example.chat")
                    .putInt(Settings.MODE, Settings.Mode.MANUAL.id)
                    .putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            service.root = chat("old", ">右侧消息");
            event(service, "example.chat");
            idle(800);
            AccessibilityNodeInfo target = service.root.getChild(1);
            // A context menu can own the foreground window when the message reports a long press.
            AccessibilityWindowInfo menu = AccessibilityWindowInfo.obtain();
            shadowOf(menu).setId(45);
            shadowOf(service.root).setAccessibilityWindowInfo(menu);
            touch(service, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED, target, 1200);
            event(service, "example.chat");
            idle(600);
            assertEquals(Arrays.asList(">右侧消息"), engine.requests);
            service.root = chat("old", ">右侧消息");
            touch(service, AccessibilityEvent.TYPE_VIEW_CLICKED, target, 2000);
            touch(service, AccessibilityEvent.TYPE_VIEW_CLICKED, target, 2190);
            assertEquals(1, engine.requests.size());
            touch(service, AccessibilityEvent.TYPE_VIEW_CLICKED, target, 2360);
            assertEquals(Arrays.asList(">右侧消息", ">右侧消息"), engine.requests);
            settings.prefs.edit().putInt(Settings.MODE, Settings.Mode.SELECTED.id).commit();
            touch(service, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED, target, 3300);
            assertEquals(2, engine.requests.size());
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    @Test public void manualModeSkipsAutoAndPickerChecksCurrentPackage() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine)service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            Settings settings = new Settings(service);
            settings.prefs.edit().putString(Settings.APP, "example.chat")
                    .putBoolean(Settings.ON, true).putInt(Settings.MODE, Settings.Mode.MANUAL.id).commit();
            service.onServiceConnected();
            service.root = chat("old");
            event(service, "example.chat");
            idle(800);
            service.root = chat("old", "new");
            event(service, "example.chat");
            idle(800);
            assertTrue(engine.requests.isEmpty());
            org.robolectric.shadows.ShadowWindowManagerImpl manager =
                    org.robolectric.shadow.api.Shadow.extract(service.getSystemService(android.view.WindowManager.class));
            android.view.View button = manager.getViews().stream()
                    .filter(v -> "点选消息翻译".contentEquals(String.valueOf(v.getContentDescription())))
                    .findFirst().orElseThrow();
            assertTrue(button.performClick());
            idle(30);
            android.view.View picker = manager.getViews().stream()
                    .filter(v -> v instanceof android.widget.FrameLayout).findFirst().orElseThrow();
            picker.dispatchTouchEvent(android.view.MotionEvent.obtain(0, 10, 0, 52, 440, 0));
            picker.dispatchTouchEvent(android.view.MotionEvent.obtain(0, 70, 1, 52, 440, 0));
            idle(160);
            assertEquals(Arrays.asList("old"), engine.requests);
            assertFalse(manager.getViews().contains(picker));
            service.onStartPicking();
            service.onPick(52, 530);
            service.root.setPackageName("other.app");
            idle(800);
            assertEquals(1, engine.requests.size());
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }

    @Test public void newMessagesNeverTriggerTranslationEvenWithOldPreferences() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine)service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            Settings settings = new Settings(service);
            settings.prefs.edit().putString(Settings.APP, "example.chat")
                    .putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            service.root = chat("history");
            event(service, "other.app");
            idle(800);
            assertEquals(0, service.reads.get());
            event(service, "example.chat");
            idle(1200);
            assertTrue("foreground should be checked", service.reads.get() > 0);
            assertTrue(engine.requests.isEmpty());
            service.root = chat("history", ">mine", "hello", "hello");
            event(service, "example.chat");
            event(service, "example.chat");
            idle(1200);
            assertTrue(engine.requests.isEmpty());
            for (int previousMode : new int[]{0, 1, 2, 3, 4}) {
                settings.prefs.edit().putInt(Settings.MODE, previousMode).commit();
                service.root = chat("history");
                event(service, "example.chat");
                idle(1100);
                service.root = chat("history", "new message");
                event(service, "example.chat");
                idle(1500);
                assertTrue(engine.requests.isEmpty());
            }
            settings.prefs.edit().putBoolean(Settings.ON, false).commit();
            service.root = chat("hello", "after pause");
            event(service, "example.chat");
            idle(1200);
            assertTrue(engine.requests.isEmpty());
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }
}
