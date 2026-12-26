# Hoverboard

Native Android BLE controller for the `ihvbd01` hoverboard. Version **1.5.1** (`versionCode` 12) replaces the stock iHoverboard 1.0.1 app with a local GATT client: no maps, ride tracking, accounts, ads, or ride-upload backend. The app can check public GitHub Releases over HTTPS for updates.

The launcher name is **Hoverboard**. The application id stays `com.ihvbd.controller`, so this build updates in place over earlier sideloaded versions.

[Protocol reference](docs/PROTOCOL.md)

## Screenshots

These images are **simulated UI previews** of earlier compact Compose screens. They are not photographs of a phone or a live board. v1.4.0 keeps the two kid-facing tabs and can show Jack's Board and Charlie's Board at the same time.

<p align="center">
  <img src="docs/screenshots/dashboard.png" alt="Dashboard preview" width="180" />
  <img src="docs/screenshots/lights.png" alt="Lights preview" width="180" />
  <img src="docs/screenshots/admin.png" alt="Admin preview" width="180" />
  <img src="docs/screenshots/board-switcher.png" alt="Board switcher preview" width="180" />
</p>

| Dashboard | Lights | Admin | Board switcher |
| --- | --- | --- | --- |
| Read-only ride display: speed, battery estimate, odometer, trip, session time, top speed | RGB preview, scenes, favourite colours, sliders, light modes | Units, PIN, power, gear, presets, Slow Down, experimental tuning, security, diagnostics | Jack's Board connected, Charlie's Board saved |

## Features

- Two compact kid-facing tabs, Dashboard and Lights, that stay on one phone screen
- Simultaneous connections to Jack's Board and Charlie's Board, each with its own GATT session, telemetry, and high scores
- Boards, Scanner, and Dashboard show live Connecting / Authenticating / Retry states so a second board can join without dropping the first
- Dashboard switches to a dual-board split view when both boards are live
- Lights can target Both boards or one nickname, including synced Rainbow / Police / Festive / Sunset scenes
- Dashboard is a read-only riding display: live speed, battery, remaining-time estimate, odometer, trip, session time, and high scores
- Subtle Admin button on Dashboard, protected by the optional 4-digit Parent PIN
- Saved boards for Jack's and Charlie's hoverboards, with nickname, advertised name, MAC, and per-MAC Keystore password
- Per-board high scores keyed by MAC: top speed, longest ride, total sessions, plus live session time
- Dashboard stats strip that opens a Board Stats sheet with Jack's Board vs Charlie's Board scores and a per-board reset
- Battery remaining-time estimate after a 2% drop over at least 2 minutes, counted down to a 10% reserve
- App-driven LED scenes on Lights: Rainbow, Police, Festive, and Sunset, plus up to 4 saved favourite colours
- Admin holds units, auto-reconnect, Parent PIN, power, gear, Indoor / Balanced / Outdoor presets, Slow Down, and experimental tuning sliders
- BLE notification watchdog waits 8 seconds before dropping a quiet link
- Admin footer shows the installed `Hoverboard vX.Y.Z (versionCode)` string
- Optional 4-digit parent PIN for Admin; Dashboard and Lights stay open
- Low-battery vibration and a dismissible Dashboard banner at 20% or below
- Human-readable `AA A3` self-check rows and decoded telemetry in Admin
- Mutual-auth handshake ported from the stock app, default password `000000`
- Serialized GATT writes, write-type matching, 200 ms control spacing, and F6 confirmation hold
- BLE diagnostics log with copy, save, and export
- GitHub Actions auto-release on `v*` tags, attaching `Hoverboard-<version>.apk`
- In-app updater checks `https://api.github.com/repos/ryanspencercouk/hoverboard/releases/latest` and can download/install a newer APK

## Compared with the stock iHoverboard app

