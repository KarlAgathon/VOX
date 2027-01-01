# VOX 0.1.5 · Android debug MVP

On-device dictation companion for ARM64 phones running Android 10 or later. VOX does not change your default keyboard. The normal mode uses an Android accessibility overlay and requires explicit microphone and accessibility consent.

## Install and use

1. Install the debug APK on a compatible phone. Allow space for both the APK and about 118 MiB of unpacked models.
2. Launch VOX. It verifies and imports the bundled models even in airplane mode. If import fails, check storage and tap Retry.
3. Allow microphone access. Read the accessibility disclosure before enabling VOX in system settings. Android may restrict accessibility for sideloaded applications.
4. Keep Samsung Keyboard or Gboard selected. Focus a normal text field with the keyboard open. Tap V to dictate, tap again to finish or tap × to cancel. A long press opens language choices and Hide. Drag the icon to move it. Hide lasts until the keyboard closes and reopens.
5. The preview stays in the overlay. VOX checks the original field, text and selection before writing the final result. Copy is manual. VOX does not press Send.
6. If Android blocks the microphone, Settings offers an optional voice-only input method. Enable it and explicitly select it for dictation. Use Keyboards to return to the previous input method. No automatic switching occurs.

The icon defaults to 44 dp with a minimum 48 dp touch area. Settings include opacity, position reset, vibration, punctuation, high-accuracy final processing and a silence timer. AUTO uses TinyLID with Silero speech detection once per utterance, limited to bs, en and de. Choose Bosanski for guaranteed Latin postprocessing of a Bosnian session. AUTO can misclassify short utterances. No audio files, telemetry, account or network permission are used. Copying places text on the Android clipboard.

## Build from a checkout

