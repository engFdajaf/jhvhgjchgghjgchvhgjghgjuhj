# Barcode Scanner Android

A real Android barcode scanner built with CameraX and ML Kit.

## Features
- Back camera preview and runtime camera permission
- QR, EAN, UPC, CODE-128, CODE-39, Data Matrix, PDF417, and Aztec scanning
- Scan history saved locally
- Copy barcode value
- Clear history
- Torch toggle when supported
- Vibration feedback

## Build
Use JDK 17, Android SDK 34, and Gradle 8.5:

```bash
gradle clean assembleDebug --no-daemon
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Verification
The Debug APK built successfully and its v2 signature was verified. Runtime camera testing was not performed because no Android device or emulator was connected.
