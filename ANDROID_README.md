# YADU — Your Advanced Digital Utility (14-Module Native Android Project)

**Developer:** Ankit Yadav (Nawada District, Bihar, India)  
**Architecture:** 14-Module Kotlin + Jetpack Compose Clean Architecture  
**Cloud AI API Dependency:** **ZERO** (100% local voice, wake-word, intent engine, calling, WhatsApp prep, and TTS)

---

## 1. Module Structure (14 Modules)

`app`, `core`, `voice`, `wakeword`, `speech`, `intelligence`, `memory`, `automation`, `devicecontrol`, `whatsapp`, `calling`, `online`, `customization`, `ui`.

## 2. Project Setup & APK/AAB Generation

1. Export the source bundle from **Settings -> Android Source (14 Modules)** or clone the repository.
2. Open `android-yadu/` in **Android Studio Ladybug (2024.2+)** with **JDK 17** and **Android SDK 35**.
3. Run Gradle tasks locally or via `.github/workflows/android-build.yml`:

```bash
cd android-yadu
gradle assembleDebug
gradle assembleRelease
gradle bundleRelease
```

### Signed Release Keystore (GitHub Actions Secrets)
Configure these repository secrets in GitHub without committing keys:
- `YADU_KEYSTORE_BASE64`
- `YADU_KEYSTORE_PASSWORD`
- `YADU_KEY_ALIAS`
- `YADU_KEY_PASSWORD`

## 3. Permissions & Security

- `RECORD_AUDIO`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS` — Local wake-word & voice recognition with persistent service notification.
- `READ_CONTACTS`, `CALL_PHONE`, `READ_PHONE_STATE` — Contact search, duplicate disambiguation, SIM check, and confirmation-gated calling.
- `<queries>` visibility for `com.whatsapp`, `com.google.android.youtube`, `com.instagram.android`, `com.facebook.katana`, `com.android.chrome`, `com.google.android.apps.maps`, `com.google.android.calculator`.
- Never bypasses WhatsApp or Android security; prepares messages and requires user confirmation.

## 4. Offline Model Setup

- **Vosk ASR**: Place `vosk-model-small-en-in` under `filesDir/models/vosk-model-small-en-in/`.
- **openWakeWord ONNX**: Place `yadu_wakeword.onnx` under `filesDir/models/yadu_wakeword.onnx`.
- **Optional Local GGUF (`llama.cpp`)**: Place `qwen2.5-0.5b-q4.gguf` or `llama-3.2-1b-q4.gguf` in `filesDir/models/`. `LocalIntelligenceEngine.recommendModelTier()` selects based on device RAM & storage and falls back cleanly if absent.

## 5. APK Installation & Troubleshooting

Enable **Install from unknown sources** and install `app-debug.apk` or signed `app-release.apk`. If wake-word pauses on screen lock, set YADU battery usage to **Unrestricted** in Android Battery Settings.
