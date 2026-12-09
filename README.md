# Gemini TalkBack TTS (Android Studio + GitHub Actions Project)

A custom Android `TextToSpeechService` app that lets you use natural **English (India)** and **English (US)** male and female Gemini voices (`Kore`, `Leda`, `Charon`, `Orus`, `Aoede`, `Zephyr`, `Puck`) as your primary TalkBack and system-wide TTS engine on Android.

## Option A: Build the APK in Your Browser (GitHub Actions - No Software Needed)
1. Unzip `GeminiTalkBackTTS.zip`.
2. Create a free repository on GitHub and upload all files inside `GeminiTalkBackTTS` (including the `.github` folder).
3. Open the **Actions** tab on GitHub and wait ~2–3 minutes for **Build Android APK** to finish.
4. Download the **app-debug** artifact zip, extract `app-debug.apk`, and tap it on your Android phone to install.

## Option B: Build with Android Studio or Google Antigravity
1. Unzip `GeminiTalkBackTTS.zip`.
2. Open the `GeminiTalkBackTTS` folder in **Android Studio** or **Google Antigravity**.
3. Connect your Android phone via USB (with **USB Debugging** enabled) and run/install the app.

## Phone Setup After Installing
1. Get a Gemini API key from **Google AI Studio** (`https://aistudio.google.com/apikey`).
2. Open **Gemini TalkBack TTS** on your phone, paste your API key, pick your preferred `en-IN` or `en-US` voice, and tap **Save Settings**.
3. Tap **Open Android TTS Settings** (or go to **Settings > Accessibility > Text-to-speech output**) and set **Preferred engine** to **Gemini TalkBack TTS**.
4. Turn on **TalkBack**—it will now speak using your selected Gemini voice.
