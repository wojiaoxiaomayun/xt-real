package dev.xt.real;

import android.graphics.Rect;
import android.os.Looper;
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
@Config(sdk = {28, 35}, application = ServiceFlowTest.RecordingEngine.class)
public class ServiceFlowTest {
    public static class RecordingEngine extends Engine {
        final List<String> requests = new ArrayList<>();
        Job mostRecent;
        @Override Job translate(String text, Settings settings, Listener listener) {
            requests.add(text);
            mostRecent = new Job(listener);
            mostRecent.publish("test output", true);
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

    @Test public void newAppRebuildsBaselineEvenWithSameWindowId() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine)service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            new Settings(service).prefs.edit().putStringSet(Settings.APPS, Set.of("example.chat", "another.chat"))
                    .putBoolean(Settings.ON, true).commit();
            service.onServiceConnected();
            service.root = chat("history");
            event(service, "example.chat");
            idle(800);
            service.root = window("another.chat", "history", "not new");
            event(service, "another.chat");
            idle(800);
            assertTrue(engine.requests.isEmpty());
            service.root = window("another.chat", "history", "not new", "second app");
            event(service, "another.chat");
            idle(800);
            assertEquals(Arrays.asList("second app"), engine.requests);
            service.root = window("unselected", "second app", "do not read");
            event(service, "unselected");
            idle(800);
            service.root = chat("history");
            event(service, "example.chat");
            idle(800);
            service.root = chat("history", "first app");
            event(service, "example.chat");
            idle(800);
            assertEquals(Arrays.asList("second app", "first app"), engine.requests);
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
                    .putInt(Settings.MODE, Settings.SELECTED).putBoolean(Settings.ON, true).commit();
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

    @Test public void longPressAndTripleTapWorkOnOldRightSideMessages() throws Exception {
        ServiceController<ChatService> controller = Robolectric.buildService(ChatService.class).create();
        ChatService service = controller.get();
        RecordingEngine engine = (RecordingEngine) service.getApplication();
        try {
            assertTrue(ModelFile.file(service).createNewFile());
            Settings settings = new Settings(service);
            settings.prefs.edit().putString(Settings.APP, "example.chat")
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
            settings.prefs.edit().putInt(Settings.MODE, Settings.AUTO).commit();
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
                    .putBoolean(Settings.ON, true).putInt(Settings.MODE, Settings.MANUAL).commit();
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

    @Test public void onlyNewIncomingMessagesReachTheEngineAndPauseIsImmediate() throws Exception {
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
            assertTrue("baseline should be scanned", service.reads.get() > 0);
            assertTrue(engine.requests.isEmpty());
            service.root = chat("history", ">mine", "hello", "hello");
            event(service, "example.chat");
            event(service, "example.chat");
            idle(1200);
            assertEquals(Arrays.asList("hello", "hello"), engine.requests);
            settings.prefs.edit().putBoolean(Settings.ON, false).commit();
            service.root = chat("hello", "after pause");
            event(service, "example.chat");
            idle(1200);
            assertEquals(2, engine.requests.size());
        } finally {
            ModelFile.file(service).delete();
            controller.destroy();
        }
    }
}
