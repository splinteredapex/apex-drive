# Apex Drive

A full-screen, big-tile car screen for Android (built for a Pixel 8a). It opens by itself when the phone connects to the car over Bluetooth.

- **Navigate**, **Music** (Spotify by default), **Apex Logger** and **Voice** tiles. Long-press a tile to change its app.
- **SOS**, always top right: one tap starts driving directions to Noble's Hospital, Strang, Braddan.
- Speed and heading, now-playing controls, and a night mode that dims and warms the app's own colours after sunset.
- Never changes the phone's brightness. No internet access.

## Install

Open the APK on the phone, allow "install unknown apps" when asked, then tap Install. Open Apex Drive once and allow **Nearby devices**.

## How it opens itself

When the car connects over Bluetooth, Apex Drive switches on Android's built-in **car mode**. Apex Drive is registered as the car home screen, so Android itself opens it, and while driving the Home button returns to it. When the car disconnects, car mode ends. No "Display over other apps" or other restricted permission is used.

The car is matched by its Bluetooth name (default `Car`), or by its exact device once picked in Settings.

## Permissions

| Permission | Why | When |
| --- | --- | --- |
| Nearby devices | See when the car connects | Required |
| Location | Speed, heading, local sunset time | Only if turned on in Settings |
| Notification access (track info) | Song name and artwork | Only if turned on in Settings |

## Build

GitHub Actions builds every push to `main`. Locally, with the Android SDK:

```
BT=$ANDROID_HOME/build-tools/35.0.0
ANDROID_JAR=$ANDROID_HOME/platforms/android-35/android.jar \
AAPT2=$BT/aapt2 D8=$BT/d8 ZIPALIGN=$BT/zipalign APKSIGNER=$BT/apksigner \
KEYSTORE=path/to/release.jks KEYSTORE_PASSWORD=... \
./build.sh
```

Signing uses two repository secrets, `KEYSTORE_BASE64` (the .jks file, base64-encoded) and `KEYSTORE_PASSWORD`. Every version must be signed with the same key to install over the last one. When the secrets are set, CI publishes the signed APK as the `app-latest` release; without them it only checks that the app compiles.
