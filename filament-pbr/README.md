# Filament PBR Android Prototype

A real Android APK using the official Filament Android AAR and Java API.

## Included
- Filament Engine, Renderer, Scene, View, Camera, and SwapChain
- PBR lit material compiled with Filament matc
- Directional light with shadows
- Rotating PBR cube and a ground plane
- Android Choreographer frame loop

## Build
Use JDK 17, Android SDK 34, and Gradle 8.5:

```bash
gradle clean assembleDebug --no-daemon
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Verification
The Debug APK built successfully and its v2 signature was verified. Runtime testing was not performed because no Android device or emulator was connected.

This is a graphics prototype, not a complete game and not Call of Duty-level realism.
