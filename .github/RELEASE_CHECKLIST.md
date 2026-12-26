# Release checklist

Documentation is kept updated on every release.

- [ ] `versionName` and `versionCode` bumped in `app/build.gradle.kts`
- [ ] `README.md` matches every shipped feature in this version
- [ ] `docs/PROTOCOL.md` matches the current BLE behaviour
- [ ] `docs/DEBUG.md` matches the current debug export
- [ ] Screenshot captions still describe the current UI
- [ ] `./gradlew test` and `./gradlew assembleDebug` pass
- [ ] No keystore, Parent PIN, real MAC, or personal info committed
- [ ] Tag `vX.Y.Z` points at the release commit on `main`
- [ ] GitHub Release attaches `Hoverboard-X.Y.Z.apk`
- [ ] If signing secrets are configured, the APK is signed with the permanent release keystore
