**简体中文** | [English](README_EN.md)

📖 **使用指南**：[简体中文版](docs/USER_GUIDE_zh.md)

# notPipeWatch

> notPipe 的手表版。界面按"顶栏页码 + 药丸分页 + 深色圆角卡片 + 表冠滚动"这套手表范式重新实现，业务层沿用 notPipe 的 YouTube / Invidious / Piped / Yt2009 取流能力。

[![Version](https://img.shields.io/badge/version-0.11.0dev-512BD4)]()
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0.html)
[![Made with AI](https://img.shields.io/badge/made%20with-AI-FF6B6B)](docs/AI_DISCLOSURE.md)
[![Platform](https://img.shields.io/badge/platform-Android%204.0%2B-brightgreen)]()

---

## ⚠️ AI 生成声明

> **本项目由 AI 辅助生成。**
>
> - **AI 深度参与部分**：把 notPipe 的业务树整包迁移到新工程、按手表范式重写界面层（`WatchActivity` / `WatchClockView` / `WatchPrefs` / `WatchUi` / `WatchTabStrip` / `WatchList` 与全部布局资源）、以及本套文档。
> - **开发者负责部分**：方向决策、真机测试与验收、Bug 定位、发布决策。
>
> 详细边界与踩到的坑见 [docs/AI_DISCLOSURE.md](docs/AI_DISCLOSURE.md)。

---

## 📦 版本与来源

当前版本：**v0.11.0dev**，完整历史见 [CHANGELOG.md](CHANGELOG.md)。

| 部分 | 来源 | 许可 |
| --- | --- | --- |
| 业务层（取流、播放、缓存、五个页面的业务逻辑） | [gohoski/notPipe](https://github.com/gohoski/notPipe) | WTFPL v2 |
| JSON 解析（`cc.nnproject.json`，源码内联） | Arman Jussupgaliyev | MIT（见 `LICENSE-NNJSON`） |
| 界面层（基类、时钟、表冠、主题、布局、图标） | 本工程自行实现 | GPL-3.0（随整体分发） |
| 播放器 `player/` | [styisme/notPipePlayer](https://github.com/styisme/notPipePlayer)，移植自 BiliClient 的 `PlayerActivity` 与 ijkplayer | GPL-3.0 |
| 圆屏判定、圆屏留白与滚轮滚动；播放器的圆屏留白、胶囊底与轻震（`compileOnly`） | [styisme/wear-uikit](https://github.com/styisme/wear-uikit)（`com.github.styisme:wear-uikit:v1.7.1`） | MIT |

> **界面层范式来自 [哔哩终端 BiliClient](https://github.com/huanli233/BiliClient)**（GPL-3.0）：顶栏页码 + 表盘时钟、点顶栏返回、右上角菜单、圆屏内缩、表冠滚动这些交互形态照它在手表上的观感做，界面层代码为本工程自行编写。
>
> **但播放器 `player/` 是 BiliClient 播放器的直接移植**（`PlayerActivity` + `ijkplayer-java` + 三个 ijk 原生库 + 裁剪后的 `activity_player.xml`），因此**整个应用按 GPL-3.0 分发**（v0.11.0dev 起，此前为 MIT）。来源与边界详见 [docs/ATTRIBUTION.md](docs/ATTRIBUTION.md)。

谨以致谢 huanli233（哔哩终端作者）。

---

## ✨ 核心特性

### ⌚ 小屏上必须处理好的四件事
- **顶栏页码 + 表盘时钟**：左侧返回箭头与页码，右侧自绘小时钟（`WatchClockView`，半分钟刷新），五个页面统一 `<include>` 同一份 `view_top`。
- **顶栏分工**：内页整条顶栏可点＝返回（小屏上比找箭头好按），菜单键与表冠主键（KEYCODE 285）同样生效；**主页例外**——左边那枚返回箭头已去掉，整条顶栏点开就是菜单，"退出应用"收在菜单最后一项。
- **应用内 DPI 缩放**：`attachBaseContext` 里重建带 `densityDpi` 的 Context，绕过 Android 11+ 的系统限制，设置页给 默认 / 160 / 200 / 240 / 280 五档。
- **数字按语言显示**：中文用「万 / 亿」（`14999 → 1.5万`），英文等仍用 K / M / B；手动切语言后立即跟着变。
- **右上角菜单**：主页不铺常驻 Tab，右上角一个按钮（或直接点顶栏）弹出 首页 / 订阅 / 我的 / 搜索 / 离线缓存 / 设置 / 退出，当前页高亮。
- **视频详情三页**：照哔哩终端的做法拆成 简介 / 评论 / 相关 三页，顶部分页条切换，滚轮只管当前那页的滚动；简介页放封面、标题、UP 主、播放量与点赞/收藏/分享/画质入口。
- **播放区只当封面用**：视频页不再内联播放，播放区只显示封面，**点一下直接进全屏播放页**；退出时带回进度，下次接着放。
- **离线缓存**：视频页菜单「缓存到本地」把整条视频下到应用私有目录（`files/offline/`，与播放缓存分开，不会被「清理缓存」顺手删掉），主页菜单「离线缓存」列出来、点开即放，长按删单条、菜单删全部，底部显示条数与总占用。
- **听视频**：视频页菜单「听视频」，播放页只要声音——不出画面、不阻止熄屏，持一把部分唤醒锁保证熄屏后继续解码，屏幕上换成大字时间与标题。
- **代理**：设置页填服务器与端口、勾上开关，接口请求、封面图、视频流全部先走这个 HTTP 代理（HTTPS 由 Java 与 ffmpeg 各自 CONNECT 打隧道）；改完下一次请求就生效。
- **播放器设置**（移植自哔哩终端「设置 → 播放器」）：解码方式（硬解 / 软解）、显示方式（自动 / Texture / Surface）、音频 OpenSL ES、默认听视频、熄屏继续播放、循环播放、长按倍速、视频可缩放、缩放时可移动——写在播放器库自己的 `watchplayer` 偏好里，下次打开视频生效。
- **界面语言可切换**：设置页第一项在「跟随系统 / 简体中文 / 繁體中文 / English / Español / Русский」之间选，选中即重建页面；跟随系统时交回系统资源匹配。
- **播放页也吃同一套观感**：`player/` 以 `compileOnly` 依赖 `wear-uikit`，圆屏留白改走 `UikitUi.applyRoundPadding`（宿主没带库时自动退回旧的 3% 算法）、顶栏与底部控制条套 `UikitUi.getPillBackground` 胶囊底、表冠拨动给一次 `HAPTIC_LIGHT` 轻震；**界面缩放的档位随 `PlayerUi.setDensityDpi()` 传进播放器**，在 `attachBaseContext` 里重建 Context，设置页调 160/200/240/280 时播放页一起变。
- **设置照哔哩终端拆成层级**：一级只列条目（右侧带当前值），点进去才是「外观与语言 / 播放器 / 取流与实例 / 代理」四个子页；选项用 UI 库的全屏选择器，输入用全屏输入页。
- **浮层与控件统一走 UI 库**：顶栏菜单是 `UikitBottomSheet` 底部弹层、分页条是 `UikitTabView`、加载态是 `UikitLoadingView`、单选是 `UikitCompatRadioButton`、提示是 `UikitToast`、确认框是 `UikitUi.showConfirm`。
- **圆屏优化交给 UI 库**：圆屏判定走 `wear-uikit` 的 `WearHardwareUtils.isRoundScreen`（手动设定 → `WindowInsets.isRound` → 宽高比兜底），留白走 `UikitUi.applyRoundPadding`（圆屏左右 24dp / 方屏 12dp，下巴留白再 +32dp）；设置里的圆屏开关会同步成库的 `SHAPE_ROUND` 与下巴留白。
- **滚轮效果**：列表滚动时离中线越远越小越淡（1.0→0.75、1.0→0.3，与库 `UikitUi.applyWheelEffect` 同一组常量）；表冠每格一次轻震（`WearHardwareUtils.HAPTIC_LIGHT`，50ms 节流）；视频页的纵向滚动直接挂库的 `bindRotaryEncoder`。
- **页面百分比留白**：在库给的基准之上再叠加，默认 0 即纯用库的数值。

### 🎨 三个自写的手表件
- **`WatchUi`**：dp 换算、圆屏判定（偏好开关 + 宽高比 0.95~1.05）、列表内边距（圆屏 12dp / 方屏 6dp）、卡片背景与配色取用。
- **`WatchTabStrip`**：药丸分页条替代原生 `TabWidget`，选中态填强调色 `#FBFB87`，文字走深色。
- **`WatchList`**：`ListView` + 表冠（监听 `SOURCE_ROTARY_ENCODER`，倍率读偏好，默认 3×），按行高做阻尼滚动。

### ▶️ 播放器独立成库
- 播放页（`PlayerActivity`，ijkplayer 内核）已抽到独立仓库 **[styisme/notPipePlayer](https://github.com/styisme/notPipePlayer)**（GPL-3.0，`minSdk 14`，移植自哔哩终端的播放器）。
- 能力：传 URL 直接起播、退出回传进度、表冠 ±5 秒、单击显隐 / 双击暂停 / 左右拖动 seek / 长按 2×、倍速 0.5×~2×（API 23+）、沉浸式全屏；另支持「听视频」模式（`EXTRA_AUDIO_ONLY`，只出声、允许熄屏、部分唤醒锁）。
- 主工程用 `implementation project(':player')` 引用（源码内联在 `player/` 与上游仓库一致），因链接 GPL 代码，主工程整体按 GPL-3.0 分发。

### 🎬 notPipe 的能力原样保留
- **多后端取流**：Invidious、Piped、Yt2009、TypeType、YtApiLegacy，实例列表可远程更新。
- **播放与缓存**：`VideoCache` / `VideoStorage` / `VideoContentProvider` 照搬；实际播放交给上面的独立播放库。用户主动缓存的离线副本另走 `OfflineCache`（`files/offline/` + `index.json`）。
- **频道、搜索、订阅、历史**：首页分页与 `ChannelActivity` 的业务逻辑未改。

---

## 📱 快速上手

下载：

- GitHub Release：<https://github.com/styisme/notPipeWatch/releases>
- HiWear 资源页：<https://bbs.hiwear.net/resources/3794/>

步骤：

1. 侧载 release APK（约 1.1MB）或 debug APK（约 3.3MB，可断点）。
2. 首次启动进设置页填实例地址（Invidious / Piped / Yt2009 任一可用实例），或直接走默认公共实例。
3. 主界面药丸分页切换 首页 / 搜索 / 订阅 / 历史；拨表冠或滑动滚动列表。
4. 设置页可调：界面语言、界面缩放、横向边距、表冠灵敏度、圆屏模式。
5. 播放页手势：单击显隐控件、双击暂停、左右拖动跳转、长按 2×、表冠前后 5 秒。

详细步骤与排障见 [docs/USER_GUIDE_zh.md](docs/USER_GUIDE_zh.md)。

---

## 🛠️ 自行编译

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug        # 或 :app:assembleRelease
```

- **Gradle 8.10.2 + AGP 8.7.3 + JDK 17**，compileSdk 33 / minSdk 14 / targetSdk 26。
- **只有一个外部依赖**：`androidx.appcompat:appcompat:1.6.1`。JSON、表冠、时钟、卡片全部自带实现，没有 material、没有 Kotlin、没有 Gson。
- JDK 17 若报 `PKIX path building failed`，加 `JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts"`。

---

## 🚧 架构局限性与风险提示（极度重要）

1. **尚未真机验证**：构建环境无 `/dev/kvm`，模拟器起不来。当前只通过资源链接、Java 编译、`aapt2 dump badging`、五页面 `findViewById` 与布局 id 的静态核对。
2. **release 包未做功能回归**：release 开了 R8 压缩与资源收缩（约 1.1MB），debug 约 3.3MB。若 release 异常而 debug 正常，请优先用 debug 包定位混淆问题。
3. **公共实例随时会挂**：取流依赖第三方 Invidious / Piped / Yt2009 实例，实例失效不是本 App 能修的，请在设置页换实例。
4. **包名与官方冲突**：`applicationId` 仍是 `io.github.gohoski.notpipe`，不能与官方 notPipe 互相覆盖安装，装之前请先卸载官方版。
5. **v0.6.0dev → v0.6.1dev 会重置设置**：偏好文件从 `bili_terminal` 改名为 `notpipe_watch`，旧设置不会迁移，重新调一次即可。

---

## 📄 许可

[GNU GPL v3.0](LICENSE)：播放器移植自哔哩终端 BiliClient（GPL-3.0），链接它的整体必须按 GPL 分发。业务层来自 notPipe（WTFPL v2），JSON 来自 `cc.nnproject.json`（MIT，保留 `LICENSE-NNJSON`）。二次分发请保留 [docs/ATTRIBUTION.md](docs/ATTRIBUTION.md) 中的署名与致谢。
