# nekoCapture

A minimal Android camera app with a **live slider to control rear flash brightness** — so close-ups and low-light shots don't get blown out white.

Built for **Samsung Galaxy S26 Ultra / S26+** (Camera2 `LEVEL_3` required for dimming). Other devices fall back to normal on/off flash.

## No tracking. No ads. No nonsense.

- 🚫 **No ads** — none, ever
- 🚫 **No analytics or telemetry** — the app does not phone home
- 🚫 **No accounts, no sign-in, no cloud**
- 🚫 **No internet permission** — the app literally cannot send data anywhere, even if it wanted to
- 🚫 **No third-party SDKs** — no Firebase, no Crashlytics, no AdMob
- 📁 **Photos never leave your device** — saved only to the app's local folder

If you want to verify, the source is right here. The `AndroidManifest.xml` has no `INTERNET` permission.

## What it does

- 📸 **Live flash brightness slider** — pick a level from 1 to max, shoot at that brightness
- 🖼️ **One-tap photo capture** — JPEG by default, saved to `Android/data/com.fastcapnow.app/files/Pictures/`
- 🧪 **Long-press for RAW + JPEG** — saves a `.dng` and a `.jpg` with matching filenames
- 🎯 **Auto everything else** — AE and AF stay automatic; no manual ISO/shutter/white balance
- 🚫 **No gallery, no settings screen, no clutter** — just preview, slider, shutter

## What it doesn't do

- ❌ Video recording (planned)
- ❌ Night Mode / multi-frame stacking / HDR
- ❌ Portrait mode, zoom lens switching, 200MP mode
- ❌ Gallery integration — files live in the app's external files folder
- ❌ Work on non-flagship Samsung devices with dimmed flash (the slider hides itself)

## Device support

| Device | Dim flash | RAW | Notes |
|---|---|---|---|
| Galaxy S26 Ultra | ✅ Expected | ✅ Expected | Primary target |
| Galaxy S26+ | ✅ Expected | ✅ Expected | Same Camera2 tier |
| Galaxy S25 / S24 / S23 Ultra | ⚠️ Unverified | ⚠️ Unverified | May work, not tested |
| A-series / older models | ❌ No | ❌ No | Slider hides, basic flash only |

The app checks `FLASH_INFO_STRENGTH_MAXIMUM_LEVEL` at startup. If it's `1`, dimming is unsupported and the slider is hidden — no crashes, no fake promises.

## Install

Download the latest `app-debug.apk` from [Releases](../../releases) and sideload it:

```bash
adb install app-debug.apk