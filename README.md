<div align="center">

<img src="docs/banner.png" alt="SickTv - Clean, ad-free Android TV and Google TV launcher and wireless ADB debloater" width="100%" />

# SickTv for Android TV & Google TV

**Ad-free, lightweight custom launcher and wireless ADB debloater for Android TV, Google TV, and Fire TV — remove bloatware and install a clean home screen straight from your Android phone, no PC or root required.**

[![Latest Release](https://img.shields.io/github/v/release/Sayan201/SickTv?style=flat-square&color=ff4d57)](https://github.com/Sayan201/SickTv/releases/latest)
[![Supported TVs](https://img.shields.io/badge/supported%20TVs-562%20models-1f6feb?style=flat-square)](examples/README.md)
[![Downloads](https://img.shields.io/github/downloads/Sayan201/SickTv/total?style=flat-square&color=2ea043)](https://github.com/Sayan201/SickTv/releases)
[![Android 8+](https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square)](https://github.com/Sayan201/SickTv/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-grey?style=flat-square)](LICENSE)

[**Download APKs**](https://github.com/Sayan201/SickTv/releases/latest) · [**Supported TVs (562)**](examples/README.md) · [**How to Debloat**](#how-to-debloat-android-tv--google-tv-without-a-pc) · [**Troubleshooting**](docs/TROUBLESHOOTING.md) · [**FAQ**](#frequently-asked-questions-faq)

</div>

---

SickTv replaces ad-heavy stock TV home screens with a fast, minimal, liquid-glass Android TV launcher (`com.sayan.tvhome`) and pairs it with **SickTv Companion** (`app.sicktv`), a phone app that discovers your TV over Wi-Fi, safely disables bloatware and telemetry using reversible `pm disable-user` commands, and manages launchers over wireless ADB.

## Before vs After

![Side-by-side comparison of cluttered stock Android TV home screen versus clean ad-free SickTv launcher](docs/stock-vs-new-side.jpg)

## Key Features

### SickTv Launcher (`com.sayan.tvhome`) — for Android TV & Google TV
- **Clean, ad-free home screen:** Zero sponsored rows, banners, or recommendation clutter — just your apps in a customizable 3-to-6-column dock with smooth D-pad focus and long-press move/App Info menu.
- **Bing Daily Wallpaper Engine:** Automatically loads Bing's daily photo with adaptive light/dark pill contrast and bundled offline fallback photos ([wallpaper credits](docs/wallpaper-sources.md)).
- **Live weather, greeting, and clock:** Celsius weather bar using approximate location or IP geolocation via Open-Meteo.
- **Interactive CPU & Memory tile with Hybrid Clear Cache:** Shows live CPU and RAM usage beside Inputs. Select it to clear caches (runs `pm trim-caches 999G` over local loopback ADB `127.0.0.1:5555` when enabled, clears launcher cache, and reclaims idle background RAM) or long-press to open TV Storage settings.
- **Liquid-glass top controls:** Acrylic dropdown menus for TV **Inputs** (HDMI/AV/tuner), **Wi-Fi** networks, and **Settings** (System Settings, Launcher Settings, and GitHub update check with notification badge).
- **Ambient screensaver & standby mode:** Configurable idle timer (3, 5, 10, 15 min, or Never) with yesterday's Bing photo and a soft-scrim clock using `DreamService` metadata and `FLAG_KEEP_SCREEN_ON`.

| Clean Home Screen | TV Inputs Menu | Ambient Clock Screensaver |
| :---: | :---: | :---: |
| ![SickTv Launcher clean home screen with daily wallpaper, weather bar, CPU/RAM tile, and custom app dock](docs/new-home.jpg) | ![SickTv liquid-glass TV Inputs dropdown showing HDMI and AV sources](docs/inputs-menu.jpg) | ![SickTv ambient clock screensaver over Bing daily photo](docs/clock-screensaver.png) |

### SickTv Companion (`app.sicktv`) — for Android Phones
- **No PC, no root, no command line:** Automatically discovers Android TV and Google TV devices on your local Wi-Fi and connects via wireless ADB (pairing supported on Android 11+).
- **1-tap reversible debloating:** Disables manufacturer bloatware, telemetry, ACR tracking, and background junk safely for user `0` using curated profiles covering **562 TV models**.
- **Built-in Launcher Manager:** Install and switch between **SickTv Launcher**, CleanYourTv, Projectivy Launcher, FLauncher, AT4K Launcher, and Monet Launcher — or tap **Restore Stock Home** to revert at any time.
- **Unified Apps, Files & Tweaks workspace:** Sideload APKs, browse/manage running and built-in TV apps, transfer files, clear all TV app caches, and control your TV with the built-in remote.
- **AGSL Liquid Glass UI:** Refractive crystal lower navigation capsule with velocity jelly physics and selectable wallpapers (Cosmic Nebula, Zangetsu Obsidian, Deep Aurora).

## Supported Smart TVs & Streaming Devices (562 Models)

Curated, community-tested debloat profiles synced from [Gathin23/cleanyourtv](https://github.com/Gathin23/cleanyourtv) are available in [**examples/**](examples/README.md) and loaded automatically by SickTv Companion:

- **Google & NVIDIA:** Chromecast with Google TV (4K & HD), Google TV Streamer 4K, NVIDIA Shield TV & Shield TV Pro, onn. 4K Streaming Box
- **Major TV Brands:** Sony Bravia, TCL, Xiaomi / Redmi (Mi TV & Mi Box S), Hisense, Philips, Samsung/Tizen-free Android TV OEMs, Haier, Skyworth / Coocaa, Toshiba, Sharp, JVC, Acer, Thomson, BenQ, CHiQ, Metz, OnePlus, Realme
- **Amazon Fire TV** *(debloat only — Fire OS locks Home):* Fire TV Stick 4K / 4K Max / Lite / 3rd Gen and Fire TV Omni / 4K smart TVs
- **Projectors & Streaming Boxes:** Anker Nebula, XGIMI, Epson, Formovie, Dangbei, Wanbo, Homatics, Mecool, RockTek, Formuler

Don't see your exact model? Browse the full index in [examples/README.md](examples/README.md) — SickTv also matches profiles by manufacturer so you can review and safely customize packages manually.

## How to Debloat Android TV & Google TV Without a PC

1. Connect your **Android phone** and your **TV** to the same Wi-Fi network.
2. On the TV, open **Settings → System → About**, tap **Build** 7 times to unlock Developer options, then enable **Network Debugging** (or **Wireless Debugging** on Android 11+).
3. Download and install **`sicktv-companion.apk`** on your phone from [GitHub Releases](https://github.com/Sayan201/SickTv/releases/latest).
4. Open **SickTv**, select your discovered TV (enter the pairing code if prompted on Android 11+), and review the curated debloat list for your model to disable unwanted bloatware.
5. Open the **Launcher** tab and tap **SickTv Launcher** to install and set it as your default home screen (or tap **Restore Stock Home** whenever you want to return to the factory launcher).
6. Turn off Network/Wireless Debugging when you finish setup (unless you want the launcher's CPU/MEM tile to run local `pm trim-caches` on port `5555`).

## Downloads (GitHub Releases)

Every release tag automatically builds, signs, and publishes two official APKs on [GitHub Releases](https://github.com/Sayan201/SickTv/releases/latest):

| File | App | Package ID | Target |
| :--- | :--- | :--- | :--- |
| **`launcher.apk`** | SickTv Launcher | `com.sayan.tvhome` | Android TV & Google TV (Android 8.0+) |
| **`sicktv-companion.apk`** | SickTv Companion | `app.sicktv` | Android phones (Android 8.0+) |

## Frequently Asked Questions (FAQ)

### How do I remove ads and bloatware from Android TV or Google TV without a PC?
Install `sicktv-companion.apk` on your Android phone, connect it to your TV over local Wi-Fi using wireless ADB, pick your TV's curated debloat profile (562 models supported), and optionally install SickTv Launcher to replace the ad-supported home screen.

### Is debloating with SickTv safe and reversible?
Yes. SickTv uses Android's `pm disable-user --user 0` command instead of uninstalling system apps. Every disabled app stays intact and can be re-enabled at any time from SickTv Companion or via `tools/recovery.py`.

### Can I restore my stock Android TV launcher later?
Yes. Open SickTv Companion, go to the **Launcher** tab, and tap **Restore Stock Home** to re-enable your TV's factory launcher and switch back.

### Does SickTv work on Amazon Fire TV Sticks?
Debloating works across Fire OS 6, 7, and 8 devices (telemetry, ads, shopping, ACR, and preloaded bloatware). Fire OS prevents replacing the default Home launcher, so Fire TV profiles are debloat-only.

### How does the CPU/MEM tile Clear All Cache feature work?
Clicking the CPU/MEM tile attempts to run `pm trim-caches 999G` across all apps via local loopback ADB (`127.0.0.1:5555`) when TCP ADB is enabled and authorized once. If port `5555` is closed or declined, it gracefully falls back to clearing the launcher's own cache and reclaiming idle background RAM. Holding (long-pressing) the tile opens TV Storage settings.

### Does SickTv require root access?
No. Neither SickTv Launcher nor SickTv Companion requires root access.

## Repository Structure & Docs

| Path | Description |
| :--- | :--- |
| [launcher/](launcher/) | SickTv Launcher Android TV app source (`com.sayan.tvhome`) |
| [launcher/companion/](launcher/companion/) | SickTv Companion mobile app source (`app.sicktv`) and JSON device catalog |
| [examples/](examples/README.md) | 562 curated TV and streaming box debloat profiles |
| [tools/](tools/) | ADB utilities, recovery helper, and upstream device sync script |
| [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md) | Common Android TV, Google TV, and Fire TV fixes |
| [docs/REMOTE.md](docs/REMOTE.md) | Remote button mapping and navigation notes |
| [docs/app-library.md](docs/app-library.md) | App library guide |
| [docs/wallpaper-sources.md](docs/wallpaper-sources.md) | Bing Daily Wallpaper and offline photo credits |
| [RELEASE_NOTES.md](RELEASE_NOTES.md) | Latest release changelog |

## Privacy & Security

SickTv contains no ads, no analytics, no private Wi-Fi credentials, and no bundled signing keys. Debloat lists are transparent plain text files under [examples/](examples/). Once setup is complete, disable Network/Wireless Debugging in your TV's Developer options and revoke any authorizations you no longer need. See [SECURITY.md](SECURITY.md) to report vulnerabilities.

## Credits & License

SickTv builds upon [CleanYourTV by Gathin23](https://github.com/Gathin23/cleanyourtv) (MIT License) and expands it with a customizable universal Android TV / Google TV launcher and the SickTv Companion mobile app. See [LICENSE](LICENSE) and [CONTRIBUTING.md](CONTRIBUTING.md).
