# Orbit Android Player

Orbit is an Android-first Kotlin media player prototype using AndroidX Media3 1.11.2.

## Open the project
Open this `VPlayer` folder in Android Studio. Use JDK 17 and Android SDK 35, then allow Gradle to sync.

## First-draft features
- Direct HTTP/HTTPS/RTSP URL playback
- Local file selection through Android's document picker
- Sample MP4 and HLS launchers
- Media3 modules for HLS, DASH, SmoothStreaming and RTSP
- Hardware decoder fallback and network retry
- Double-tap skip and horizontal swipe-to-seek gestures

## Compatibility
Actual codec/container support depends on Android's available MediaCodec decoders, the Android version, device hardware and the media encoding. No player can guarantee every file or zero buffering on every device.

See [ARCHITECTURE.md](ARCHITECTURE.md) for the current architecture and next milestones.
