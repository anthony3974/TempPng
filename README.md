# TempPng

An Android camera app for temporary photos: each one is deleted after 24 hours.

Kotlin, Jetpack Compose and CameraX. Android 10 (API 29) and up; targets Android 17 (API 37).

## Features

- Take a photo with the rear or front camera
- Photos stay inside the app: they don't appear in the gallery and aren't backed up
- Each photo shows the time it has left
- Photos older than 24 hours are deleted when the app starts or comes back to the screen, and
  while it's open. Nothing runs in the background.
- View or delete a photo
- A settings screen, almost empty for now

The only permission is the camera. There is no internet access.

## Plan

1. Basics, with a 24 hour lifetime (version 1.0)
2. Testing
3. Longer lifetimes
4. High definition
5. The features under [Later](#later)

No video.

## Later

**Camera screen**

- Flash toggle
- Pull-up options bar: filter, self-timer, grid, aspect ratio
- Lock button and a "box with an X" button (what they do is still to be decided)

**Settings**

- How long files are kept: 1h, 6h, 12h, 1d, 2d, 3d, 5d and up, to 30 days
- Storage statistics: files cleaned and space saved
- Camera settings: high quality photos, watermark, shutter sound, save location, blur
  detection with an optional blur badge in the library
- General settings: notify before photos are deleted, cleanup on startup, save to gallery,
  also delete saved copies, wallpaper colors, About
- Privacy and terms

## Building

Open the folder in Android Studio, or:

```sh
./gradlew testDebugUnitTest assembleRelease
```

Release signing reads `keystore.properties` (not in the repo). Without it, the release APK is
built unsigned.
