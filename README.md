# Orbit — Android Media Player

An Android-first Kotlin video player prototype.

- Native Android Studio project: [VPlayer/](VPlayer/)
- Setup guide: [VPlayer/README.md](VPlayer/README.md)
- Architecture: [VPlayer/ARCHITECTURE.md](VPlayer/ARCHITECTURE.md)
- Original first-draft archive: [VPlayer.zip](VPlayer.zip)

Open the `VPlayer` folder in Android Studio with JDK 17 and Android SDK 35. The project uses AndroidX Media3 1.11.2.

Playback currently covers direct HTTP/HTTPS/RTSP URLs, HLS, DASH, SmoothStreaming modules and local media selected through Android's document picker. Actual codec support depends on each phone's available decoders and the media encoding.
