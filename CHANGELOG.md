# Changelog

## [0.15 beta](https://github.com/NekoEncodes/nekocapture/releases/tag/v0.15-beta) · In-app reports

- Replaced the browser handoff with one popup. Choose a category, describe the problem and tap **Send**. The popup closes after confirmation.
- Shortened the wording and made device and camera settings optional. If delivery fails, your draft stays in the popup.
- Added internet permission for sending reports. Taking photos and recording video still work offline.
- This beta has a separate app ID and signing key. Keep older installations until you have backed up their files.

[Download the APK](https://github.com/NekoEncodes/nekocapture/releases/download/v0.15-beta/nekoCapture-0.15-beta.apk) · SHA-256 `a8908607cbbce31b4b2a22fe90f158140f08771c2b00bb8709e22d541de0f8bd`

## [0.14 beta](https://github.com/NekoEncodes/nekocapture/releases/tag/v0.14-beta) · Discord reports

- **Settings → Report a bug** now opens a browser form that sends to Discord after review. No GitHub account is required.

- Fixed the relay’s HTTP 503 error and verified one live test report with Discord.
- Added a [public reporting form](https://nekocapture-reports.mildladle128.chatgpt.site/) with spam limits and disabled mentions. The beta opens it in the browser with optional device details. The camera keeps working offline.
- [0.14 beta](https://github.com/NekoEncodes/nekocapture/releases/download/v0.14-beta/nekoCapture-0.14-beta.apk) installs alongside 0.13 and uses separate app storage. Keep 0.13 installed to preserve its files.

## 0.13

**Settings → Report a bug** in this APK opens GitHub Issues. Use the [Discord form](https://nekocapture-reports.mildladle128.chatgpt.site/) to report without changing versions.

[First GitHub release](https://github.com/NekoEncodes/nekocapture/releases/tag/v0.13) · The signed APK matches the original 0.13 download.

- Added one gentle tap when the horizon or overhead bubble settles at level. The cue stays quiet during recording and capture.
- Added a live mono microphone meter with a peak marker and color warnings during video recording with sound.
- Both indicators have separate controls in Settings. Microphone recording remains off by default.

## 0.12

Neko reported that the Galaxy S26 Ultra picker only offered 12M.

- Search across lenses for native photo sizes, including 50M and 200M. Check maximum-resolution streams on routed cameras and additional Ultra HDR JPEG sizes. Show the limits Android reports and offer a shortcut to the phone’s camera when a size is missing.

- Replaced the small 3D LUT sample with a full-screen editor. The preview preserves the frame’s proportions and uses up to 1,024 pixels on the long edge.
- Tap a preset, drag the strength slider and hold the image to compare with the original. The app processes each chosen look in the background.

## 0.11

Neko found that holding the shutter at 1× on a Galaxy S26 Ultra didn’t save a RAW + JPEG pair. That report prompted this update.

- Try RAW + JPEG on 1× and other physical lenses that Android exposes through a logical camera. Use the selected sensor’s metadata for DNG.
- Retry advertised RAW sizes before falling back to JPEG. Explain unavailable combinations and offer a standard size or Auto 1× where possible.
- Keep the completed JPEG when DNG metadata is missing or the DNG write fails. Show which files were saved.
- One Android 15 emulator camera saved two consecutive pairs at 1×. Another kept the JPEG when DNG creation failed. [See both results](GUIDE.md#raw--jpeg-at-1).

## 0.10

Neko’s Galaxy S26 Ultra screenshots showed the app switching from 4K 60 to 1080p 60 after tapping Apply.

- Fixed the video picker silently substituting 1080p 60 for 4K 60. A different resolution or rate requires a new choice.
- Check the camera’s 4K recording profile and adjust bitrate to the encoder’s range. Prefer fixed 60 fps when available.
- Added per-lens search results and saved video dimensions to Camera info.

## 0.9

- Open the phone's gallery from the circular thumbnail. Remove the internal viewer.
- Hold the selected brightness through photo exposure in Flash mode. Wait for metering and cancel on timeout. Keep hardware Pulse and Auto separate.
- Put modes and brightness together in a compact panel. Center Looks, simplify zoom labels and move Settings beside zoom.
- Add exposure timing checks and Android emulator screenshots.

## 0.8

- Open a GitHub issue draft from Settings → Report a bug. Device and camera details are opt-in. No photos or logs are attached.
- Add a web bug report template and move the full instructions to the [guide](GUIDE.md).

## 0.7

- Add a circular recent capture thumbnail and a local photo and video viewer. Move the torch next to zoom.
- Simplify lens names and stabilization labels. Keep camera IDs and reported modes in Camera info.
- Combine video resolution and speed. Search same-side cameras and encoders for 60 fps, 8K and compatible HLG video. Check saved MP4 transfer metadata.
- Add photo HDR scene requests, automatic flash, manual single-flash levels and precapture metering on compatible hardware.
- Add three color presets and private 3D .cube import with adjustable strength. Save a graded JPEG copy or render a look into SDR video.
- Add host checks for LUT imports, interpolation and video mode ranking. No new app permissions.

## 0.6

- Enumerate physical lens IDs, request specific output routes and show camera ID and focal-length feedback.
- Add a fallback for selected physical cameras that accept YUV at the requested size but reject JPEG.
- Add MP shortcuts, per-camera JPEG maxima, maximum sensor pixel mode and saved JPEG dimension checks.
- Add per-camera optical, electronic and synchronized preview stabilization options with reported mode feedback.
- Refine the viewfinder gradients and horizon guide. Extend host checks for routing, MP labels and YUV strides.

## 0.5

- Rebuilt the viewfinder with a full-screen preview, remembered Fit option, mint controls, swipeable modes and compact size and settings panels.
- Added vertical torch dragging in photo and video with a temporary gauge and retained timeout, thermal checks and device limits.
- Added a zoom strip, quick front/rear flip and a separate ultrawide fallback where supported. Recording keeps the same camera session.
- Added checks for preview geometry and brightness gestures.

## 0.4

- Added first-run setup, app storage, Gallery export and Android folder selection with local recovery on export failure.
- Added H.265/HEVC, a frame rate shortcut, 60 fps search across cameras and codecs, session frame rate parameters and saved clip average fps reporting.
- Added front-camera selection, orientation-aware saves, tap metering, volume shutter and a horizon level with overhead bubble.
- Added checks for timing, metering coordinates, orientation and level calculations.

## 0.3

- Added H.264 MP4 recording, optional microphone audio, adjustable light during capture, video sizes and frame rate selection.
- Added pinch zoom, step buttons, presets, 1× reset and a crop fallback for older cameras.
- Added a clock, free storage, elapsed recording time, time remaining estimate and low-space recording stop.
- Added photo and video settings, grid, camera capability information and a reset option.
- Bounded torch requests, added light timeouts and Android 10+ thermal checks, and added host checks for capture calculations.

## 0.2

- Added JPEG resolution selection with pixel dimensions and megapixel counts.
- Added switching between independently accessible rear cameras.
- Added zoom presets on supported Android 11+ cameras.
- Added a retry with default camera settings after a camera error.

## 0.1

- Introduced portrait rear-camera preview, automatic exposure and continuous autofocus where available.
- Added adjustable continuous light on compatible cameras.
- Added tap for JPEG and long press for paired DNG and JPEG files.
- Saved photos locally without network permission.
