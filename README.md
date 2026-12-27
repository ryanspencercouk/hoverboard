# Hoverboard

Native Android BLE controller for the `ihvbd01` hoverboard. Version **1.6.0** (`versionCode` 14) replaces the stock iHoverboard 1.0.1 app with a local GATT client: no maps, ride tracking, accounts, ads, or ride-upload backend. The app can check public GitHub Releases over HTTPS for updates.

The launcher name is **Hoverboard**. The application id stays `com.ihvbd.controller`, so this build updates in place over earlier sideloaded versions.

- [Protocol reference](docs/PROTOCOL.md)
- [Debug log export](docs/DEBUG.md)
- [Release checklist](.github/RELEASE_CHECKLIST.md)
- [Contributing](CONTRIBUTING.md)

Documentation is updated on every release so README, `docs/`, and the release checklist match the shipped app.

## Screenshots

These images are **simulated UI previews** of the current Hoverboard screens. They are not photographs of a phone or a live board.

<p align="center">
  <img src="docs/screenshots/dashboard.png" alt="Dashboard preview" width="180" />
  <img src="docs/screenshots/lights.png" alt="Lights preview" width="180" />
  <img src="docs/screenshots/admin.png" alt="Admin preview" width="180" />
  <img src="docs/screenshots/board-switcher.png" alt="Board switcher preview" width="180" />
</p>

| Dashboard | Lights | Admin | Boards |
| --- | --- | --- | --- |
| Read-only ride display: speed, battery estimate, odometer, trip, session time, top speed. Dual-board split view when both boards are live | RGB preview, scenes, favourite colours, sliders, light modes, Both / nickname targeting | Units, Parent PIN, power, gear, presets, Slow Down, experimental tuning, self-check, Export Debug Log | Connect All, live Connecting / Authenticating / Retry, local nicknames |

## Features

### Everyday riding

- Two compact kid-facing tabs, Dashboard and Lights, that stay on one phone screen
- Dashboard is a read-only riding display: live speed, battery, remaining-time estimate, odometer, trip, session time, and high scores
- Subtle Admin button on Dashboard, protected by the optional 4-digit Parent PIN
- Per-board high scores keyed by MAC: top speed, longest ride, total sessions, plus live session time
- Dashboard stats strip that opens a Board Stats sheet with Board 1 vs Board 2 scores and a per-board reset
- Battery remaining-time estimate after a 2% drop over at least 2 minutes, counted down to a 10% reserve
- Low-battery vibration and a dismissible Dashboard banner at 20% or below
- App-driven LED scenes on Lights: Rainbow, Police, Festive, and Sunset, plus up to 4 saved favourite colours

### Dual-board BLE

- Simultaneous connections to Board 1 and Board 2, each with its own GATT session, telemetry, and high scores
- Boards, Scanner, and Dashboard show live Connecting / Authenticating / Retry states so a second board can join without dropping the first
- Connect All starts saved boards one after another, pauses scanning during each GATT connect, and waits 400 ms between connections
- Dashboard switches to a dual-board split view when both boards are live
- Lights can target Both boards or one nickname, including synced Rainbow / Police / Festive / Sunset scenes
- Saved boards keep a local nickname, advertised name, MAC, and per-MAC Keystore password
- Local nicknames such as Board 1 and Board 2 stay on the phone and are never written to the hoverboard. Users can type any custom nickname on their own device

### Admin

- Admin holds units, auto-reconnect, Parent PIN, local board nicknames, power, gear, Indoor / Balanced / Outdoor presets, Slow Down, and experimental tuning sliders
- When both boards are live, Admin can target Board 1 or Board 2
- **Slow Down** targets every currently connected board, waits for the BLE writes, and reports an honest result such as `Slowed down all 2 boards` or a partial failure with Retry
- Admin does not change the board Bluetooth name, BLE passcode, or lock codes
- Optional 4-digit Parent PIN locks Admin on the phone or tablet; Dashboard and Lights stay open
- Admin auto-locks when leaving Admin or when the app stops. Five failed PIN attempts start a 30-second cooldown that escalates on later lockouts
- Parent PIN is stored as a per-install salted PBKDF2 hash. Existing Keystore-encrypted PINs migrate on the next successful unlock
- Admin footer shows the installed `Hoverboard vX.Y.Z (versionCode)` string
- Human-readable `AA A3` self-check rows and decoded telemetry in Admin
- **Export Debug Log** writes `hoverboard-debug-YYYYMMDD-HHMMSS.txt` with an app/device snapshot, updater state, crash capture, scanner/session tables, and a 2,000-entry App + BLE event buffer. Export works even when no board is connected

