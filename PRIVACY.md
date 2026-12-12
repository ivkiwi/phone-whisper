# Privacy Policy for Phone Whisper

Phone Whisper is an Android dictation app that records speech, transcribes it, and inserts the result into text fields across apps.

## Data handling

Phone Whisper supports two transcription modes.

### Local mode

In local mode, audio is processed on-device using local speech recognition models. Audio does not leave the device.

### Existing recordings

File transcription always uses the selected local model. Cloud transcription and cleanup
settings do not apply. You can pick a recording or share it to Phone Whisper. The optional
HTTP API accepts recordings from clients on the same device with your token. It stores
the upload temporarily in the app's private cache, deletes it when the request finishes,
and returns the transcript to that client. The client can then use or transmit the text
according to its own settings.

### Cloud mode

In cloud mode, recorded audio is sent directly from the device to the configured OpenAI-compatible transcription API to generate text.

If optional cleanup is enabled, the transcribed text is also sent directly from the device to the configured OpenAI-compatible chat API to improve punctuation, capitalization, and clarity.

## API keys

If you use cloud features, your API keys, API base URLs, and selected model IDs are stored locally on your device in app storage and used only for direct requests to the configured providers.

I do not operate a relay server for these requests.

## Accessibility Service

Phone Whisper uses Android Accessibility Service only to identify the currently focused text field and insert dictated text after you explicitly interact with the floating overlay button.

Phone Whisper is not designed to monitor browsing, collect screen content for analytics, or perform background automation.

## Data collection

I do not run a backend for Phone Whisper and do not collect user accounts, analytics, or uploaded recordings myself.

Third-party services you choose to use may process data according to their own terms and privacy policies.

## Contact

For questions about privacy, contact: pol.avms@gmail.com
