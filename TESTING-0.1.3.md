# VOX 0.1.3 RC1 verification

Source commit b3f4b1e. Android ARM64 only, API 29 or later. This is a prerelease for testing.

## Passed locally

- Release assembly, all 20 JVM tests, Android lint with no issues, v3 signing certificate matching 0.1.2, 16 KiB APK and native LOAD alignment, checksums for the three speech packs, Silero, TinyLID and TinyPar. No internet permission.
- Tested the native recognizer via the Linux x86-64 JNI build and model files from this APK. One human FLEURS test recording per language produced partial and committed text. TinyLID identified all three languages with complete audio. German needed more than the first three seconds.
- Replayed the Bosnian recording twice through one detector with each of the six pause lengths and trailing silence. Each repetition produced one endpoint. The 480 ms setting ended an English phrase at 1.984 s of a 10.56 s recording, well before the speaker finished. The full audio tests fed the complete files independently of this check. Try 2–3 seconds for longer pauses.
- Repeated a Bosnian recording three times in a long session. TinyPar produced a replacement event. A separate commit added an unwanted “Hvala” at the end. Exact paragraph boundaries and semantic topic changes are unverified.
- A single Linux test measured session opening at about 388 ms cold and 0.4–1.4 ms with cached weights. This excludes decoding and insertion. No end-to-end speed is claimed on Android.

## Failed checks and limitations

- During development an initial native build lacked ggml version definitions and the first link omitted the JNI entry point. Both were fixed and the exported function was checked. An intermediate lint run reported two indentation errors while the source was changing. The final lint run passed. Gradle warned it could not strip libvox.so. The NDK build already strips the library.
- The synthetic eSpeak mixed-language fixture was transcribed poorly, including “Good and time” and “Hvala”. Vocabulary hints and exact dictionary mappings help specific words, but do not provide full multilingual recognition inside a single utterance. The dictionary tests use text input. Test human mixed speech on the phone.
- Tested Unsloth Qwen3 0.6B Q4_K_M through the local JNI editor. A first academic prompt returned poor Bosnian grammar. Adding a worked Bosnian example produced “Smatram da ovo ima pozitivan utjecaj na studente.” for “Ja mislim da je ovo baš dobro za studente.” English and German returned text with the original prompt, with limited stylistic improvement and some meaning drift. A second example-based prompt timed out for English and German under load. Only the Bosnian example is used in the app. The 1.7B and 4B download links responded, but inference with those larger models is untested. Rules alone do not provide a complete grammar checker. Numbers and known dictionary terms are checked but other meaning changes remain possible.

## Device checks still needed

1. Install over 0.1.2 and open VOX to complete the bundled model import. Verify permissions, airplane mode and microphone restrictions.
2. Select Bosanski and enable Quick chat, 2 s, Keep listening after insert and New paragraph after each insert. With Samsung Keyboard and Gboard, dictate two phrases in WhatsApp. Check paragraph separation. Send manually between two more phrases and confirm the next insertion targets the cleared field. Stop with V. Cancel with ×.
3. Check stopping on focus loss, keyboard closure, lock, other edits and rotation. Test secure fields, long dictation, Gmail, browser and ChatGPT. Continuous listening is available on the floating icon. The optional VOX keyboard remains single-turn.
4. Test natural multilingual speech and adjust the personal dictionary. Check list and quotation cues. Try offline voice editing on short, non-sensitive text and review the result before sending. Measure performance, memory use and battery load on the actual device.
