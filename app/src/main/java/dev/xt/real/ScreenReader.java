package dev.xt.real;

import android.graphics.Rect;
import android.os.Build;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Collect only visible, non-editable text. All binder calls run on the scan worker. */
final class ScreenReader {
    private static final Pattern NON_MESSAGE = Pattern.compile(
            "(^|_)(avatar|time|timestamp|date|nickname|sender|username|status|toolbar|badge|subtitle|action|reaction|divider|title|hint)(_|$)");
    private static final int MAX_NODES = 1200;
    private final Rect screen = new Rect();
    private final List<Item> items = new ArrayList<>();
    private int count;
    private final String pkg;
    private final float density;
    private boolean selectionOnly;
    private boolean preferRange;
    private boolean pointBlocked;
    private int touchX, touchY;
    private final Rect touchArea = new Rect();

    private static final class Item {
        final Rect rect;
        final String text;
        Item(Rect rect, String text) { this.rect = rect; this.text = text; }
    }

    ScreenReader(String pkg, float density) {
        this.pkg = pkg;
        this.density = density;
    }

    // Read the live range when the user presses the button; never reuse an earlier selection.
    String selected(AccessibilityNodeInfo root) {
        selectionOnly = true;
        if (!collectTargets(root, -1, -1) || items.isEmpty()) return null;
        // Some views expose the same selection on both the container and its child.
        Item first = items.get(0);
        for (Item item : items) {
            if (!first.text.equals(item.text) || !Rect.intersects(first.rect, item.rect)) return null;
        }
        return first.text;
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
        return at(root, x, y, false);
    }

    String at(AccessibilityNodeInfo root, int x, int y, boolean preferRange) {
        this.preferRange = preferRange;
        if (x < 0 || y < 0 || !collectTargets(root, x, y) || pointBlocked) return null;
        Item best = null, nearby = null;
        boolean ambiguous = false;
        for (Item item : items) {
            if (item.rect.contains(x, y)) {
                if (best == null || best.rect.contains(item.rect)) best = item;
            } else if (nearby == null) {
                nearby = item;
            } else if (!nearby.text.equals(item.text) || !Rect.intersects(nearby.rect, item.rect)) {
                ambiguous = true;
            }
        }
        if (best != null) return best.text;
        return ambiguous || nearby == null ? null : nearby.text;
    }

    private boolean collectTargets(AccessibilityNodeInfo root, int x, int y) {
        if (root == null || !pkg.contentEquals(safe(root.getPackageName()))) return false;
        root.getBoundsInScreen(screen);
        if (screen.isEmpty() || (x >= 0 && !screen.contains(x, y))) return false;
        touchX = x;
        touchY = y;
        int margin = Math.round(8 * density);
        touchArea.set(x - margin, y - margin, x + margin + 1, y + margin + 1);
        visit(root, 0);
        return true;
    }

    private void visit(AccessibilityNodeInfo node, int depth) {
        if (++count > MAX_NODES || depth > 48) return;
        String type = safe(node.getClassName());
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        boolean visible = node.isVisibleToUser() && Rect.intersects(screen, bounds);
        if (node.isPassword() || (Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive())
                || (node.getPackageName() != null && !pkg.contentEquals(node.getPackageName()))
                || node.isEditable() || type.endsWith("EditText") || node.getInputType() != 0) {
            if (visible && bounds.contains(touchX, touchY)) pointBlocked = true;
            return;
        }
        if (selectionOnly || (preferRange && bounds.contains(touchX, touchY)
                && node.getTextSelectionStart() >= 0 && node.getTextSelectionEnd() >= 0
                && node.getTextSelectionStart() != node.getTextSelectionEnd())) {
            if (visible && !node.isShowingHintText()) selection(node, bounds);
        } else if (visible && (touchX < 0 || Rect.intersects(touchArea, bounds))
                && !type.endsWith("Button") && !type.endsWith("Switch")
                && !type.endsWith("CheckBox") && !node.isCheckable() && !node.isShowingHintText()) {
            String id = safe(node.getViewIdResourceName());
            id = id.substring(id.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
            CharSequence text = node.getText();
            // Some custom chat views publish the bubble only as an accessibility label.
            boolean bubble = node.isLongClickable() && bounds.contains(touchX, touchY);
            if ((text == null || text.length() == 0) && (node.getChildCount() == 0 || bubble)
                    && !type.endsWith("ImageView")) text = node.getContentDescription();
            if (text != null && text.length() > 0 && text.length() <= 2000) {
                String value = text.toString().trim();
                if (!value.isEmpty() && (bounds.contains(touchX, touchY) || !NON_MESSAGE.matcher(id).find()))
                    items.add(new Item(bounds, value));
            }
        }
        for (int i = 0; i < node.getChildCount() && count < MAX_NODES; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            try { visit(child, depth + 1); }
            finally { recycle(child); }
        }
    }

    @SuppressWarnings("deprecation")
    static void recycle(AccessibilityNodeInfo node) {
        if (Build.VERSION.SDK_INT < 33) node.recycle();
    }

    private static String safe(CharSequence text) { return text == null ? "" : text.toString(); }
}
