# nekoCapture

Portrait rear camera for Android 9+. Galaxy S26 Ultra and S26+ are intended targets. Hardware behavior remains unverified.

Turn Light on to preview continuous illumination. The same torch setting is requested during capture. On Android 15+ the slider appears when Camera2 exposes torch strength control in capture requests. Otherwise use on/off where available. Auto exposure and continuous autofocus (where supported) remain active.

Tap for JPEG. Hold for matching DNG + JPEG when RAW is available. A rejected RAW session retries with JPEG only. No gallery, video, network permission, analytics or third-party runtime dependencies.

Photos live in Android/data/com.fastcapnow.app/files/Pictures/. Copy them before uninstalling or clearing data. Android file managers may restrict access.

## Version 0.2

Tap the MP button for JPEG sizes in pixels. The list includes standard and high-resolution JPEG streams advertised for that camera. RAW stays at its native size. Changing resolution reopens the camera and resets the light.

Lens appears for multiple independently accessible rear cameras. Switching resets resolution, zoom and lighting. On Android 11+ the × menu offers supported zoom presets when available. Logical cameras choose their own optics and may crop digitally. If a configuration fails, tap the status to retry with defaults.

Check saved JPEG dimensions at two sizes, switch rear cameras, compare zoom framing in preview and capture, and retest RAW and light on each camera.

## Build

Use JDK 17, Android SDK 35 and Gradle 8.11.1. Run `gradle assembleDebug` at the project root or download the nekoCapture artifact from a successful Android APK workflow and unzip it. Install with `adb install app/build/outputs/apk/debug/app-debug.apk` or `adb install app-debug.apk` from the extracted directory. Separate CI runs can use different debug keys. Keep a stable local signing key for updates.

## Device checks

- Deny then grant camera access, background and reopen. Check that the LED goes off on exit.
- Compare low and high illumination on a close subject. Check framing and JPEG rotation.
- Hold for RAW, inspect both files and verify matching names, DNG orientation and exposure.
- Try repeated taps, unavailable RAW, and a device without adjustable torch strength.
- Copy captures with `adb pull /sdcard/Android/data/com.fastcapnow.app/files/Pictures/`.

