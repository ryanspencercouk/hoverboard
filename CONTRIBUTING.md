# Contributing

Hoverboard is a sideloaded Android BLE controller. Keep changes small, tested, and documented.

## Build

```bash
./gradlew test lintDebug assembleDebug
```

## Documentation on every release

Documentation is kept updated on every release. Before tagging `vX.Y.Z`, update:

- `README.md` version, features, install notes, and safety notes
- `docs/PROTOCOL.md` if the BLE handshake, commands, or telemetry decode changed
- `docs/DEBUG.md` if the debug export contents changed
- PIN, updater, Slow Down, reconnect, and high-score guarantees if those behaviours changed
- `.github/RELEASE_CHECKLIST.md`
- Screenshot captions in README if the UI changed

Do not commit real board MAC addresses, Parent PINs, keystores, or personal info.

## Release checklist

Follow [.github/RELEASE_CHECKLIST.md](.github/RELEASE_CHECKLIST.md) for version bumps, docs, tests, signing, and tags.
