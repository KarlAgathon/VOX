# VOX 0.1.4 RC1 verification

Source ca7bd9706429756f7a3e0217c3e8ecf5755a4739. ARM64, Android 10 or later. Signed with the 0.1.3 certificate. This is a prerelease.

## Passed locally

- Release build and all 23 JVM tests including OK and Okej command prefixes, delayed selection updates, hidden cursor insertion and unrelated edit rejection. Android lint reported no issues.
- Verified v3 signature, package version 5, 16 KiB alignment, all six speech asset checksums and no Internet permission.
- Linux JNI smoke test with the signed APK's speech files and one FLEURS recording per language produced partial and committed text for BS, EN and DE. TinyLID classified all three complete recordings correctly.
- Linux x86-64 CPU, Qwen3 0.6B Q4_K_M with the app's prompt. Two successive calls for the same Bosnian sentence took 5199 ms and 3097 ms. English took 1459 ms and German 2332 ms on different inputs. This is a single run, not an Android speed estimate.
- Triggered Turn.finishNow() 350 ms into a long local model call. The caller returned without a rewrite 56 ms after the signal. A shortened 1 s test deadline returned after 1005 ms. The next grammar request succeeded. The native worker can still be finishing a cancelled operation. Requests during this interval fall back to basic corrections.

## Limitations and failed quality checks

- The small model rewrote “Ja mislim da je ovo baš dobro za studente.” as “Da je to dobro za studente.” both times. This incomplete output is unacceptable as an academic rewrite. Neither fluency nor fidelity is guaranteed. The 1.7B and 4B editors were not tested in this run.
- German AUTO was undecided at three seconds. The English 480 ms silence threshold detected an early boundary 1.984 s into 10.56 s of speech. The full recording test is separate. Try 2–3 s pauses and continuous listening.
- The recording shows the spoken command appearing in the WhatsApp draft. It does not expose all overlay interactions. A write that cannot be confirmed still offers explicit Copy. VOX does not retry an uncertain insertion or send a message.

## Pending physical device checks

Install over 0.1.3. Confirm existing editor and settings are retained. Try Samsung Keyboard and Gboard with WhatsApp, Gmail, browser and ChatGPT in airplane mode. Check repeated V taps, dragging and hiding, rapid manual send, continuous paragraphs, cancellation, focus changes, lock screen, protected fields, rotation, microphone access and long sessions. Check the 4B editor with both deadlines and a tap during editing. Measure actual end-to-end delay, memory pressure and output quality before considering Stable.
