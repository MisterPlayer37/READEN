# READEN Android Alpha Reader

Minimal Jetpack Compose (Material 3, minSdk 26) reader for `.readen` v0.1 packages.

- **Open in Android Studio**: Open `android/` as a Gradle project and sync.
- **CLI Build**: Run `./gradlew assembleDebug` inside `android/` (requires Android SDK 35 & Gradle wrapper).
- **Test with Demo**: Pack `dist/demo.readen` via `engine-rs/`, copy it to the device/emulator, and tap **Import** in the app.
