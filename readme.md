# nekoCapture

An offline Android camera for close-ups and low-light photos and videos. Frame the shot, pinch to zoom and adjust the rear light as you go.

**[Download nekoCapture 0.6](downloads/nekoCapture-0.6.apk?raw=true)** · [Changelog](CHANGELOG.md) · [Source](app/src/main/java/com/fastcapnow/app) · [Checks](checks/CaptureMathTest.java)

Android 9+ · Front and rear cameras · Portrait controls · Debug build for device testing

## Install or update

Open the APK and choose Install or Update. Grant camera access. Audio is off by default. To record sound, switch to Video, open Settings and turn on Microphone. Declining that permission leaves silent recording available.

The 0.6 download uses the same package and signing certificate as the earlier 0.1 through 0.5 downloads. Back up your media before clearing data or uninstalling. To install over an earlier build from an authorized computer, run `adb install -r nekoCapture-0.6.apk`.

<details>
<summary>Verify the download</summary>

Run `sha256sum nekoCapture-0.6.apk` and compare the SHA-256 digest.

```text
5d098e48227e6ba044040f4455215d8ff4f759ad3d2edd7dd9cb82693a04ae8d
```

Run `apksigner verify --print-certs nekoCapture-0.6.apk` with Android SDK Build Tools. The signing certificate SHA-256 digest is `a17afada50a7b3789a2fed7d635ee5012150fa1017ed8bbe412976411d4bbe6f`.

</details>

## First launch

Choose where to save new captures, which mode to open in, video codec, preferred rate, microphone, level and grid. Tap Apply. Use **Settings → Setup & storage** to revisit these choices. Your existing files stay where they are. The app remembers the last lens and selected sizes when possible.

## Viewfinder

The camera opens in **Full**. It fills the screen by cropping the preview without stretching it. Tap **Full** to switch to **Fit** and see the entire preview. Your selection is remembered. Changing this view does not crop the saved photo or video. For careful framing use Fit, especially with a 4:3 sensor on a tall phone.

- Tap **Photo** or **Video**, or swipe left for video and right for photo. The big center button captures or records. Hold it in Photo for RAW + JPEG where available.
- Tap the lightning bolt beside the shutter to toggle the torch. Press and slide up to brighten, down to dim. The vertical gauge disappears when released. Start on the button, not on the preview.
- Tap a **dotted zoom stop** to request an exposed physical camera. The app estimates the stop from lens focal length and sensor width. Other stops can use digital cropping. Pinch to adjust, then release to request the closest suitable rear camera. Hold a stop for local zoom presets.
- Select **Auto** in the camera list to return control to Android. Tap the circular arrows for front/rear or hold them for the full list. The upper camera button also opens the list.
- Tap the MP or video size button for quick choices. The four dots open Settings. If the video stabilization button replaces the framing control, use **Settings → Preview** for Fit or Full.

## Verify the lens

Watch the mint readout below the controls. It shows the camera ID and reported focal length in millimeters when available. **Requested** means the app targeted a physical output but received no corresponding physical result. **Auto · ID unknown** means the device did not identify the active module. Check **Settings → Camera info → Last photo** for the capture readout and actual decoded JPEG dimensions.

