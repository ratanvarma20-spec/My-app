# Orbit – Android media player

**Package:** `com.example.vplayer`  
**Stack:** Kotlin, Android Views, AndroidX Media3 1.11.2, LibVLC Android 3.7.8  
**Minimum Android version:** API 24  
**Compile SDK:** 36

## App architecture

```
MainActivity
  ├─ URL/file launch
  ├─ Engine selector (Media3 / LibVLC)
  ├─ MediaLibraryActivity
  │    ├─ MediaStore scan
  │    ├─ search, filter, sorting
  │    └─ FavoriteStore
  └─ StreamManagerActivity
       ├─ saved stream URLs
       └─ M3U/M3U8 playlist import
              │
              ▼
PlaybackLauncher
  ├─ Media3 -> PlayerActivity -> MediaController
  │                         ↕ SessionToken
  │                   PlaybackService
  │                    ├─ ExoPlayer
  │                    └─ MediaSession (notification/system controls)
  └─ LibVLC -> VlcPlayerActivity
       ├─ VLCVideoLayout
       ├─ audio/subtitle track selection
       └─ external subtitles and sync
```

## Playback features
- Media3: progressive HTTP/HTTPS, HLS, DASH, SmoothStreaming, RTSP, Android MediaCodec decoding, decoder fallback, audio/text selection, external SRT/VTT, subtitle style settings, fit/zoom/stretch, speed and seek gestures.
- LibVLC: optional alternate playback path; external SRT/ASS/SSA/VTT subtitles, audio/text track selection, subtitle delay and playback speed.
- Background playback/system transport controls: Media3 MediaSessionService.
- Local library: MediaStore video/audio scan with user-granted permissions, search, sort and favourites.
- Streaming manager: persistent source list and M3U/M3U8 playlist import.
- Recent media: last 30 items stored locally.

## Compatibility and limitations
Media3 codec coverage is bounded by Android's installed decoders. LibVLC has independent demux/decoder capabilities but still cannot guarantee every proprietary codec, DRM scheme or damaged file. The LibVLC activity is not yet connected to the Media3 background service. Stream headers/authentication, remote SMB/NFS browsing, RTMP and per-device hardware validation remain follow-up work. No player can promise universal format support, zero buffering or crash-free playback on every device.

## Test before release
Test low-memory devices, multiple Android versions and both engine modes. Include H.264/HEVC/AV1 samples, multiple audio codecs, external subtitles, live HLS/DASH/RTSP sources, screen lock/background playback for Media3 and long-duration playback.
