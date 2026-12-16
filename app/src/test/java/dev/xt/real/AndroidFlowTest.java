package dev.xt.real;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.PersistableBundle;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import android.widget.EditText;
import android.widget.ListView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowDialog;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Set;
import java.util.List;
import java.util.HashSet;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
public class AndroidFlowTest {
    @Test public void oldSettingsKeepScopeAndAllowAutomaticSources() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        new Settings(activity).prefs.edit().putString(Settings.APP, "com.tencent.mm")
                .putString(Settings.FROM, "jpn_Jpan").commit();
        Settings old = new Settings(activity);
        assertEquals(Set.of("com.tencent.mm"), old.apps);
        assertEquals("jpn_Jpan", old.from);
        old.prefs.edit().putStringSet(Settings.APPS,
                Set.of("one.chat", "second.chat", activity.getPackageName())).commit();
        old.direction(Set.of("eng_Latn", "jpn_Jpan"), "zho_Hans");
        Settings multi = new Settings(activity);
        assertEquals(Set.of("one.chat", "second.chat"), multi.apps);
        assertEquals(Settings.DETECT, multi.from);
        assertEquals(Set.of("eng_Latn", "jpn_Jpan"), multi.sources);
        multi.direction(Set.of(), "zho_Hans");
        assertEquals(Settings.DETECT, new Settings(activity).from);
        assertTrue(new Settings(activity).sources.isEmpty());
        multi.prefs.edit().putStringSet(Settings.APPS, Set.of()).commit();
        assertTrue(new Settings(activity).apps.isEmpty());
    }

    @Test public void sourcePickerSwitchesBetweenSingleMultiAndAll() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.selectLanguage(true);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        android.widget.ListView list = dialog.getListView();
        assertTrue(list.isItemChecked(1));
        list.performItemClick(null, 3, 3);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertEquals(Set.of("eng_Latn", "jpn_Jpan"), new Settings(activity).sources);
        activity.selectLanguage(true);
        dialog = ShadowAlertDialog.getLatestAlertDialog();
        list = dialog.getListView();
        assertTrue(list.isItemChecked(1));
        assertTrue(list.isItemChecked(3));
        list.performItemClick(null, 0, 0);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertTrue(new Settings(activity).sources.isEmpty());
        new Settings(activity).direction(Set.of("heb_Hebr", "jpn_Jpan"), "zho_Hans");
        activity.selectLanguage(true);
        dialog = ShadowAlertDialog.getLatestAlertDialog();
        dialog.getListView().performItemClick(null, 1, 1);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertEquals(Set.of("eng_Latn", "heb_Hebr", "jpn_Jpan"), new Settings(activity).sources);
    }

    @Test @Config(application = ServiceFlowTest.RecordingEngine.class)
    public void selectionMenuOnlyTranslatesExplicitInput() throws Exception {
        ServiceFlowTest.RecordingEngine engine = (ServiceFlowTest.RecordingEngine)
                org.robolectric.RuntimeEnvironment.getApplication();
        assertTrue(ModelFile.file(engine).createNewFile());
        try {
            Intent intent = new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                    .putExtra(Intent.EXTRA_PROCESS_TEXT, "selected phrase");
            SelectedTextActivity activity = Robolectric.buildActivity(SelectedTextActivity.class, intent).setup().get();
            assertEquals(java.util.List.of("selected phrase"), engine.requests);
            assertEquals(android.app.Activity.RESULT_CANCELED, shadowOf(activity).getResultCode());
            assertFalse(new Settings(engine).enabled);
            activity.finish();
        } finally { ModelFile.file(engine).delete(); }
    }

    @Test public void defaultIsOffAndModelPickerIsLocalOnly() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertFalse(new Settings(activity).enabled);
        activity.primary();
        AlertDialog model = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(model.isShowing());
        model.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Intent picker = shadowOf(activity).getNextStartedActivityForResult().intent;
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, picker.getAction());
        assertTrue(picker.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false));
        assertFalse(new Settings(activity).enabled);
    }

    @Test public void swappingLanguagesDoesNotActivateService() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        activity.swap();
        Settings s = new Settings(activity);
        assertEquals("zho_Hans", s.from);
        assertEquals("eng_Latn", s.to);
        assertFalse(s.enabled);
    }

    @Test public void ignoresUnselectedWindowPasswordEditableAndInvisibleNodes() {
        AccessibilityNodeInfo root = node("", 0, 0);
        root.setBoundsInScreen(new Rect(0, 0, 400, 800));
        AccessibilityNodeInfo pw = node("password", 20, 110);
        pw.setPassword(true);
        AccessibilityNodeInfo input = node("draft", 20, 640);
        input.setEditable(true);
        AccessibilityNodeInfo hidden = node("hidden", 20, 210);
        hidden.setVisibleToUser(false);
        AccessibilityNodeInfo secret = node("private", 20, 310);
        secret.setAccessibilityDataSensitive(true);
        for (AccessibilityNodeInfo n : new AccessibilityNodeInfo[]{pw, input, hidden, secret,
                node("title", 50, 12), node("reply", 260, 450), node("message", 20, 390)}) {
            shadowOf(root).addChild(n);
        }
        assertNull(new ScreenReader("unrelated.app", 1f).at(root, 45, 410));
        for (int y : new int[]{120, 220, 320, 660})
            assertNull(new ScreenReader("example.chat", 1f).at(root, 45, y));
        assertEquals("message", new ScreenReader("example.chat", 1f).at(root, 45, 410));
        assertEquals("reply", new ScreenReader("example.chat", 1f).at(root, 270, 470));
    }

    @Test public void explicitSelectionReadsCustomBubbleButHonorsSensitiveRegions() {
        AccessibilityNodeInfo root = node("", 0, 0);
        root.setBoundsInScreen(new Rect(0, 0, 400, 800));
        AccessibilityNodeInfo right = node("", 250, 310);
        right.setClassName("android.view.View");
        right.setContentDescription("custom bubble");
        AccessibilityNodeInfo editor = node("draft", 20, 510);
        editor.setEditable(true);
        AccessibilityNodeInfo pw = node("password", 20, 585);
        pw.setPassword(true);
        AccessibilityNodeInfo secret = node("personal", 20, 660);
        secret.setAccessibilityDataSensitive(true);
        for (AccessibilityNodeInfo n : new AccessibilityNodeInfo[]{right, editor, pw, secret})
            shadowOf(root).addChild(n);
        assertEquals("custom bubble", new ScreenReader("example.chat", 1f).at(root, 280, 320));
        assertEquals("custom bubble", new ScreenReader("example.chat", 1f).forGesture(right));
        assertNull(new ScreenReader("different.app", 1f).forGesture(right));
        for (int y : new int[]{520, 600, 680, 780})
            assertNull(new ScreenReader("example.chat", 1f).at(root, 26, y));
        assertNull(new ScreenReader("example.chat", 1f).forGesture(pw));
        assertNull(new ScreenReader("example.chat", 1f).forGesture(editor));
        shadowOf(root).addChild(node("another", 14, 180));
        assertNull(new ScreenReader("example.chat", 1f).forGesture(root));
    }

    @Test public void pickerAllowsSmallMarginsButNeverGuessesBetweenMessagesOrThroughInputs() {
        AccessibilityNodeInfo root = node("", 0, 0);
        root.setBoundsInScreen(new Rect(0, 0, 400, 800));
        shadowOf(root).addChild(node("one", 40, 300));
        shadowOf(root).addChild(node("two", 40, 350));
        assertEquals("one", new ScreenReader("example.chat", 1f).at(root, 33, 320));
        assertNull(new ScreenReader("example.chat", 1f).at(root, 31, 320));
        assertNull(new ScreenReader("example.chat", 1f).at(root, 85, 345));
        AccessibilityNodeInfo input = node("private", 15, 300);
        input.setEditable(true);
        shadowOf(root).addChild(input);
        assertNull(new ScreenReader("example.chat", 1f).at(root, 33, 320));
        assertNull(new ScreenReader("example.chat", 1f).at(root, 90, 320));
    }

    @Test public void longClickableBubbleMayLabelDecorativeChildren() {
        AccessibilityNodeInfo bubble = node("", 40, 300);
        bubble.setClassName("android.view.ViewGroup");
        bubble.setContentDescription("custom text");
        bubble.setLongClickable(true);
        shadowOf(bubble).addChild(node("", 40, 300));
        assertEquals("custom text", new ScreenReader("example.chat", 1f).at(bubble, 45, 305));
        shadowOf(bubble).addChild(node("precise text", 40, 300));
        assertEquals("precise text", new ScreenReader("example.chat", 1f).at(bubble, 45, 305));
    }

    @Test public void nestedSelectionIsOneRangeButSeparateSelectionsAreAmbiguous() {
        AccessibilityNodeInfo root = node("", 0, 0);
        root.setBoundsInScreen(new Rect(0, 0, 400, 800));
        AccessibilityNodeInfo parent = node("hello world", 40, 300);
        parent.setTextSelection(0, 5);
        AccessibilityNodeInfo child = node("hello world", 40, 300);
        child.setTextSelection(5, 0);
        shadowOf(parent).addChild(child);
        shadowOf(root).addChild(parent);
        assertEquals("hello", new ScreenReader("example.chat", 1f).selected(root));
        assertEquals("hello", new ScreenReader("example.chat", 1f).at(root, 50, 310, true));
        assertEquals("hello world", new ScreenReader("example.chat", 1f).at(root, 50, 310));
        AccessibilityNodeInfo other = node("hello", 40, 400);
        other.setTextSelection(0, 5);
        shadowOf(root).addChild(other);
        assertNull(new ScreenReader("example.chat", 1f).selected(root));
    }

    @Test public void pasteOnlyAcceptsOrdinaryText() {
        ClipData secret = ClipData.newPlainText("", "sensitive");
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
        secret.getDescription().setExtras(extras);
        assertNull(TranslationOverlay.plainText(secret));
        assertNull(TranslationOverlay.plainText(ClipData.newRawUri("", android.net.Uri.parse("content://private"))));
        assertNull(TranslationOverlay.plainText(null));
        assertEquals("copied text", TranslationOverlay.plainText(ClipData.newPlainText("", "  copied text  ")));
    }

    private AccessibilityNodeInfo node(String text, int x, int y) {
        AccessibilityNodeInfo node = AccessibilityNodeInfo.obtain();
        node.setPackageName("example.chat");
        node.setClassName("android.widget.TextView");
        node.setText(text);
        node.setBoundsInScreen(new Rect(x, y, x + 110, y + 40));
        node.setVisibleToUser(true);
        return node;
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void homeFitsPhoneAndShowsSetupAction() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        View root = ((ViewGroup)activity.findViewById(android.R.id.content)).getChildAt(0);
        root.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1550, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 780, 1550);
        View action = find(root, "导入离线模型");
        assertNotNull(action);
        assertTrue(action.isShown());
        assertTrue(action.getWidth() > 250);
        Bitmap bitmap = Bitmap.createBitmap(780, 1550, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        File dest = new File("build/reports/home.png");
        dest.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(dest)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
        }
    }

    private View find(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView)view).getText())) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), text);
                if (match != null) return match;
            }
        }
        return null;
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void threeExplicitModesAndConfirmationControlsChanges() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(3, Settings.Mode.values().length);
        assertEquals(Settings.Mode.COMBINED, Settings.Mode.fromId(4));
        assertEquals(Settings.Mode.SELECTED, Settings.Mode.fromId(0));
        assertEquals(Settings.Mode.SELECTED, Settings.Mode.fromId(2));
        activity.selectMode();
        Dialog dialog = ShadowDialog.getLatestDialog();
        View body = renderSheet(dialog, "modes", false);
        assertNull(find(body, "仅自动"));
        assertNotNull(find(body, "选中文本翻译"));
        assertNotNull(find(body, "点选 + 粘贴"));
        View manual = (View) find(body, "仅手动").getParent().getParent();
        manual.performClick();
        assertTrue(manual.isSelected());
        assertEquals(Settings.Mode.SELECTED, new Settings(activity).mode);
        find(body, "完成").performClick();
        assertEquals(Settings.Mode.MANUAL, new Settings(activity).mode);

        android.graphics.drawable.Drawable icon = new Ui(activity).bubble();
        Bitmap bitmap = Bitmap.createBitmap(156, 156, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, 156, 156);
        icon.draw(new Canvas(bitmap));
        save(bitmap, "floating");
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void combinedPanelShowsBothActionsAndDismissesTouchLayer() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        new Settings(activity).prefs.edit().putString(Settings.THEME, Settings.Theme.ROSE.name()).commit();
        Ui ui = new Ui(activity);
        int[] dismissals = {0};
        TranslationOverlay overlay = new TranslationOverlay(activity, () -> {});
        overlay.offerPick(() -> dismissals[0]++);
        try {
            org.robolectric.shadows.ShadowWindowManagerImpl manager =
                    org.robolectric.shadow.api.Shadow.extract(activity.getSystemService(android.view.WindowManager.class));
            View panel = manager.getViews().stream().filter(v -> find(v, "粘贴") != null)
                    .findFirst().orElseThrow();
            int width = ui.dp(292);
            panel.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1320, View.MeasureSpec.AT_MOST));
            panel.layout(0, 0, width, panel.getMeasuredHeight());
            assertNotNull(find(panel, activity.getString(R.string.overlay_title, "点选文字")));
            View paste = find(panel, "粘贴");
            assertTrue(paste.isShown());
            assertEquals("粘贴翻译", paste.getContentDescription());
            assertTrue(paste.getHeight() >= ui.dp(48));
            assertTrue(paste.getWidth() < ui.dp(80));
            assertTrue(paste.getBackground() instanceof android.graphics.drawable.InsetDrawable);
            assertTrue(find(panel, "×").getRight() <= panel.getWidth());
            Bitmap bitmap = Bitmap.createBitmap(width, panel.getHeight(), Bitmap.Config.ARGB_8888);
            panel.draw(new Canvas(bitmap));
            save(bitmap, "combined");
            find(panel, "×").performClick();
            assertEquals(1, dismissals[0]);
            overlay.offerPaste("请先复制要翻译的文字。");
            width = ui.dp(356);
            panel.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1320, View.MeasureSpec.AT_MOST));
            panel.layout(0, 0, width, panel.getMeasuredHeight());
            assertTrue(paste.isShown());
            bitmap = Bitmap.createBitmap(width, panel.getHeight(), Bitmap.Config.ARGB_8888);
            panel.draw(new Canvas(bitmap));
            save(bitmap, "paste");
        } finally {
            overlay.clear();
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void previewThemeOnlyCommitsOnDone() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(Settings.Theme.COAST, Settings.Theme.current(activity));
        Set<Integer> accents = new HashSet<>();
        for (Settings.Theme theme : Settings.Theme.values()) accents.add(new Ui(activity, theme).accent);
        assertEquals(6, accents.size());
        activity.selectTheme();
        Dialog dialog = ShadowDialog.getLatestDialog();
        View body = renderSheet(dialog, "themes", false);
        View purple = (View) find(body, "鸢尾紫").getParent().getParent();
        purple.performClick();
        assertTrue(purple.isSelected());
        assertEquals(Settings.Theme.COAST, Settings.Theme.current(activity));
        find(body, "×").performClick();
        assertEquals(Settings.Theme.COAST, Settings.Theme.current(activity));
        activity.selectTheme();
        body = ShadowDialog.getLatestDialog().findViewById(android.R.id.content);
        ((View) find(body, "鸢尾紫").getParent().getParent()).performClick();
        find(body, "完成").performClick();
        assertEquals(Settings.Theme.IRIS, Settings.Theme.current(activity));
        assertEquals(new Ui(activity, Settings.Theme.IRIS).accent, new Ui(activity).accent);
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(application = ServiceFlowTest.RecordingEngine.class)
    public void trialTranslatesOnDemandAndDropsEditedResult() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ServiceFlowTest.RecordingEngine engine = (ServiceFlowTest.RecordingEngine) activity.getApplication();
        engine.output = "明天有空一起喝杯咖啡吗？";
        assertTrue(ModelFile.file(activity).createNewFile());
        try {
            activity.trial();
            Dialog dialog = ShadowDialog.getLatestDialog();
            EditText input = dialog.findViewById(android.R.id.edit);
            View body = dialog.findViewById(android.R.id.content);
            assertTrue(engine.requests.isEmpty());
            find(body, "翻译").performClick();
            shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(List.of(activity.getString(R.string.trial_english)), engine.requests);
            assertNotNull(find(body, engine.output));
            renderSheet(dialog, "trial", false);
            assertEquals(View.VISIBLE, find(body, "复制译文").getVisibility());
            find(body, "复制译文").performClick();
            assertEquals(engine.output, TranslationOverlay.plainText(
                    activity.getSystemService(android.content.ClipboardManager.class).getPrimaryClip()));
            find(body, "清空").performClick();
            assertEquals(0, input.length());
            assertNull(find(body, engine.output));
            assertFalse(find(body, "翻译").isEnabled());
            input.setText("a".repeat(2001));
            assertFalse(find(body, "翻译").isEnabled());
            input.setText("new text");
            find(body, "翻译").performClick();
            input.setText("edited before result");
            shadowOf(android.os.Looper.getMainLooper()).idle();
            assertNull(find(body, engine.output));
            engine.success = false;
            engine.output = "翻译失败，请稍后重试";
            find(body, "翻译").performClick();
            shadowOf(android.os.Looper.getMainLooper()).idle();
            assertNotNull(find(body, engine.output));
            assertEquals(View.INVISIBLE, find(body, "复制译文").getVisibility());
            dialog.dismiss();
        } finally {
            ModelFile.file(activity).delete();
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void appSearchAndSelectedFilterPreserveOffscreenChoices() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        AppPicker picker = new AppPicker(activity, Set.of("sample.chat"));
        ResolveInfo info = new ResolveInfo();
        info.activityInfo = activity.getPackageManager().getActivityInfo(activity.getComponentName(), 0);
        picker.bind(List.of(new AppPicker.App("浏览器", "sample.browser", info),
                new AppPicker.App("聊天", "sample.chat", info),
                new AppPicker.App("阅读", "sample.reader", info)));
        Set<String> result = new HashSet<>();
        picker.show(result::addAll);
        Dialog dialog = ShadowDialog.getLatestDialog();
        View body = renderSheet(dialog, "apps", true);
        ListView list = dialog.findViewById(android.R.id.list);
        EditText search = dialog.findViewById(android.R.id.edit);
        assertEquals("sample.chat", picker.getItem(0).pkg);
        search.setText("BROWSER");
        assertEquals(1, list.getCount());
        list.performItemClick(null, 0, 0);
        search.setText("阅读");
        assertEquals("sample.reader", picker.getItem(0).pkg);
        search.setText("");
        find(body, activity.getString(R.string.selected_apps_count, 2)).performClick();
        assertEquals(2, list.getCount());
        assertTrue(result.isEmpty());
        find(body, "完成").performClick();
        assertEquals(Set.of("sample.chat", "sample.browser"), result);
    }

    private View renderSheet(Dialog dialog, String name, boolean tall) throws Exception {
        View body = ((ViewGroup) dialog.findViewById(android.R.id.content)).getChildAt(0);
        body.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1320, tall ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST));
        body.layout(0, 0, 780, body.getMeasuredHeight());
        Bitmap bitmap = Bitmap.createBitmap(780, body.getHeight(), Bitmap.Config.ARGB_8888);
        body.draw(new Canvas(bitmap));
        save(bitmap, name);
        return body;
    }

    private void save(Bitmap bitmap, String name) throws Exception {
        File dest = new File("build/reports/" + name + ".png");
        dest.getParentFile().mkdirs();
        try (FileOutputStream out = new FileOutputStream(dest)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
        }
    }
}