Camera2 may expose individual cameras separately or as [physical outputs of a logical camera](https://developer.android.com/media/camera/camera2/multi-camera). The app tries both. Some modules are private or reject particular stream combinations. For a routed camera rejecting JPEG, the app can retry at the same size using supported YUV frames up to 16 MP and encode JPEG locally. These files have limited metadata. Unsupported modes may fall back to the standard size or main camera. Check the readout after switching.

Changing cameras reopens the preview and resets the torch. Select your camera before recording. During a clip, zoom remains in the current session. A fixed module can only crop digitally, while Auto may choose another lens. Maximum-resolution stills also keep the selected camera.

## Megapixels

Tap the MP badge for up to four quick resolution choices and aspect ratios. **All sizes** lists exact dimensions. **All lenses** lists the largest reported JPEG on each camera and lets you select it.

The app checks standard and high-resolution JPEG sizes, plus the maximum sensor pixel mode where exposed on Android 12+ for independently opened devices. It requests maximum pixel mode only for the still output. Labels such as 12M, 50M or 200M describe approximate megapixels. The app does not enlarge photos to invent a missing sensor mode. RAW pairing is disabled for maximum-only outputs and physical streams routed through another camera.

## Video stabilization

Tap **Steady** or the active mode at the top of Video before pressing REC. Options are filtered per camera. The selection is saved for that camera.

| Choice | Request |
| --- | --- |
| Off | Disable controllable stabilization |
| OIS | Optical lens stabilization |
| EIS | Electronic video stabilization |
| Sync | Stabilized preview and recording where available on Android 13+ |

The viewfinder displays the reported stabilization state when provided. A device can ignore a request at some resolutions or rates. If the session is rejected, stabilization resets and the app may ask you to retry. Sync does not implement Samsung's proprietary horizon lock.

## Find 60 fps

1. Switch to Video. Tap the **fps** button and select **Find all 60 fps modes**.
2. Choose a camera, size and codec. A range of [60, 60] targets fixed 60 fps. A range such as [30, 60] allows the phone to slow down. Try 1920 × 1080 first.
3. Record in good light for at least five seconds. After saving, check **Settings → Camera info** for the last clip's average computed from its frame count and duration, when available.

This scan checks the regular Camera2 frame rate ranges, both preview and recorder timings and compatible H.264 and H.265 encoders. The app sets the target during session creation and in the capture request. If there is no match, the dialog shows the camera's reported ranges. The stock camera may offer modes that third-party apps cannot access. See [Android frame rate documentation](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest#CONTROL_AE_TARGET_FPS_RANGE).

## Shoot

| Control | How to use it |
| --- | --- |
| Photo | Tap the shutter for JPEG. Hold for paired DNG and JPEG where RAW is available. Tap during a countdown to cancel. |
| Video | Tap Video, then REC. Tap STOP to save H.264 or H.265 MP4. Leaving the app ends recording. Very short clips can fail before the first keyframe. |
| Zoom | Pinch or use the floating presets. Works during recording. Zoom below 1× depends on camera support. |
| Tap preview | Temporarily prioritize the tapped area for continuous autofocus and/or autoexposure when the camera supports metering regions. |
| Level | Align the line until it turns green. For overhead shots, center the bubble. The overlay stays out of the saved file. |
| Camera | Select a separately exposed front or rear camera. A logical camera may switch lenses automatically or crop digitally. |
| Resolution | Choose JPEG dimensions or a video size. RAW uses its own native size. Set size, camera and frame rate before recording. |
| Light | Toggle continuous illumination or drag vertically from the lightning bolt in photo or video, including while recording. The light resets when the camera reopens. |
| Status | See local time, free space, elapsed recording time and estimated recording time left. The estimate uses target bitrate, audio and overhead. Actual file sizes vary. |

Video mode filters advertised camera sizes, target frame rates and AVC or HEVC encoder capabilities up to 3840 × 2160 and 60 fps. Some combinations can still fail or deliver fewer frames. Try 1080p at 30 fps if available. Recording requires over 144 MiB free at startup and attempts to stop at 128 MiB free. Keep extra space available.

## Settings

- **Photo** offers JPEG quality, size and a 0, 2, 5 or 10 second timer.
- **Video** offers H.264 or H.265, resolution, target frame rate, microphone and stabilization where supported.
- **Both** offer volume-button shutter, level, lens, exposure compensation, white balance presets, thirds grid, light timeout, Camera info and reset where applicable. Exposure and focus remain automatic.
- Microphone preference, timer, quality, grid, stabilization and light timeout persist locally. The controls stay portrait. Saved media orientation uses the phone angle at capture start. Samsung-specific processing, night stacking and portrait effects are outside this build.

## How the light works

Open **Settings → Camera info** to see the selected camera's reported maximum, zoom range and available controls. Variable brightness requires Android 15+ and support for Camera2 [torch strength](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest#FLASH_STRENGTH_LEVEL). Other flash-equipped cameras retain on/off where possible.

The app requests integer steps from 1 through the camera's reported maximum. It has no voltage, current or lumen controls. Turning the light off resets the adjustable level to 1. The light times out after 120 seconds by default. Select 30, 60, 120 or 300 seconds in Settings. Adjusting brightness does not extend the timer.

On Android 10+ the app checks the [system thermal status](https://developer.android.com/reference/android/os/PowerManager#getCurrentThermalStatus()) when switching on and periodically during use. It requests light shutoff at moderate throttling or higher. This is a device-wide signal, not an LED thermometer. Android 9 has the timer only. Camera firmware may limit or ignore a request. Stop use if the phone gets unusually hot.

## Privacy and files

The [manifest](app/src/main/AndroidManifest.xml) declares camera and optional microphone access. No internet permission, ads, accounts, analytics, cloud upload or third-party runtime SDKs. Android backup is disabled.

| Save location | Behavior |
| --- | --- |
| App folder | Default. Files stay in the app's external Pictures and Movies folders. Back them up before clearing data or uninstalling. |
| Gallery | Android 10+. Exports to Pictures/nekoCapture and Movies/nekoCapture. System gallery backup preferences apply. |
| Choose a folder | Grant access through the Android picker. Select a local folder to stay offline. A cloud-backed provider can sync files independently. |

The app stages captures locally. Exports can temporarily require space for two copies. The free-space display and time estimate refer to local storage. The app checks exported length before deleting its staging copy. If export fails, look for the original in the app folder. Wait for the save result before removing an external drive. Copy app files using an authorized ADB connection.

```sh
adb pull /sdcard/Android/data/com.fastcapnow.app/files/Pictures/ ./nekoCapture-photos/
adb pull /sdcard/Android/data/com.fastcapnow.app/files/Movies/ ./nekoCapture-videos/
```

## Build and check

Use JDK 17, Android SDK 35 and Gradle 8.11.1. From the repository root run

```sh
mkdir -p build/checks
javac -d build/checks app/src/main/java/com/fastcapnow/app/CaptureMath.java app/src/main/java/com/fastcapnow/app/PlaneCopy.java checks/CaptureMathTest.java
java -cp build/checks com.fastcapnow.app.CaptureMathTest
gradle assembleDebug
```

The output is `app/build/outputs/apk/debug/app-debug.apk`. The [Android APK workflow](.github/workflows/android.yml) also builds a debug artifact. Local and CI signing keys may differ from the published download.

## Device test checklist

Galaxy S26 Ultra and S26+ are target devices. Physical camera operation remains unverified. Host checks cover the math for limits, timers, bitrate and storage estimates.

1. Toggle Full/Fit and compare framing against a saved image. Check the Photo/Video swipe and ensure a pinch does not change modes. Check Camera info. Select a 30-second light timeout and try the lowest level on a stationary object.
2. Record a short silent video. Zoom both ways and change brightness by one step. Check playback, orientation, timer and saved size.
3. Check timeout during recording, then stop. Confirm the light is off after leaving the app. Test microphone denial and a separate opt-in clip.
4. Compare two JPEG sizes, test RAW pairing and try another camera if exposed.
5. Test Gallery and a chosen folder with JPEG, DNG and MP4. Reopen the app to check the saved destination. Test an unavailable folder and verify local recovery.
6. Compare a 30 fps clip and a supported 60 fps clip, verify playback and orientation, and check the level in portrait, landscape and overhead. If a configuration fails, tap the status message to retry.

[Report issues](https://github.com/NekoEncodes/nekocapture/issues) with the model, Android version, camera ID, selected size, frame rate and steps to reproduce.
