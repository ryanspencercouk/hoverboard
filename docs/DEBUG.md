# App + BLE debug log export

Hoverboard 1.6.0 can export a single plain-text triage file from Admin, even when no board is connected.

## How to export

1. Open Admin. If a Parent PIN is set, unlock Admin first.
2. Tap **Export Debug Log**, or use Copy / Save / Share in the diagnostics card.
3. The file name is `hoverboard-debug-YYYYMMDD-HHMMSS.txt`.
4. Share uses Android `FileProvider` and the system share sheet. Save uses the Storage Access Framework.
5. Shared debug files are written under `cache/exports/`. Downloaded updater APKs stay under `cache/updates/`.

## What the file contains

### App & Device Snapshot

- `versionName`, `versionCode`, build type, package name
- Signing certificate SHA-256 fingerprint
- Export timestamp in UTC and local time
- Android version / SDK, manufacturer, and model
- Runtime permission states for `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `ACCESS_FINE_LOCATION`, `REQUEST_INSTALL_PACKAGES`, and notifications
- Bluetooth adapter state
- Location services enabled state

### App State & Updater Diagnostics

- Active screen (Dashboard, Lights, or Admin)
- Units and other local settings
- Parent PIN enabled flag. The PIN value is never written
- Saved boards: local nickname, MAC, advertised name, link state, and auto-connect flag
- Updater last check timestamp, latest fetched version, last error, and current status

### Previous Crash Report

A lightweight `UncaughtExceptionHandler` writes the last crash summary and stack trace to the app files directory, then delegates to the default handler. The next export includes that report when one exists.

### BLE Integration Diagnostics

- Scanner state, filters, and discovered devices with RSSI
- Per-board session table: connection state, reconnect attempts, GATT status, MTU, discovered service/characteristic UUIDs, queue depth, last telemetry age, and last telemetry values

### Event logs

- Timestamped app events: Connect, Disconnect, Connect All, Check for updates, screen/tab changes, updater download/install, and caught exceptions
- Interleaved App + BLE events, up to 2,000 entries: scan start/stop/results/errors, `connectGatt`, `onConnectionStateChange`, `onServicesDiscovered`, CCCD writes, auth steps, raw TX/RX frames (hex + ASCII), queue timeouts, telemetry decode errors, and disconnects

## Privacy

- Parent PIN values are never logged in plaintext
- `CODE=` and `SC+` board passcodes are redacted
- Do not commit exported logs, real MAC addresses, or personal nicknames into this repository
