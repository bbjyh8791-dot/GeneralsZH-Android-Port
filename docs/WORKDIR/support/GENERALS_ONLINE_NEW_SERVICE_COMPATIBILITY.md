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
