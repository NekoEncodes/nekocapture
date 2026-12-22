# nekoCapture guide

[Back to the app](readme.md) · [Download 0.15 beta](https://github.com/NekoEncodes/nekocapture/releases/download/v0.15-beta/nekoCapture-0.15-beta.apk) · [Report a bug](https://nekocapture-reports.mildladle128.chatgpt.site/)

## Install or update

**[0.15 beta APK](https://github.com/NekoEncodes/nekocapture/releases/download/v0.15-beta/nekoCapture-0.15-beta.apk)** opens reports inside the camera. It installs as **nekoCapture 0.15 β**, with its own settings and files. Keep older versions installed until you have backed up your photos and videos. Verify the download against the [SHA-256 in the changelog](CHANGELOG.md).

**[0.14 beta APK](https://github.com/NekoEncodes/nekocapture/releases/download/v0.14-beta/nekoCapture-0.14-beta.apk)** adds Discord reporting in Settings. Install it alongside 0.13. The two apps have separate settings and app folders. Back up your photos and videos before removing either app.

### 0.13 with GitHub Issues

Download **nekoCapture-0.13.apk** under Assets on the [first release page](https://github.com/NekoEncodes/nekocapture/releases/tag/v0.13). Open it and choose Install or Update. If you already installed 0.13 from this repository, you have the same build. Grant camera access. Audio is off by default. To record sound, switch to Video, open Settings and turn on Microphone. Declining that permission leaves silent recording available.

The 0.13 download uses the same package and signing certificate as the earlier 0.1 through 0.12 downloads. Back up your media before clearing data or uninstalling. To install over an earlier build from an authorized computer, run `adb install -r nekoCapture-0.13.apk`.

<details>
<summary>Verify the download</summary>

Run `sha256sum nekoCapture-0.13.apk` and compare the SHA-256 digest.

```text
866e7c9ace20ae1cc7362b7ebb0505a2aed5dc5e6f941adbe9ca77752118a274
```

Run `apksigner verify --print-certs nekoCapture-0.13.apk` with Android SDK Build Tools. The signing certificate SHA-256 digest is `a17afada50a7b3789a2fed7d635ee5012150fa1017ed8bbe412976411d4bbe6f`.

</details>

Screenshots show the Android 15 emulator. The successful RAW example is from 0.11. The viewfinder and video screens show 0.13. The report popup shows 0.15 beta. The remaining screens show 0.12. Your phone may offer more lenses, flash controls and resolutions.

## First launch

Choose where to save new captures, which mode to open in, video codec, preferred rate, microphone, level and grid. Tap Apply. Use **Settings → Setup & storage** to revisit these choices. Your existing files stay where they are. The app remembers the last lens and selected sizes when possible.

## Viewfinder

<a href="screenshots/photo.webp"><img src="screenshots/photo.webp" width="242" alt="The gallery circle sits left of the shutter. Tap the four dots above the camera switch for Settings."></a>

*The gallery circle sits left of the shutter. Tap the four dots above the camera switch for Settings.*

The camera opens in **Full**. It fills the screen by cropping the preview without stretching it. Use **Settings → Preview** to switch to **Fit** and see the entire preview. Your selection is remembered. Changing this view does not crop the saved photo or video. For careful framing use Fit, especially with a 4:3 sensor on a tall phone.

- Tap **Photo** or **Video**, or swipe left for video and right for photo. The big center button captures or records. Hold it in Photo for RAW + JPEG where available.
- Tap the lightning bolt beside the zoom strip to toggle the torch. Press and slide up to brighten, down to dim. The vertical gauge disappears when released. Start on the button.
- Tap a **zoom stop** to request the nearest available lens. The app estimates the stop from lens focal length and sensor width. Other stops can use digital cropping. Pinch to adjust, then release to request the closest suitable rear camera. Hold a stop for local zoom presets.
- Select **Auto** in the camera list to return control to Android. Tap the circular arrows for front/rear or hold them for the full list. The upper camera button also opens the list.
- Tap the MP or video size button for quick choices. The four dots beside zoom open Settings. Use **Settings → Preview** for Fit or Full.

## Level vibration

With **Settings → Level** on, tilt the phone until the line turns mint and hold it steady for a moment. You’ll feel one light tap. For overhead shots, center the bubble. Move away from level to reset the cue. It stays quiet during a countdown, shutter capture or recording.

**Vibrate when level** is on by default. Turn it off to keep just the visual guide. If you don’t feel a tap, check the phone’s touch vibration settings.

## Microphone meter

<p align="center">
<a href="screenshots/video.webp"><img src="screenshots/video.webp" width="36%" alt="Video preview with Mic on before recording"></a>
<a href="screenshots/mic.webp"><img src="screenshots/mic.webp" width="36%" alt="MIC bar and peak reading below the recording timer"></a>
</p>

*Before recording, look for Mic on. During recording, the meter appears below the timer. This emulator had a silent input.*

In **Video**, open **Settings → Microphone**, grant access and start recording. The MIC bar shows the peak of the mono audio signal about ten times a second. The white marker briefly holds recent peaks. Amber means the sound is getting loud. Red means it’s close to the recording limit. Move farther from the source if it stays red.

The scale runs from −60 to 0 dBFS. It estimates digital signal strength. The meter appears only during recording when the recorder reports levels. Turn off **Settings → Mic meter** to hide it while keeping sound. Turn off **Microphone** for silent clips. Neither overlay appears in saved media.

## Gallery

The round button left of the shutter shows the latest accessible nekoCapture photo or video frame. Tap it to launch your preferred gallery. Android can ask which app to use. If no gallery handles this request, the app tries a viewer for the latest exported item with temporary read access, then the system photo collection.

**To see new shots there**, select **Settings → Setup & storage → Gallery** on Android 10+. Existing app-folder files stay private and do not automatically appear in your gallery. Back them up before uninstalling.

## Verify the lens

The camera picker uses names such as Auto, Ultra wide, Main, Tele and Selfie. Lens names and zoom stops are estimates based on camera metadata. Open **Settings → Camera info** for camera IDs and the reported focal length in millimeters when available. **Requested** means the app targeted a physical output but received no corresponding physical result. **Auto · ID unknown** means the device did not identify the active module. Check **Settings → Camera info → Last photo** for the capture readout and actual decoded JPEG dimensions.

Camera2 may expose individual cameras separately or as [physical outputs of a logical camera](https://developer.android.com/media/camera/camera2/multi-camera). The app tries both. Some modules are private or reject particular stream combinations. For a routed camera rejecting JPEG, the app can retry at the same size using supported YUV frames up to 16 MP and encode JPEG locally. These files have limited metadata. Unsupported modes may fall back to the standard size or main camera. Check the readout after switching.

Changing cameras reopens the preview and resets the torch. Select your camera before recording. During a clip, zoom remains in the current session. A fixed module can only crop digitally, while Auto may choose another lens. Maximum-resolution stills also keep the selected camera.

## Megapixels

<a href="screenshots/sizes.webp"><img src="screenshots/sizes.webp" width="242" alt="Tap the MP badge to see available sizes. Select All lenses to compare cameras."></a>

*Tap the MP badge to see available sizes. Select All lenses to compare cameras.*

Tap the MP badge in Photo. The quick row prioritizes the current size and **200M**, **50M** and **12M** when Android lists them. A tap can switch lenses. **All sizes** lists exact dimensions on this lens. **All lenses** compares large sizes on the same side of the phone.

If a high-resolution mode is missing, tap **Why no 50M or 200M?** to see each lens’s largest reported JPEG. **Open camera app** launches your phone’s camera separately. Select the size there and use that app’s save settings. In nekoCapture, check **Settings → Camera info → Last photo** for the saved dimensions.

The app checks standard and high-resolution JPEG sizes, maximum sensor mode on Android 12+ including routed lenses when supported, and additional Ultra HDR JPEG sizes on Android 14+. It requests maximum pixel mode only for the still output. Labels such as 12M, 50M or 200M describe approximate megapixels. The app does not enlarge photos to invent a missing sensor mode. Maximum-only sensor modes still require JPEG only.

## RAW + JPEG at 1×

1. In **Photo**, select **1×** and a standard size such as **12M**. Hold the shutter. A successful pair has matching filenames ending in `.jpg` and `.dng`.
2. If the camera rejects the combination, hold the shutter to see why. When offered, tap **Try** to switch to a standard JPEG size or **Auto 1×**. Check your framing and hold the shutter again. Auto lets the phone select the lens.
3. Open **Settings → Camera info → RAW** to check the configured sensor size or the reason RAW is unavailable. A configured stream can still fail at capture. If the JPEG completes but the DNG fails, look for **JPEG only** in the save message.

<p align="center">
<a href="screenshots/raw.webp"><img src="screenshots/raw.webp" width="38%" alt="Successful RAW + JPEG save at 1× on the Android emulator"></a>
<a href="screenshots/raw-unavailable.webp"><img src="screenshots/raw-unavailable.webp" width="38%" alt="RAW unavailable after a virtual camera rejected DNG data"></a>
</p>

*Two Android 15 emulator cameras. The first saved both files at 1×. The second kept the JPEG when DNG creation failed.*

The app tries the selected lens’s advertised RAW sizes from largest to smallest during setup. For a lens routed through a logical camera, the DNG uses that physical lens’s capture metadata. No synthetic RAW files are created.

## Video stabilization

Tap **Steady** or the active mode at the top of Video before pressing REC. Options are filtered per camera. The selection is saved for that camera.

| Choice | Request |
| --- | --- |
| Off | Disable controllable stabilization |
| Lens | Optical lens stabilization |
| Smooth | Electronic video stabilization |
| Live | Stabilized preview and recording where available on Android 13+ |

**Settings → Camera info** shows the reported stabilization state when provided. A device can ignore a request at some resolutions or rates. If the session is rejected, stabilization resets and the app may ask you to retry. Live does not implement Samsung's proprietary horizon lock.

## Video size, 60 fps and 8K

1. Open **Video** and tap the size and speed button. Pick **8K**, **4K**, **1080p** or **720p** and **60**, **30** or **24 fps**, then **Apply**. **All sizes** lists resolutions on the active camera. Settings also offers a format preference.
2. For **4K 60**, the app looks for **3840 × 2160 at 60 fps** across lenses on the same side and both codecs. It prefers fixed 60 fps. **Up to** means the phone can slow down. Switching lenses turns off the torch.
3. If no combination matches, the app keeps your current mode. Tap **Try 4K 30** to keep the detail or **Try 1080p 60** to keep the motion smooth. For 8K, the picker starts at 30 if you were using 60. Check both selections before tapping Apply.
4. Record for at least five seconds in good light. Open **Settings → Camera info → Last video** to check the saved MP4 dimensions and average fps when available. **Last video search** lists what each camera reported. If recording fails, try turning off Looks and stabilization and test again.

The search checks regular Camera2 frame rate ranges, preview and recorder timings, and encoder limits. On Android 12 and later, a matching camera profile can also qualify standard-range 4K 60 when generic recorder timing is slower. The app still needs a 60 fps camera range, preview and encoder. A camera can reject a session even after those checks. Vendor-only modes and constrained high-speed sessions are outside this build.

## HDR

- **Video** requests 10-bit HLG with HEVC Main 10 on compatible Android 13+ cameras. Turn Looks off first. The app checks the saved MP4 transfer metadata. **HLG** confirms that tag. **HDR unconfirmed** means the app could not verify the tag. This does not measure scene dynamic range or implement Samsung HDR10+.
- **Photo** requests the camera's HDR scene mode if advertised. HDR and photo lighting are mutually exclusive. HDR resets on mode and manual lens changes.

## Looks and LUTs

<p align="center">
<a href="screenshots/looks.webp"><img src="screenshots/looks.webp" width="31%" alt="Full-screen Dusk preview at 80 percent"></a>
<a href="screenshots/mono.webp"><img src="screenshots/mono.webp" width="31%" alt="Mono at 80 percent on the same frame"></a>
<a href="screenshots/original.webp"><img src="screenshots/original.webp" width="31%" alt="Holding the Mono preview shows the original colors"></a>
</p>

*Dusk, Mono and the original. Hold the image to see the original. Release to see the look again.*

Tap **Looks** to open a full-screen preview of one camera frame. Select **Amber**, **Dusk**, **Mono** or an imported **Custom** LUT. Slide to adjust strength and tap **Apply** to use it in Photo and Video. **Cancel** discards adjustments. Choose **Off** and tap **Apply** to disable the look.

**Import .cube** opens the file picker. A valid import replaces the Custom slot and activates it immediately. Reopen Looks to adjust strength. The preview preserves the camera frame’s proportions and uses up to 1,024 pixels on its long edge. The live viewfinder stays ungraded.

- **Photos** retain the full original JPEG and any paired RAW. A separate `_LUT.jpg` copy uses trilinear interpolation. Large images are downsampled for the copy to keep processing near or below 16 MP. The copy has limited metadata.
- **Standard-range video** bakes the look into one MP4 using OpenGL ES 3 and an external camera texture. No original video is saved alongside it. High resolutions or speeds may overload the GPU or fail to configure. Try 1080p at 30 fps first.
- Import one red-fastest RGB 3D cube, 2–65 points per axis, up to 16 MiB. Optional domain limits or a 3D input range are supported. Choose a LUT for standard video or JPEG color. No log conversion, 1D shapers or HDR grading. The app stores the last imported table privately.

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

Video mode filters advertised camera sizes, target frame rates and AVC or HEVC encoder capabilities up to 7680 × 4320 and 60 fps. Some combinations can still fail or deliver fewer frames. Try 1080p at 30 fps if available. Recording requires over 144 MiB free at startup and attempts to stop at 128 MiB free. Keep extra space available.

## Settings

- **Photo** offers JPEG quality, size and a 0, 2, 5 or 10 second timer.
- **Video** offers H.264 or H.265, resolution, target frame rate, microphone and stabilization where supported.
- **Both** offer volume-button shutter, level, lens, exposure compensation, white balance presets, thirds grid, light timeout, Camera info and reset where applicable. Exposure and focus remain automatic.
- Microphone preference, timer, quality, grid, stabilization and light timeout persist locally. The controls stay portrait. Saved media orientation uses the phone angle at capture start. Samsung-specific processing, night stacking and portrait effects are outside this build.

## How the light works

If a short pulse leaves a dark photo, choose **Flash → Flash**, set the level and tap **Apply**. The camera uses steady illumination for that shot. It waits for at least 240 ms and three settled readings on matching preview frames, then requests the same level during exposure. The light switches off on capture completion. Timeouts and thermal limits can cancel the shot.

- **Auto** lets the camera decide whether to use flash, where supported.
- **Pulse** requests a brief hardware flash. A metering preflash is normal. Pulse and steady lighting use separate device-defined brightness limits.
- **Torch** stays on between shots. Slide up or down from the bolt to adjust it during preview or recording.
- **Off** uses ambient light. A fixed-brightness mode has no level slider.

Open **Settings → Camera info** to see the selected camera's reported maximum, zoom range and available controls. Variable brightness requires Android 15+ and support for Camera2 [torch strength](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest#FLASH_STRENGTH_LEVEL). Other flash-equipped cameras retain on/off where possible.

The app requests integer steps from 1 through the camera's reported maximum. It has no voltage, current or lumen controls. Turning the torch off resets its level to 1. The torch times out after 120 seconds by default. Select 30, 60, 120 or 300 seconds in Settings. Adjusting brightness does not extend the timer.

On Android 10+ the app checks the [system thermal status](https://developer.android.com/reference/android/os/PowerManager#getCurrentThermalStatus()) when switching on and periodically during use. It requests light shutoff at moderate throttling or higher. This signal describes the whole device. Android 9 has the timer only. Camera firmware may limit or ignore a request. Stop use if the phone gets unusually hot.

## Privacy and files

The [0.15 beta manifest](app/src/main/AndroidManifest.xml) declares camera, microphone and internet permissions. Microphone use is optional. Only tapping **Send** starts a network request for a report. Versions 0.13 and 0.14 use external apps for reports and have no internet permission. No ads, analytics or automatic uploads. Android backup is disabled.

| Save location | Behavior |
| --- | --- |
| App folder | Default. Files stay in the app's external Pictures and Movies folders. Back them up before clearing data or uninstalling. |
| Gallery | Android 10+. Exports to Pictures/nekoCapture and Movies/nekoCapture. System gallery backup preferences apply. |
| Choose a folder | Grant access through the Android picker. Select a local folder to stay offline. A cloud-backed provider can sync files independently. |

The app stages captures locally. Exports can temporarily require space for two copies. The free-space display and time estimate refer to local storage. The app checks exported length before deleting its staging copy. If export fails, look for the original in the app folder. Wait for the save result before removing an external drive. For 0.15 beta, copy app files using an authorized ADB connection. For 0.14 beta replace `com.fastcapnow.app.inappbeta` with `com.fastcapnow.app.discordpreview`. For 0.13 use `com.fastcapnow.app`.

```sh
adb pull /sdcard/Android/data/com.fastcapnow.app.inappbeta/files/Pictures/ ./nekoCapture-photos/
adb pull /sdcard/Android/data/com.fastcapnow.app.inappbeta/files/Movies/ ./nekoCapture-videos/
```

## Report a bug

In **0.15 beta**, tap **Settings → Report a bug**. Pick a category and describe what happened in 8 to 1,200 characters. Check **Include device & camera settings** to preview optional details.

<img src="screenshots/native-report.webp" width="270" alt="Report popup inside the camera on Android 15"> <img src="screenshots/native-details.webp" width="270" alt="Optional device and camera details visible before sending">

Tap **Send** to share the category, message, app version and any selected details with the nekoCapture Discord channel. Keep private information out. No photos or logs are attached. After confirmation, the popup closes and the camera shows **Report sent. Thanks!** If delivery fails, keep the popup open to retry. Cancel discards the draft.

The relay allows three attempts per IP address or fallback session and 30 total per ten-minute window. **0.14 beta** opens the [web form](https://nekocapture-reports.mildladle128.chatgpt.site/) in a browser. **0.13** opens GitHub Issues.

## Build and check

The beta APK contains the public relay address. The webhook stays on the server. Configure the relay with the encrypted server secret `DISCORD_WEBHOOK` and a D1 binding named `DB`. Apply the migration under `relay/drizzle`. Never put the secret in Android resources, Gradle or source control. Use Node 24 in `relay` and run `node test.mjs` to exercise simulated delivery and rate limits.

Use JDK 17, Android SDK 35 and Gradle 8.11.1. From the repository root run

```sh
mkdir -p build/checks
javac -d build/checks app/src/main/java/com/fastcapnow/app/CaptureMath.java app/src/main/java/com/fastcapnow/app/PlaneCopy.java app/src/main/java/com/fastcapnow/app/Cube.java app/src/main/java/com/fastcapnow/app/BugReport.java checks/*.java
java -cp build/checks com.fastcapnow.app.CaptureMathTest
java -cp build/checks com.fastcapnow.app.CubeTest
java -cp build/checks com.fastcapnow.app.BugReportTest
gradle assembleDebug
```

The output is `app/build/outputs/apk/debug/app-debug.apk`. The [Android APK workflow](.github/workflows/android.yml) also builds a debug artifact. Local and CI signing keys may differ from the published download.

### Release checklist

For each update, review every Markdown file, including the issue template. Update the download, version, checksum, changelog and instructions together. The **Capture Android screens** workflow runs for app and workflow changes on `preview/in-app-reports`. You can also run it manually in Actions. Check the captured images, refresh the README and this guide, then verify the links on the default branch. Use an actual flash-equipped phone to test light timing.

## Device test checklist

Open a draft with and without device settings. Confirm that an empty message stays open. Check that offline submission keeps the draft and a confirmed report returns to the camera.

Neko tests nekoCapture on a Galaxy S26 Ultra. Those tests uncovered the 4K 60 downgrade and the 1× RAW + JPEG issue. The S26+ is also a target device.

In release notes, credit the original device report and record follow-up results separately by version, device and feature.

Host checks cover routing, light limits, timers, bitrate, storage estimates, video mode ranking and [LUT parsing and interpolation](checks/CubeTest.java).

1. Toggle Full/Fit and compare framing against a saved image. Check the Photo/Video swipe and ensure a pinch does not change modes. Check Camera info. Select a 30-second light timeout and try the lowest level on a stationary object.
2. Record a short silent video. Zoom both ways and change brightness by one step. Check playback, orientation, timer and saved size.
3. Check timeout during recording, then stop. Confirm the light is off after leaving the app. Test microphone denial and a separate opt-in clip. Speak softly and loudly, check the peak marker, hide the meter and verify playback still has sound.
4. Compare the 12M, 50M and 200M options with Last photo where available. Check the missing-size explanation on a limited camera. Hold at 1× and verify the matching JPEG and DNG open correctly. Compare the 1× lens with Auto. Test a JPEG-only mode, the Try button where available, and a normal tap after a rejected pair.
5. Test Gallery and a chosen folder with JPEG, DNG and MP4. Reopen the app to check the saved destination. Test an unavailable folder and verify local recovery.
6. Compare a 30 fps clip and a supported 60 fps clip, verify playback and orientation, and check the level in portrait, landscape and overhead. Confirm a single tap after settling, no repeats while still and no vibration during recording. If a configuration fails, tap the status message to retry.
7. Compare Auto, Flash at low and medium levels, Pulse and Torch on a stationary object. Check that switching to HDR disables photo lighting.
8. Open Looks, compare Dusk and Mono, drag strength to both ends, and hold the preview to see the original. Check Cancel and Apply. Apply Mono, take a photo, and check the gallery circle, graded copy and original. Import a valid cube and a malformed file. Confirm the last working custom table survives. Record and play a graded clip. Verify the gallery button opens an external app and returns to the camera with Back.
9. Start at 1080p 60. Select 4K 60 and check for an exact match or an explicit choice. With Looks off, test 4K60, 8K30 and HDR independently. Check the active lens, decoded file dimensions, frame rate and HLG tag. Verify a rejected mode leaves the app usable.

[Report issues](https://nekocapture-reports.mildladle128.chatgpt.site/) with the model, Android version, camera ID, selected size, frame rate and steps to reproduce.
