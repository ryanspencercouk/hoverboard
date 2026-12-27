# ihvbd01 BLE protocol

Technical reference for the Hoverboard controller talking to an `ihvbd01` board. The implementation lives in `app/src/main/java/com/ihvbd/controller/protocol/` and `ble/`.

Default board password: `000000`.

Hoverboard does not expose Admin actions that write a new board password, Bluetooth hardware name, or lock code. The app also does not ship command builders for `SN+`, `SC+`, or lock-password frames. Those protocol commands remain documented here for reference only. Local nicknames and the Parent PIN never go over BLE.

## Dual-board sessions

The app can keep two independent GATT sessions at once, one per MAC. `DualConnectPolicy` allows at most two active sessions (`CONNECTING`, `AUTHENTICATING`, `RECONNECTING`, or `CONNECTED`). Connections are serialized: scanning pauses during `connectGatt`, duplicate connects to a busy MAC are ignored, and the controller waits 400 ms before starting the next board. Dashboard, Boards, and Scanner show Connecting / Authenticating / Retry while a session is coming up so the first board stays live.

Each session has its own telemetry, diagnostics buffer, reconnect attempts, and high scores. Lights can target both sessions or one nickname.

Writes on a session are serialized so gear, preset, unit, light, and Slow Down sequences cannot interleave. GATT write completions use per-operation deferred results with timeouts. Disconnect, error, timeout, and session teardown always close the GATT handle. Auto-reconnect uses bounded exponential backoff with jitter, and a manual disconnect cancels the active reconnect job.

Admin **Export Debug Log** records scanner state, the per-board session table, and interleaved App + BLE events. See [DEBUG.md](DEBUG.md).

## GATT

| Role | UUID |
| --- | --- |
| Service | `bb0cc0f0-efc4-11ed-a05b-0002a5d5c51b` |
| Write | `bb0cc0f1-efc4-11ed-a05b-0002a5d5c51b` |
| Notify | `bb0cc0f4-efc4-11ed-a05b-0002a5d5c51b` |
| CCCD | `00002902-0000-1000-8000-00805f9b34fb` |

Enable notifications by writing `ENABLE_NOTIFICATION_VALUE` to the notify characteristic CCCD.

Writes are serialized. The write type follows the characteristic properties: `PROPERTY_WRITE` (`0x08`) uses `WRITE_TYPE_DEFAULT`; otherwise `WRITE_TYPE_NO_RESPONSE`. Control frames that must land in order are spaced by 200 ms. After a gear, speed, power, or steering command, the UI holds the requested value until an `F6` frame confirms it, or until the hold window expires.

## Scan filter

The app scans with `ScanFilter.setServiceUuid(SERVICE)`. Some boards advertise the service UUID in reverse byte order inside the raw scan record:

```
1B C5 D5 A5 02 00 5B A0 ED 11 C4 EF F0 C0 0C BB
```

`ScanMatcher` accepts a device when any of these match:

1. Parsed service UUID list contains the forward UUID
2. Raw advertisement hex contains `1BC5D5A502005BA0ED11C4EFF0C00CBB`
3. Raw advertisement hex contains the forward UUID without hyphens

A "show all devices" fallback disables the filter.

## Connection handshake

1. Connect GATT, discover services, request MTU, request high connection priority.
2. Enable notify + CCCD.
3. Mutual authentication, unless skipped in Admin diagnostics.
4. Password authentication with `CODE=`.
5. `GETDEVID`, `+UNIT=?`, `+PRGB=?`.
6. Mark the link connected and remember the board profile.

If notifications stop for 8 seconds after the first packet, the client drops the link and may auto-reconnect saved boards.

## Mutual authentication

Port of the stock `BleEncryption` / `BleMutualAuthentication` challenge-response. The stock app does not hard-fail later steps if this handshake is incomplete, but boards that require it still expect the same messages.

ASCII commands and replies:

| Direction | Message | Meaning |
| --- | --- | --- |
| App → board | `+VER?` | Start handshake |
| Board → app | `+VER=...` | Version reply; app then sends `+PM?` if it still needs a challenge |
| App → board | `+PM?` | Request board nonce |
| Board → app | `+PM>` + 12 hex chars | 6-byte nonce. Full notification length is 16 |
| App → board | `+PM<` + 8 hex chars | Encrypted response |
| Board → app | `+PM=OK` or `+PM>OK` | Board accepted the app |
| Board → app | `+PM=NK` | Board rejected the app |
| App → board | `+PA<` + 6 raw bytes | App challenge. Bytes are 0–255, not necessarily printable |
| Board → app | `+PA>` + 8 hex chars | Board hash of the challenge |

