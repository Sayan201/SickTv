## SickTv v2.5.0 / Companion v1.1.0 (Release 2026-12-26)

### Highlights in This Release

#### SickTv Launcher v2.5.0
- **CPU/MEM Tile Hybrid Cache Clear**:
  - **Select (short click)** on the CPU/MEM tile to clear caches and refresh live stats:
    - Attempts real `pm trim-caches 999G` across all apps via a minimal pure-Java local loopback ADB client (`127.0.0.1:5555`) with an owner-only RSA-2048 keypair persisted in app-private storage (zero extra dependencies, first-time TV authorization only).
    - Also clears the launcher's own cache (preserving any downloaded update APK) and calls `killBackgroundProcesses()` on idle non-persistent apps to reclaim RAM.
    - Gracefully falls back to launcher-cache + RAM reclaim when ADB `5555` is closed, declined, or unavailable, reporting exact freed space/RAM via toast.
  - **Hold (long press)** on the CPU/MEM tile to open TV Storage settings (`ACTION_INTERNAL_STORAGE_SETTINGS`).
  - Added D-pad focusability, light/dark pill focus tinting, `1.04×` focus scale animation, RTL/LTR edge handling, and English/Hebrew accessibility strings.

#### SickTv Companion v1.1.0
- Unchanged from `v2.4.0`: NexText-style AGSL liquid glass lower capsule and 562 synced `Gathin23/cleanyourtv` device profiles.

### Downloads (2 Apps)
- **`launcher.apk`**: SickTv Launcher for Android TV (`com.sayan.tvhome`, v2.5.0).
- **`sicktv-companion.apk`**: SickTv Companion app for Android phones (`app.sicktv`, v1.1.0).

---
*Signed with project release key for persistent sideloading and verified updates.*
