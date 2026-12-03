# Apex Drive

A full-screen, big-tile car screen for Android (built for a Pixel 8a). It opens by itself when the phone connects to the car over Bluetooth.

- **Maps**, **Music** and **Apex Logger** tiles. Long-press a tile to choose which app it opens.
- **SOS** button, always top right: one tap starts driving directions to Noble's Hospital, Strang, Braddan.
- Closes itself when the car disconnects (can be switched off).
- Keeps the screen on, hides the status and navigation bars, works in portrait and landscape.

## Install

Open the APK on the phone, allow "install unknown apps" when asked, then tap Install. Open Apex Drive once and follow the yellow **Finish setup** banner.

## How it opens itself

Android only lets an app open from the background if it holds **Display over other apps**. Apex Drive listens for the car's Bluetooth connection and opens straight away. If Android ever blocks it, a notification appears instead: tap it to open.

The car is matched by its Bluetooth name (default `Car`), or by its exact device once picked from the paired list in Setup.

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
