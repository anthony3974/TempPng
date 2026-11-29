# TempPng

An Android camera app for temporary photos: take one, use it, and it deletes itself after a
day, or whatever time you choose.

Kotlin, Jetpack Compose and CameraX. Android 10 (API 29) and up; targets Android 17 (API 37).
No video.

## Features

**Camera**

- Rear and front cameras, and flash (off, automatic, on)
- Options: black and white or sepia filter, 3 or 10 second self-timer, rule of thirds grid,
  and 4:3, 16:9 or square photos

**Temporary photos**

- Kept for 24 hours unless you choose otherwise: 1, 6 or 12 hours, or 1, 2, 3, 5, 7, 14 or
  30 days
- Photos stay inside the app: they don't appear in the gallery and aren't backed up
- Each one shows the time it has left
- Expired photos are deleted when the app opens or comes back to the screen, and while it's
  in use. Nothing is deleted in the background.
- View, delete, or save a permanent copy to the gallery

**Settings**

- Storage statistics: photos cleaned up and space freed
- High quality photos, date watermark, shutter sound, and location in photos
- Blur check, labelling photos Sharp, Soft or Blurry
- Notifications before photos expire
- Automatic cleanup can be turned off, and can also delete saved gallery copies
- Wallpaper colours (Android 12 and up)

## Privacy

There is no internet access, and no ads or tracking. The camera is the only permission needed.
Location and notifications are asked for only if you turn those settings on. The app also
starts with the phone, to set its notification alarms again.

## Ideas

- A lock button and a "delete all" style button on the camera screen (not decided yet)

## Building

Open the folder in Android Studio, or:

```sh
./gradlew testDebugUnitTest assembleDebug
```

You need the Android SDK (platform 37). Release signing reads `keystore.properties`, which
isn't in the repo; without it `assembleRelease` builds an unsigned APK:

```properties
storeFile=/path/to/your.jks
storePassword=...
keyAlias=...
keyPassword=...
```

The launcher icon is drawn by `scripts/make_icon.py` (needs `rsvg-convert`).
