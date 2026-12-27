# Release checklist

Documentation is kept updated on every release.

- [ ] `versionName` and `versionCode` bumped in `app/build.gradle.kts`
- [ ] `README.md` matches every shipped feature in this version
- [ ] `docs/PROTOCOL.md` matches the current BLE behaviour
- [ ] `docs/DEBUG.md` matches the current debug export
- [ ] Screenshot captions still describe the current UI
- [ ] `./gradlew test lintDebug assembleDebug` pass
- [ ] No keystore, Parent PIN, real MAC, or personal info committed
- [ ] Tag `vX.Y.Z` matches `versionName` and points at the release commit on `main`
- [ ] All four signing secrets are present; the release workflow fails closed if any is missing
- [ ] GitHub Release attaches `Hoverboard-X.Y.Z.apk` and `Hoverboard-X.Y.Z.apk.sha256`
- [ ] The APK is signed with the permanent release keystore
- [ ] In-app updater can fetch the `.sha256` asset and reject a mismatched APK
- [ ] Slow Down, Parent PIN lock-on-exit, and dual-board reconnect still match README
