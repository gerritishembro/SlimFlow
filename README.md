# SlimFlow

Hold-to-talk dictation for Android, with speech clean-up, lists, rewriting and translation.

- Hold the floating bubble and speak. Let go to type the text into the active field.
- Speech is transcribed by Groq Whisper (`whisper-large-v3-turbo`, temperature 0).
- Put your own Groq API key in the app Settings. The key stays in the app's private storage.

## Features in 1.1

- **Clean dictation** (on by default): after Whisper, the text goes to Groq `openai/gpt-oss-20b` (temperature 0) to remove fillers (uh, uhm, um, like, you know, sort of, kind of, "zeg maar", "je weet wel", "nou"), stutters and repeated words. It fixes self-corrections ("at 9pm, wait no, I mean 6pm" becomes "at 6pm"), punctuation, capitalization and small grammar slips. Meaning, language and wording style stay the same. Turn off **Clean dictation** in Settings to type the raw text.
- **List formatting**: say "grocery list butter milk eggs", "make a list: ...", "boodschappenlijstje" or "maak een lijst". SlimFlow does not type the command. It types one bullet per line, for example:

  ```
  - Butter
  - Milk
  - Eggs
  ```

  Fillers are removed from the items too. A list command with no items waits for the next sentence and shows **List** in the bubble.
- **Rewrite mode**: say "make this formal", "maak dit formeel", "make this casual", "make it shorter" or "make it professional". The dock shows **Formal** (or the chosen style). The next sentence is rewritten by Groq in the same language and only the result is typed. Then SlimFlow goes back to normal.
- **Translation mode**: say "translate this to Chinese" or "vertaal dit naar Chinees" (any language). The dock shows **Translate: Chinese**. The next sentence is translated by Groq and only the translation is typed. Then SlimFlow goes back to normal.
- Clean-up runs before translation and rewrite.
- If there is silence after a mode command, the mode stays active and waits for a real sentence.
- **Cancel a mode**: say "cancel", "never mind", "laat maar" or "annuleer dat", tap the bubble once, or press **Cancel mode** on the main screen.

## Download

[Download SlimFlow.apk](https://github.com/gerritishembro/SlimFlow/releases/download/v1.1/SlimFlow.apk)

## Install

1. Open the APK link on the phone.
2. Allow install from this source.
3. Open SlimFlow and allow Microphone, Display over other apps, and SlimFlow input access.

## Source and tests

The Android project is in `android/`. Open it with Android Studio, or build a debug APK with Gradle 8.7, JDK 17 and Android SDK 34 (`gradle assembleDebug` in `android/`).

Run the unit tests with `gradle testDebugUnitTest` in `android/`. The tests cover command detection, clean-up, list formatting, rewrite, translation, mode reset and the full speech flow. The GitHub workflow runs the tests before it builds the APK and publishes it to release v1.1.
