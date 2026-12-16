package dev.xt.real;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Set;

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
        assertNull(new ScreenReader("unrelated.app", 1f).read(root));
        ScreenReader.Snapshot snapshot = new ScreenReader("example.chat", 1f).read(root);
        assertEquals(2, snapshot.lines.size());
        assertEquals("message", snapshot.lines.get(0).text);
        assertTrue(snapshot.lines.get(0).incoming);
        assertFalse(snapshot.lines.get(1).incoming);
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
}
