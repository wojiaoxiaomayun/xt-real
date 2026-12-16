package dev.xt.real;

import android.graphics.Rect;
import android.os.Build;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Collect only visible, non-editable text. All binder calls run on the scan worker. */
final class ScreenReader {
    private static final Pattern NON_MESSAGE = Pattern.compile(
            "(^|_)(avatar|time|timestamp|date|nickname|sender|username|status|toolbar|badge|subtitle|action|reaction|divider|title|hint)(_|$)");
    private static final int MAX_NODES = 360;
    private final Rect screen = new Rect();
    private final List<Item> items = new ArrayList<>();
    private int count, headerBottom, composerTop;
    private final String pkg;
    private final float density;
    private boolean manual;
    private boolean selectionOnly;
    private boolean pointBlocked;
    private int touchX, touchY;

    static final class Snapshot {
        final int window;
        int heading;
        final List<MessageDelta.Line> lines = new ArrayList<>();
        Snapshot(int window) { this.window = window; }
    }

    private static final class Item {
        final Rect rect;
        final String text;
        Item(Rect rect, String text) { this.rect = rect; this.text = text; }
    }

    ScreenReader(String pkg, float density) {
        this.pkg = pkg;
        this.density = density;
    }

    // Read the live range when the user presses 译; never reuse an earlier selection.
    String selected(AccessibilityNodeInfo root) {
        selectionOnly = true;
        if (!collectTargets(root, -1, -1) || items.size() != 1) return null;
        return items.get(0).text;
    }

    private void selection(AccessibilityNodeInfo node, Rect bounds) {
        int a = node.getTextSelectionStart(), b = node.getTextSelectionEnd();
        if (a < 0 || b < 0 || a == b) return;
        int start = Math.min(a, b), end = Math.max(a, b);
        CharSequence text = node.getText();
        if (text == null || end > text.length() || end - start > 2000) return;
        String range = text.subSequence(start, end).toString().trim();
        if (!range.isEmpty()) items.add(new Item(bounds, range));
    }

    // A click may be reported on a bubble's container, with its text on a child.
    // Refuse to guess between distinct messages. The picker can disambiguate them.
    String forGesture(AccessibilityNodeInfo source) {
        if (!collectTargets(source, -1, -1)) return null;
        String result = null;
        for (Item item : items) {
            if (result != null && !item.text.equals(result)) return null;
            result = item.text;
        }
        return result;
    }

    String at(AccessibilityNodeInfo root, int x, int y) {
        if (x < 0 || y < 0 || !collectTargets(root, x, y) || pointBlocked) return null;
        Item best = null;
        for (Item item : items) {
            if (!item.rect.contains(x, y)) continue;
            if (best == null || best.rect.contains(item.rect)) best = item;
        }
        return best == null ? null : best.text;
    }

    private boolean collectTargets(AccessibilityNodeInfo root, int x, int y) {
        if (root == null || !pkg.contentEquals(safe(root.getPackageName()))) return false;
        root.getBoundsInScreen(screen);
        if (screen.isEmpty() || (x >= 0 && !screen.contains(x, y))) return false;
        manual = true;
        touchX = x;
        touchY = y;
        visit(root, 0, new Snapshot(root.getWindowId()));
        return true;
    }

    Snapshot read(AccessibilityNodeInfo root) {
        if (!pkg.contentEquals(safe(root.getPackageName()))) return null;
        root.getBoundsInScreen(screen);
        if (screen.isEmpty()) return null;
        headerBottom = screen.top + Math.min((int) (density * 76), screen.height() / 5);
        composerTop = screen.bottom - (int) (density * 32);
        Snapshot snapshot = new Snapshot(root.getWindowId());
        visit(root, 0, snapshot);
        items.sort(Comparator.comparingInt((Item x) -> x.rect.top).thenComparingInt(x -> x.rect.left));
        Item last = null;
        for (Item item : items) {
            if (item.rect.centerY() >= composerTop) continue;
            if (last != null && last.text.equals(item.text) && Rect.intersects(last.rect, item.rect)) continue;
            snapshot.lines.add(new MessageDelta.Line(item.text, item.rect.centerX() < screen.centerX()));
            last = item;
        }
        return snapshot;
    }

    private void visit(AccessibilityNodeInfo node, int depth, Snapshot snapshot) {
        if (++count > MAX_NODES || depth > 30) return;
        String type = safe(node.getClassName());
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        boolean visible = node.isVisibleToUser() && Rect.intersects(screen, bounds);
        if (node.isPassword() || (Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive())
                || (node.getPackageName() != null && !pkg.contentEquals(node.getPackageName()))
                || node.isEditable() || type.endsWith("EditText") || node.getInputType() != 0) {
            if (manual && visible && bounds.contains(touchX, touchY)) pointBlocked = true;
            if (visible && bounds.top > screen.centerY()) composerTop = Math.min(composerTop, bounds.top);
            return;
        }
        if (selectionOnly) {
            if (visible && !node.isShowingHintText()) selection(node, bounds);
        } else if (visible && (!manual || touchX < 0 || bounds.contains(touchX, touchY))
                && !type.endsWith("Button") && !type.endsWith("Switch")
                && !type.endsWith("CheckBox") && !node.isCheckable() && !node.isShowingHintText()) {
            String id = safe(node.getViewIdResourceName());
            id = id.substring(id.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
            CharSequence text = node.getText();
            // Some custom chat views publish the bubble only as an accessibility label.
            if ((text == null || text.length() == 0) && node.getChildCount() == 0
                    && !type.endsWith("ImageView") && (manual || type.endsWith("TextView")
                    || type.equals("android.view.View"))) text = node.getContentDescription();
            if (text != null && text.length() > 0 && text.length() <= 2000) {
                String value = text.toString().trim();
                if (manual) {
                    if (!value.isEmpty() && (touchX >= 0 || !NON_MESSAGE.matcher(id).find()))
                        items.add(new Item(bounds, value));
                } else if (bounds.centerY() < headerBottom) {
                    if (snapshot.heading == 0 && !value.isEmpty() && !id.contains("status")
                            && !id.contains("subtitle") && !id.contains("time")) {
                        snapshot.heading = value.hashCode();
                    }
                } else if (!value.isEmpty() && !NON_MESSAGE.matcher(id).find()) {
                    items.add(new Item(bounds, value));
                }
            }
        }
        for (int i = 0; i < node.getChildCount() && count < MAX_NODES; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            try { visit(child, depth + 1, snapshot); }
            finally { recycle(child); }
        }
    }

    @SuppressWarnings("deprecation")
    static void recycle(AccessibilityNodeInfo node) {
        if (Build.VERSION.SDK_INT < 33) node.recycle();
    }

    private static String safe(CharSequence text) { return text == null ? "" : text.toString(); }
}
