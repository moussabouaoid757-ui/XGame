# XGame

Advanced Android Gaming Hub & Performance Dashboard.

XGame is an open-source Android gaming companion focused on a clean game library, per-game profiles, useful device information, and quick gaming tools.

## Project status

**Version:** 0.1.0 (starter scaffold)

The initial Android project uses Kotlin, Jetpack Compose, Material 3, and GitHub Actions.

## Build

The GitHub Actions workflow builds a debug APK on pushes to `main` and on manual workflow dispatch.

## Planned modules

- Game library and launcher
- Per-game profiles
- Device and memory information
- Network information
- Gaming quick tools and notification controls
- Floating gaming dashboard, subject to Android overlay permissions

## Platform limitations

Android restricts access to other apps' live frame rates, CPU/GPU frequency controls, force-stopping background apps, and some thermal sensors. XGame will only display measurements and controls that are genuinely available to an ordinary app or through permissions the user explicitly grants. It will not claim unsupported performance boosts.

## Development

- Kotlin
- Jetpack Compose
- Android SDK
- GitHub Actions