`BleEncryption.encryptionStringOfValue` takes 12 hex characters and returns 8 lowercase hex characters. Known vectors:

| Nonce | Hash |
| --- | --- |
| `000000000000` | `c000f238` |
| `FFFFFFFFFFFF` | `30000c38` |
| `0123456789AB` | `c08878f4` |
| `AABBCCDDEEFF` | `3246e4a2` |
| `1234567890AB` | `d38261fe` |
| `DEADBEEFCAFE` | `e1d253a8` |
| `010203040506` | `cc02fc06` |
| `FEDCBA987654` | `3c8886f4` |
| `A1B2C3D4E5F6` | `2c42fca6` |
| `0F1E2D3C4B5A` | `b846a4e6` |

The `+PA<` payload is hashed by parsing the first 12 characters as hex pairs, matching the stock app.

## Password authentication

```
CODE=000000
```

The board replies `CODE_OK` or `CODE_NG`. The default code is `000000`. After a successful login the password is stored per MAC with Android Keystore AES-GCM. Three rejected attempts clear the stored password and disconnect.

## ASCII commands

| Command | Purpose |
| --- | --- |
| `CODE=<password>` | Board password |
| `GETDEVID` | Request model / device id |
| `+UNIT=?` | Query units |
| `+UNIT=0` / `+UNIT=1` | km / miles. Follow with the binary unit frame |
| `SN+<name>` | Rename advertised Bluetooth name. Documented only; the app does not send this |
| `SC+<password>` | Change board password. Documented only; the app does not send this |
| `+PRGB=?` | Query lights |
| `+PRGB=AE` | Lights off |
| `+PRGB=<mode><tt><colour>` | Set lights |

Light modes: `A4` Solid, `A2` Random, `A3` Strobe, `A9` Music, `AE` Off. `tt` is `00`–`99`. Colour is six hex digits. The ihvbd01 default sends BGR order; Admin can switch to RGB.

App-driven scenes keep the board in Solid mode and rewrite colour on a timer: Rainbow every 600 ms (`+PRGB=A405...`), Police every 450 ms, Festive red/green alternate, Sunset warm orange/purple cycle. A manual colour, swatch, board light mode, or disconnect stops the scene loop.

Useful ASCII notifications:

| Prefix | Meaning |
| --- | --- |
| `+UNIT=0` / `+UNIT=1` | Units |
| `MODE` + digit | Gear hint |
| `HLGT=0/1` | Headlight |
| `+LOCK=0/1` | Lock state |
| `+CRZE=0/1` | Cruise |
| `+SPLT=0/1` | Speed limit |
| model text containing `ihvbd01` | Board model |

## Binary frames

Most control and telemetry frames are:

```
AA <payload...> <checksum> BB
```

Two checksum families are used.

### Zero-bit-count checksum

Used by standby, tuning, gear, and self-check frames. Count the `0` bits in the payload bytes between `AA` and the checksum. Example: payload `0F 01` has checksum `0B`, so standby-on is `AA 0F 01 0B BB`.

| Action | Frame |
| --- | --- |
| Standby on | `AA0F010BBB` |
| Standby off | `AA0F000CBB` |
| Power intensity `n` (`0`–`6`) | `AA 5F <n> <zero-bits> BB` |
| Steering `n` (`0`–`10`) | `AA 7F <n> <zero-bits> BB` |
| Max speed seekbar `n` (`0`–`9`) | `AA 6F <n+6> <zero-bits> BB` |
| Self-check start | `AA8F010ABB` |
| Self-check stop | `AA8F000BBB` |

Max speed seekbar `0` is 6 km/h; seekbar `9` is 15 km/h. The board accepts `AA 6F` max-speed writes in Beginner gear as well as Sport. Max speed is the tilt-back/warning threshold, not a hard brake.

Gear changes send three frames, 200 ms apart:

| Direction | Sequence |
| --- | --- |
| Beginner → Sport | `AA5F0608BB`, `AA7F0907BB`, `AA6F0F06BB` |
| Sport → Beginner | `AA5F0608BB`, `AA7F0607BB`, `AA6F0F06BB` |

Riding presets reuse the same builders:

