package dev.xt.real;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.PlaybackParams;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** One utterance at a time. Never persist text or PCM. */
final class Speech {
    interface Playback { void cancel(); }
    interface Listener { void update(int state, boolean done); }

    private static final int RATE = 24000;
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private Session current;
    // Worker thread only.
    private long handle;
    private VoicePack loaded;
    private Speaker loadedSpeaker;
    private ScheduledFuture<?> expiry;

    Speech(Context context) { this.context = context; }

    void remove(VoicePack voice, java.util.function.Consumer<Boolean> result) {
        if (current != null) current.cancel();
        worker.execute(() -> {
            if (loaded == voice) unload();
            try {
                voice.remove(context);
                main.post(() -> result.accept(true));
            } catch (java.io.IOException | SecurityException e) {
                main.post(() -> result.accept(false));
            }
        });
    }

    Playback play(String text, VoicePack voice, Listener listener) {
        return play(text, voice, Speaker.selected(context, voice), Speaker.rate(context), listener);
    }

    Playback play(String text, VoicePack voice, Speaker speaker, int rate, Listener listener) {
        if (current != null) current.cancel();
        Session session = new Session(listener);
        current = session;
        worker.execute(() -> session.run(text, voice, speaker, rate));
        return session;
    }

    private void unload() {
        if (handle != 0) NativeSpeech.close(handle);
        handle = 0;
        loaded = null;
        loadedSpeaker = null;
    }

    static List<String> phrases(String text) {
        List<String> parts = new ArrayList<>();
        String rest = text.replace('\0', ' ').trim();
        while (rest.length() > 220) {
            int cut = 220;
            for (int i = cut; i > 50; i--) {
                if ("。！？".indexOf(rest.charAt(i - 1)) >= 0) { cut = i; break; }
                if (!Character.isWhitespace(rest.charAt(i))) continue;
                if (cut == 220) cut = i;
                if (".!?;:".indexOf(rest.charAt(i - 1)) >= 0) { cut = i; break; }
            }
            if (Character.isHighSurrogate(rest.charAt(cut - 1))) cut--;
            parts.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        if (!rest.isEmpty()) parts.add(rest);
        return parts;
    }

    private final class Session implements NativeSpeech.Sink, Playback {
        private final Listener listener;
        private volatile boolean cancelled;
        private AudioTrack track;
        private long written;

        Session(Listener listener) { this.listener = listener; }

        @Override public synchronized void cancel() {
            cancelled = true;
            if (current == this) current = null;
            if (track != null && track.getState() == AudioTrack.STATE_INITIALIZED) {
                track.pause();
                track.flush();
            }
        }

        private void publish(int status, boolean done) {
            main.post(() -> {
                if (cancelled || current != this) return;
                if (done) current = null;
                listener.update(status, done);
            });
        }

        void run(String text, VoicePack voice, Speaker speaker, int rate) {
            if (cancelled) return;
            if (expiry != null) expiry.cancel(false);
            try {
                if (loaded != voice || loadedSpeaker != speaker || handle == 0) {
                    unload();
                    handle = NativeSpeech.open(voice.dir(context).getAbsolutePath(), voice.lang,
                            speaker == Speaker.DEFAULT ? null : speaker.file(context).getAbsolutePath());
                    if (handle == 0) { publish(R.string.voice_load_failed, true); return; }
                    loaded = voice;
                    loadedSpeaker = speaker;
                }
                if (cancelled) return;
                if (context.getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL) {
                    publish(R.string.in_call, true);
                    return;
                }
                int min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT);
                if (min <= 0) { publish(R.string.no_audio, true); return; }
                synchronized (this) {
                    if (cancelled) return;
                    track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
                            .setBufferSizeInBytes(Math.max(2 * min, RATE * 4 / 5))
                            .setTransferMode(AudioTrack.MODE_STREAM).build();
                    if (rate != 10) track.setPlaybackParams(new PlaybackParams().allowDefaults()
                            .setPitch(1f).setSpeed(rate / 10f));
                    track.play();
                }
                for (String phrase : phrases(text)) {
                    if (cancelled) return;
                    if (!NativeSpeech.speak(handle, phrase.getBytes(StandardCharsets.UTF_8), this)) {
                        publish(R.string.speech_failed, true);
                        return;
                    }
                }
                long deadline = SystemClock.elapsedRealtime() + 2000;
                while (!cancelled && track.getPlaybackHeadPosition() < written &&
                        SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(12);
                publish(written > 0 ? R.string.read_done : R.string.no_speech, true);
            } catch (RuntimeException | LinkageError failure) {
                publish(R.string.audio_failed, true);
            } finally {
                synchronized (this) {
                    if (track != null) { track.release(); track = null; }
                }
                expiry = worker.schedule(Speech.this::unload, 1, TimeUnit.MINUTES);
            }
        }

        // Called synchronously from Phonon, once per block. Stop quickly even with a full audio queue.
        @Override public boolean write(float[] pcm) {
            int offset = 0;
            long deadline = SystemClock.elapsedRealtime() + 3000;
            while (!cancelled && offset < pcm.length) {
                int n = track.write(pcm, offset, pcm.length - offset, AudioTrack.WRITE_NON_BLOCKING);
                if (n < 0 || SystemClock.elapsedRealtime() > deadline) throw new IllegalStateException();
                if (n == 0) { SystemClock.sleep(8); continue; }
                if (written == 0) publish(R.string.reading, false);
                written += n;
                offset += n;
                deadline = SystemClock.elapsedRealtime() + 3000;
            }
            return !cancelled;
        }
    }
}
