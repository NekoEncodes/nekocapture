# nekoCapture

An offline Android camera for close-ups and low-light photos and videos. Frame the shot, pinch to zoom and adjust the rear light as you go.

**[Download nekoCapture 0.3](downloads/nekoCapture-0.3.apk?raw=true)** · [Changelog](CHANGELOG.md) · [Source](app/src/main/java/com/fastcapnow/app) · [Checks](checks/CaptureMathTest.java)

Android 9+ · Rear cameras · Portrait · Debug build for device testing

## Install or update

Open the APK and choose Install or Update. Grant camera access. Audio is off by default. To record sound, switch to Video, open Settings and turn on Microphone. Declining that permission leaves silent recording available.

The 0.3 download uses the same package and signing certificate as the earlier 0.1 and 0.2 downloads. Back up your media before clearing data or uninstalling. To install over an earlier build from an authorized computer, run `adb install -r nekoCapture-0.3.apk`.

<details>
<summary>Verify the download</summary>

Run `sha256sum nekoCapture-0.3.apk` and compare the SHA-256 digest.

```text
82a54dc917560a439a0168d4794e2a0c9c571da6a6a1e52a092b3763ad345d14
```

Run `apksigner verify --print-certs nekoCapture-0.3.apk` with Android SDK Build Tools. The signing certificate SHA-256 digest is `a17afada50a7b3789a2fed7d635ee5012150fa1017ed8bbe412976411d4bbe6f`.

</details>

## Shoot

| Control | How to use it |
| --- | --- |
| Photo | Tap the shutter for JPEG. Hold for paired DNG and JPEG where RAW is available. Tap during a countdown to cancel. |
| Video | Tap Video, then REC. Tap STOP to save H.264 MP4. Leaving the app ends recording. Very short clips can fail before the first keyframe. |
| Zoom | Pinch, tap − or +, tap the ratio to select a preset or tap 1× to reset. Works during recording. Zoom below 1× depends on camera support. |
| Lens | Select a separately exposed rear camera. A logical camera may switch lenses automatically or crop digitally. |
| Resolution | Choose JPEG dimensions or a video size. RAW uses its own native size. Set size, camera and frame rate before recording. |
| Light | Toggle continuous illumination or drag the brightness slider in photo or video, including while recording. The light resets when the camera reopens. |
| Status | See local time, free space, elapsed recording time and estimated recording time left. The estimate uses target bitrate, audio and overhead. Actual file sizes vary. |

Video mode filters advertised camera sizes, target frame rates and AVC encoder capabilities up to 3840 × 2160 and 60 fps. Some combinations can still fail or deliver fewer frames. Try 1080p at 30 fps if available. Recording requires over 144 MiB free at startup and attempts to stop at 128 MiB free. Keep extra space available.

## Settings

- **Photo** offers JPEG quality, size and a 0, 2, 5 or 10 second timer.
- **Video** offers resolution, target frame rate, microphone and stabilization where supported.
- **Both** offer lens, exposure compensation, white balance presets, thirds grid, light timeout, Camera info and reset where applicable. Exposure and focus remain automatic.
- Microphone preference, timer, quality, grid, stabilization and light timeout persist locally. Lens-dependent settings reset when switching cameras.

## How the light works

Open **Settings → Camera info** to see the selected camera's reported maximum, zoom range and available controls. The slider requires Android 15+ and support for Camera2 [torch strength](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest#FLASH_STRENGTH_LEVEL). Other flash-equipped cameras retain on/off where possible.

The app requests integer steps from 1 through the camera's reported maximum. It has no voltage, current or lumen controls. Turning the light off resets the adjustable level to 1. The light times out after 120 seconds by default. Select 30, 60, 120 or 300 seconds in Settings. Moving the slider does not extend the timer.

On Android 10+ the app checks the [system thermal status](https://developer.android.com/reference/android/os/PowerManager#getCurrentThermalStatus()) when switching on and periodically during use. It requests light shutoff at moderate throttling or higher. This is a device-wide signal, not an LED thermometer. Android 9 has the timer only. Camera firmware may limit or ignore a request. Stop use if the phone gets unusually hot.

## Privacy and files

The [manifest](app/src/main/AndroidManifest.xml) declares camera and optional microphone access. No internet permission, ads, accounts, analytics, cloud upload or third-party runtime SDKs. Android backup is disabled.

Images and videos stay in the app's external files directory. Gallery apps and file managers may not show them. **Uninstalling or clearing app data can remove your files.** Copy them first using an authorized ADB connection.

```sh
adb pull /sdcard/Android/data/com.fastcapnow.app/files/Pictures/ ./nekoCapture-photos/
adb pull /sdcard/Android/data/com.fastcapnow.app/files/Movies/ ./nekoCapture-videos/
```

## Build and check

Use JDK 17, Android SDK 35 and Gradle 8.11.1. From the repository root run

```sh
mkdir -p build/checks
javac -d build/checks app/src/main/java/com/fastcapnow/app/CaptureMath.java checks/CaptureMathTest.java
java -cp build/checks com.fastcapnow.app.CaptureMathTest
gradle assembleDebug
```

The output is `app/build/outputs/apk/debug/app-debug.apk`. The [Android APK workflow](.github/workflows/android.yml) also builds a debug artifact. Local and CI signing keys may differ from the published download.

## Device test checklist

Galaxy S26 Ultra and S26+ are target devices. Physical camera operation remains unverified. Host checks cover the math for limits, timers, bitrate and storage estimates.

1. Check Camera info. Select a 30-second light timeout and try the lowest level on a stationary object.
2. Record a short silent video. Zoom both ways and change brightness by one step. Check playback, orientation, timer and saved size.
3. Check timeout during recording, then stop. Confirm the light is off after leaving the app. Test microphone denial and a separate opt-in clip.
4. Compare two JPEG sizes, test RAW pairing and try another camera if exposed. If a configuration fails, tap the status message to retry.

[Report issues](https://github.com/NekoEncodes/nekocapture/issues) with the model, Android version, camera ID, selected size, frame rate and steps to reproduce.