### BLE, updates, and release

- Mutual-auth handshake ported from the stock app, default password `000000`
- Serialized GATT writes, write-type matching, 200 ms control spacing, and F6 confirmation hold
- Each board session serializes complete write sequences, times out stalled GATT operations, and closes GATT handles on disconnect, error, or teardown
- Auto-reconnect uses bounded exponential backoff with jitter. Manual disconnect cancels the active reconnect job. Scans stop on timeout, cancel, or failure
- BLE notification watchdog waits 8 seconds before dropping a quiet link
- Top-speed high scores stay in canonical km/h and convert to km/h or mph only for display, including mixed-unit dual-board views
- In-app updater checks `https://api.github.com/repos/ryanspencercouk/hoverboard/releases/latest` about every 6 hours, or immediately from Admin **Check for updates**, and can download/install a newer APK
- Updater downloads only HTTPS GitHub release hosts, requires the published `.sha256` file, and checks package name, versionCode, and signing certificate before install
- GitHub Actions auto-release on `v*` tags, attaching `Hoverboard-<version>.apk`
- Permanent release signing is required. The release workflow fails closed if any signing secret is missing, asserts that a `v*` tag matches `versionName`, and publishes a SHA-256 checksum next to the signed APK
- Pull requests and pushes to `main` run `./gradlew test lintDebug assembleDebug`

## Compared with the stock iHoverboard app

| | Stock iHoverboard 1.0.1 | Hoverboard 1.6.0 |
| --- | --- | --- |
| Network | HTTP backend, accounts, ride upload | HTTPS GitHub Releases check only. Cleartext traffic is disabled |
| Location / maps | GPS ride tracking | No location permission on Android 12+; legacy scan location is capped at API 30 |
| Extra permissions | Camera, microphone, storage, ads / Facebook SDKs | BLE scan/connect, `VIBRATE`, `INTERNET`, and `REQUEST_INSTALL_PACKAGES` for the in-app updater |
| Password storage | App preferences | Per-MAC Android Keystore AES-GCM |
| BLE stack | Stock service wrapper | Dual GATT sessions, serialized writes, CCCD notify, write-type matching |
| UI | Multi-screen stock flow | Two compact kid tabs plus a PIN-gated Admin screen |
| Board identity | Rename / password / lock controls | App-only Parent PIN and local nicknames. No writes that change the board name, passcode, or lock codes |
| Backup | Typical consumer app defaults | `allowBackup=false` |

## Install

This repository builds a debug APK for sideloading. Tagged GitHub Releases also attach `Hoverboard-<version>.apk`. It is not a Play Store listing.

1. Build or copy `app/build/outputs/apk/debug/app-debug.apk`, or download the APK from the GitHub Release.
2. On the phone, allow installs from the file manager or browser you use to open the APK.
3. Install the APK. If an older `com.ihvbd.controller` build is already present, install over it; do not uninstall first unless you intend to wipe saved boards and Keystore passwords.
4. Grant Nearby devices / Bluetooth permission. Android 11 and older also ask for location because legacy BLE scan requires it.
5. Power the hoverboard, open Hoverboard, and scan. The default board password is `000000`.
6. To ride both boards, save Board 1 and Board 2, then tap **Connect All**. Dashboard shows both live boards together.

### Family Link

A parent account can approve the sideload:

1. On the child phone, open the APK. Family Link should prompt for parent approval.
2. Approve the install from the parent device.
3. After install, leave Bluetooth permission allowed so the child can use Dashboard and Lights.
4. Optional: set a Parent PIN in Admin so Admin stays locked.
5. Riding controls, including **Slow Down**, live in Admin.
6. After the first signed GitHub Release is installed, later updates can use the in-app updater. Allow Hoverboard to install unknown apps if Android asks.

If Family Link blocks unknown sources, install once from the parent phone's approval flow rather than disabling supervision.

## In-app updater

On launch, Hoverboard checks the public GitHub Releases API if the last check is older than 6 hours. Admin **Check for updates** forces a check. When a newer `versionName` is available, the app shows a banner and dialog, downloads the APK and matching `.sha256` file from allowlisted HTTPS GitHub hosts, verifies the checksum, package name, newer `versionCode`, and signing certificate, then opens the Android package installer. A missing, malformed, or mismatched checksum fails closed.

