# Spotify Integration Setup — YADU AI (Android)

YADU AI integrates Spotify under **Settings → My Favourite Music** for personal playlist playback via:
- **Spotify Auth Library** (`com.spotify.android:auth:2.1.1`) + OAuth 2.0 **PKCE** (no client secret stored in the app)
- **Hardware-backed Keystore encryption** (`KeystoreCryptoManager`) for per-user access/refresh tokens
- **Spotify App Remote SDK** (`spotify-app-remote`) optional local `.aar` hook + **Spotify Web API / Native URI** fallback

---

## 1. Spotify Developer Dashboard Configuration

1. Open the [Spotify Developer Dashboard](https://developer.spotify.com/dashboard) and create an app (e.g., `YADU AI`).
2. Under **Redirect URIs**, add:
   ```
   yadu://spotify-callback
   ```
3. Under **Android Packages**:
   - **Package name (Release):** `com.ankityadav.yadu`
   - **Package name (Debug):** `com.ankityadav.yadu.debug`
   - **SHA-1 Fingerprint:** add both your **debug** SHA-1 and **release** keystore SHA-1.
     ```bash
     # Debug SHA-1:
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
     # Release SHA-1:
     keytool -list -v -keystore <your-release.jks> -alias <your-alias>
     ```
4. Copy your **Client ID** from the dashboard.
   - **Security Rule:** Never place your Spotify Client Secret inside source code, `AndroidManifest.xml`, or GitHub repositories. YADU AI uses OAuth 2.0 **PKCE**, which does not require a Client Secret on Android.

---

## 2. Supplying `SPOTIFY_CLIENT_ID`

You can configure your Spotify Client ID in either way:

- **Option A — Build-Time (Gradle / CI Secret):**
  Add `YADU_SPOTIFY_CLIENT_ID=<your-client-id>` in `gradle.properties`, CI environment variables (GitHub Actions secret `YADU_SPOTIFY_CLIENT_ID`), or `-PYADU_SPOTIFY_CLIENT_ID=...`.
- **Option B — On-Device Settings:**
  Open **YADU Settings → My Favourite Music** and paste your public Spotify Client ID into the Client ID field before tapping **Connect Spotify**.

---

## 3. Optional Full App Remote SDK (`.aar`)

Because Spotify distributes `spotify-app-remote-release-*.aar` only through the [Spotify Android SDK GitHub repository](https://github.com/spotify/android-sdk/releases) (not Maven Central), `app/build.gradle.kts` automatically includes any `.aar` file placed inside `android-yadu/app/libs/`.

1. Download the official release zip from `https://github.com/spotify/android-sdk/releases`.
2. Copy `app-remote-lib/spotify-app-remote-release-*.aar` to `android-yadu/app/libs/`.
3. Rebuild in Android Studio or GitHub Actions. `SpotifyController` automatically detects `SpotifyAppRemote` at runtime and uses `PlayerApi` directly for play/pause/resume/skip/shuffle and live track state.
