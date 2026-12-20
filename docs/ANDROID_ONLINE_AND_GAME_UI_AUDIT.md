# Android Online and In-Game UI Audit

Date: 2026-12-20  
Branch reviewed: `main`

## Scope

This audit reviews the Android package supplied for comparison, the three supplied runtime screenshots, and the current Android/native implementation in this repository. It records findings and compatibility boundaries without importing third-party UI assets or reproducing another product's screen layouts.

## Findings

### 1. Launcher sign-in transport fallback

The launcher authentication code uses the legacy contract endpoints:

- Primary: `https://api.playgenerals.online/env/prod/contract/1/`
- Alternate: `https://api-ru.playgenerals.online/env/prod/contract/1/`

The shared JSON POST helper already retries the alternate host after a genuine transport failure. The initial `LoginCode` GET did not: it only contacted the primary host. This meant a device that could reach the alternate host could still fail before the browser sign-in flow began.

**Fix committed:** `GeneralsOnlineSession.fetchLoginCode()` now tries both configured hosts, records sanitized diagnostic details, and stops on a valid server response that explicitly declines to issue a code.

Commit: `591a37fd0dbada1fde523b5150cc8cb15a8de843`

Static verification: the committed method was fetched again from `main` and inspected after the write. A device build/runtime test has not yet been performed.

### 2. Native game connection is a separate path

The launcher and native game do not share the same request implementation:

- The launcher has automatic primary-to-alternate fallback for its authentication requests.
- Native game requests obtain their endpoint through `NGMP_OnlineServicesManager::GetAPIEndpoint()`.
- The native endpoint selector uses `Network_UseAlternativeEndpoint()`; the settings class defaults this to `false` unless a user settings file overrides it.

Therefore, the launcher fallback fix alone does **not** prove that in-game MOTD, lobby, or WebSocket setup will work on a network that cannot reach the primary host. This is a separate compatibility issue and must be addressed consistently rather than assuming a launcher login guarantees native connectivity.

### 3. Current service compatibility boundary

The checked-in native implementation targets the older `playgenerals.online` contract-v1 API and its existing authentication/session model.

The current public service update dated 2026-12-06 announces a new online service/client and explicitly says older clients cannot join games hosted by the new client. The public announcement documents browser sign-in providers, but does not publish a drop-in Android API contract or client registration details.

Consequently:

- Do not silently replace the existing API base URL with a guessed newer hostname.
- Do not assume the old `LoginCode`, `CheckLogin`, or `LoginWithToken` payloads are accepted by the new service.
- Do not ship an account flow that appears successful but cannot enter current lobbies.
- A proper migration requires the new client/service protocol, supported client identity/version rules, session lifecycle, WebSocket/realtime contract, and any required client registration or anti-cheat constraints.

### 4. In-game UI asset coverage

The supplied comparison package contains a broad set of game window definitions, including the main menu, options, single-player, network connection, and online lobby/login screens.

The current repository's Android asset override directory contains only:

- `android/app/src/main/assets/gamedata/Window/ExtrasMenu.wnd`
- `android/app/src/main/assets/gamedata/Window/GroupPanel.wnd`

The tracked game-data tree also contains only the existing Extras menu override. There are no tracked Android overrides for the main menu or the online welcome/login/lobby screens. This explains why editing the existing Extras/GroupPanel files cannot redesign those other screens.

The correct next step is to implement original, minimal WND overrides using the engine's supported window types, callbacks, and existing game resources. Do not copy complete third-party WND files or their visual identity into this repository. Each override must preserve the callback/name contract expected by the native menu code.

### 5. Native WND control contract and Android override deployment

The Android runtime copies files under `assets/gamedata/` into the app-specific external-files directory, then selected runtime files are synchronized to their engine-owned destinations. `Window/` overrides are synchronized to the selected game folder. Online menu assets use a separate `GeneralsOnlineGameData/Menus/` staging path and must not be treated as ordinary `Window/` overrides.

The native online welcome menu resolves these named controls from `WOLWelcomeMenu.wnd`:

