package dev.xt.real;

import android.app.Application;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** The activity and accessibility service share a single serial, lazily opened model. */
public class Engine extends Application {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> release;
    private long handle;
    private Job running;
    private boolean detectorReady;
    int progress = -1;
    String importError;
    Runnable importObserver;

    void install(Uri uri) {
        if (progress >= 0) return;
        importError = null;
        progress = 0;
        notifyObserver();
        worker.execute(() -> {
            String problem = null;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                ModelFile.install(in, ModelFile.file(this), ModelFile.SHA256,
                        percent -> main.post(() -> { progress = percent; notifyObserver(); }));
                closeModel();
            } catch (IOException | RuntimeException e) {
                problem = "导入失败。请选择完整的 " + ModelFile.NAME + "，并确保手机有至少 400 MB 可用空间。";
            }
            String error = problem;
            main.post(() -> {
                importError = error;
                progress = -1;
                notifyObserver();
            });
        });
    }

    private void notifyObserver() {
        if (importObserver != null) importObserver.run();
    }

    private synchronized void closeModel() {
        if (handle != 0) NativeMt.close(handle);
        handle = 0;
    }

    interface Listener { void show(String text, boolean done); }

    private String identify(String text, Settings settings) throws IOException {
        if (!detectorReady) {
            try (InputStream in = getAssets().open("lid.176.ftz")) {
                ByteArrayOutputStream data = new ByteArrayOutputStream(938013);
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) data.write(buf, 0, n);
                FastText.init(data.toByteArray());
                detectorReady = true;
            }
        }
        return LanguageId.identify(text, settings.sources, settings.to);
    }

    final class Job implements NativeMt.Stream {
        private volatile boolean cancelled;
        volatile String source;
        volatile boolean hasTranslation;
        private final Listener listener;
        private String latest = "";
        private long lastUpdate;

        Job(Listener listener) { this.listener = listener; }

        void cancel() {
            cancelled = true;
            synchronized (Engine.this) {
                if (running == this) NativeMt.cancel(handle);
            }
        }

        @Override public boolean update(byte[] utf8) {
            if (cancelled) return false;
            latest = new String(utf8, StandardCharsets.UTF_8);
            long now = SystemClock.uptimeMillis();
            if (now - lastUpdate >= 90 && !latest.isEmpty()) {
                publish(latest, false);
                lastUpdate = now;
            }
            return !cancelled;
        }

        void publish(String value, boolean done) {
            main.post(() -> { if (!cancelled) listener.show(value, done); });
        }

        void execute(String text, Settings settings) {
            if (cancelled) return;
            if (release != null) release.cancel(false);
            try {
                source = settings.from;
                if (Settings.DETECT.equals(source)) {
                    try {
                        source = identify(text, settings);
                    } catch (IOException | RuntimeException | LinkageError e) {
                        publish("语言识别不可用，请手动指定原文语言", true);
                        return;
                    }
                    if (cancelled) return;
                    if (source == null || source.equals(settings.to)) {
                        publish(source == null ? "无法识别或不在所选范围内，请指定原文语言"
                                : "原文已是" + Settings.name(settings.to), true);
                        return;
                    }
                }
                if (handle == 0) {
                    handle = NativeMt.open(getApplicationInfo().nativeLibraryDir,
                            ModelFile.file(Engine.this).getAbsolutePath());
                }
                synchronized (Engine.this) {
                    if (cancelled) return;
                    running = this;
                }
                int code = NativeMt.run(handle, text.replace('\0', ' ').getBytes(StandardCharsets.UTF_8),
                        source, settings.to, this);
                hasTranslation = (code == 0 || code == -2) && !latest.trim().isEmpty();
                String output = switch (code) {
                    case 0 -> latest.trim().isEmpty() ? "没有生成译文" : latest.trim();
                    case -2 -> latest.trim() + "…（已截断）";
                    case 4 -> "模型不支持这组语言";
                    case 5 -> "消息太长，请分段试译";
                    default -> "翻译失败，请稍后重试";
                };
                publish(output, true);
            } catch (RuntimeException | LinkageError e) {
                publish("模型加载失败，请检查模型文件和手机可用内存", true);
            } finally {
                synchronized (Engine.this) { running = null; }
                release = worker.schedule(Engine.this::closeModel, 2, TimeUnit.MINUTES);
            }
        }
    }

    Job translate(String text, Settings settings, Listener listener) {
        Job job = new Job(listener);
        worker.execute(() -> job.execute(text, settings));
        return job;
    }
}