Linux x86-64, JDK 21, Android SDK 35, build tools 34.0.0 and 35.0.0, NDK r27c (27.2.12479018), Rust 1.101.0, Python 3, curl, binutils and bash. Set JAVA_HOME and ANDROID_HOME. Host smoke tests also require gcc, espeak and ffmpeg.

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
rustup toolchain install 1.101.0 --profile minimal --target aarch64-linux-android
rustup override set 1.101.0
python3 scripts/fetch.py
scripts/native.sh
./gradlew testDebugUnitTest lintDebug assembleDebug
scripts/verify.sh
scripts/smoke.sh
```

The output is `app/build/outputs/apk/debug/app-debug.apk`. The workflow under .github/workflows produces a debug artifact only. The wrapper distribution is SHA-256 pinned. Debug keys are local to the build environment and APK bytes can vary. Repeat the fetch and native steps after deleting the root build directory. Large binaries and generated native code are excluded from Git.

## Sources and licenses

- [TinyASR Rust and C headers](https://github.com/dkaraush/tinyasr/tree/c2e03f26442ab2e4b9e14c3919a85eede2f86d84) under Apache 2.0. scripts/source.lock lists upstream Git blob IDs.
- [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR/tree/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models) under Apache 2.0. app/src/main/assets/models.lock pins compressed sizes and LFS SHA-256 digests. The packs are bg-sr-hr-bs-sl-mk for Bosnian, en-ru-uk for English and fr-de for German, plus TinyLID and Silero VAD. The builder appends .pack so Android preserves the original gzip bytes.
- [Silero VAD](https://github.com/snakers4/silero-vad) under MIT. Both license texts are included in app assets.

## Known boundaries

- Android does not expose a universal third-party FLAG_SECURE test to an accessibility service. VOX respects platform visibility and redaction, excludes password and Android 14+ accessibility-sensitive nodes, marks the overlay secure and uses no screen capture. Protection of every custom secure field cannot be guaranteed.
- Accessibility text replacement is a checked read followed by a write. Android provides no atomic compare-and-set. Editors may reject changes, alter formatting or fail to restore a cursor. Unsupported fields may offer Copy or expose no editable node. The optional IME uses InputConnection instead.
- Modern Android may reject a microphone foreground service or silence background input. The voice-only IME is also subject to platform policy. Recording is bounded by an in-memory queue, with failure on excessive recognition backlog. AUTO gives up after about 12 seconds without detected speech. The optional 3–10 second timer uses a fixed energy threshold. Quick chat uses Silero and takes precedence. Disabling high accuracy selects greedy low-CPU processing. TinyASR still finalizes the stream.
- See TESTING.md for verified results and outstanding device tests.

## 0.1.4 release candidate

Run `./gradlew testReleaseUnitTest lintRelease assembleRelease` after the native build. For offline signing, set VOX_KEY_DIR to the protected directory containing vox.p12 (alias vox) and the password file named password. Run `scripts/sign.sh` to sign and verify. Keep the private key and password out of Git, APKs, logs and Actions artifacts. Back up the key securely to preserve future update compatibility.

The release variant disables debugging. The launcher disclosure explains why Android accessibility is required. VOX requests keyboard/window and focus notifications, without view IDs. Android 13+ also supplies an accessibility input connection for direct edits alongside the active keyboard. It still needs access to focused editable nodes to preserve text when inserting. Audio capture requires microphone and foreground service permissions. The icon uses standard system haptic feedback without a separate vibration permission. No internet, SMS, contacts, storage or system overlay permission is requested. Android can still block a sideloaded accessibility service. Respect device protections and seek a Play Protect review if it is flagged.

### Quick chat

Enable Quick chat under Get started. Tap V once and speak. After Silero detects speech followed by about 0.7 seconds of quiet, VOX finishes recognition and inserts the result once. Only the user sends it. Long pauses can end a message early. Tap V again to finish manually in noise. For short messages choose a language directly to skip language detection. High-accuracy final pass can be turned off to reduce computation.

Automatic corrections and the generative editor are opt-in. See the 0.1.4 notes below.

## VOX 0.1.4

Quick chat offers pauses from 0.48 to 5 seconds. Enable Keep listening after insert for the floating V to commit each phrase and continue recording. The same microphone stays active until stopped. Sending a message is always manual. Clearing a VOX draft is supported when the editor stays focused and the keyboard remains visible. Changing focus, editing the text, locking or closing the keyboard stops the session. A later cancellation leaves previously inserted phrases in place. The optional VOX keyboard remains single-turn. The recognizer keeps one set of model weights warm and starts a fresh session per phrase.

Bosnian uses a personal vocabulary by default. It hints to the TinyASR final pass and restores exact phrases after recognition. Use one term or alias = spelling per line. This helps known mixed-language words, with no guarantee for arbitrary code switching. Set Bosanski explicitly for mixed messages.

Spelling & grammar rules works without extra downloads. Voice commands supports a prefix or suffix, or a command by itself with a selection. Use Ispravi akademski, Ispravi gramatiku or Skrati tekst in Bosnian. English and German commands are listed in the app. A command in a separate phrase after a pause needs a selection.

For generative editing, download one supported Qwen3 GGUF via an external browser and import it through the system picker. VOX checks its SHA-256 before replacing the local model. See OfflineEditor.kt for pinned Hugging Face revisions, sizes and checksums, including Qwen 1.7B Q8, 4B Q4 and Unsloth 0.6B Q4. Model licenses are Apache 2.0. The optional editor uses [llama.cpp](https://github.com/ggml-org/llama.cpp/tree/a7a98e0fffed794396b3fbad4dcdbbc184963645) under MIT. scripts/editor.sh pins the source archive. No model is downloaded by the app. Editing is experimental, limited to short passages and may time out, change meaning or require significant memory. Always review before sending. The automatic rule set is limited and cannot perform academic rewriting on its own.

### Formatting

Paragraphs, lists & quotes enables the official TinyPar pack from the same pinned TelegramMessenger/TinyASR revision. It estimates breaks in longer transcripts. For explicit breaks say novi pasus, new paragraph or neuer Absatz. Use prvo … drugo … treće, first … second … third or erstens … zweitens … drittens for dash lists. Use citiram … kraj citata, open quote … end quote or ich zitiere … Ende des Zitats for quotes. Unmarked lists and theme changes are ambiguous. Turn formatting off for literal dictation. With continuous mode, New paragraph after each insert creates a blank line between chunks of an unsent draft.

### 0.1.4 response and insertion changes

Bosnian commands accept an optional OK or Okej prefix. During offline editing tap V to end the session and skip the current rewrite. A 20 second default wait prevents a slow editor from blocking dictation indefinitely. Enable the 90 second option for longer edits. A skipped rewrite uses basic corrections for newly dictated text and leaves a selected draft alone. Only weights are reused for up to a minute between edits. No past prompts or conversation history are passed into the next request.

A new tap on V dismisses an unclaimed Copy option and begins another dictation. The app waits for acknowledgement of asynchronous commits without repeating them. Copy remains an explicit fallback when a write cannot be confirmed.

### 0.1.5 chat update

Tap V to expand a compact status bar. Red indicates recording, grey indicates finishing. Hide live words in Floating icon for a language and status display. Quick chat inserts after the selected pause. Keep listening continues until stopped. VOX never presses Send.

The Bosnian recognizer occasionally emits a 40 ms “Hvala” in silence. VOX ignores this specific timing pattern after a previous word and a gap. It preserves standalone thanks, normally timed words and words with no timing data. Model timings are estimates, so check the draft.

Standardni bosanski is enabled by default for Bosnian, including Auto when BS is detected. It applies offline spelling, selected agreement rules and a limited vocabulary of standard Ijekavian forms. It cannot infer every dialect or intended pronoun. Disable it for verbatim dialect and turn off the separate spelling rules if needed.
