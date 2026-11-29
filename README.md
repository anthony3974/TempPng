# TempPng

An Android camera for photos you only need for a while. Take one, use it, and it deletes itself
after 24 hours, or whatever time you choose.

- Photos stay inside the app, out of your gallery and backups
- No internet access, accounts, ads or tracking
- Android 10 (API 29) and up

## Features

### Camera

- Rear and front cameras
- Flash: off, automatic or on, where the camera has one
- Filters: black and white, or sepia
- Self-timer: 3 or 10 seconds
- Rule of thirds grid
- Shapes: 4:3, 16:9 or square

### Temporary photos

- Keep them for 1, 6 or 12 hours, or 1, 2, 3, 5, 7, 14 or 30 days. The default is 1 day.
- Each photo shows the time it has left
- Pinch to zoom in on a photo and drag to move around it, or double tap to zoom in and out
- Delete one early, or save a permanent copy to the gallery (in `Pictures/TempPng`)
- Changing the keep time applies to the photos you already have. The app asks first if that
  would expire any.

### Settings

| Setting                     | What it does                                              | Default |
|-----------------------------|-----------------------------------------------------------|---------|
| High quality photos         | Largest size and least compression; slower, bigger files  | Off     |
| Watermark                   | Adds the app name, date and time to photos                | Off     |
| Shutter sound               | Plays a sound when taking a photo                         | Off     |
| Save location               | Records where a photo was taken, inside the photo         | Off     |
| Blur detection              | Checks how sharp each new photo is                        | On      |
| Show blur indicator         | Labels photos Sharp, Soft or Blurry in the list           | On      |
| Expiry notifications        | Warns you before photos expire                            | Off     |
| Automatic cleanup           | Deletes expired photos                                    | On      |
| Delete gallery copies too   | Also deletes the saved copy when its photo expires        | Off     |
| Allow saving to the gallery | Shows the save button                                     | On      |
| Wallpaper colours           | Takes the app's colours from your wallpaper (Android 12+) | Off     |

The main settings page also shows how many photos cleanup has removed and the space freed.

## Good to know

- **Deletion happens in the app.** Expired photos are deleted when TempPng opens or comes back
  to the screen, and while it's in use. Nothing is deleted in the background.
- **Turning off automatic cleanup** keeps expired photos until you delete them.
- **Uninstalling deletes your photos**, except copies you saved to the gallery.
- **Notifications can be late**, especially while the phone is asleep. They come a day ahead
  for keep times of 7 days or more, 15 minutes ahead for 1 hour, and an hour ahead otherwise.
- **Blur labels are an estimate** and can be wrong for very plain or dark scenes.
- **Photos are JPEG files**, despite the app's name. Front camera photos are mirrored, as in
  the preview.
- **No video.**

## Permissions

| Permission    | When it's asked for                                                |
|---------------|--------------------------------------------------------------------|
| Camera        | When the app first opens                                           |
| Location      | Only if you turn on Save location                                  |
| Notifications | Only if you turn on Expiry notifications (Android 13+)             |
| Run at startup | Granted on install; sets notification alarms again after a restart |

A saved or shared copy of a photo carries its location with it, if Save location was on.
Deleting a photo removes the file; it is not a secure erase.

## Building

Written in Kotlin with Jetpack Compose and CameraX. You need Android Studio, or the Android SDK
(platform 37) and a JDK for Gradle.

Open the folder in Android Studio, or run:

```sh
./gradlew testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

### Release signing

`./gradlew assembleRelease` builds an unsigned APK unless there is a `keystore.properties` file
in the project folder. It is ignored by git:

```properties
storeFile=/path/to/your.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Project layout

Source files are in `app/src/main/java/com/tony3974/temppng/`.

| File                                       | Contents                                        |
|--------------------------------------------|-------------------------------------------------|
| `MainActivity.kt`                          | Screens, navigation and theme                   |
| `CameraScreen.kt`                          | Preview, shutter and camera options             |
| `PhotosScreen.kt`                          | Photo list and viewer                           |
| `ZoomablePhoto.kt`, `Zoom.kt`              | Zooming in on a photo                           |
| `SettingsScreens.kt`, `AppSettings.kt`     | Settings pages and stored choices               |
| `PhotoStore.kt`, `Cleanup.kt`              | Photo files, expiry and statistics              |
| `PhotoSaver.kt`, `PhotoEditing.kt`         | Filters, watermark and saving                   |
| `Sharpness.kt`                             | Blur measurement                                |
| `Gallery.kt`                               | Copies in the phone's gallery                   |
| `LocationTracker.kt`                       | Location for photos                             |
| `ExpiryNotifier.kt`, `ExpiryWarnings.kt`   | Expiry notifications                            |
| `Components.kt`                            | Shared top bar and confirmation dialog          |

The launcher icon is drawn by `scripts/make_icon.py`, which needs `rsvg-convert`.
