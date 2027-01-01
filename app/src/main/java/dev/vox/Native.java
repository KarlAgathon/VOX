package dev.vox;

final class Native {
    static { System.loadLibrary("vox"); }
    native long detector(byte[] vad);
    native void trim();
    native boolean pause(long detector, float[] samples, int frames);
    native void freeDetector(long detector);
    native long open(String path, String vad, String language, boolean refine, String paragraphs);
    native void hint(long stream, String terms);
    native byte[] feed(long stream, float[] samples, int count);
    native void close(long stream);
    native String detect(byte[] lid, byte[] vad, float[] samples, int count);
}
