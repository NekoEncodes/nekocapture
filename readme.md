# nekoCapture

A small, offline Android camera for close-ups and low-light photos. Adjust the rear light while you frame the shot, then tap for JPEG or hold for RAW + JPEG.

**[Download nekoCapture 0.2 for Android](https://github.com/NekoEncodes/nekocapture/raw/04e1fde3db584ad4a9a17c1010beb09d21402c42/downloads/nekoCapture-0.2.apk)** · [What's new](CHANGELOG.md) · [Camera source](app/src/main/java/com/fastcapnow/app/CameraActivity.java)

Android 9+ · Portrait orientation · Rear cameras · Debug build

## Install or update

Open the downloaded APK on your phone, choose Install or Update, then grant camera access. The 0.2 download uses the same signing certificate as the original 0.1 debug APK. If Android reports a signature conflict, back up your photos before removing any installed version.

To install from a computer with ADB, run `adb install -r nekoCapture-0.2.apk`.

<details>
<summary>Verify the APK</summary>

SHA-256 for the 0.2 download

```text
df16e2baff1f66d64dfc88b6db52d47231005f2dcc18caf2403ec434a4d1cd90
```

Run `sha256sum nekoCapture-0.2.apk` and compare the result. The signature was verified during packaging. This build is intended for testing.

</details>

## Take a photo

| Control | What it does |
| --- | --- |
| **MP** | Pick a JPEG resolution by megapixels and exact pixel dimensions. Changing size resets the light. |
| **Lens** | Switch between rear cameras Android exposes separately. Switching resets resolution, zoom and light. |
| **×** | Choose a supported zoom preset on Android 11+. The phone may switch lenses automatically or crop digitally. |
| **Light** | Toggle continuous illumination. On supported Android 15+ cameras, drag the slider to change brightness. |
| **Tap shutter** | Save a JPEG at the selected resolution. |
| **Hold shutter** | Save a DNG and JPEG with matching names when RAW is available. The MP setting only affects JPEG. |

Exposure is automatic. Continuous autofocus is used when available. The app requests the same torch level during preview and capture.

## Find your photos

Photos stay in the app's Pictures folder and do not appear automatically in your gallery. Some file managers restrict access to Android/data.

**Copy your photos before uninstalling or clearing app data.** With USB debugging enabled and your computer authorized, run

```sh
adb pull /sdcard/Android/data/com.fastcapnow.app/files/Pictures/ ./nekoCapture-photos/
```

## Camera support

The Galaxy S26 Ultra and S26+ are the primary targets. Physical device testing is pending. Available controls depend on what each camera exposes through Camera2.

- A missing Lens button means only one rear camera is independently accessible. Check the zoom menu for other fields of view.
- The slider requires adjustable torch strength in capture requests. Cameras with basic torch support retain the on/off button.
- The MP menu lists standard and high-resolution JPEG sizes advertised by the selected camera. Access to 50 MP or 200 MP modes is device-dependent.
- If a camera rejects simultaneous RAW and JPEG capture, the app retries with JPEG only. If the camera becomes unavailable, tap the status message to retry with defaults.

## Privacy

The [manifest](app/src/main/AndroidManifest.xml) requests only camera permission. The app has no internet permission, ads, analytics, accounts, cloud uploads or third-party runtime SDKs. Android backup is disabled.

## Build from source

Use JDK 17, Android SDK 35 and Gradle 8.11.1. From the repository root, run

```sh
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The [Android APK workflow](.github/workflows/android.yml) also builds a debug APK. Successful [Actions runs](https://github.com/NekoEncodes/nekocapture/actions/workflows/android.yml) provide a zipped artifact named `nekoCapture`. Local and CI builds may use different signing keys, so they may require a separate installation.

## Help test nekoCapture

Try two JPEG sizes and check saved dimensions. Compare preview and capture framing across lenses and zoom presets. Check DNG orientation, light brightness and whether the light turns off when leaving the app.

[Report an issue](https://github.com/NekoEncodes/nekocapture/issues) with your phone model, Android version, camera ID, resolution and steps to reproduce.
