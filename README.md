# ThorHub

A dual-screen Android launcher designed for the AYN Thor.

Browse games with the D-pad on the lower screen. See artwork and details on the upper screen. Launch a game, return Home and pick up where you left off.

> Design stage · No APK is available yet. The first prototype will test navigation across both displays on a physical Thor.

[Architecture and research](docs/architecture.md) · [Performance test plan](docs/architecture.md#7-release-gates)

## What we're building

| Area | Planned behavior |
| --- | --- |
| Displays | Swap the library and details between screens. Keep browsing if one display disconnects. |
| Controls | Switch between touch and controller input without losing your selection. |
| Library | Browse offline, scan internal storage and microSD folders, and keep favorites when a card is removed. |
| Launching | Open Android apps and games through separately installed emulators. |
| Power | Stop hidden animations and cancel artwork requests as you scroll past games. |

## Roadmap

- [x] Design the app architecture and test library indexing with 10,000 synthetic entries on desktop SQLite.
- [ ] Build a two-screen prototype with 100 sample tiles and test input on a Thor.
- [ ] Add local folders, search, favorites and the first emulator profile.
- [ ] Add custom artwork, themes and optional Android Home integration.
- [ ] Measure startup, frame timing, memory and battery use on real hardware.

## Engineering approach

Start with Kotlin and Jetpack Compose. Both screens share a selection and an artwork cache. Room and SQLite keep the library available offline. Consider Rust for CPU-intensive work once profiling identifies a bottleneck.

The database experiment verified pagination and recovery from interrupted scans. Device performance remains unmeasured.

## Feedback

Which screen should show your library when you open the lid? Share your preferred layout in [Issues](https://github.com/102389/ThorHub/issues) and include how you use the D-pad and touch controls.
