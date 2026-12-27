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
- [ ] All signing secrets and verified RELEASE_SIGNER_SHA256 repository variable are configured; signed APK signer/package/version verified
- [ ] Release includes companion APK SHA-256 checksum
- [ ] Required PR CI checks pass; protect main and release tags in repository settings
- [ ] Verify upgrade compatibility against prior supported signed installs
