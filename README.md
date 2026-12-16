# SlimFlow

Hold-to-talk dictation for Android.

- Hold the floating bubble and speak. Let go to type the text into the active field.
- Speech is transcribed by Groq Whisper (`whisper-large-v3-turbo`, temperature 0).
- Put your own Groq API key in the app Settings. The key stays in the app's private storage.

## Download

[Download SlimFlow.apk](https://github.com/gerritishembro/SlimFlow/releases/download/v1.0/SlimFlow.apk)

## Install

1. Open the APK link on the phone.
2. Allow install from this source.
3. Open SlimFlow and allow Microphone, Display over other apps, and SlimFlow input access.

## Source

The Android project is in `android/`. Open it with Android Studio, or build a debug APK with Gradle 8.7, JDK 17 and Android SDK 34 (`gradle assembleDebug` in `android/`).
