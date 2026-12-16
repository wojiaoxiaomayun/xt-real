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
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TranslationService extends AccessibilityService
        implements SharedPreferences.OnSharedPreferenceChangeListener, ManualOverlay.Listener {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService scanner = Executors.newSingleThreadExecutor();
    private TranslationOverlay overlay;
    private ManualOverlay manual;
    private Settings.Theme theme;
    private final TripleTap taps = new TripleTap();
    private int requestId;
    private long popupUntil;
    private Engine.Job job;
    private Settings settings;
    private String sessionPackage = "";
    private static final int GESTURE = -1, SELECTED_TEXT = -2;
    private int window = -1;
    private boolean connected, scheduled;

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { reset(); }
    };

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        if (!connected) {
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
        Settings.Theme current = Settings.Theme.current(this);
        if (theme != current) {
            theme = current;
            manual = new ManualOverlay(this, this);
            overlay = new TranslationOverlay(this, this::paste);
        }
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        info.packageNames = settings.enabled ? settings.apps.toArray(new String[0]) : new String[]{getPackageName()};
        info.eventTypes = settings.enabled ? AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                | AccessibilityEvent.TYPE_VIEW_SCROLLED | AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED : 0;
        if (settings.enabled) {
            if (settings.gestures())
                info.eventTypes |= AccessibilityEvent.TYPE_VIEW_CLICKED | AccessibilityEvent.TYPE_VIEW_LONG_CLICKED;
            else if (settings.mode == Settings.Mode.SELECTED)
                info.eventTypes |= AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED;
            info.flags |= AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        } else {
            info.flags &= ~AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        }
        info.notificationTimeout = 0; // Keep individual clicks for triple tap.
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
            if (settings.gestures() && !locked() && !manual.picking() && !overlay.pasting()) gesture(event);
            return;
        }
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            taps.clear();
        // Only watch window identity here. Content is read on explicit user action.
        if (window < 0 || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || event.getWindowId() != window) schedule(135);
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
        if (overlay.pasting() || activeWindow() != window || window < 0) return;
        popupUntil = 0;
        taps.clear();
        if (settings.canPick()) {
            cancelTranslation();
            boolean combined = settings.mode == Settings.Mode.COMBINED;
            manual.showPicker(combined);
            if (combined && manual.picking()) overlay.offerPick(manual::dismiss);
        } else readSelection(null, SELECTED_TEXT, -1);
    }

    @Override public void onCancelPicking() { overlay.clear(); }

    @Override public void onPick(int screenX, int screenY) {
        overlay.clear();
        int request = requestId;
        main.postDelayed(() -> {
            if (request == requestId && stillActive() && settings.canPick())
                readSelection(null, screenX, screenY);
        }, 75);
    }

    private void readSelection(AccessibilityNodeInfo source, int x, int y) {
        cancelTranslation();
        readTarget(source, x, y, requestId, false);
    }

    private void readTarget(AccessibilityNodeInfo source, int x, int y, int id, boolean retry) {
        int expectedWindow = window;
        String pkg = sessionPackage;
        boolean preferRange = settings.mode == Settings.Mode.COMBINED;
        submitScan(() -> {
            AccessibilityNodeInfo node = source;
            String value = null;
            boolean unavailable = true;
            try {
                if (x != GESTURE) {
                    // A just-opened selection menu can leave a stale (even 0 x 0) cached root.
                    if (Build.VERSION.SDK_INT >= 33) clearCache();
                    node = getRootInActiveWindow();
                }
                if (node != null && node.getWindowId() == expectedWindow
                        && pkg.equals(String.valueOf(node.getPackageName()))) {
                    Rect bounds = new Rect();
                    node.getBoundsInScreen(bounds);
                    unavailable = bounds.isEmpty();
                    ScreenReader reader = new ScreenReader(pkg, getResources().getDisplayMetrics().density);
                    value = x == SELECTED_TEXT ? reader.selected(node)
                            : x == GESTURE ? reader.forGesture(node) : reader.at(node, x, y, preferRange);
                }
            } catch (RuntimeException stale) {
                // The original view may have disappeared as its menu opened.
                unavailable = true;
            } finally {
                if (node != null) ScreenReader.recycle(node);
            }
            String text = value;
            boolean emptyWindow = unavailable;
            main.post(() -> {
                if (id != requestId) return;
                if (emptyWindow && !retry && x != GESTURE) {
                    main.postDelayed(() -> {
                        if (id != requestId) return;
                        if (!stillActive()) { reset(); return; }
                        readTarget(null, x, y, id, true);
                    }, 150);
                    return;
                }
                if (!stillActive()) { reset(); return; }
                if (text == null) {
                    String reason = emptyWindow ? "请先复制要翻译的文字。"
                            : x == SELECTED_TEXT ? "未读到选区，请复制选中的文字。"
                            : x == GESTURE ? "未读到这条消息，请复制消息文字。"
                            : "请点文字中央重试，或先复制文字。";
                    overlay.offerPaste(reason);
                } else translate(text);
            });
        });
    }

    private void paste() {
        if (overlay.pasting()) return;
        if (!stillActive()) { reset(); return; }
        popupUntil = 0;
        cancelWork();
        overlay.requestPaste(text -> {
            if (!stillActive()) { reset(); return; }
            if (text == null || text.isEmpty() || text.length() > 2000) {
                overlay.offerPaste(text != null && text.length() > 2000
                        ? "文字太长，请分段复制。" : "没有可粘贴的普通文字，请复制后重试。");
                return;
            }
            translate(text);
        });
    }

    private void schedule(long delay) {
        if (!scheduled) scheduled = main.postDelayed(checkWindow, delay);
    }

    private final Runnable checkWindow = () -> {
        scheduled = false;
        if (overlay.pasting()) { schedule(150); return; }
        int id = activeWindow();
        if (id < 0) reset();
        else if (id != window && SystemClock.uptimeMillis() >= popupUntil) enter(id);
    };

    void submitScan(Runnable task) { scanner.execute(task); }

    private boolean locked() {
        return !getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void enter(int id) {
        reset();
        window = id;
        manual.show();
        main.postDelayed(guard, 450);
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
            if (locked() || (!overlay.pasting() && !stillActive())) reset();
            else main.postDelayed(this, 450);
        }
    };

    private void translate(String message) {
        String target = "  →  " + Settings.name(settings.to);
        overlay.begin(settings.sourceLabel() + target);
        job = ((Engine)getApplication()).translate(message, settings, (text, done) -> {
            if (!stillActive()) { reset(); return; }
            if (Settings.DETECT.equals(settings.from) && job.source != null)
                overlay.setDirection(Settings.name(job.source) + target);
            overlay.show(text, done);
            if (done) job = null;
        });
    }

    private void cancelTranslation() {
        cancelWork();
        if (overlay != null) overlay.clear();
    }

    private void cancelWork() {
        requestId++;
        if (job != null) job.cancel();
        job = null;
    }

    private void reset() {
        main.removeCallbacks(checkWindow);
        main.removeCallbacks(checkLaunch);
        main.removeCallbacks(guard);
        scheduled = false;
        window = -1;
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
