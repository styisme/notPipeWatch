[简体中文](README.md) | **English**

📖 **User guide**: currently Chinese only — [docs/USER_GUIDE_zh.md](docs/USER_GUIDE_zh.md)

# notPipeWatch

> The watch edition of notPipe. The UI is re-implemented for small round screens (top bar with page name and clock, pill tabs, dark rounded cards, rotary-crown scrolling); the data layer is notPipe's YouTube / Invidious / Piped / Yt2009 stack.

[![Version](https://img.shields.io/badge/version-0.11.0dev-512BD4)]()
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0.html)
[![Made with AI](https://img.shields.io/badge/made%20with-AI-FF6B6B)](docs/AI_DISCLOSURE.md)
[![Platform](https://img.shields.io/badge/platform-Android%204.0%2B-brightgreen)]()

---

## ⚠️ AI disclosure

> **This project is AI-assisted.** The package migration, the whole watch UI layer (`WatchActivity`, `WatchClockView`, `WatchPrefs`, `WatchUi`, `WatchTabStrip`, `WatchList` and all layouts/resources) and this documentation were written with an LLM. Direction, device testing and release decisions are human.

Details: [docs/AI_DISCLOSURE.md](docs/AI_DISCLOSURE.md).

---

## 📦 Version and provenance

Current version: **v0.11.0dev**. History: [CHANGELOG.md](CHANGELOG.md).

| Part | Source | License |
| --- | --- | --- |
| Business layer (streaming, playback, cache, the logic behind all five screens) | [gohoski/notPipe](https://github.com/gohoski/notPipe) | WTFPL v2 |
| JSON parser (`cc.nnproject.json`, inlined source) | Arman Jussupgaliyev | MIT (`LICENSE-NNJSON`) |
| UI layer (base activity, clock, crown, theme, layouts, icons) | Written for this project | GPL-3.0 (as part of the whole) |
| Player `player/` | [styisme/notPipePlayer](https://github.com/styisme/notPipePlayer), ported from BiliClient's `PlayerActivity` + ijkplayer | GPL-3.0 |
| Round-screen detection/insets and wheel scrolling | [styisme/wear-uikit](https://github.com/styisme/wear-uikit) (`com.github.styisme:wear-uikit:v1.7.1`) | MIT |

> **The UI paradigm is inspired by [BiliClient / 哔哩终端](https://github.com/huanli233/BiliClient)** (GPL-3.0): top-bar page name with a clock, tap-to-exit bar, round-screen insets, crown scrolling. **No BiliClient source code, layout or resource is included.** v0.6.0dev did reuse its code (hence GPL-3.0 at the time); v0.6.1dev rewrote and removed all of it. See [docs/ATTRIBUTION.md](docs/ATTRIBUTION.md).

With gratitude to huanli233, author of BiliClient.

---

## ✨ What you get

- **Top bar**: back chevron, page name, and a self-drawn clock (`WatchClockView`); the whole bar is tappable to exit. Menu key and crown-press (KEYCODE 285) also exit.
- **Locale-aware counts**: Chinese renders 万 / 亿 (`14999 → 1.5万`); other locales keep K / M / B. Follows the in-app language switch immediately.
- **Top-right menu**: the home page keeps no permanent tab bar; one button opens Home / Subscriptions / You / Search / Settings with the current page highlighted.
- **Playback area is just a cover**: the video page no longer plays inline — it shows the thumbnail only, and a tap opens the full-screen player. The exit position is handed back so the next tap resumes.
- **Offline cache**: *Save offline* in the video menu downloads the whole clip into a private `files/offline/` folder, kept apart from the playback cache so *Clear cache* cannot wipe it. *Offline cache* in the home menu lists them, tap to play, long-press to delete one, menu to delete all.
- **Listen only**: *Listen only (audio)* opens the player without the picture, lets the screen turn off and holds a partial wake lock so audio keeps decoding. The screen shows a large elapsed time and the title.
- **Proxy**: set the server and port in Settings and flip the switch; API calls, thumbnails and video streams all go through that HTTP proxy (HTTPS tunnels via CONNECT on both the Java and ffmpeg sides). Takes effect on the next request.
- **Player settings** (ported from BiliClient → Settings → Player): decoding (hardware / software), video surface (auto / Texture / Surface), OpenSL ES audio, audio-only by default, keep playing with the screen off, loop, long-press 3×, pinch to scale, move while scaled. Stored in the player library's own `watchplayer` preferences and applied to the next video.
- **Selectable UI language**: follow the system, or lock Simplified/Traditional Chinese, English, Spanish or Russian from the first row in Settings — the page rebuilds instantly. Automatic mode hands locale matching back to the system.
- **In-app DPI scaling** via `attachBaseContext` (five steps in settings).
- **Round-screen handling comes from wear-uikit**: detection via `WearHardwareUtils.isRoundScreen` (manual override → `WindowInsets.isRound` → aspect ratio), insets via `UikitUi.applyRoundPadding` (24dp sides when round, 12dp when square, +32dp chin when enabled).
- **Wheel scrolling**: list items scale to 0.75 and fade to 0.3 away from the vertical centre (same constants as `UikitUi.applyWheelEffect`), with a light haptic per crown notch (`HAPTIC_LIGHT`, throttled to 50 ms); the video page uses `bindRotaryEncoder` directly.
- **Three watch widgets**: `WatchUi` (dp, round detection, list insets), `WatchTabStrip` (pill tabs), `WatchList` (`ListView` + rotary crown, step from preferences).
- **All of notPipe's streaming backends and playback stack kept intact** — Invidious, Piped, Yt2009, TypeType, `VideoActivity`, `VideoCache`, `VideoContentProvider`.

---

## 🛠️ Build

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
```

Gradle 8.10.2 + AGP 8.7.3 + JDK 17, compileSdk 33 / minSdk 14 / targetSdk 26. **Single external dependency**: `androidx.appcompat:appcompat:1.6.1` — no material, no Kotlin, no Gson.

---

## 🚧 Limitations

1. **Not yet verified on a device.** No `/dev/kvm` on the build machine, so no emulator. Only resource linking, Java compilation, `aapt2 dump badging` and static id checks were done.
2. **release is untested** (R8 on, ~1.1MB) while debug is ~3.3MB — use debug to triage if release misbehaves.
3. **Third-party instances may be down**; switch instances in settings.
4. **Same applicationId as upstream notPipe** — uninstall the official build first.
5. **Settings reset between v0.6.0dev and v0.6.1dev**: the preference file was renamed from `bili_terminal` to `notpipe_watch`.

---

## 📄 License

GNU GPL v3.0 — the player is ported from BiliClient (GPL-3.0), so everything linking it ships under GPL.
