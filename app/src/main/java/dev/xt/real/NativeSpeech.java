package dev.xt.real;

final class NativeSpeech {
    static {
        try { android.system.Os.setenv("RAYON_NUM_THREADS", "2", false); }
        catch (android.system.ErrnoException ignored) { /* Use the runtime default. */ }
        System.loadLibrary("xtspeech");
    }
    interface Sink { boolean write(float[] pcm); }
    static native long open(String dir, String language, String speakerFile);
    static native boolean speak(long handle, byte[] utf8, Sink sink);
    static native void close(long handle);
}