| | Stock iHoverboard 1.0.1 | Hoverboard 1.5.0 |
| --- | --- | --- |
| Network | HTTP backend, accounts, ride upload | HTTPS GitHub Releases check only. Cleartext traffic is disabled |
| Location / maps | GPS ride tracking | No location permission on Android 12+; legacy scan location is capped at API 30 |
| Extra permissions | Camera, microphone, storage, ads / Facebook SDKs | BLE scan/connect, `VIBRATE`, `INTERNET`, and `REQUEST_INSTALL_PACKAGES` for the in-app updater |
| Password storage | App preferences | Per-MAC Android Keystore AES-GCM |
| BLE stack | Stock service wrapper | Serialized GATT queue, CCCD notify, write-type matching |
| UI | Multi-screen stock flow | Two compact kid tabs plus a PIN-gated Admin screen |
| Backup | Typical consumer app defaults | `allowBackup=false` |

## Install

This repository builds a debug APK for sideloading. Tagged GitHub Releases also attach `Hoverboard-<version>.apk`. It is not a Play Store listing.

1. Build or copy `app/build/outputs/apk/debug/app-debug.apk`, or download the APK from the GitHub Release.
2. On the phone, allow installs from the file manager or browser you use to open the APK.
3. Install the APK. If an older `com.ihvbd.controller` build is already present, install over it; do not uninstall first unless you intend to wipe saved boards and Keystore passwords.
4. Grant Nearby devices / Bluetooth permission. Android 11 and older also ask for location because legacy BLE scan requires it.
5. Power the hoverboard, open Hoverboard, and scan. The default board password is `000000`.

### Family Link

A parent account can approve the sideload:

1. On the child phone, open the APK. Family Link should prompt for parent approval.
2. Approve the install from the parent device.
3. After install, leave Bluetooth permission allowed so the child can use Dashboard and Lights.
4. Optional: set a Parent PIN in Admin so Admin stays locked.
5. Riding controls, including **Slow Down**, live in Admin.

If Family Link blocks unknown sources, install once from the parent phone's approval flow rather than disabling supervision.

## Build and test

Requirements: JDK 17+, Android SDK 35.

```bash
./gradlew test
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk` and signed with the debug keystore.

## Auto-release

`.github/workflows/release.yml` runs on `v*` tag pushes and `workflow_dispatch`. It sets up JDK 17, accepts the runner Android SDK licenses with `sdkmanager`, installs platform 35 and build-tools 35.0.0, runs `./gradlew test`, builds an APK, renames it to `Hoverboard-<version>.apk`, and creates or updates the GitHub Release with generated notes.

If `SIGNING_KEYSTORE_BASE64` is set, the workflow decodes that keystore and runs `./gradlew assembleRelease` with:

- `SIGNING_KEYSTORE_BASE64`
- `SIGNING_KEYSTORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

Never commit a keystore or those secret values. If the secrets are empty, the workflow falls back to `./gradlew assembleDebug`.

```bash
git tag v1.5.0
git push origin v1.5.0
```

## Architecture

- `protocol/` — UUIDs, scan matching, stock encryption, mutual auth, command builders, checksums, telemetry, self-check, presets, Slow Down, battery drain estimate, LED scenes
- `ble/` — scan, GATT queue, handshake, reconnect, diagnostics export
- `data/` — Keystore passwords and PIN, saved board profiles, per-MAC stats, favourite colours, app preferences
- `ui/` — Jetpack Compose Material 3 screens for Dashboard, Lights, Admin, scanner, board switcher, and board stats
- `update/` — GitHub Releases check, APK download, and install helper

Connection flow: scan → GATT connect → notify → mutual auth → `CODE=` → `GETDEVID` / units / lights query → live `F1`–`F7` telemetry.

See [docs/PROTOCOL.md](docs/PROTOCOL.md) for frame layouts, checksums, the `F6` gear decode, and the `AA A3` fault table.

## Safety notes

- Default board password is `000000`. Change it in Admin if the board is shared.
- Parent PIN is off until a parent sets one.
- Dashboard is read-only for riding. Power, gear, presets, Slow Down, and tuning live in Admin.
- Some `ihvbd01` motor controllers ignore speed, power, and steering limits. Treat those Admin sliders as experimental.
- Max speed can be adjusted in Beginner gear. It sets the board's tilt-back/warning threshold, not a hard brake.
- **Slow Down** immediately queues Beginner gear, max speed 0, power 2, and steering 4.
- Low-battery alert fires once per connection until the reported battery rises above 25% or the board reconnects.
- Battery ride-time is an estimate from observed drain and stops at a 10% reserve. It shows `Est. —` until the board has dropped at least 2% over 2 minutes.
