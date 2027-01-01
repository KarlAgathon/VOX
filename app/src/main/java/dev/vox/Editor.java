package dev.vox;

import java.util.concurrent.atomic.AtomicBoolean;

final class Editor {
    static { System.loadLibrary("editor"); }
    native byte[] generate(String path, byte[] prompt, AtomicBoolean cancelled);
}
