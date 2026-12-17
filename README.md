# Command & Conquer: Generals – Zero Hour (Android Port)

An independent community project bringing **Command & Conquer: Generals – Zero Hour** to Android, with a dedicated launcher and touch-friendly controls.

> **Unofficial fan project.** This project is not affiliated with, endorsed by, or sponsored by Electronic Arts, Westwood Studios, or the owners of the Command & Conquer trademarks.

## Project overview

The goal is to make the classic Zero Hour experience practical to set up and play on modern Android devices, while keeping the original game experience at its core.

The repository contains the Android port, its launcher, and the supporting tools needed to configure and diagnose an installation.

### Launcher features

- **Game folder setup** — choose the folder containing your own game files and review the installation status.
- **Organized settings** — access game and launcher options through dedicated sections.
- **Custom appearance** — personalize the launcher's color theme.
- **Control editor** — customize the on-screen control layout.
- **Audio and display controls** — adjust the available volume and brightness settings.
- **Language support** — localized launcher interface across 14 languages, including right-to-left languages.
- **Logs and diagnostics** — view, clear, and share logs when troubleshooting.

### Android port

- Native Android application targeting **64-bit ARM (arm64-v8a)**.
- Android launcher and setup flow integrated with the game runtime.
- Touch-oriented input for playing an RTS on a touchscreen.
- OpenGL ES and Vulkan-based rendering paths, with compatibility depending on the device and graphics driver.

### Online multiplayer

The Android port retains its existing **GeneralsOnline** multiplayer client. Online play between Android players is supported, including account sign-in, the lobby, Custom Match, Quickmatch, player stats, and friends/social features. Matches use the port's peer-to-peer transport.

**Cross-play with Windows PC clients is currently disabled** at the GeneralsOnline developers' request. This does not affect online matches between Android players. LAN games between phones on the same Wi-Fi network are also supported.

This documents the existing project functionality; it does not announce or introduce a new GeneralsOnline service integration.

## Current release status

The project is preparing its **first public release**. No public APK download is available yet.

When the first release is ready, its APK and release notes will be published on the [GitHub Releases page](https://github.com/bbjyh8791-dot/GeneralsZH-Android-Port/releases).

Please do not treat development builds or test APKs as stable public releases.

## Requirements

- An Android device running **Android 9 (API 28) or later**.
- A **64-bit ARM** processor (arm64-v8a).
- Your own legally obtained copy of *Command & Conquer: Generals* and *Zero Hour* game data.

**Game data is not included in this repository or in the APK.** You must provide your own game files. The project does not distribute the original game assets.

## Getting started

The first-run launcher guides you through selecting the folder that contains your game files.

Before installing a public build, check this README for the current release link and version-specific instructions. Setup details and technical notes for developers are available in:

- [Android port documentation](docs/port/ANDROID_PORT.md)
- [Touch controls documentation](docs/port/TOUCH_CONTROLS.md)

## Building from source

This is a native Android port with a substantial C++ codebase. Building it requires the Android NDK and the project's native dependencies.

The repository's Android build script produces the APK and both supported simulation-rate engine variants:

```bash
./scripts/build/android/build-dual-hz.sh
```

See [AGENTS.md](AGENTS.md) and [Android port documentation](docs/port/ANDROID_PORT.md) for the current build environment, dependency setup, and packaging workflow.

## Reporting problems

If you encounter a problem, please open an issue and include:

- Your device model and Android version.
- The game version/build you installed.
- The graphics backend selected in the launcher, if relevant.
- A clear description of what happened and how to reproduce it.
- Relevant logs, after checking that they do not contain personal information.

[Open an issue](https://github.com/bbjyh8791-dot/GeneralsZH-Android-Port/issues)

## Project lineage and credits

This work builds on earlier community contributions to the Generals source port, including:

- [TheSuperHackers — GeneralsGameCode](https://github.com/TheSuperHackers/GeneralsGameCode)
- [Fighter19 — CnC Generals Zero Hour](https://github.com/Fighter19/CnC_Generals_Zero_Hour)
- [fbraz3 — GeneralsX](https://github.com/fbraz3/GeneralsX)

Thank you to the original developers, open-source contributors, and community members whose work made this project possible. Their respective licenses and contributions remain theirs.

## Legal

*Command & Conquer*, *Generals*, and *Zero Hour* are trademarks and/or copyrighted works of their respective owners. All original game assets remain the property of their respective rights holders.

This repository contains community-developed software and does not provide the commercial game or its copyrighted assets. You are responsible for obtaining and using game data lawfully.

---

**Project repository:** [GeneralsZH-Android-Port](https://github.com/bbjyh8791-dot/GeneralsZH-Android-Port)
