package dev.xt.real;

/** Only accessibility clicks on the same view count. No raw touch listener on other apps. */
final class TripleTap {
    private int count, window, target;
    private long first, last;

    boolean click(int window, int target, long time) {
        if (count == 0 || this.window != window || this.target != target
                || time < last || time - last > 420 || time - first > 800) {
            this.window = window;
            this.target = target;
            first = time;
            count = 0;
        } else if (time - last < 35) {
            return false; // duplicate event for a single click
        }
        last = time;
        if (++count != 3) return false;
        clear();
        return true;
    }

    void clear() { count = 0; }
}
