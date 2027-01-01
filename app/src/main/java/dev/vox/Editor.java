package dev.vox;

import java.util.concurrent.atomic.AtomicBoolean;

final class Editor {
    native void release();
    static { System.loadLibrary("editor"); }
    native byte[] generate(String path, byte[] prompt, AtomicBoolean cancelled);
}
