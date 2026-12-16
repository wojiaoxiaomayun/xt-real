package dev.xt.real;

final class FastText {
    static { System.loadLibrary("xtlid"); }
    static native void init(byte[] model);
    static native String[] rank(byte[] input, float[] scores);
}
