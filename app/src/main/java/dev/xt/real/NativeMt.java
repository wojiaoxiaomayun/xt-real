package dev.xt.real;

final class NativeMt {
    static { System.loadLibrary("xt"); }

    interface Stream { boolean update(byte[] utf8); }

    static native long open(String libraryDirectory, String modelPath);
    static native int run(long handle, byte[] text, String source, String target, Stream stream);
    static native void cancel(long handle);
    static native void close(long handle);
}
