package dev.xt.real;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TranslationService extends AccessibilityService
        implements SharedPreferences.OnSharedPreferenceChangeListener, ManualOverlay.Listener {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService scanner = Executors.newSingleThreadExecutor();
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private final MessageDelta delta = new MessageDelta();
    private TranslationOverlay overlay;
    private ManualOverlay manual;
    private final TripleTap taps = new TripleTap();
    private int requestId;
    private boolean selecting;
    private long popupUntil, resumeAutoAt;
    private final Runnable resumeAuto = this::next;
    private Engine.Job job;
    private Settings settings;
    private String sessionPackage = "";
    private static final int GESTURE = -1, SELECTED_TEXT = -2;
    private int window = -1, heading, generation;
    private long settleUntil;
    private boolean scrollingUp, busy, dirty, connected, scheduled;

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { reset(); }
    };

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        if (!connected) {
            overlay = new TranslationOverlay(this);
            manual = new ManualOverlay(this, this);
            registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
            new Settings(this).prefs.registerOnSharedPreferenceChangeListener(this);
            connected = true;
        }
        configure();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (connected) configure();
    }

    private void configure() {
        reset();
        sessionPackage = "";
        settings = new Settings(this);
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        info.packageNames = settings.enabled ? settings.apps.toArray(new String[0]) : new String[]{getPackageName()};
        info.eventTypes = settings.enabled ? AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                | AccessibilityEvent.TYPE_VIEW_SCROLLED | AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED : 0;
        if (settings.enabled && settings.mode != Settings.AUTO) {
            if (settings.gestures())
                info.eventTypes |= AccessibilityEvent.TYPE_VIEW_CLICKED | AccessibilityEvent.TYPE_VIEW_LONG_CLICKED;
            info.eventTypes |= AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED;
            info.flags |= AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        } else {
            info.flags &= ~AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        }
        info.notificationTimeout = 0; // keep individual clicks; content scans are coalesced below
        setServiceInfo(info);
        // Launching a chat that's already open can produce no content-change event.
        if (settings.enabled) main.postDelayed(checkLaunch, 900);
    }

    private final Runnable checkLaunch = () -> {
        if (window != -1 || !connected || !settings.enabled || locked()) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        try {
            if (root.getPackageName() != null && settings.apps.contains(root.getPackageName().toString())) {
                sessionPackage = root.getPackageName().toString();
                schedule(0);
            }
        } finally { ScreenReader.recycle(root); }
    };

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!connected || !settings.enabled || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        if (!settings.apps.contains(pkg)) return;
        if (!sessionPackage.equals(pkg)) {
            // Window IDs can be recycled, so package changes always invalidate in-flight work.
            if (activeWindow(pkg) < 0) return;
            reset();
            sessionPackage = pkg;
        }
        int type = event.getEventType();
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED || type == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) {
            if (settings.gestures() && !locked() && !manual.picking()) gesture(event);
            return;
        }
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            taps.clear();
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            scrollingUp = event.getScrollDeltaY() < 0 || (event.getItemCount() > 0
                    && event.getToIndex() >= 0 && event.getToIndex() < event.getItemCount() - 1);
        }
        // Coalesce bursts without starving an active chat.
        schedule(135);
    }

    private void gesture(AccessibilityEvent event) {
        if (window == -1) schedule(60);
        AccessibilityNodeInfo source;
        try { source = event.getSource(); }
        catch (RuntimeException stale) { source = null; }
        boolean hold = event.getEventType() == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED;
        int sourceWindow = source == null ? event.getWindowId() : source.getWindowId();
        if (!hold) {
            Rect rect = new Rect();
            if (source != null) source.getBoundsInScreen(rect);
            int identity = source == null ? 0 : 31 * source.hashCode() + rect.hashCode();
            if (!taps.click(sourceWindow, identity, event.getEventTime())) {
                if (source != null) ScreenReader.recycle(source);
                return;
            }
        }
        taps.clear();
        int active = activeWindow();
        if (active == -1 || (!hold && sourceWindow >= 0 && active != sourceWindow)) {
            if (source != null) ScreenReader.recycle(source);
            return;
        }
        int origin = sourceWindow >= 0 ? sourceWindow : active;
        if (window != origin) enter(origin);
        // A long press can briefly open WeChat's own context menu in a new window.
        if (hold) popupUntil = SystemClock.uptimeMillis() + 2500;
        readSelection(source, GESTURE, -1);
    }

    @Override public void onStartPicking() {
        if (settings.mode == Settings.AUTO || activeWindow() != window || window < 0) return;
        popupUntil = 0;
        taps.clear();
        readSelection(null, SELECTED_TEXT, -1);
    }

    @Override public void onCancelPicking() { next(); }

    @Override public void onPick(int screenX, int screenY) {
        int token = generation;
        int request = requestId;
        main.postDelayed(() -> {
            if (token == generation && request == requestId && stillActive() && settings.mode != Settings.AUTO)
                readSelection(null, screenX, screenY);
        }, 75);
    }

    private void readSelection(AccessibilityNodeInfo source, int x, int y) {
        cancelTranslation();
        selecting = true;
        int id = requestId, expectedWindow = window;
        String pkg = sessionPackage;
        submitScan(() -> {
            AccessibilityNodeInfo node = source;
            String value = null;
            try {
                if (x != GESTURE) node = getRootInActiveWindow();
                ScreenReader reader = new ScreenReader(pkg, getResources().getDisplayMetrics().density);
                if (node != null && node.getWindowId() == expectedWindow)
                    value = x == SELECTED_TEXT ? reader.selected(node)
                            : x == GESTURE ? reader.forGesture(node) : reader.at(node, x, y);
            } catch (RuntimeException stale) {
                // The original view may have disappeared as its menu opened.
            } finally {
                if (node != null) ScreenReader.recycle(node);
            }
            String text = value;
            main.post(() -> {
                if (id != requestId) return;
                selecting = false;
                if (!stillActive()) { reset(); return; }
                if (text == null) {
                    if (x == SELECTED_TEXT && settings.mode != Settings.SELECTED) {
                        manual.showPicker();
                        return;
                    }
                    overlay.begin("点选翻译");
                    overlay.show(x == SELECTED_TEXT ? "没有读到选中文字。请在选词菜单中点「随译」，或切换到「仅手动」点选整条消息。"
                            : x == GESTURE ? "没读到这条消息。请关闭菜单，点「译」再点消息文字。"
                            : "这里没有可读取的文字。请点文字中央，或复制后粘贴到「试译一句」。", true);
                    deferAuto();
                } else translate(text, true);
            });
        });
    }

    private void schedule(long delay) {
        if (busy) { dirty = true; return; }
        if (!scheduled) scheduled = main.postDelayed(scan, delay);
    }

    private final Runnable scan = () -> {
        scheduled = false;
        if (!connected || !settings.enabled || locked()) { reset(); return; }
        int token = generation;
        String pkg = sessionPackage;
        boolean auto = settings.automatic();
        boolean away = scrollingUp;
        scrollingUp = false;
        busy = true;
        submitScan(() -> {
            ScreenReader.Snapshot snapshot = capture(pkg, auto);
            main.post(() -> {
                busy = false;
                if (token == generation && connected) accept(snapshot, away);
                if (dirty && connected && settings.enabled) {
                    dirty = false;
                    schedule(110);
                }
            });
        });
    };

    void submitScan(Runnable task) { scanner.execute(task); }

    private boolean locked() {
        return !getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private ScreenReader.Snapshot capture(String pkg, boolean auto) {
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return null;
            if (!auto) return new ScreenReader.Snapshot(root.getWindowId());
            return new ScreenReader(pkg, getResources().getDisplayMetrics().density).read(root);
        } catch (RuntimeException staleWindow) {
            return null;
        } finally {
            if (root != null) ScreenReader.recycle(root);
        }
    }

    private void enter(int id) {
        reset();
        window = id;
        settleUntil = SystemClock.uptimeMillis() + 420;
        if (settings.automatic()) schedule(450);
        if (settings.mode != Settings.AUTO) manual.show();
        main.postDelayed(guard, 450);
    }

    private void accept(ScreenReader.Snapshot snapshot, boolean away) {
        if (snapshot == null || locked()) { reset(); return; }
        long now = SystemClock.uptimeMillis();
        if (snapshot.window != window && now < popupUntil) return;
        if (snapshot.window != window || (heading != 0 && snapshot.heading != 0 && heading != snapshot.heading)) {
            enter(snapshot.window);
        }
        if (!settings.automatic()) return;
        if (snapshot.heading != 0) heading = snapshot.heading;
        if (now < settleUntil) {
            delta.baseline(snapshot.lines);
            return;
        }
        for (String line : delta.changes(snapshot.lines, away, settings.left, settings.from)) {
            if (queue.size() == 8) queue.removeFirst();
            queue.addLast(line);
        }
        next();
    }

    // Package-scoped events do not announce a switch to an unrelated app.
    // Check only window identity here, never read another app's text.
    private int activeWindow() { return activeWindow(sessionPackage); }

    private int activeWindow(String pkg) {
        if (!connected || !settings.enabled || locked()) return -1;
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            return root != null && root.getPackageName() != null
                    && pkg.contentEquals(root.getPackageName()) ? root.getWindowId() : -1;
        } catch (RuntimeException staleWindow) {
            return -1;
        } finally {
            if (root != null) ScreenReader.recycle(root);
        }
    }

    private boolean stillActive() {
        int actual = activeWindow();
        return actual >= 0 && window >= 0 && (actual == window || SystemClock.uptimeMillis() < popupUntil);
    }

    private final Runnable guard = new Runnable() {
        @Override public void run() {
            if (!stillActive()) reset();
            else main.postDelayed(this, 450);
        }
    };

    private void next() {
        if (job != null || queue.isEmpty() || selecting || manual.picking()
                || SystemClock.uptimeMillis() < resumeAutoAt) return;
        if (!stillActive()) { reset(); return; }
        translate(queue.removeFirst(), false);
    }

    private void translate(String message, boolean byHand) {
        boolean detect = Settings.DETECT.equals(settings.from);
        String prefix = byHand ? "手动  ·  " : "";
        String target = "  →  " + Settings.name(settings.to);
        if (byHand || !detect) overlay.begin(prefix + settings.sourceLabel() + target);
        boolean[] waitingForSource = {detect};
        job = ((Engine)getApplication()).translate(message, settings, (text, done) -> {
            if (!stillActive()) { reset(); return; }
            if (byHand || !job.skipped) {
                if (waitingForSource[0]) {
                    waitingForSource[0] = false;
                    String label = prefix + Settings.name(job.source == null ? Settings.DETECT : job.source) + target;
                    if (byHand) overlay.setDirection(label);
                    else overlay.begin(label);
                }
                overlay.show(text, done);
            }
            if (done) {
                job = null;
                if (byHand) deferAuto();
                else next();
            }
        });
    }

    private void deferAuto() {
        resumeAutoAt = SystemClock.uptimeMillis() + 4500;
        main.postDelayed(resumeAuto, 4500);
    }

    private void cancelTranslation() {
        requestId++;
        selecting = false;
        resumeAutoAt = 0;
        main.removeCallbacks(resumeAuto);
        if (job != null) job.cancel();
        job = null;
        if (overlay != null) overlay.clear();
    }

    private void reset() {
        generation++;
        main.removeCallbacks(scan);
        main.removeCallbacks(checkLaunch);
        main.removeCallbacks(guard);
        scrollingUp = dirty = scheduled = false;
        window = -1;
        heading = 0;
        queue.clear();
        delta.clear();
        taps.clear();
        popupUntil = 0;
        cancelTranslation();
        if (manual != null) manual.hide();
    }

    @Override public void onInterrupt() { reset(); }

    @Override public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }

    private void disconnect() {
        if (!connected) return;
        connected = false;
        settings.prefs.unregisterOnSharedPreferenceChangeListener(this);
        unregisterReceiver(screenOff);
        reset();
        settings.prefs.edit().putBoolean(Settings.ON, false).apply();
    }

    @Override public void onDestroy() {
        disconnect();
        scanner.shutdownNow();
        super.onDestroy();
    }
}
