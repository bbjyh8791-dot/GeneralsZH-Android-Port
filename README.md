# Command & Conquer Generals: Zero Hour — Android

> **This is an unofficial, community-made fan port.** It is not affiliated
> with, endorsed by, or produced by Electronic Arts, Westwood Studios, or any
> other rights holder, and it is not an official Google Play / App Store
> release. It's a fork maintained by volunteers (see
> [Lineage & credits](#lineage--credits)) built from EA's own GPL v3 source
> release. If you saw this described anywhere as an "official" release, that's
> wrong — please don't spread it further.

<p align="center">
  <a href="https://github.com/MYSOREZ/GeneralsZH-Android-Port/releases/latest"><img alt="Download the latest APK" src="https://img.shields.io/github/v/release/MYSOREZ/GeneralsZH-Android-Port?label=Download%20APK&style=for-the-badge&logo=android&logoColor=white&color=3DDC84"></a>
  <a href="https://gitverse.ru/MYSOREZ/Generals_ZeroHour/releases"><img alt="Mirror on GitVerse" src="https://img.shields.io/badge/Mirror-GitVerse-5B5BD6?style=for-the-badge"></a>
  <a href="https://boosty.to/antikeks_m/donate"><img alt="Support on Boosty" src="https://img.shields.io/badge/Support-Boosty-F15F2C?style=for-the-badge"></a>
</p>
<p align="center">
  <a href="#quick-start--android"><img alt="Quick start" src="https://img.shields.io/badge/Quick%20start-2b3137?style=flat-square"></a>
  <a href="#touch-controls"><img alt="Touch controls" src="https://img.shields.io/badge/Touch%20controls-2b3137?style=flat-square"></a>
  <a href="#known-issues"><img alt="Known issues" src="https://img.shields.io/badge/Known%20issues-2b3137?style=flat-square"></a>
  <a href="https://github.com/MYSOREZ/GeneralsZH-Android-Port/issues"><img alt="Report a problem" src="https://img.shields.io/badge/Report%20a%20problem-2b3137?style=flat-square"></a>
  <a href="#heroes-of-the-project"><img alt="Heroes of the project" src="https://img.shields.io/badge/Heroes%20of%20the%20project-2b3137?style=flat-square"></a>
</p>
<p align="center">
  <img alt="Downloads" src="https://img.shields.io/github/downloads/MYSOREZ/GeneralsZH-Android-Port/total?label=downloads">
  <img alt="Stars" src="https://img.shields.io/github/stars/MYSOREZ/GeneralsZH-Android-Port?label=stars">
  <img alt="License" src="https://img.shields.io/badge/license-GPL--3.0-blue">
  <img alt="Android 9+ arm64" src="https://img.shields.io/badge/Android-9%2B%20arm64-3DDC84">
</p>

### Generals — the front line just went mobile.

You thought this war was over? That the GLA was finished, the Particle Cannon had fallen silent
and the last SCUD Storm had burned out? Think again. The war has gone global — and commanding it
from a bunker, chained to a desk behind a stationary PC, is no longer enough. The front needs a
new breed of officer: forward commanders who deploy their HQ anywhere and lead the charge on the
move. **The world needs more Generals. Your time has come, Mobile Generals.**

*Command & Conquer: Generals – Zero Hour* launches a full-scale invasion of Android, and nine
Generals are waiting for your orders. Rule the skies with General Granger's air power, burn
through the enemy with General Alexander's lasers, or unleash General Townes' Particle Cannon for
the USA. Steamroll the line with General Kwai's Overlords, bring down General Tao's nuclear fire,
or bury the enemy under General Fai's endless infantry for China. Or fight the GLA way — poison
the battlefield with Dr. Thrax's toxins, rig it to blow with General Juhziz, and strike unseen
with Prince Kassad's stealth.

Build your Command Center, secure your supply lines and wipe the enemy off the map — straight
from your touchscreen — and take it online against other commanders on Android.

*General, the uplink is ready. Target coordinates received — engage!*

<img width="500" height="281" alt="IMG_3457_500" src="https://github.com/user-attachments/assets/aeaf6692-36e6-40c8-b9f8-8066d014ec4b" />

**Zero Hour running natively on Android** — campaign, skirmish, Generals Challenge,
and full online multiplayer (GeneralsOnline: lobby, custom match, quickmatch,
persona/stats, friends & social), with touch controls built for RTS (tap-select,
drag-box, long-press deselect, two-finger pan, pinch/anchor zoom). No emulation:
this is the real 2003 engine compiled for ARM64, rendering DirectX 8 →
[DXVK](https://github.com/doitsujin/dxvk) → **Vulkan native** — no translation
layer beyond DXVK itself, since Android speaks Vulkan directly.

There is a **second, independent renderer**: DirectX 8 → **OpenGL ES 3.0**,
through a native translation layer written for this port (optionally routed
through [ANGLE](https://github.com/google/angle)), with **no DXVK and no
Vulkan involved at all**. It started as the way to run on phones whose Vulkan
driver can't carry DXVK and is now the default, because it has worked on every
device tested so far; Vulkan remains one tap away in the launcher.

Built on EA's GPL v3 source release, standing on a chain of community work —
[TheSuperHackers](https://github.com/TheSuperHackers/GeneralsGameCode),
[Fighter19's original Unix port](https://github.com/Fighter19/CnC_Generals_Zero_Hour), and
[fbraz3/GeneralsX](https://github.com/fbraz3/GeneralsX) — this fork is the
Android port: native touch controls, the in-app launcher, GeneralsOnline
multiplayer, and language packs. See
[Lineage & credits](#lineage--credits) for who built what, and
[the story of the port](docs/port/PORT_STORY.md) for how it went. The macOS
and iOS/iPadOS builds inherited from the original project are not maintained
here; their notes are in [docs/port/APPLE_PLATFORMS.md](docs/port/APPLE_PLATFORMS.md).

**No game assets are included or distributed.** You need your own copy
([Steam](https://store.steampowered.com/app/2732960/), ~$5 on sale).

## Status

| Feature | Status |
|---|---|
| Campaign / Skirmish / Generals Challenge | ✅ Working |
| Rendering — OpenGL ES (DirectX 8 → GLES 3.0, no DXVK) | ✅ Working — **the default.** A native backend written for this port; it works on every device tested so far, including ones whose Vulkan driver renders corrupted graphics. |
| Rendering — Vulkan (DirectX 8 → DXVK → Vulkan) | ✅ Working — selectable in Setup. Native Vulkan 1.3 (Adreno 7xx/8xx), adaptive Vulkan 1.1 fallback (Mali-G76/G57). Faster where the driver handles it; unusable on some (PowerVR BXM, Samsung Xclipse — see [Known issues](#known-issues)). |
| Audio | ✅ Working (OpenAL, OpenSL/AAudio backends) |
| Video / cutscenes | ✅ Working (FFmpeg) |
| Touch controls | ✅ Working — native touch, not mouse emulation (see [Touch controls](#touch-controls)) |
| Online multiplayer (GeneralsOnline) | ✅ Working — real matches between real players, P2P transport |
| Cross-play with PC (Windows) GeneralsOnline players | ⛔ Turned off — since 18/10/2026, for an indefinite time, at the request of the GeneralsOnline developers. Online games between Android players are not affected |
| LAN games between phones | ✅ Working — on the same Wi-Fi network |
| Game text languages | ✅ English plus 12 packs: Russian, Ukrainian, German, French, Spanish, Brazilian Portuguese, Polish, Interslavic, Simplified Chinese, Korean, Arabic, Persian — right-to-left layout and CJK glyphs included. [Add yours](languages/README.md) |
| Updates without a new APK | ✅ Signed engine builds and network settings straight from this repository (Home → Updates) |
| Simulation rate | ✅ 30 Hz (retail) or 60 Hz, chosen in the launcher — the APK carries both engines |
| Upscaling (OpenGL ES) | ✅ The 3D scene rendered below screen resolution and sharpened back (Snapdragon GSR), interface at full resolution — Launcher → Graphics |
| Interface size | ✅ Larger menus, command bar and HUD for small screens — Launcher → Interface |
| Text input | ✅ Chat, lobby names and passwords in an Android text field: cursor, selection, copy and paste |
| Performance on Vulkan-1.1-only GPUs (Mali) | ⚠️ Playable, but CPU-bound — expect lower FPS and occasional freezes on weaker/older phones |

- **Android**: primary target. Grab a prebuilt APK from
  [Releases](../../releases/latest) — no toolchain needed. Campaign, skirmish,
  and Generals Challenge run natively. **Online
  multiplayer works, including actual matches — and, since 1.3.0, against PC
  players**: [GeneralsOnline](https://www.playgenerals.online) (the community
  service by the GeneralsOnline Development Team that replaced the long-dead
  GameSpy servers; this port brings its client to Android) drives account login,
  the multiplayer lobby, Custom Match (create/browse/join, live room + player
  lists, chat), Quickmatch, My Persona (stats/rank), and Communicator
  (friends/social) — and matches now actually start and play: a P2P transport
  (Valve's [GameNetworkingSockets](https://github.com/ValveSoftware/GameNetworkingSockets),
  built from source for Android with native ICE/STUN/TURN, no external WebRTC
  dependency) replaces the legacy transport that internet games never had a
  real implementation for. This has been shaken out against real players and
  real devices, including bug reports from outside testers via this repo's
  [issue tracker](../../issues) — see
  [`docs/port/ANDROID_PORT.md`](docs/port/ANDROID_PORT.md) for the device/driver
  matrix and the full bring-up log.

## Touch controls

Battlefield input is **native**: a finger is not turned into a mouse. Taps,
double taps, long presses, the two-finger cancel and ability targeting are
resolved directly against the engine's own decision-making — pick what is
under the finger, project it into the world, ask the engine what order that
means. The orders produced are identical to the ones the mouse path
produces, so multiplayer and replays are unaffected.

Taps on the control bar and menus are still ordinary clicks, deliberately: a
tap on a button *is* a click, and the window manager's handling of it is
correct. The window manager also gets first refusal on every battlefield tap,
so a tap on a panel never falls through to the map underneath.

| Gesture | Action |
|---|---|
| Tap onEZ General

Command & Conquer: Generals Zero Hour – Android Edition

Developed & Optimized by Engineer Zain

EZ General is an enhanced fork of the original Generals Zero Hour Android Port, bringing the classic real-time strategy experience to Android devices with additional performance optimizations, stability improvements, and engine-level fixes.

The project preserves the original port's features while introducing independent improvements focused on gameplay performance and reliability.

---

🚀 Features

🎮 Core Gameplay

- Native ARM64 Android support.
- Full Campaign mode.
- Skirmish mode.
- Generals Challenge.
- Classic Generals Zero Hour gameplay.
- Offline gameplay support.

🌐 Online Multiplayer

- Generals Online multiplayer.
- Custom Match.
- Quickmatch.
- Multiplayer Lobby.
- Friends & Social features.
- Player Statistics and Ranking.
- LAN Multiplayer over Wi-Fi.
- Online performance optimizations.

⚙️ Graphics & Rendering

- OpenGL ES 3.0 Renderer.
- Vulkan Renderer.
- DXVK Support.
- ANGLE Support.
- Adreno GPU support.
- Mali GPU support.
- Graphics upscaling options.

📱 Touch Controls

- Touch-based RTS controls.
- Tap to Select.
- Double Tap Selection.
- Drag Box Selection.
- Two-Finger Camera Movement.
- Pinch to Zoom.
- Minimap Interaction.
- Touch-Based Ability Targeting.

🔧 Additional Features

- Multiple language support.
- Arabic language and RTL support.
- Audio support.
- Video and Cutscene support.
- Integrated Game Launcher.
- Game File Manager.
- Log Viewer.
- In-App Updates.
- Custom Interface Scaling.
- Chat Text Input.

---

⚡ EZ General Improvements

EZ General introduces additional improvements developed by Engineer Zain.

1. 60Hz Architecture Fixes

- Fixes and improvements to the 60Hz architecture.
- Improved high-refresh-rate gameplay handling.

2. Online Performance Optimization

- Performance improvements during online multiplayer sessions.
- Additional optimizations for multiplayer gameplay.

3. Offline Stability Improvements

- Improved stability during offline gameplay.
- Additional reliability improvements.

---

🖥️ Graphics Compatibility

The project supports multiple graphics rendering paths:

Renderer| Description
OpenGL ES 3.0| Main Android rendering path
Vulkan| Alternative graphics rendering path
DXVK| DirectX-to-Vulkan translation
ANGLE| OpenGL translation support

GPU compatibility depends on the device and graphics driver.

---

📥 Installation

1. Download the latest EZ General APK from the Releases section.
2. Install the APK on your Android device.
3. Obtain the original Generals Zero Hour game files.
4. Import or locate the required game files using the launcher.
5. Configure graphics and controls.
6. Launch the game and enjoy.

Note: Original game data files are not included. A legally obtained copy of the original game is required.

---

👨‍💻 Development

EZ General Edition

Developed and maintained by:

Engineer Zain

This fork focuses on:

- Engine-level improvements.
- 60Hz architecture fixes.
- Online multiplayer performance.
- Offline gameplay stability.

---

❤️ Credits & Acknowledgements

EZ General is based on the original Generals Zero Hour Android Port.

All original developers, contributors, copyright notices, and license terms are acknowledged and respected.

Original Project:

https://github.com/bbjyh8791-dot/GeneralsZH-Android-Port

EZ General is an independent community fork and is not officially affiliated with Electronic Arts.

---

📜 Disclaimer

Command & Conquer and Generals Zero Hour are trademarks and properties of their respective owners.

This project is an unofficial, community-developed Android port and is not affiliated with or endorsed by Electronic Arts.

All original intellectual property rights remain with their respective owners. month (amounts in US dollars, approximate where the
donation was in another currency). The launcher shows the current month only; at the end of every
month its heroes move here. Thank you!

**November 2026** — $6.83 of the $20 monthly subscription so far

| Hero | Amount |
|---|---|
| Sammy Denilson | $1.86 · Boosty |
| Nox and Iki GAMING | $1.87 · Boosty |
| Unknown General | $1 · USDC |
| Diaa Abu Jazar | $2.10 · Boosty |

**October 2026** — $18.73 of the $20 monthly subscription

| Hero | Amount |
|---|---|
| Diaa Abu Jazar | $2 · Boosty |
| hein htetsan | $0.19 · Boosty |
| [UA]Den^ | $4.79 · Boosty |
| Zhask Dominator | $6.21 · Boosty |
| Mukhiddin (WaruEdition) | $2.81 · Boosty |
| Shahre Masore | $0.47 · Boosty |
| MAD ATOM | $1.88 · Boosty |
| Unknown General | $0.38 · USDT |

## Popularity

<a href="https://star-history.com/#MYSOREZ/GeneralsZH-Android-Port&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=MYSOREZ/GeneralsZH-Android-Port&type=Date&theme=dark">
    <img alt="Star history" src="https://api.star-history.com/svg?repos=MYSOREZ/GeneralsZH-Android-Port&type=Date" width="600">
  </picture>
</a>

## Lineage & credits

This port is the newest link in a long chain, and the earlier links did foundational
work that this repo inherits everywhere:

- **Westwood / EA Pacific** — the game; **EA** — the GPL v3 source release
- **[TheSuperHackers/GeneralsGameCode](https://github.com/TheSuperHackers/GeneralsGameCode)** —
  the community mainline: build modernization, VC6→modern toolchain, and much of the
  cross-platform groundwork, including the FFmpeg video backend authored by
  **[feliwir](https://github.com/feliwir)** (of [OpenSAGE](https://github.com/OpenSAGE/OpenSAGE)),
  who also authored the OpenAL audio device work this port's audio stack builds on
- **[Fighter19/CnC_Generals_Zero_Hour](https://github.com/Fighter19/CnC_Generals_Zero_Hour)** —
  the original Unix/64-bit port: SDL3 platform management, C++17
  filesystem/threading, Freetype/Fontconfig text rendering, and the DXVK approach
  this renderer path descends from
- **[fbraz3/GeneralsX](https://github.com/fbraz3/GeneralsX)** — the macOS/Linux port,
  integrating and extending the above
- **[ammaarreshi/Generals-Mac-iOS-iPad](https://github.com/ammaarreshi/Generals-Mac-iOS-iPad)** —
  the macOS / iOS / iPadOS port this repository was forked from (arm64-ios cross-build,
  DXVK on iOS, touch controls, app lifecycle, packaging)
- **[GeneralsOnline Development Team](https://github.com/GeneralsOnlineDevelopmentTeam)** —
  [GeneralsOnline](https://www.playgenerals.online), the online service and PC client
  whose client this port brings to Android, and whose community data patch and
  maps the launcher downloads
- **This fork** — the Android port (the GeneralsOnline client on Android,
  touch controls, in-app launcher, language packs, device
  bring-up), plus engine fixes throughout, offered upstream
- **DXVK, SDL, OpenAL Soft, FFmpeg, GameNetworkingSockets, Liberation Fonts** — the load-bearing walls

Not part of that chain: **[tarek369/GeneralsZH-Android](https://github.com/tarek369/GeneralsZH-Android)**
is a separate, independent Android port — this one is not built on it. Problems its users
report are checked against this port too, and fixed here when they turn out to exist here as
well; a couple of bugs (a duplicate-symbol build break, an INI-parsing gap) were traced faster
thanks to its published engineering log.

Engine code **GPL v3** (EA's source release → the chain above → this fork). Game
assets: not included, not licensed here.
