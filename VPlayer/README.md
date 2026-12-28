# Orbit Android Media Player

Orbit is an Android-first Kotlin media player using AndroidX Media3 and the optional VideoLAN LibVLC engine.

## Included in this build
- Local video/audio library with search, type filters, sorting and favourites.
- Local file picker and recent playback history.
- URL playback for HTTP/HTTPS and RTSP.
- HLS, DASH, SmoothStreaming and RTSP modules in Media3.
- Saved stream sources and M3U playlist import.
- Selectable Media3 or LibVLC playback engine.
- Media3 audio/subtitle track selection, external SRT/VTT loading, subtitle appearance settings and playback speed.
- LibVLC alternate playback path, audio/subtitle selection, external SRT/ASS/SSA/VTT subtitle loading, subtitle delay and playback-rate controls.
- Media3 MediaSessionService for background playback notifications and system controls.
- Playback history, decoder fallback, bounded network retry and live-window recovery.
- Eye-comfort Orbit theme and custom launcher icon.

## Build
Open this `VPlayer` folder in Android Studio with JDK 17 and Android SDK 36.

```bash
gradle -p VPlayer :app:assembleDebug
```

## Compatibility
Media3 uses Android platform codecs. LibVLC offers a broader independent demux/decode path, but neither engine guarantees every codec, DRM source, zero buffering or crash-free playback on every device. Actual behavior depends on device ABI, OS, file encoding, stream/server behavior and memory.

The LibVLC engine currently plays in its own activity. Media3 is connected to the MediaSessionService for background notification/headset controls. Test both engines on real devices before publishing.