- Navigation/actions: `WOLWelcomeMenuParent`, `ButtonBack`, `ButtonOptions`, `ButtonQuickMatch`, `ButtonCustomMatch`, `ButtonBuddies`, `ButtonMyInfo`.
- Information panel: `InfoListbox`.
- Optional/legacy labels: `StaticTextServerName`, `StaticTextLastUpdated`, `StaticTextLadderWins`, `StaticTextLadderLosses`, `StaticTextLadderPoints`, `StaticTextLadderRank`, `StaticTextDisconnects`, `StaticTextHighscoreWins`, `StaticTextHighscoreLosses`, `StaticTextHighscorePoints`, `StaticTextHighscoreRank`.
- The source also looks up `ButtonLadder`; its pointer and the statistics labels must remain optional unless all call sites are proven to require them.

The native login source expects a different control contract, including `ButtonUseAccount`, `ButtonDontUseAccount`, `ButtonTOS`, `ParentTOS`, `ButtonTOSOK`, `ListboxTOS`, `ComboBoxEmail`, `ComboBoxLoginName`, `TextEntryLoginName`, `TextEntryPassword`, `CheckBoxRememberInfo`, and date-entry controls. The inspected packaged login definition exposes a materially different set of names, including `ComboBoxServer` and `CheckBoxAutoLogin`. Resolve this mismatch against the exact build configuration and native source before replacing the login screen.

The packaged welcome definition also omits several optional labels that the current native source attempts to resolve. Many pointers are guarded, but each dereference and event route still needs a call-site audit before reducing or replacing the control tree.

**Implementation decision:** start with the online welcome screen only. Preserve every active native control name and its parent/child relationship, retain optional legacy fields as harmless hidden controls when required, and change geometry/visual styling independently. Do not combine a login-flow rewrite with the first visual override.

### 6. Existing online-menu work on the development line: compatibility review

A review of the existing development line found two WND candidates:

- `GeneralsOnlineGameData/Menus/WOLWelcomeMenu.wnd`
- `GeneralsOnlineGameData/Menus/WOLCustomLobby.wnd`

The accompanying Android-side work stages these files under the APK's `gamedata/GeneralsOnlineGameData/Menus/` tree and copies an explicit allowlist into `DataPackInstaller.userDataDir()/GeneralsOnlineGameData/Menus/` using a temporary file and atomic replacement. That deployment code is not present on `main`.

The current native Android entry point still pushes `Menus/WOLWelcomeMenu.wnd`, while the staged files are stored under the separate `GeneralsOnlineGameData/Menus/` namespace. The source review did not establish a matching native path-resolution bridge on `main`. Do not transplant the WND files or their Java sync helper until this path contract is made explicit and verified; otherwise the game can continue failing to load the intended layout.

The candidate welcome WND also does not define `ButtonQuickMatch` or `ButtonLadder`, although the current `WOLWelcomeMenu.cpp` looks up both controls and routes their IDs. The pointers are guarded in some paths, but the missing controls mean those actions cannot be exposed by that layout. The custom-lobby WND has a substantially closer match to the native `WOLLobbyMenu.cpp` control contract, but its runtime loading path still needs resolution.

**Decision:** retain these files as implementation references, not as ready-to-ship assets. First reconcile the pushed layout filename with the user-data staging location; then complete the welcome-screen control set and re-audit all lobby controls and callbacks before selectively applying anything to `main`.

## Next implementation sequence

1. Resolve the legacy-vs-current online service target and obtain authoritative protocol/client requirements before changing authentication endpoints.
2. Make native endpoint selection consistent with the endpoint that the launcher successfully used, or implement a bounded transport fallback for native HTTP requests. Preserve explicit user override behavior.
3. Add a diagnostic distinction between launcher authentication failure, native API failure, and WebSocket/realtime failure.
4. Implement one original in-game menu override at a time, beginning with the online welcome/login entry flow; verify every referenced callback and window ID against the native source before shipping.
5. Build the Android APK and test on-device: launcher sign-in, return-from-browser handling, session refresh, native MOTD, lobby list, and a real join attempt.

## Validation status

- [x] Reviewed the supplied package's asset inventory and online-related assets.
- [x] Reviewed the supplied screenshots: launcher API transport failures and a separate in-game connection failure are visible.
- [x] Reviewed launcher auth/session code and native endpoint selection.
- [x] Committed and re-read the launcher `LoginCode` fallback fix.
- [ ] Android build and device runtime test.
- [ ] Native endpoint fallback or endpoint handoff.
- [ ] Current-service protocol migration assessment.
- [ ] Original in-game UI overrides and visual validation.