The updater needs `INTERNET` and `REQUEST_INSTALL_PACKAGES`. If Android has not allowed installs from Hoverboard, the dialog offers **Allow installs**, which opens the unknown-sources setting for this package.

## Build and test

Requirements: JDK 17+, Android SDK 35.

```bash
./gradlew test lintDebug assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk` and signed with the debug keystore.

Local release signing uses the same environment variables as CI:

- `SIGNING_KEYSTORE_PATH`
- `SIGNING_KEYSTORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

```bash
./gradlew assembleRelease
```

## Auto-release and permanent signing

`.github/workflows/ci.yml` runs on pull requests and pushes to `main`. It uses JDK 17 and the Android SDK, then runs `./gradlew test lintDebug assembleDebug`.

`.github/workflows/release.yml` runs on `v*` tag pushes and `workflow_dispatch`. It sets up JDK 17, accepts the runner Android SDK licenses with `sdkmanager`, installs platform 35 and build-tools 35.0.0, runs `./gradlew test`, builds a signed APK, writes `Hoverboard-<version>.apk.sha256`, and creates or updates the GitHub Release with generated notes.

Release signing requires all four secrets:

- `SIGNING_KEYSTORE_BASE64`
- `SIGNING_KEYSTORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

Never commit a keystore or those secret values. If any secret is missing, the workflow exits non-zero and does not publish a debug-signed APK. When the workflow is triggered by a `v*` tag, the tag version must match `versionName` in `app/build.gradle.kts`.

Use the same release keystore for every tagged build so the in-app updater can install over the previous APK.

```bash
git tag v1.6.0
git push origin v1.6.0
```

Before tagging, update `versionName` / `versionCode`, README, `docs/`, and the release checklist. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Architecture

- `protocol/` — UUIDs, scan matching, stock encryption, mutual auth, command builders, checksums, telemetry, self-check, presets, Slow Down, battery drain estimate, LED scenes
- `ble/` — dual-board scan/connect policy, per-MAC GATT sessions, handshake, reconnect, diagnostics
- `data/` — Keystore passwords and PIN, saved board profiles, per-MAC stats, favourite colours, app preferences
- `debug/` — app event log, crash capture, redaction, and the App + BLE debug report formatter
- `ui/` — Jetpack Compose Material 3 screens for Dashboard, Lights, Admin, scanner, board switcher, and board stats
- `update/` — GitHub Releases check, APK download, and install helper

Connection flow: scan → serialized GATT connect → notify → mutual auth → `CODE=` → `GETDEVID` / units / lights query → live `F1`–`F7` telemetry. A second board repeats that flow on its own session after a short gap.

See [docs/PROTOCOL.md](docs/PROTOCOL.md) for frame layouts, checksums, the `F6` gear decode, and the `AA A3` fault table. See [docs/DEBUG.md](docs/DEBUG.md) for the exported debug file.

## Safety notes

- Default board password is `000000`. This app uses that code to connect and does not offer Admin controls to change the board passcode, Bluetooth hardware name, or lock codes.
- Parent PIN is off until a parent sets one. The PIN only locks Admin on the phone or tablet. Leaving Admin or stopping the app locks Admin again.
- Local board nicknames such as Board 1 and Board 2 stay on the device and are never written to the hoverboard. Existing saved nicknames on a phone are left unchanged.
- Dashboard is read-only for riding. Power, gear, presets, Slow Down, and tuning live in Admin.
- Some `ihvbd01` motor controllers ignore speed, power, and steering limits. Treat those Admin sliders as experimental.
- Max speed can be adjusted in Beginner gear. It sets the board's tilt-back/warning threshold, not a hard brake.
- **Slow Down** immediately queues Beginner gear, max speed 0, power 2, and steering 4 on every connected board, then reports the actual write results.
- Low-battery alert fires once per connection until the reported battery rises above 25% or the board reconnects.
- Battery ride-time is an estimate from observed drain and stops at a 10% reserve. It shows `Est. —` until the board has dropped at least 2% over 2 minutes.
- Debug exports redact Parent PIN values and `CODE=` / `SC+` passcodes. They still include board nicknames and MAC addresses from the phone, so share a log only with someone helping diagnose the app.
