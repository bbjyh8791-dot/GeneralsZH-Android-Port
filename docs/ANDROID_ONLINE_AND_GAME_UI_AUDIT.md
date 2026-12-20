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

The Flux APK supplied for this audit packages its online WND layouts in the ordinary game-window namespace: `assets/gamedata/Window/Menus/`. In particular, it contains `WOLLoginMenu.wnd`, `WOLWelcomeMenu.wnd`, `WOLCustomLobby.wnd`, `WOLQuickMatchMenu.wnd`, `WOLMapSelectMenu.wnd`, and related online screens. This is distinct from the separate community data-pack directory `GeneralsOnlineGameData/`; the two paths must not be conflated. On our Android port, the supported `assets/gamedata/Window/` override/synchronization path is therefore the relevant deployment route to investigate for these WND files.

The native online welcome menu resolves these named controls from `WOLWelcomeMenu.wnd`:

- Navigation/actions: `WOLWelcomeMenuParent`, `ButtonBack`, `ButtonOptions`, `ButtonQuickMatch`, `ButtonCustomMatch`, `ButtonBuddies`, `ButtonMyInfo`.
- Information panel: `InfoListbox`.
- Optional/legacy labels: `StaticTextServerName`, `StaticTextLastUpdated`, `StaticTextLadderWins`, `StaticTextLadderLosses`, `StaticTextLadderPoints`, `StaticTextLadderRank`, `StaticTextDisconnects`, `StaticTextHighscoreWins`, `StaticTextHighscoreLosses`, `StaticTextHighscorePoints`, `StaticTextHighscoreRank`.
- The source also looks up `ButtonLadder`; its pointer and the statistics labels must remain optional unless all call sites are proven to require them.

The native `WOLLoginMenu.cpp` currently shown on `main` does **not** load a layout named `WOLLoginMenu.wnd`: its `WOLLoginMenuInit()` builds its name keys with the `GameSpyLoginProfile.wnd:` prefix. Its expected controls include `WOLLoginMenuParent`, `ButtonBack`, `ButtonLogin`, `ButtonCreateAccount`, `ButtonUseAccount`, `ButtonDontUseAccount`, `ButtonTOS`, `ParentTOS`, `ButtonTOSOK`, `ListboxTOS`, `ComboBoxEmail`, `ComboBoxLoginName`, `TextEntryLoginName`, `TextEntryPassword`, `CheckBoxRememberInfo`, and date-entry controls. By contrast, the Flux package's `WOLLoginMenu.wnd` identifies its root and children with the `WOLLoginMenu.wnd:` prefix and exposes controls such as `ButtonLogin`, `ButtonCreateAccount`, `ComboBoxServer`, `ComboBoxLoginName`, `TextEntryPassword`, and `CheckBoxRememberPassword`/`CheckBoxAutoLogin`; it does not provide the full set of IDs required by the current `WOLLoginMenu.cpp`. This is a hard filename-and-control-contract mismatch, not just a styling difference. Do not install the Flux login WND as an override for the current native login code.

The packaged login definition exposes a concrete set of login controls and callback bindings, but it must be compared against our exact `WOLLoginMenu.cpp` build before reuse. The same applies to the welcome definition: optional labels and action buttons differ between source revisions, so a visual resemblance alone is not sufficient. Every lookup, pointer guard, event ID, and callback route must be audited before replacing the control tree.

**Implementation decision:** the Flux welcome WND is the safer first visual reference because its root filename and most visible action IDs align more closely with the current welcome flow. The login WND is not a drop-in replacement: first determine whether the active native login screen is intentionally `GameSpyLoginProfile.wnd` or whether another source/build variant is used. Do not rename the Flux file to disguise this mismatch; that would not repair the missing controls or callback contract.

**Implementation decision:** start with the online welcome screen only. Preserve every active native control name and its parent/child relationship, retain optional legacy fields as harmless hidden controls when required, and change geometry/visual styling independently. Do not combine a login-flow rewrite with the first visual override.

### 6. Existing online-menu work on the development line: compatibility review

Inspection of the supplied Flux APK confirms that its online WND files are packaged directly under `assets/gamedata/Window/Menus/`, not under `GeneralsOnlineGameData/Menus/`. The package includes at least:

- `WOLLoginMenu.wnd`
- `WOLWelcomeMenu.wnd`
- `WOLCustomLobby.wnd`
- `WOLQuickMatchMenu.wnd`
- `WOLMapSelectMenu.wnd`
- `WOLBuddyOverlay.wnd`

This corrects the earlier path assumption in this audit. The `GeneralsOnlineGameData/` directory belongs to the community data-pack content and is not the path used by these menu definitions. The correct next step is to validate the existing `Window/Menus/` asset-copy and game-folder synchronization path on `main`, then prototype an original WND override there.

