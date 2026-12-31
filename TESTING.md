# VOX v0.1.0 verification

## Local results

The final clean debug build passed 54 Gradle tasks, including 7 JVM tests with zero failures or skips. Android lint found no issues. The tests cover digraph casing, mixed-script text, selection replacement, cursor spacing, invalid ranges, streaming events, punctuation and password input types.

The debug APK is 131,617,447 bytes, package dev.vox, version 0.1.0 (1), min API 29, target 35, arm64-v8a only. The delivered file has SHA-256 `221e4bdc76c14e76e1926d3428aa18b2cb419792134e491ebd9e94f634fbf75c`. apksigner verified the v2 signature. zipalign -c -P 16 4 passed. All ELF LOAD segments in both shared libraries align to 16 KiB. No INTERNET permission was present. All five packaged files matched upstream SHA-256 values and the production importer unpacked them successfully on Linux.

Native tests used the same JNI C bridge and Rust revision built for Linux x86-64, mono float PCM at 16 kHz, and models extracted directly from the final APK. All six sessions emitted partial and commit events. The test asserts event types and language choice over a full sample. It does not assert exact transcripts. Recognition was run with the specified language, independently of the AUTO test. No Android execution is implied.

### Human speech

One recording per language from [Google FLEURS](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd/data), test split, compared with the corresponding TSV. These files are not distributed with VOX.

| Sample | AUTO at 3 s | AUTO full clip | Recognition versus reference |
| --- | --- | --- | --- |
| bs_ba 10005377857209247030.wav | bs | bs | Latin script, matching words, additional comma |
| en_us 1003119935936341070.wav | en | en | Sentence break, capitalization and year changed to years |
| de_de 10004059102127011984.wav | no decision | de | Kowloon became Kovlum and Sie became lowercase |

### Synthetic speech

scripts/smoke.sh generates three local eSpeak fixtures outside the app. All full clips were classified correctly. At three seconds synthetic Bosnian was classified as English. English and German were classified correctly. English recognition dropped the greeting and cut off the ending. German substituted words around “und besuchen”. Bosnian returned only “Hvala” for a much longer sentence. This is a poor recognition result even though the inference smoke test passed. No accuracy or latency benchmark is claimed.

### Failures during development

- Initial Java/Kotlin targets differed. Both now target Java 17. A Kotlin character mapping type error was fixed before tests.
- Three lint permission constant errors were fixed. A later clean run cleared the remaining backup configuration warning.
- The first APK failed model verification because Android expanded gzip assets during packaging. The final package preserves the compressed bytes with a .pack suffix. The archive and import checks now pass.
- Gradle warned it could not strip native libraries with the local SDK. The native script already strips libvox.so using NDK llvm-strip. Both packaged libraries passed alignment inspection.
- The GitHub Actions workflow is configured in the checkout. It was not executed on GitHub. No release or remote publication was made.

## Device checks still pending

ADB listed no device and the environment had no Android emulator or KVM. Installation, Android ARM64 inference, permission behavior and the following checks have not been verified. A debug signature and alignment check do not prove installation or runtime compatibility.

1. Install on ARM64 Android 10 and a recent Android 14+ Samsung phone. Include a 16 KiB device where possible. Test a fresh offline import, insufficient storage, retry, reboot and airplane mode.
2. With both Samsung Keyboard and Gboard, repeat in WhatsApp, Gmail, browser text areas and ChatGPT. Check focused fields, text selection, mid-sentence insertion, hint text, multiline text, emoji, rich text, unsupported fields, manual Copy and no auto-send.
3. Exercise keyboard open/close, long-press Hide and reopen, rotation, different sizes, opacity, dragging to screen edges, position persistence and reset. Confirm the previous keyboard remains selected.
4. Test password, sensitive and secure fields, lock/unlock, screen off, app switch, focus change, service disable, cursor movement and concurrent edits. Confirm no unintended insertion or continued recording.
5. Exercise microphone denial and revocation, hardware privacy switch, silenced recording, foreground notification, cancellation, short and long speech, silence timeout, and optional voice-only IME selection and return.
6. Dictate natural Bosnian, English and German in explicit and AUTO modes. Check Latin digraphs, partial updates, punctuation, final pass, battery, memory and latency. Record device and OS details without retaining user text or audio.
