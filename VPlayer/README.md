# Orbit Android Player

Orbit is an Android-first media player prototype built with Kotlin and AndroidX Media3.

## Open the project

Open the `VPlayer` folder in Android Studio. Use JDK 17 and allow Gradle to sync.

## First-draft features

- Play a direct HTTP or HTTPS media URL
- Open a local file using Android's document picker
- Start a sample MP4
- Start a sample HLS stream
- Media3 playback modules for HLS, DASH, SmoothStreaming and RTSP
- Double-tap skip and swipe-to-seek gestures

## Compatibility

This build uses Android's available MediaCodec decoders. It cannot guarantee every codec/container on every device. The stream's encoding, device decoder support, network speed and source availability all matter.

See [ARCHITECTURE.md](ARCHITECTURE.md) for the current architecture and next milestones.
