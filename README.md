# NEXORA MUSIC

A black-and-violet Android music player built with Kotlin, Jetpack Compose and AndroidX Media3.

## Implemented

- Import multiple local audio files through Android's document picker.
- Persistent local library with saved URI permissions.
- Media3 / ExoPlayer playback with a background MediaSession service.
- Playback queue, next / previous, seek bar and playback position.
- Android media notification and lock-screen integration through MediaSession.
- Favorites and persistent playlists.
- Track search and full now-playing dialog.
- Embedded album artwork extraction from local audio files, shown in the library and player.
- Custom neon music-note / orbit launcher icon.
- LRC lyric import, timestamp parsing, active-line highlighting and automatic scrolling.
- Listening history (up to 30 recent tracks).
- Sleep timer (15 / 30 / 45 / 60 minutes).
- Shuffle and repeat-one controls.
- Persistent playback-speed presets from 0.75x to 2x.
- Four persistent accent themes: violet, lime, blue and pink.
- System audio-effect equalizer presets: flat, bass, pop, rock and classical.
- Black / violet Compose interface.

## Build

GitHub Actions builds a debug APK on pushes and pull requests. The APK is published as a workflow artifact when the build succeeds.

## Known limitations

- Device testing is still required, especially for background playback, audio effects and Android-version-specific notification behavior.
- Lyrics are imported from user-provided .lrc files; automatic online lyric lookup is not implemented.
- Online music services require official APIs and appropriate authorization. The app does not bypass DRM or access restricted streams.
- Editable multi-band equalizer sliders and release signing remain future work.

## Status

Active development. A successful CI build and physical-device verification are required before calling the app release-ready.