| Preset | Gear | Max speed | Power | Steering |
| --- | --- | --- | --- | --- |
| Indoor | Beginner | 0 (6 km/h) | 2 | 4 |
| Balanced | Sport | 4 (10 km/h) | 4 | 8 |
| Outdoor | Sport | 9 (15 km/h) | 6 | 9 |

If the current gear already matches, the preset skips the gear sequence and only sends power, steering, and max speed.

Admin **Slow Down** uses the Indoor targets: Beginner gear, max speed 0, power 2, steering 4. It holds those values the same way a preset does. When two boards are connected, Slow Down writes to both sessions and waits for each result before reporting success or a partial failure.

### XOR checksum

Used by unit and lock-password frames. XOR every byte from `AA` up to but not including the checksum.

| Action | Frame |
| --- | --- |
| Units km | `AA190600B5BB` |
| Units miles | `AA190601B4BB` |
| Enter lock password | `AA 16 0B <6 ASCII chars> <xor> BB`. Documented only; the app does not send this |
| Change lock password | `AA 17 11 <old 6> <new 6> <xor> BB`. Documented only; the app does not send this |

## Telemetry frames

Standard telemetry notifications are 6-byte frames: `AA <type> <b2> <b3> <checksum> BB`.

| Type | Decode |
| --- | --- |
| `F1` | Battery = `min(b2, 100)`, speed raw = `b3 / 10` km/h |
| `F2` | Odometer raw = `((b2 << 8) \| b3) / 10` km |
| `F3` | Trip raw = `((b2 << 8) \| b3) / 10` km |
| `F6` | Gear, power, steering, max speed |
| `F7` | Power state from low nibble of `b3`: `1` on, `2` standby |

Display units multiply speed and distance by `0.62` when the UI is in mph / miles.

### F6 decode

Live hardware example: `AA F6 06 A7 0B BB`

- Power = low nibble of `b2` → `6`
- Gear comes from the **high nibble of `b3`**, not the low nibble of `b2`
  - high nibble `< 8` → Beginner
  - high nibble `>= 8` → Sport
- Steering = high nibble of `b3`, clamped to `1`–`10` → `10`
- Max speed seekbar = low nibble of `b3` minus `1`, clamped to `0`–`9` → `6`

`0xA7` high nibble is `0xA` = 10, so this frame is Sport, power 6, steering 10, max speed 6.

Using the low nibble of `b2` for gear is wrong: that nibble is power (`0`–`6`) and would always look like Beginner.

### Extra frames

Boards may also emit other 6-byte types, including `F4`, `F5`, `FA`, and `C0`. The controller stores `b2`, `b3`, and the 16-bit value `(b2 << 8) | b3`. Admin labels these as extra / unverified board sensors and does not invent units.

## Self-check (`AA A3`)

Start with `AA8F010ABB`, stop with `AA8F000BBB`. Result frames are 10 bytes:

```
AA A3 .. b3 .. .. b6 .. .. BB
```

Build a 9-bit fault string:

```
binary(b3)[1:8] + binary(b6)[6:8]
```

Each bit maps to one component. `'1'` is Fault, `'0'` is OK.

| Bit | Component |
| --- | --- |
| 0 | Brake |
| 1 | Hall sensor |
| 2 | Controller |
| 3 | Motor phase |
| 4 | Battery |
| 5 | Accelerator |
| 6 | Communication |
| 7 | Battery temp protection |
| 8 | Battery temp alert |

Example: `b3 = 0x40` (`01000000`) sets bit 0, so Brake is Fault and the other eight components are OK.

## Notification parsing

A single notify packet may mix ASCII and binary. The parser walks the buffer and treats the bytes between frames as UTF-8 text.

Known inbound frames are parsed by length, not by scanning for the first `0xBB`:

- `AA Fx` telemetry and `AA C0` extra frames are 6 bytes and must end with `0xBB` at index 5. Payload bytes such as speed `18.7` (`b3 = 0xBB`) or an odometer/trip low byte of `0xBB` stay inside the frame.
- `AA A3` self-check frames are 10 bytes and must end with `0xBB` at index 9, even when a payload byte is `0xBB`.
- Unknown or variable frames still fall back to delimiter scanning.

Truncated or malformed frames are kept as binary leftovers and are not applied over the last confirmed telemetry. Inbound checksum enforcement is intentionally deferred until real hardware packet captures confirm the board checksum algorithm, so valid frames are not dropped.
