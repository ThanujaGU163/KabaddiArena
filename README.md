# Kabaddi-Arena

Kabaddi-Arena is now a native Android Studio project built with Kotlin and Jetpack Compose. Open this folder in Android Studio, wait for Gradle sync, select the `app` run configuration, choose an emulator or phone, and press Run.

## What is included

- Native Compose live raid and tackle logger with undo
- Dynamic raid, tackle, empty raid, super tackle, and momentum metrics
- Matti court heatmap with raid route path
- Player profile and downloadable scouting card
- Local match history/action persistence with Android `SharedPreferences`
- Season trend aggregation and weakness advisor
- Coach roster mode with substitutions
- Opponent profiling, village leaderboard, and tournament bracket
- Scout report content with highlight link

## Android Studio run steps

1. Open Android Studio.
2. Choose **Open** and select this folder: `C:\Users\kiran\OneDrive\Documents\New project`.
3. Wait until Gradle sync finishes.
4. In the top toolbar, select **app**.
5. Select an emulator or connect a phone with USB debugging enabled.
6. Press the green **Run** button.

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk` after a successful build.

## Notes

The older `index.html`, `styles.css`, and `app.js` files are kept only as the original web prototype reference. Android Studio runs the native app from the `app` module.