The native `WOLWelcomeMenu.cpp` on `main` resolves controls including `ButtonBack`, `ButtonOptions`, `ButtonQuickMatch`, `ButtonLobby`, `ButtonBuddies`, `ButtonLadder`, `ButtonMyInfo`, and `InfoListbox` (some builds/source revisions use `ButtonCustomMatch`; verify the exact active build's IDs before changing the layout). The WND must preserve the exact names and expected parent/child hierarchy used by the compiled callback code. The supplied Flux WND is a reference for its own matching binary, not proof that its control contract matches our current native build.

### 7. Exact WOL welcome-layout compatibility check

A control-name extraction was run against the packaged Flux `WOLWelcomeMenu.wnd` (35 named entries, including two empty-name entries) and compared with the current `WOLWelcomeMenu.cpp` lookups on `main`.

**Present and aligned:** `WOLWelcomeMenuParent`, `ButtonBack`, `ButtonOptions`, `InfoListbox`, `StaticTextTitle`, `ButtonQuickMatch`, `ButtonCustomMatch`, `ButtonBuddies`, `ButtonMyInfo`, and `StaticTextNumPlayersOnline`.

**Missing from the Flux WND:** `StaticTextUSALastWeek`, `StaticTextChinaLastWeek`, `StaticTextGLALastWeek`, `StaticTextUSAToday`, `StaticTextChinaToday`, and `StaticTextGLAToday`; also absent are the legacy server/ladder/highscore labels and `ButtonLadder`.

This is more than cosmetic: the current `WOLWelcomeMenuInit()` calls `updateOverallStats()` unconditionally, and that function obtains the six missing faction-stat windows and passes each result to `GadgetStaticTextSetText()` without a null check. Installing the Flux welcome WND unchanged therefore risks a null-window failure during menu initialization. The missing legacy labels are looked up but not all are actively written in the current code; the six overall-stat controls are the immediate compatibility blockers.

**Implementation consequence:** do not ship the Flux WND unchanged. A safe original welcome override must either preserve/add the six required stats controls under their exact NameKeys (they may be visually hidden/offscreen only if the engine safely supports that) or first harden the native update routine with null checks and verify that no other code path assumes those controls exist. Keep all active navigation IDs and the exact `WOLWelcomeMenu.wnd:` prefix.

**Decision:** do not transplant Flux's complete visual assets. Use its package to identify screen coverage and layout capabilities, then create original, minimal WND overrides in the verified `Window/Menus/` path. Before enabling an override, compare every referenced name and callback against the exact native source/build and confirm that the runtime actually loads the replacement.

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


## Custom lobby source and asset deployment follow-up

- The native callback implementation is **`WOLLobbyMenu.cpp`**, not a file named `WOLCustomLobby.cpp`. The latter name is the WND layout/shell route; `WOLGameSetupMenu.cpp` also pushes `Menus/WOLCustomLobby.wnd`.
- `WOLLobbyMenu.cpp` directly looks up these named controls in `WOLCustomLobby.wnd`: `WOLLobbyMenuParent`, `GadgetParent`, `SliderChatAdjust`, `TextEntryChat`, `ButtonGameListToggle`, `ButtonBack`, `ButtonHost`, `ButtonBuddy`, `ButtonEmote`, `ButtonJoin`, `ListboxPlayers`, `ListboxChat`, `ParentGameListLarge`, `ListboxGamesLarge`, `ComboBoxGroupRooms`, and `ButtonRefresh` (some are found through literal name-key lookups rather than the NAMEKEY macro).
- Flux's `WOLCustomLobby.wnd` contains 50 NAME entries. Its core callback controls include the required names above, but this is not yet a full compatibility certification: setup/host/join flows and helper routines in `WOLGameSetupMenu.cpp` must be checked before changing the layout.
- The repository's Android packaged Window overrides currently contain only `ExtrasMenu.wnd` and `GroupPanel.wnd`; there is no tracked `Window/Menus/` override for the online screens. The online community data installer is not the deployment mechanism for these WND assets: it extracts only `GeneralsOnlineGameData/` and `Maps/` into the user-data directory. Therefore adding a WOL WND under the Android asset tree alone must not be assumed to override the engine's active menu layout. The asset-copy/lookup route must be verified before shipping any online menu WND.
- The native online lobby implementation remains engine-owned. Keep the existing callback contracts and lobby protocol untouched while designing any replacement layout.


## Verified Android loose-WND deployment path

The asset deployment path is now confirmed from the Android activity and native filesystem code:

1. `GeneralsZHActivity.onCreate()` invokes `extractBundledRuntime()` during game startup.
2. `extractBundledRuntime()` calls `copyAssetTree("gamedata", getExternalFilesDir(null))`. The recursive copier mirrors APK assets below `android/app/src/main/assets/gamedata/` into the app's external-files game working directory, removing the leading `gamedata/` prefix. Thus `gamedata/Window/Menus/Foo.wnd` is extracted as `<external-files-dir>/Window/Menus/Foo.wnd`.
3. `Window/` is the explicit `ALWAYS_OVERWRITE_PREFIX`: shipped loose WND overrides are overwritten on every extraction/startup, while most other runtime assets are copied only when absent. This is intentional so updated UI layouts reach existing installs.
4. The native `StdBIGFileSystem` resolves the primary asset directory and propagates it to `TheLocalFileSystem->setAssetRootPath(primaryAssetsDirectory)`. `StdLocalFileSystem` then resolves loose relative filenames from that asset root, including case-insensitive paths. The WND files therefore participate in the ordinary local-file lookup path; they are not extracted by `DataPackInstaller`.

**Implementation consequence:** adding a project-owned WND at `android/app/src/main/assets/gamedata/Window/Menus/<layout>.wnd` is the correct Android packaging route. The previous uncertainty about whether Java extracts the Window subtree is resolved. Before adding files, retain the exact relative directory and filename expected by the native menu push/callback code. Do not modify the community data-pack installer for UI deployment.

Relevant source locations checked: `GeneralsZHActivity.java` (`onCreate`, `extractBundledRuntime`, `copyAssetTree`), `StdBIGFileSystem.cpp` (primary asset root setup), and `StdLocalFileSystem.cpp` (loose-file resolution). No WND UI file has been added yet; this is a verified deployment-path finding, not a device test.


## Full native online-flow callback audit (2026-12-20)

A second pass extracted the literal name-key lookups and screen transitions from the complete native source files. This resolves several important naming ambiguities before any WND override is added.

### Welcome menu

The active welcome callback source is `WOLWelcomeMenu.cpp`. Its active menu namespace is `WOLWelcomeMenu.wnd:`. The action contract includes `WOLWelcomeMenuParent`, `ButtonBack`, `ButtonOptions`, `ButtonQuickMatch`, `ButtonCustomMatch`, `ButtonBuddies`, `ButtonMyInfo`, `ButtonLadder`, and `InfoListbox`. Player/server/stat labels are optional lookups; the six faction win-rate labels are now null-guarded in the native update routine. The online count label is also guarded.

### Login menu: two distinct native layouts

The complete `WOLLoginMenu.cpp` source supports **two separate layout namespaces**:
- `GameSpyLoginProfile.wnd:` for profile/account creation and the full registration flow.
- `GameSpyLoginQuick.wnd:` for the quick-login flow.

The profile layout requires the root and controls for Back/Login/Create Account/Use Account/Don't Use Account/TOS, the TOS parent/list/OK button, email and login-name combo boxes, login-name/password entries, remember-info checkbox, and month/day/year entries. The quick layout has its own matching root/action/TOS controls, login-name/password entries, and remember-password checkbox. The source transitions between `Menus/GameSpyLoginProfile.wnd`, `Menus/GameSpyLoginQuick.wnd`, and `Menus/WOLWelcomeMenu.wnd`.

This confirms the Flux `WOLLoginMenu.wnd` is not the native login asset expected by this source. The correct files to audit and eventually override are the two `GameSpyLogin*.wnd` layouts, not a renamed Flux login file. Do not remove the profile or quick-login path while modernizing the visuals.

### Lobby and game setup are separate native screens

The lobby callback source is `WOLLobbyMenu.cpp`, using the `WOLCustomLobby.wnd:` namespace. Its literal control contract includes `WOLLobbyMenuParent`, `ButtonBack`, `ButtonHost`, `ButtonRefresh`, `ButtonJoin`, `ButtonBuddy`, `ButtonEmote`, `ButtonGameListToggle`, `SliderChatAdjust`, `TextEntryChat`, `ListboxPlayers`, `ListboxChat`, `ComboBoxGroupRooms`, and `GadgetParent`. The source pushes the game-setup screen as `Menus/GameSpyGameOptionsMenu.wnd` and returns to `Menus/WOLWelcomeMenu.wnd`.

The setup callback source is `WOLGameSetupMenu.cpp`; it does **not** use `WOLCustomLobby.wnd` as its own layout namespace. Its principal controls are under `GameSpyGameOptionsMenu.wnd:`: `GameSpyGameOptionsMenuParent`, `ButtonBack`, `ButtonStart`, `ButtonCommunicator`, `TextEntryChat`, `TextEntryMapDisplay`, `ListboxChatWindowGameSpyGameSetup`, `ButtonEmote`, `ButtonSelectMap`, `MapWindow`, and `StaticTextGameName`. Map selection additionally uses `WOLMapSelectMenu.wnd:ListboxMap` and `WOLMapSelectMenu.wnd:WinMapPreview`. A separate score-screen chat lookup uses `ScoreScreen.wnd:ListboxChatWindowScoreScreen`.

**Compatibility rule:** the lobby browser, staging lobby, game setup, map selector, profile login, and quick login are distinct WND contracts. A visual redesign must preserve each filename prefix, exact NameKeys, callback event routing, and the screen transition graph. A single Flux WND cannot replace several of these layouts.

### Asset inventory follow-up

The tracked Android override tree still has no project-owned online WND definitions. The Android extraction mechanism is known to deploy `Window/` assets, but no online override is considered complete until its source layout has been audited and the WND syntax has been checked against the engine's parser and existing project assets. No login, lobby, or networking behavior was changed in this pass.

### Validation boundary

- [x] Re-read the complete native welcome, login, lobby, and game-setup source files from `main`.
- [x] Extracted literal NameKey namespaces and WND screen transitions.
- [x] Confirmed profile-login and quick-login are separate native flows.
- [x] Confirmed lobby and game setup use different WND filenames and namespaces.
- [x] Locate an external community-maintained Zero Hour original-data snapshot containing six of the required online WNDs; audit its file headers, root names, and key inventory. `GameSpyGameOptionsMenu.wnd` remains unavailable in that snapshot.
- [ ] Validate an original WND override with the engine parser/build.
- [ ] Build and device-test welcome, login, lobby, host/join, and network behavior.


## Source WND availability and syntax feasibility check

The complete tracked repository tree was queried on `main` for all files ending in `.wnd`. Only three WND files are currently tracked:
- `GeneralsZH/Data/Window/Menus/ExtrasMenu.wnd`
- `android/app/src/main/assets/gamedata/Window/ExtrasMenu.wnd`
- `android/app/src/main/assets/gamedata/Window/GroupPanel.wnd`

None of the original online layouts referenced by the native callbacks are present in the repository: `WOLWelcomeMenu.wnd`, `WOLCustomLobby.wnd`, `GameSpyLoginProfile.wnd`, `GameSpyLoginQuick.wnd`, `GameSpyGameOptionsMenu.wnd`, `WOLQuickMatchMenu.wnd`, or `WOLMapSelectMenu.wnd`.

The two Android WND examples confirm the parser's general file structure (`FILE_VERSION = 2`, optional layout block, root `WINDOWTYPE = USER`, `SCREENRECT`, fully qualified `NAME`, callbacks, font/text colors, and nine-state draw data). They do **not** provide the complete online widget templates, callback registration names, listbox/combobox data structures, or all layout-specific initialization expectations. Creating a full lobby/login replacement by guessing those blocks would risk invalid WND parsing or silently nonfunctional controls.

### Safe implementation boundary

- The Android Window deployment route is verified, so project-owned WND overrides will be picked up.
- The exact native contracts for Welcome, profile login, quick login, lobby, game setup, and map selection are now documented above.
- The repository does not contain the original matching online WNDs from which we can safely preserve all control definitions and callback bindings.
- The supplied Flux APK contains layouts for a different build/source contract. Its login layout is demonstrably incompatible, and its Welcome layout omits controls expected by our current source unless native guards are added. Its Lobby and game-setup files have not yet been certified against every callback/helper path.
- Therefore no speculative login/lobby WND has been added. This is deliberate: a malformed or mismatched WND can break entry to multiplayer even if the screen looks correct.

### Remaining work before a safe all-screen UI delivery

1. Obtain the exact original online WND set matching this repository's native source revision (from the matching game data/source release or a known-good build of this exact port).
2. Compare each control definition, event ID, callback, and child hierarchy against the source contracts already recorded.
3. Build original visual styling on top of those verified definitions, preserving all behavior controls.
4. Add all required WNDs under `android/app/src/main/assets/gamedata/Window/Menus/` and verify packaging in the generated APK.
5. Build and device-test the complete path: online welcome, both login modes, lobby list, host/join, game setup, map selection, and return navigation.

No additional native networking or authentication behavior was modified during this source-layout feasibility check.


## External original-layout source located (2026-12-20)

A community-maintained Zero Hour game-patch repository was located:
- Repository: `TheSuperHackers/GeneralsGamePatch`
- Pinned source revision: `6c7f40d6af6a4babb77a33a4502ec7656446c13e`
- Source directory: `Patch104pZH/GameFilesOriginalZH/Window/Menus/`

The following original-data WND files were successfully retrieved from that pinned revision and inspected (these are references only; they have **not** been copied into this project):
| Layout | Retrieved bytes | Source blob |
|---|---:|---|
| `WOLWelcomeMenu.wnd` | 124,624 | `e8d7667c05793e547a3ce3185eae11617052cc46` |
| `WOLCustomLobby.wnd` | 136,863 | `c31be2d26ca23835a944ce575970bdbdc87b333f` |
| `GameSpyLoginProfile.wnd` | 170,700 | `b8e52b35e93bff76e26f404efd6551a4798bda23` |
| `GameSpyLoginQuick.wnd` | 54,920 | `a5c48daa85be4b158fccd4f5a0eaf6a0a27c20a6` |
| `WOLQuickMatchMenu.wnd` | 322,197 | `669f65783d24f5ca5d01394421ee310b02fe7f2b` |
| `WOLMapSelectMenu.wnd` | 67,187 | `63daece67788c22461d175603d34f7b666cfead1` |

This is a major improvement over the previous state: we now have real original-ZH layout definitions to use as structural references rather than guessing WND syntax. However, the source snapshot is the community's 1.04 patch original-data set, so it must still be checked against this port's exact C++ callback contracts before any file is shipped. In particular:
- The six retrieved files have their expected filename prefixes and original root windows.
- The lobby WND exposes the core controls expected by `WOLLobbyMenu.cpp`, including `ButtonHost`, `ButtonJoin`, `ListboxPlayers`, `ListboxChat`, and `ComboBoxGroupRooms`.
- The login profile and quick-login layouts are separate files, consistent with the two native login flows.
- The welcome, quick-match, and map-select files are now available for full NameKey/event/callback comparison.
- A matching `GameSpyGameOptionsMenu.wnd` was **not** found in this source snapshot. It remains a blocker for a complete host/join-to-game-setup UI replacement.

### Next safe implementation steps

1. Compare every native `Find/WinMgr` NameKey and registered callback against the six retrieved WNDs, not merely their root names.
2. Locate the missing game-setup WND from another original-ZH data source or the user's local game data.
3. Build a project-owned visual redesign while preserving required native NameKeys and event IDs. Do not copy Flux's incompatible login layout over these files.
4. Only then add the verified, appropriately sourced WNDs to Android assets and run a real APK/device test.

No WND files or multiplayer behavior have been changed by this audit update.


### Native NameKey comparison results

A direct string-key comparison was run between the current `main` C++ sources and the retrieved 1.04 original-data layouts:

| Layout | Native unique keys checked | Keys present | Result |
|---|---:|---:|---|
| `WOLCustomLobby.wnd` | 14 | 14 | All direct native lobby keys are present |
| `WOLWelcomeMenu.wnd` | 28 | 9 | Several server/player/ladder/stat keys are absent |
| `GameSpyLoginProfile.wnd` | 20 | 17 | `ButtonUseAccount`, `ButtonDontUseAccount`, and `TextEntryLoginName` are absent |
| `GameSpyLoginQuick.wnd` | 14 | 10 | `ButtonDontUseAccount`, `ComboBoxEmail`, `TextEntryPassword`, and `CheckBoxRememberPassword` are absent |

Important interpretation:
- The lobby WND is the strongest candidate: every direct NameKey referenced by the current lobby callback source is represented in the retrieved original layout.
- Welcome has optional-looking statistics and ladder fields, but each missing key must be checked at its exact use site before treating it as safe. The current source already guards some optional statistics, but the missing `ButtonLadder` and online-count fields still need explicit review.
- The two login layouts are **not yet safe to install as-is** for this port: their key sets do not fully match the current C++ references. Some references may be flow-specific or conditionally used, but the discrepancy must be resolved from the initialization and transition code before shipping.
- The 1.04 original-data set is therefore a verified reference source, not a certified drop-in asset set for this Android port.

The next implementation target should be the lobby screen because its direct control contract currently has a complete match. Login should remain untouched until the profile/quick flow-specific missing keys are reconciled. The game-setup layout remains unavailable and must be found separately.


## First Android multiplayer WND integration: custom lobby

On 2026-12-20, the original-ZH `WOLCustomLobby.wnd` was added to the Android asset tree at:
`android/app/src/main/assets/gamedata/Window/Menus/WOLCustomLobby.wnd`

Implementation details:
- Used the community original-ZH layout as the structural base, pinned to the audited repository revision.
- Preserved the original `FILE_VERSION = 2`, `WOLLobbyMenuInit/Update/Shutdown` layout hooks, `WOLLobbyMenuSystem` and `WOLLobbyMenuInput` root callbacks, all original child definitions, and image/template references.
- Compared against current `WOLLobbyMenu.cpp`: all 14 unique direct native NameKeys are present, including root, gadget parent, host/join/back/refresh, player/chat listboxes, group-room combo, chat entry, buddy/emote, and game-list controls.
- Applied a restrained dark/cyan palette pass to existing draw/text colors only. No C++ networking, lobby event, or callback logic was modified.
- The Android asset extraction path already copies `gamedata/Window/` to the runtime Window directory and force-overwrites that prefix, so this path is in the deployment tree.

Static checks passed for the file header, all three layout lifecycle hooks, root name, root system/input callbacks, dark panel color, cyan accent, and all 14 required native keys.

Validation boundary:
- This is a source-level integration only. The WND has not yet been parsed by a running game engine, packaged into an APK, or tested on a device.
- Host/join, refresh, player selection, chat, buddy/emote, and return navigation still require in-game testing.
- The layout retains original 800x600 coordinates and existing game art references. A further visual refinement pass can follow after the first Android build confirms rendering and interaction.


## Android online welcome layout integration

On 2026-12-20, an original-ZH-based welcome layout was added at:
`android/app/src/main/assets/gamedata/Window/Menus/WOLWelcomeMenu.wnd`

- Preserves the native layout lifecycle hooks: `WOLWelcomeMenuInit`, `WOLWelcomeMenuUpdate`, and `WOLWelcomeMenuShutdown`.
- Keeps the required root and primary navigation controls: Back, Options, Quick Match, Custom Match, Buddies, My Info, InfoListbox, and StaticTextTitle.
- Uses the same restrained dark/cyan palette treatment as the Android custom lobby.
- The 19 additional server/statistics/ladder controls absent from the community original-ZH layout are not required for the core navigation path. Inspection confirmed the ladder/highscore population routine is currently commented out; server-name assignment is null-guarded. The optional online-player count is null-guarded.
- Static structural checks passed: FILE_VERSION, lifecycle hooks, root name, required controls, palette markers, and balanced WINDOW/END block counts (33 each).

Validation boundary:
- This layout has not yet been rendered by the game engine or tested in an Android build.
- The optional ButtonLadder callback path and actual Welcome-to-Lobby navigation still need runtime verification.


## Android profile login layout integration

On 2026-12-20, the original-ZH profile login layout was added at:
`android/app/src/main/assets/gamedata/Window/Menus/GameSpyLoginProfile.wnd`

Compatibility review against `WOLLoginMenu.cpp`:
- The active profile namespace is `GameSpyLoginProfile.wnd:`; the separate quick-login namespace is `GameSpyLoginQuick.wnd:`. A generic Flux `WOLLoginMenu.wnd` is not a valid replacement.
- The profile layout contains the root, Back/Login/Create Account, Terms of Service parent/list/OK, email and login-name combo boxes, password entry, remember-info checkbox, and date-of-birth entries required by the profile initialization path.
- `ButtonUseAccount`, `ButtonDontUseAccount`, and `TextEntryLoginName` are referenced by shared/alternate-flow code but are not part of this original profile layout. The profile path does not assert these controls; the quick path does assert its own `ButtonUseAccount` and `TextEntryLoginName`. Therefore the quick layout was deliberately not installed in this change.
- Kept the original profile WND lifecycle hooks and root callbacks. Applied a restrained cyan accent palette pass while preserving the original control structure and image/template references.
- Static checks passed for FILE_VERSION, WOLLoginMenu init/update/shutdown hooks, root name, root system/input callbacks, required profile controls, and balanced WINDOW/END blocks (34 each).

Validation boundary:
- The login layout has not yet been parsed by the game engine or tested in an Android build.
- The actual profile-login flow, saved credentials, TOS overlay, create-account flow, and transition to WOLWelcomeMenu still require runtime testing.
- Quick/non-profile login remains intentionally untouched until its required controls and compile-time selection path are resolved.


## Login flow compile-path clarification

A follow-up review of the current CMake compile-definition configuration found no definition of `ALLOW_NON_PROFILED_LOGIN`. Therefore the current Android build follows the profile-login path in `WOLLoginMenu.cpp`; the alternate quick/non-profiled branch guarded by that macro is not compiled into this build.

Consequences for the installed profile layout:
- `TextEntryLoginName` belongs to the guarded non-profiled path; its absence from `GameSpyLoginProfile.wnd` is expected and does not block the current profile path.
- `ButtonUseAccount` and `ButtonDontUseAccount` are looked up in shared source, but the profile path does not assert either control. The required profile assertions are Back, Login, Create Account, email combo, login-name combo, and password entry.
- The profile WND supplies those asserted controls and the additional TOS, remember-info, and date fields used by profile login/create-account.
- `GameSpyLoginQuick.wnd` is intentionally not part of this Android integration while the macro remains undefined.

This is a source/configuration review, not a runtime confirmation. If the build later enables `ALLOW_NON_PROFILED_LOGIN`, the quick layout must be completed and validated before enabling that macro.


## Game setup screen reference recovered from the supplied Flux APK

The supplied APK contains `assets/gamedata/Window/Menus/GameSpyGameOptionsMenu.wnd` (1,079,356 bytes, 109 WINDOW blocks). This closes the earlier gap where the original GameSpy game-setup WND could not be located online.

Audit against the current project sources:
- `WOLGameSetupMenu.cpp` uses the root, Back, Start, chat entry/list, map display, map picker, map preview window, communicator button, and game title.
- It also constructs eight-slot controls dynamically: Player, PlayerTemplate, Team, Color, Accept, GenericPing, and MapStartPosition (indices 0–7). All of those named controls are present in the APK reference layout.
- The APK layout retains `WOLGameSetupMenuInit/Update/Shutdown`, root callbacks `WOLGameSetupMenuSystem/Input`, and the map-preview draw callback `W3DDrawMapPreview`.
- Its 109 WINDOW blocks are balanced by 109 END blocks.
- `WOLMapSelectMenu.cpp` is a separate layout namespace. The APK's `WOLMapSelectMenu.wnd` contains its map list, OK/Back, preview, system/user filters, and eight map-start-position markers.

Decision:
- Do not install the 1.08 MB Flux layout verbatim. It is being used as a control-contract and visual reference only; the project will receive an original, leaner Android layout after the helper-window and callback dependencies are fully checked.
- The layout references several art/template assets. Their availability in this Android runtime must be checked before using any extracted layout.
- No C++ networking or game-setup logic has been changed by this audit.

Validation boundary:
- This is a static comparison against the user-supplied APK and current C++ source. It is not a game-engine parse or an in-game test.


## Android online map selection layout integration

Added `android/app/src/main/assets/gamedata/Window/Menus/WOLMapSelectMenu.wnd` on 2026-12-20, based on the original-ZH community layout and restyled with the shared dark/cyan palette.

Compatibility:
- All 7 static NameKeys referenced by the current `WOLMapSelectMenu.cpp` are present: root, map preview, Back, OK, map list, system maps, and user maps.
- All 8 dynamically generated `ButtonMapStartPosition0..7` controls are present.
- Preserved `WOLMapSelectMenuInit/Update/Shutdown` and the original system/input callbacks.
- Static checks passed: FILE_VERSION, all required keys, palette marker, and balanced WINDOW/END blocks (17 each).

No C++ map-selection behavior was changed. The new layout is source-integrated only; rendering, map-list population, map preview, and start-position placement still need an in-game Android test.


## Quick Match WND compatibility gate

Compared the original-ZH community `WOLQuickMatchMenu.wnd` and the supplied Flux APK layout against current `WOLQuickMatchMenu.cpp`.

- 20 of the 26 statically referenced NameKeys are present in the original-ZH WND.
- The six absent keys are `ButtonSelectAllMaps`, `ButtonSelectNoMaps`, `TextEntryMaxDisconnects`, `TextEntryMaxPointPercent`, `TextEntryMinPointPercent`, and `TextEntryWaitTime`.
- The three point/disconnect text-entry controls are commented out in the current C++ source. `TextEntryWaitTime` is looked up but its read/write use is commented out.
- `ButtonSelectAllMaps` and `ButtonSelectNoMaps` are actively handled in the input callback, so omitting them would silently remove those controls from the UI.

Decision: do not install the Quick Match WND yet. It needs two real button definitions with correct parentage, geometry, draw states, and text before it can be considered compatible. No guessed controls have been added.


## Expanded Quick Match and game-setup contract review

### Quick Match
The supplied Flux APK's `WOLQuickMatchMenu.wnd` also does not define `ButtonSelectAllMaps` or `ButtonSelectNoMaps`. These are not a Flux-vs-original naming difference: both current C++ handlers explicitly respond to these controls and toggle every map's selected state. They remain a real UI gap in both reference layouts.

The wait-time entry is only looked up; all reads/writes are commented out and the actual request sets `widenTime = 0`. The max/min point and max-disconnect text entries are also fully commented out; active max-disconnect selection is handled by `ComboBoxMaxDisconnects`. Therefore the only missing functional controls that must be designed for the current implementation are the two map-selection buttons.

No speculative controls were inserted. A future Android-specific Quick Match layout must place both buttons as children of the correct parent, preserve the current map-list interaction, and use valid localized text keys / existing button templates.

### Game setup
The current `WOLGameSetupMenu.cpp` uses the separate namespace `GameSpyGameOptionsMenu.wnd:`. Its statically named controls include:
- Root and actions: `GameSpyGameOptionsMenuParent`, `ButtonBack`, `ButtonStart`, `ButtonCommunicator`, `ButtonEmote`, `ButtonSelectMap`.
- Chat and map: `TextEntryChat`, `TextEntryMapDisplay`, `ListboxChatWindowGameSpyGameSetup`, `MapWindow`, `StaticTextGameName`.
- Eight player slots are generated dynamically using `ComboBoxPlayer%d`, `StaticTextPlayer%d`, `ComboBoxColor%d`, `ComboBoxPlayerTemplate%d`, `ComboBoxTeam%d`, `ButtonAccept%d`, `GenericPing%d`, and `ButtonStartPosition%d` / `ButtonMapStartPosition%d`.

The supplied Flux layout has 109 named windows and includes these player-slot families, but it also includes extra controls and a large amount of presentation detail. It remains a reference, not an asset to copy into the Android project. The Android layout should be authored as a compact, touch-friendly native WND only after all dynamically generated names, helper windows, templates, and callback dependencies are accounted for.

No game setup C++ or networking behavior was changed in this pass.


## Quick Match control placement and localization follow-up

A deeper source-layout inspection was performed against the pinned original-ZH WOLQuickMatchMenu.wnd at GeneralsGamePatch revision 6c7f40d6af6a4babb77a33a4502ec7656446c13e, and against the current Android WOLQuickMatchMenu.cpp.

Verified details:
- The original menu root is WOLQuickMatchMenuParent; it owns the existing screen controls and the SubParent content container.
- The map list is a SCROLLLISTBOX named ListBoxMapSelect, positioned at original 800x600 coordinates (500,124)-(740,298).
- The original bottom action buttons use PUSHBUTTON, ButtonSmall, and existing button draw-data families (Buttons-Left/Middle/Right, disabled and highlighted variants). They are placed as children under the same menu content hierarchy, not nested inside the map list.
- The native callback compares the selected control's window ID against ButtonSelectAllMaps / ButtonSelectNoMaps, then updates every map row's image, item data, and text color. No additional C++ callback or network changes are required.
- The original source layout has no definitions for either missing control, and the supplied Flux layout also lacks them.

Implementation gate still open:
- The two buttons need non-overlapping geometry that fits beside/below the existing map list without obscuring current controls.
- Their visible text must use verified existing localization keys (or properly added localized keys across supported game languages). A guessed GUI key would render as missing text and is not acceptable.
- The repository does not currently contain a committed WOLQuickMatchMenu.wnd in its Android asset tree, so this is not a one-line patch to an existing Android layout. The full original layout must be reviewed for art/template dependencies and redistribution constraints before it is adopted as a base.

No WND asset or C++ behavior was changed in this follow-up. This records verified layout facts and keeps the UI implementation blocked until localization and asset provenance are resolved.


## Game setup layout dependency audit (Flux reference)

The Flux APK's assets/gamedata/Window/Menus/GameSpyGameOptionsMenu.wnd was extracted and inspected locally (1,079,356 bytes; 109 WINDOW blocks and 109 END blocks). This confirms that the Flux layout includes all fixed C++ NameKeys used by InitWOLGameGadgets, and all eight instances (0..7) of the dynamic player-row controls:
- ComboBoxPlayer, StaticTextPlayer, ComboBoxColor, ComboBoxPlayerTemplate, ComboBoxTeam, ButtonAccept, GenericPing, and ButtonMapStartPosition.

The native code contract was rechecked in WOLGameSetupMenu.cpp:
- The setup screen resolves its parent and fixed controls by the GameSpyGameOptionsMenu.wnd namespace.
- It asserts the presence of MapWindow and each player's player-template, team, accept, ping, and map-start-position controls. Missing any of these can cause a runtime assertion/failure, even if the screen appears visually complete.
- It expects the map-start-position controls to be children of the map preview window and hides/disables them until positions are populated.
- The map selector is an overlay using the separate WOLMapSelectMenu.wnd layout; its init hides underlying setup controls and restores them on exit. This overlay relationship must be preserved.

Why the Flux file is not a safe drop-in:
- Its layout references Flux-specific templates: GOButtonSmall, GOComboBoxEntry, GOLabelRegular, GOLabelSmall, GOMainButton, GOMinorTitle, GOTextEntry, and GOTitle. No matching definitions were found in the current repository search.
- It references 64 distinct image identifiers, including custom ready-state and player-start art. Those assets and template definitions must be resolved before adopting the layout.
- The file is very large and contains custom visual dependencies, so copying it into Android assets without the associated art/templates risks missing visuals or invalid layout behavior.

Implementation decision:
- Do not copy the Flux setup WND as-is.
- Build an original, lightweight setup layout only after mapping the existing project templates and image assets, and keep every required fixed/dynamic NameKey and map-selector overlay contract intact.
- No C++ networking, matchmaking, slot, or ready-state behavior was modified. No setup WND asset was added in this step.



## Native WND building-block inventory for the game setup screen

A follow-up inventory was performed against the Android overrides currently tracked on `main`, rather than assuming that Flux's private GO* templates exist in the engine.

### What the current Android WNDs actually demonstrate

- `ExtrasMenu.wnd` demonstrates the standard `USER`, `STATICTEXT`, `HORZSLIDER`, `PUSHBUTTON`, and `ENTRYFIELD` window types. Its visual resources are limited to `NoImage`, `MainMenuRuler`, `hilightedbox`, `dehilightedbox`, and `linebox`.
- `GroupPanel.wnd` demonstrates a deliberately simple `USER` + `PUSHBUTTON` layout and uses `NoImage` for its visible button states. It is evidence that flat color fills and borders can provide a lightweight visual treatment without importing a large art set.
- `GameSpyLoginProfile.wnd` is the strongest in-repository example of the standard online-menu controls needed by a setup screen. It demonstrates `USER`, `STATICTEXT`, `PUSHBUTTON`, `CHECKBOX`, `ENTRYFIELD`, `COMBOBOX`, and `SCROLLLISTBOX`, and standard header templates `MainButton`, `LabelRegular`, `MinorTitle`, `TextEntry`, `ComboBoxEntry`, and `Title`.
- The login WND's image references include standard button, text-entry, list-selection, and vertical-scrollbar state identifiers. These are proven in an existing project asset, unlike the Flux-only GO* identifiers.

This is a practical baseline for a lightweight setup layout: reuse the standard control families and templates already demonstrated by our own login WND; prefer `NoImage` with explicit fill/border colors for panel surfaces; do not introduce new template names or assume custom image identifiers are packaged.

### Important limits of this inventory

The three inspected WNDs prove that these syntax/control families are already used by the project, but they do not prove every engine-side template definition or every texture is available in every game-data installation. The Android override directory itself contains only the two root-level WNDs plus the four current menu overrides; there is no checked-in `GlobalData.wnd` in that directory. Therefore, a new setup WND must not depend on newly invented global templates. Any image identifier beyond the explicitly demonstrated standard set still needs a resource-provenance check before use.

### Corrected player-start-position lookup interpretation

The exact `WOLGameSetupMenu.cpp` initialization code resolves each `ButtonMapStartPosition%d` by calling `winGetWindowFromId(parentWOLGameSetup, id)`, where `parentWOLGameSetup` is the root `GameSpyGameOptionsMenu.wnd:GameSpyGameOptionsMenuParent`. The source does not perform a lookup rooted at `MapWindow`. The buttons are visually associated with map positions and must be placed over the map preview, but the WND hierarchy must be validated against the engine's actual lookup semantics rather than asserting they must be direct children of `MapWindow`. All eight controls remain mandatory because the C++ code asserts each pointer.

### Implementation boundary

The next setup-layout pass can now use a constrained, evidence-based palette of standard controls and existing online-menu templates. It must still preserve every fixed and dynamic NameKey, keep all eight player rows, retain the separate `WOLMapSelectMenu.wnd` overlay, and avoid changing matchmaking/network callbacks. No speculative setup WND was added in this inventory step, and no build/device test has been claimed.



## Game setup localization and runtime-population contract

Rechecked the current `WOLGameSetupMenu.cpp` directly before drafting the Android-native setup layout.

Verified runtime behavior:
- The player-slot dropdown is populated by C++, not by static WND text. For non-local slots it inserts the existing localized labels `GUI:Open`, `GUI:Closed`, `GUI:EasyAI`, `GUI:MediumAI`, and `GUI:HardAI`.
- Color, faction/player-template, and team combo boxes are populated through the existing `PopulateColorComboBox`, `PopulatePlayerTemplateComboBox`, and `PopulateTeamComboBox` routines. The WND must provide correctly typed combo-box controls; hard-coded option labels or guessed localization keys are unnecessary.
- The player-name static text is assigned a tooltip callback and is hidden for the host. It still must exist for all eight slots because the code resolves it unconditionally.
- `ButtonAccept%d` and `GenericPing%d` are each resolved and asserted for all eight slots. The accept buttons for slots other than slot zero are initially hidden; their existence remains mandatory.
- `ButtonMapStartPosition%d` is resolved and asserted for every slot. The older `ButtonStartPosition%d` lookup is commented out and is not part of the active contract.
- The setup title is optional: the source checks the static title pointer before assigning the game name. The map preview and fixed controls remain part of the mandatory setup contract established in the prior section.

Layout consequence:
- The eight rows should expose player/slot, faction, team, color, connection/ping, and ready/accept affordances without inventing their option contents.
- Keep the map-position buttons as root-descendant controls discoverable from `GameSpyGameOptionsMenuParent`; position them visually over the map preview while preserving the separately loaded `WOLMapSelectMenu.wnd` overlay.
- Do not change matchmaking, slot assignment, ready-state, or network code to compensate for layout omissions.

This is a source-contract audit only. No setup WND has been added and no Android build or device test is claimed.



## Android multiplayer game setup layout added

Added `android/app/src/main/assets/gamedata/Window/Menus/GameSpyGameOptionsMenu.wnd` to the Android runtime assets.

Implementation:
- Used the pinned original-ZH community layout as the structural base, not the Flux APK's private 1 MB layout.
- Applied a restrained dark/cyan palette conversion to legacy blue/gold state colors while retaining the original control hierarchy, callback names, standard templates, and image identifiers.
- Kept the original `WOLGameSetupMenuInit/Update/Shutdown`, `WOLGameSetupMenuSystem`, and `WOLGameSetupMenuInput` bindings.
- Preserved the native setup control names and all eight instances of each active dynamic family: player, player label, color, faction/template, team, accept, ping, and map start position.
- Preserved the separate `WOLMapSelectMenu.wnd` overlay path and did not modify C++ matchmaking or network behavior.

Static compatibility checks on the committed WND:
- 87 WINDOW blocks and 87 END blocks.
- 87 Name entries.
- All 11 fixed controls referenced by the setup screen are present.
- All 64 dynamic controls across the eight required player-slot families are present.
- No Flux-only GO* template names were introduced.

Scope and validation:
- This is the first functional layout integration step, based on the original engine menu structure with a light visual restyle; it is not yet a full redesign or proof of touch usability.
- The referenced standard image identifiers still depend on the game's normal data assets being present.
- No Android build, parser run, or in-game/device test has been performed yet. The next validation must confirm that the engine loads this layout and that the setup controls and map overlay render and respond correctly.
