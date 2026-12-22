# Operation: Shadow Strike — Android Source

Native Android OpenGL ES 2.0 prototype.

## Included
- Terrain, lighting, fog, obstacles, and collision
- Abandoned buildings with doors, windows, partial roofs, floors, and rubble
- CC0 concrete texture with triplanar mapping and procedural fallback
- Smooth acceleration, deceleration, camera smoothing, and speed-based animation
- Third-person and first-person cameras with smooth FOV transitions
- Virtual joystick and multi-touch buttons
- Weapons, ammunition, reloading, and weapon switching
- Enemy patrol, chase, attack, and death states
- Projectiles and visual particles
- Generated sound effects through SoundPool
- Main menu, pause, restart, victory, and game-over flow

## Build
Use JDK 17, Android SDK 34, and Gradle 8.5:

```bash
gradle clean assembleDebug --no-daemon
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Verification
The Debug APK was built successfully and its v2 signature was verified. Runtime testing was not performed because no Android device or emulator was connected.

This is a prototype, not a complete AAA game. Skeletal animation, advanced physics, AAA assets, and full settings are not implemented.
