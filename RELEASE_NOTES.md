## SickTv v2.4.0 / Companion v1.1.0 (Release 2026-12-26)

### Highlights in This Release

#### SickTv Companion v1.1.0
- **NexText-Style AGSL Liquid Glass Lower Capsule**:
  - Real pixel-level Snell's Law edge refraction via AGSL `RuntimeShader` (`Android 13+ / API 33+`) over the live scrolling screen backdrop, with sub-pixel 4-tap anti-aliasing, 12-tap golden-angle disc frost, and double-band specular bevel.
  - Popping 3D crystal glass slab indicator that refracts and demagnifies the lower capsule beneath it during press, drag, and tab switches.
  - Frame-accurate jelly deformation physics, single-pop spring response, continuous bidirectional drag scrubbing, and haptic feedback.
  - Matching circular crystal liquid glass TV Remote button with subtle neon crimson icon accent.
  - Zero extra dependencies: native `RenderEffect` blur fallback on Android 12 (`API 31–32`) and frosted translucent crystal fallback on Android 8–11 (`API 26–30`).
- **Expanded TV Support (562 Devices)**:
  - Synced debloat and device profiles from `Gathin23/cleanyourtv` (`d91ee8b08864e39164218bc880ddebe323ac41c1`), up from 481 to **562 supported Android TV, Google TV, and Fire TV models** (**81 new** devices added and **136 existing** profiles refreshed while preserving safety `keep` lists).
  - Updated `tools/sync_companion_devices.py` with `--commit` and `--refresh-ids` flags for repeatable upstream syncs.

#### SickTv Launcher v2.4.0
- Version bump aligned with the `v2.4.0` stable release alongside the refreshed device catalog.

### Downloads (2 Apps)
- **`launcher.apk`**: SickTv Launcher for Android TV (`com.sayan.tvhome`, v2.4.0).
- **`sicktv-companion.apk`**: SickTv Companion app for Android phones (`app.sicktv`, v1.1.0).

---
*Signed with project release key for persistent sideloading and verified updates.*
