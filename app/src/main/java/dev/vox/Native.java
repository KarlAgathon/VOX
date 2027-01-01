package dev.vox;

final class Native {
    static { System.loadLibrary("vox"); }
    native long detector(byte[] vad);
    native boolean pause(long detector, float[] samples);
    native void freeDetector(long detector);
    native long open(String path, String vad, String language, boolean refine);
    native byte[] feed(long stream, float[] samples, int count);
    native void close(long stream);
    native String detect(byte[] lid, byte[] vad, float[] samples, int count);
}
