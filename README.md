# Phone Whisper BYOK

Fork of a fork. Tremendous lineage, tremendous app, but now with freedom. Real freedom.

This build adds the thing cloud dictation always needed:

- **BYOK**: bring your own API key.
- **Any OpenAI-compatible HTTPS endpoint**: OpenAI, OpenRouter, self-hosted proxy, whatever speaks the protocol.
- **Cloud transcription can replace the local model completely**: choose provider, key, base URL, model.
- **Cleanup/postprocessing is separate**: its own provider, own key, own base URL, own chat model. No mixing. No confusion. Beautiful separation.
- **Model choice comes from your endpoint**: the app asks `/models` and shows what your provider actually has.

Old way: one hardcoded OpenAI-shaped path. Very limited. Sad.

New way: transcription provider here, cleanup provider there, keys stay yours, models come from the endpoint. Strong architecture. Many people are saying this.

## Transcribe a recording

Download and select a local model. Tap **Transcribe recording** and choose a file, or
share one audio file from your recorder to Phone Whisper. Copy or share the resulting
text. No microphone or library-wide file access is required. File transcription always
runs on the device, even with cloud dictation or cleanup enabled.

Recordings can be up to **30 minutes**. The first audio track is decoded using Android
codecs (e.g. M4A/AAC, WAV, MP3, Ogg/Opus). Stereo is mixed to mono. The output is one
transcript without speaker labels. For longer recordings, split the file first.

### Local HTTP API

Open **Local recording API**, enable it and copy the token into your local client's
secret settings. The listener is off by default and binds only to `127.0.0.1:18761`.
It stays available when switching apps. Disable it in the same menu when finished.
After Android stops the service or the phone reboots, enable it again.

Any HTTP client on the same phone can use it. For example, with the token in
`PHONE_WHISPER_TOKEN` and a file readable by the calling app:

```sh
curl --fail-with-body --silent --show-error \
  -H "Authorization: Bearer $PHONE_WHISPER_TOKEN" \
  -H 'Content-Type: application/octet-stream' -H 'Expect:' \
  -X POST --upload-file "/path/to/recording.m4a" \
  http://127.0.0.1:18761/transcribe
```

Send the raw file bytes with `Content-Length` (up to 512 MiB). Paths, URLs, multipart
and chunked uploads are unsupported. Wait for the synchronous UTF-8 plain text response.
Use the HTTP status to distinguish a transcript (200) from an error. Errors include
400 (unreadable audio or no speech), 401 (missing/invalid token), 409 (busy),
411 (missing length), 413 (too long or large) and 503 (no working local model).
The caller controls what happens to the returned text. Keep the token out of prompts and logs.

## Voice keyboard

No accessibility service needed: enable **Phone Whisper voice** in Android keyboard settings (or from the app's Setup section) and switch to it in any text field. Bank apps that block accessibility services stay happy.

- **Voice activity detection** for streaming models: a bundled Silero VAD lets only speech reach the recognizer, so noise and silence do not turn into invented words, and each pause closes a segment. Toggle under *Local models*.
- **Mic** in the middle: tap to start, tap to stop. Text goes in through the normal keyboard channel, with smart spacing and capitalization.
- **Smart punctuation** `, . ? !`: replaces the mark the recognizer guessed ("Ты придёшь." + `?` → "Ты придёшь?"). Press two marks in a row to stack them (`?!`, `...`).
- **Fix a word**: the last phrase appears as tappable words above the mic. Tap one to select it, then:
  - **✨ Suggestions** — the cleanup LLM proposes what you probably said (uses the Post-Processing provider and key);
  - **🎤 Again** — re-dictate just that word;
  - **Aa** — flip capitalization; **Delete**; **⌨ Type** — jump to your regular keyboard with the word selected.
- **Live streaming**: with a streaming local model text appears while you speak — the current piece underlined, fixed on each pause. Punctuation keys work mid-dictation: they close the current piece and place the mark, so the next word after `.?!` starts with a capital. Other keys stop dictation first. With cleanup on, the whole phrase is replaced by the cleaned version after you stop.
- **← →** move by word, **⌫ word** deletes a word, ⌫ and arrows repeat when held.
- **Slide on the space bar** to move the cursor by characters; a tap types a space.
- Keyboard key: tap to return to your previous keyboard, hold for the list.
- **Voice input for other keyboards**: the keyboard registers as a voice-input method, so the mic key of HeliBoard and other AOSP-style keyboards opens it (enable their voice key if hidden); the keyboard key brings you back.

The keyboard and the floating button share one dictation engine, so the local model is loaded once.

## Voice input for other apps and keyboards

Like FUTO Voice Input, Phone Whisper answers Android's standard speech request
(`android.speech.action.RECOGNIZE_SPEECH`): apps and keyboards that offer a mic through it
(AnySoftKeyboard, the AOSP keyboard and others) get a floating window that starts listening at
once, shows the text as you speak, stops on **Done** or after a pause, and returns the text.
Its model and mode come from one of your voice buttons (*Voice input for other apps* in the app).
Keyboards with a mic key for a voice IME (HeliBoard, FlorisBoard) open the Phone Whisper voice
keyboard instead.

Apps using the **SpeechRecognizer API** (no window) can use Phone Whisper too: pick it as the
system speech recognition service (Android settings → System → Languages → Voice input /
Speech recognition, depending on the device). It sends partial results while you speak, ends
after a pause, and opens the microphone on behalf of the calling app.

## Install

Get `phone-whisper.apk` from the [latest release](https://github.com/ivkiwi/phone-whisper/releases/latest).

It installs next to upstream `0.4.1`:

- package id: `com.kafkasl.phonewhisper.openai`
- app label: `Phone Whisper OpenAI`

After that the app updates itself. GitHub Actions builds every push to `main` and publishes it as release `build-<n>`. *App updates* at the top of the app downloads it and opens the system installer.

## Local models

The list has only the GigaAM models (v3 CTC, v3 RNN-T, v4, Multilingual v2); long-press a downloaded model to delete it. **GigaAM v4 RNN-T** (Russian + English, punctuation). There is no sherpa-onnx conversion of it on Hugging Face yet, so ours is in the [models-gigaam-v4](https://github.com/ivkiwi/phone-whisper/releases/tag/models-gigaam-v4) release, with the export script.

**GigaAM Multilingual v2 RNN-T** (Russian with English terms, punctuation) is in the [models-gigaam-mv2](https://github.com/ivkiwi/phone-whisper/releases/tag/models-gigaam-mv2) release. The model takes a language tag, which sherpa-onnx can't pass, so the export bakes in `ru-en`. It writes English terms in Latin script more often than v4 ("feature flag", "ClickHouse"). It is also 3× larger (794 MB) and about 3× slower to decode.
