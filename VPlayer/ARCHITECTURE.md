# Orbit – Android media player

**Package:** `com.example.vplayer` (unchanged from the starter project)  
**Stack:** Kotlin, Android Views, AndroidX Media3 / ExoPlayer  
**Minimum Android version:** API 24

## Current first-draft architecture

```
MainActivity
  ├─ URL entry (HTTP / HTTPS / RTSP)
  ├─ OpenDocument file picker
  └─ Sample MP4 / HLS launchers
          │ Intent(data = Uri)
          ▼
PlayerActivity
  ├─ PlayerFactory       network, buffering, decoder configuration
  └─ PlayerGestureController
       ├─ double-tap seek
       ├─ horizontal swipe seek
       └─ tap to show / hide controls
```

The existing Media3 engine and gesture controller are retained. The first UI pass changes the brand and screen styling without replacing the playback foundation.

## Current playback support

- Progressive HTTP/HTTPS media
- HLS, DASH, SmoothStreaming and RTSP modules
- Local media opened through Android's Storage Access Framework
- Hardware decoding through Android MediaCodec, with Media3 decoder fallback enabled
- Basic playback-position restoration when the player activity stops and starts
- Limited retry for network-related playback errors and recovery from a live-window position error

## Important compatibility notes

Orbit does not claim to play every codec on every Android device. Media3 uses device-provided decoders in this configuration; actual support depends on the Android version, device hardware and media encoding. Some legacy containers/codecs, unusual audio formats, DRM streams and RTMP may require another engine or a separately built decoder extension. Network quality also affects streaming smoothness.

## Planned next milestones

1. Add subtitle selection, subtitle file import, audio-track selection and playback speed controls.
2. Add watch history, favourites, playlists and per-video resume.
3. Add a dedicated live-stream mode and stream metadata/headers support.
4. Evaluate LibVLC as an optional playback backend for formats beyond device decoders.
5. Add automated build/test workflow and a device compatibility test matrix.
