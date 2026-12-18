package dev.xt.real;

import android.app.Application;
import android.content.Context;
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
    private boolean importFailed;
    Runnable importObserver;
    final Speech speech = new Speech(this);
    Speech.Playback speak(String text, VoicePack voice, Speech.Listener listener) {
        return speech.play(text, voice, listener);
    }
    int speechProgress = -1;
    private int speechError;
    private VoicePack failedPack;
    boolean showImportedSpeakers;

    String errorMessage(Context c, boolean reading) {
        if (!reading) return importFailed ? c.getString(R.string.import_failed, ModelFile.NAME) : null;
        if (speechError == 0) return null;
        if (speechError == R.string.pack_failed)
            return c.getString(speechError, failedPack.label, c.getString(failedPack.language));
        return c.getString(speechError);
    }
    void importSpeakers(java.util.List<Uri> files) {
        if (speechProgress >= 0) return;
        speechProgress = 0;
        speechError = 0;
        notifyObserver();
        worker.execute(() -> {
            try {
                java.util.List<Speaker> added = Speaker.install(this, files);
                main.post(() -> {
                    speechProgress = -1;
                    showImportedSpeakers = true;
                    notifyObserver();
                    android.widget.Toast.makeText(this, AppLanguage.localized(this).getString(R.string.imported_voices, added.size()),
                            android.widget.Toast.LENGTH_SHORT).show();
                });
            } catch (IOException | RuntimeException failure) {
                main.post(() -> {
                    speechProgress = -1;
                    speechError = R.string.voices_failed;
                    notifyObserver();
                });
            }
        });
    }
    void removeVoice(VoicePack voice) {
        if (speechProgress >= 0) return;
        speechProgress = 0;
        speechError = 0;
        if (VoicePack.current(this) == voice)
            new Settings(this).prefs.edit().putBoolean(Settings.SPEECH_ON, false).apply();
        notifyObserver();
        speech.remove(voice, success -> {
            speechProgress = -1;
            speechError = success ? 0 : R.string.delete_failed;
            notifyObserver();
        });
    }

    void installVoice(VoicePack voice, java.util.List<Uri> files) {
        if (speechProgress >= 0) return;
        speechProgress = 0;
        speechError = 0;
        notifyObserver();
        worker.execute(() -> {
            boolean failed = false;
            try {
                voice.install(this, files, percent -> main.post(() -> {
                    speechProgress = percent;
                    notifyObserver();
                }));
            } catch (IOException | RuntimeException failure) {
                failed = true;
            }
            boolean success = !failed;
            main.post(() -> {
                speechProgress = -1;
                failedPack = success ? null : voice;
                speechError = success ? 0 : R.string.pack_failed;
                if (success)
                    new Settings(this).prefs.edit().putString(Settings.VOICE, voice.id).apply();
                notifyObserver();
            });
        });
    }

    void install(Uri uri) {
        if (progress >= 0) return;
        importFailed = false;
        progress = 0;
        notifyObserver();
        worker.execute(() -> {
            boolean failed = false;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                ModelFile.install(in, ModelFile.file(this), ModelFile.SHA256,
                        percent -> main.post(() -> { progress = percent; notifyObserver(); }));
                closeModel();
            } catch (IOException | RuntimeException e) {
                failed = true;
            }
            boolean error = failed;
            main.post(() -> {
                importFailed = error;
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
            Context labels = AppLanguage.localized(Engine.this);
            if (release != null) release.cancel(false);
            try {
                source = settings.from;
                if (Settings.DETECT.equals(source)) {
                    try {
                        source = identify(text, settings);
                    } catch (IOException | RuntimeException | LinkageError e) {
                        publish(labels.getString(R.string.detection_failed), true);
                        return;
                    }
                    if (cancelled) return;
                    if (source == null || source.equals(settings.to)) {
                        publish(source == null ? labels.getString(R.string.unknown_language)
                                : labels.getString(R.string.already_target, Settings.name(labels, settings.to)), true);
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
                    case 0 -> latest.trim().isEmpty() ? labels.getString(R.string.no_translation) : latest.trim();
                    case -2 -> latest.trim() + labels.getString(R.string.truncated);
                    case 4 -> labels.getString(R.string.unsupported_pair);
                    case 5 -> labels.getString(R.string.message_too_long);
                    default -> labels.getString(R.string.translation_failed);
                };
                publish(output, true);
            } catch (RuntimeException | LinkageError e) {
                publish(labels.getString(R.string.load_failed), true);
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
