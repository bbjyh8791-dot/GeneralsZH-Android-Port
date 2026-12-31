# Generals Online New-Service Compatibility

## Scope

Keep the EZ General Android launcher connected to **GeneralsOnline**. All work
for this investigation is isolated on
`feature/generals-online-server-compatibility`; `main` is unchanged.

## Findings from the current Android integration

The launcher already implements the GeneralsOnline browser sign-in flow. It
uses the production contract-v1 API and the same server-issued login-code
sequence used by the reference client:

1. Request a one-time code from `GET LoginCode`.
2. Open `https://www.playgenerals.online/login/?gamecode=<code>`.
3. Poll `POST CheckLogin` until the browser sign-in completes.
4. Persist the session and refresh token for the native game.
5. Refresh the session at game launch through `POST LoginWithToken`.

The current API roots are:

- Primary: `https://api.playgenerals.online/env/prod/contract/1/`
- Alternate: `https://api-ru.playgenerals.online/env/prod/contract/1/`

The public GeneralsOnline Services source still exposes the same
`env/{environment}/contract/{contract_version}` route shape and the
`LoginCode`, `CheckLogin`, and `LoginWithToken` controllers. Its current
client registry also retains `gen_online_30hz` and `gen_online_60hz` as
GameClient identities. The Android launcher correctly uses the identity of
the engine variant it will launch; it must not be changed to the desktop
launcher identity merely to make sign-in appear to work.

## Changes made on this branch

- Added alternate-host retry to the launcher's `LoginCode` GET request. The
  other authentication POST calls already retried the alternate host, but
  initial sign-in did not. This left users unable to start a new login when
  the primary API host was unreachable but the documented alternate worked.
- Removed the one-time login code from network trace output.
- Redacted bearer credentials from request traces and redacted session,
  refresh, and access tokens from JSON response traces. These traces are
  commonly shared for support and must not contain reusable credentials.

## Important compatibility boundary

The Generals Online release notes for **6 December 2026 (2026.12.0)** state
that old clients cannot join games on the new client. This is a game-client
protocol/compatibility boundary, not something a launcher URL or API host
change can solve by itself.

Therefore, the work above improves launcher authentication reachability and
protects credentials, but it does **not** claim that the Android game engine
can join matches hosted by the new Windows client. That requires a separate
source-level comparison against the current GeneralsOnline GameClient and
an explicit compatibility test.

## Verification status

- Repository default branch was confirmed as `main`; the working branch was
  created from that exact ref.
- Current Android auth code and the public GeneralsOnline Services controllers
  were compared for the login-code and session endpoints.
- Static source changes were committed on the feature branch only.
- Android build and real-device sign-in were not run in this session. The
  repository instructions prohibit dispatching an expensive Android build
  unless the owner explicitly requests a test build.

## Next engineering step

Compare the Android engine's NGMP protocol, WebSocket message handling,
matchmaking, and peer-transport code with the current upstream GameClient
after the 2026.12.0 migration. Identify the exact compatibility changes
required before changing protocol constants, client IDs, or service hosts.

## Follow-up source audit (31 December 2026)

A direct comparison was made against the current public GeneralsOnline
GameClient source, including `OnlineServices_Init.cpp`,
`OnlineServices_Auth.cpp`, `NextGenMP_defines.h`, and
`OnlineServices_MatchmakingInterface.cpp`.

Important correction to the earlier notes: the Android engine source does
contain the P2P implementation. `NetworkMesh.cpp` and
`NextGenTransport.cpp` are appended to `GAMEENGINE_SRC` when
`GENERALS_ONLINE_ENABLE_P2P_TRANSPORT` is enabled, and that option defaults
to `ANDROID`. The Android CMake configuration also finds and links Valve
GameNetworkingSockets. Therefore, it is inaccurate to describe P2P as
"not ported" or the Android build as lobby-only. The CMake and source comments
that made that claim have been corrected.

What is established from source:
- The engine and launcher use the same production contract-v1 API route shape.
- The Android engine supports the same `gen_online_30hz` /
  `gen_online_60hz` client identity family as upstream; the launcher selects
  based on the engine variant it will launch.
- The Android engine contains WebSocket, matchmaking, and P2P transport
  implementations, including Android-specific GameNetworkingSockets wiring.
- The source contains Android-specific packet framing and transport fixes;
  source presence alone does not establish successful compatibility with
  current desktop clients or live match transport.

What remains unverified:
- A successful Android build with the current P2P configuration.
- A real-device sign-in followed by lobby entry.
- A cross-platform match with a current Windows GeneralsOnline client,
  including signalling, ICE/STUN/TURN route establishment, and game-packet
  exchange.
- Whether the current upstream service's WebSocket and matchmaking message
  contracts have changed beyond the portions already ported.

No protocol constants, client IDs, or endpoint values were changed during
this audit. The next safe step is to compare the Android-specific P2P and
WebSocket implementations against current upstream behavior and use existing
device diagnostics to isolate any remaining mismatch before changing wire
protocol code.

## Authentication contract and credential-log audit (31 December 2026)

A further comparison against the current upstream `OnlineServices_Auth.cpp`
found two concrete differences relevant to the Android engine:

- Upstream models `AuthResponse` with default values and
  `NLOHMANN_DEFINE_TYPE_INTRUSIVE_WITH_DEFAULT`. The Android port used the
  strict macro, which can reject otherwise valid partial authentication
  responses when optional fields are omitted. The Android model now matches
  the tolerant upstream contract.
- The Android port previously logged raw refresh error bodies and, in debug
  builds, raw `CheckLogin` response bodies. Those responses can contain
  rotated refresh/session credentials. Both paths now log response size and
  error context only; response contents are not written to game logs.

Static source checks confirm the tolerant JSON macro is present and no raw
response body is passed to `NetworkLog` in `OnlineServices_Auth.cpp`. This is
source-level verification only; compilation and live sign-in/refresh tests
remain outstanding.

## API host selection boundary

The launcher now retries its own authentication requests against the alternate
production API host when the primary host fails. The native engine, however,
selects its API host independently through
`GenOnlineSettings::Network_UseAlternativeEndpoint()`; its default is false.
The selected host also influences the WebSocket address override. The
launcher-side retry therefore does not automatically guarantee that later
engine-owned requests (for example `ServiceConfig`, lobby, stats, and
matchmaking calls) use the same reachable host.

This is recorded as an outstanding integration gap, not silently treated as
fixed. A safe solution needs to carry the successful host choice into native
startup before the engine's first service request, or provide a bounded
request-level fallback in the native HTTP layer. The correct lifecycle and
settings initialization order must be established before implementing either
approach; no host-selection behavior was changed in this audit.
