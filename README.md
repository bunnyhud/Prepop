# NEXORA MUSIC

A black-and-violet Android music player built with Kotlin, Jetpack Compose and AndroidX Media3.

## Current implementation

- Android project scaffold with Jetpack Compose.
- Import multiple audio files through Android's document picker.
- Local library list with display names.
- Media3 / ExoPlayer playback, play and pause controls.
- Playback seek bar and elapsed / total time.
- Dark violet interface and a lyrics screen placeholder.

## Planned

- Persistent media library and playlists.
- MediaSession playback service, notification and lock-screen controls.
- Favorites, history and search.
- LRC lyric import, timestamp parsing, synchronized scrolling and tap-to-seek.
- Equalizer and sleep timer.
- App icon and release polish.

## Build

The GitHub Actions workflow builds a debug APK on pushes and pull requests.

## Status

Development build only. The project has not yet been verified on a physical Android device. Online music sources will only be integrated through supported official APIs or user-authorized streams.
