# Changelog

本文件记录版本更新历史，格式基于 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.0.0/)，版本号遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

> **关于溯源**：界面按哔哩终端（BiliClient）那套手表范式自行实现；**播放器 `player/` 自 v0.11.0dev 起改为 BiliClient 播放器的直接移植**（GPL-3.0），因此整个应用按 GPL-3.0 分发。业务来自 notPipe（WTFPL）的取流，JSON 来自 `cc.nnproject.json`（MIT）。版本号从 `v0.6.0dev` 起算——接续 notPipe 官方 `0.5.0dev` 之后的改动，`dev` 表示尚未真机验收。

## [0.17.1dev] - 2026-12-20

### Fixed
- **一打开就闪退**：`0.17.0dev` 把布局里的加载圈直接写成了 `org.uikit.UikitLoadingView`，而这个类只有 `(Context)` 一个构造，`LayoutInflater` 找不到 `(Context, AttributeSet)` 会抛 `InflateException`，主页布局一膨胀就崩。新增 `WatchLoading`（继承它并补上两参/三参构造）作为布局用的壳，四个页面的加载圈改用它。
- **加崩溃日志**：`NotPipe` 装了未捕获异常兜底，堆栈写到 `files/last_crash.txt`（含版本、SDK、机型），闪退后取这个文件就能定位；不吞异常、不改崩溃行为。
- **release 包补 uikit 的混淆白名单**：布局里的 uikit 控件是反射按类名创建的，`-keep class org.uikit.**` 缺了会在混淆后被裁掉，表现同样是进页面即崩。

### Notes
- 版本 `0.17.0dev` → `0.17.1dev`，`versionCode 1700` → `1701`（只修崩溃，不动功能与设置项）。

## [0.17.0dev] - 2026-12-20

### Changed
- **设置页照哔哩终端改成"一级菜单 + 子页"**：原来把语言、缩放、播放器、代理、实例、缓存二十多项塞在同一根滚动条里，手表上要滚很久才找得到。现在一级只列六项（外观与语言 / 播放器 / 取流与实例 / 代理 / 账号 / 清理缓存 / 关于），每项右侧直接显示当前值；点进去是子页。
  - **外观与语言**（`AppearanceSettingsActivity`）：界面语言、界面缩放、横向留白、表冠灵敏度、圆屏模式。
  - **播放器**（`PlayerSettingsActivity`）：解码方式、显示方式、OpenSL ES、默认听视频、熄屏继续、循环、长按 3×、可缩放、缩放时可移动，分「画面与解码 / 音频 / 手势」三组。
  - **取流与实例**（`StreamSettingsActivity`）：画质、流式播放、外置播放器、转码、异步初始化、全屏横屏、短视频过滤与阈值、实例更新与五个后端的实例清单。
  - **代理**（`ProxySettingsActivity`）：开关 + 服务器 + 端口，改完即生效。
  - 选项不再用 Spinner，改走 UI 库的全屏选择器（`UikitPickerActivity`）；输入项走 `UikitFullInputActivity`。
- **全站浮层换成 UI 库**：顶栏菜单由自绘浮层（`WatchMenuView`）改为 `UikitBottomSheet` 底部弹层，条目是 `UikitListItem`；所有调用点签名不变。
- **分页条换成 UI 库**：`WatchTabStrip` 内部委托 `UikitTabView`（视频页三页、频道页两页自动跟着变），选中态、触感与动画跟设置页一致。
- **加载态换成 UI 库**：主页、视频页、频道页、登录页里的 `ProgressBar` 全部换成 `UikitLoadingView`。
- **提示统一走 `UikitToast`**：五个页面的 53 处 `Toast.makeText(...).show()` 全部换成本工程的 `toast(...)`。
- **确认框换成 `UikitUi.showConfirm`**：离线缓存删除单条/全部、清理视频缓存。
- **登录页单选换成 `UikitCompatRadioButton`**。

### Added
- `WatchActivity` 新增 `toast(CharSequence)` / `toast(int)` / `haptic()` 三个便捷方法。
- 新增 29 条设置文案，五套资源（默认 / 简中 / 繁中 / 西 / 俄）齐全。

### Notes
- 版本 `0.16.0dev` → `0.17.0dev`，`versionCode 1600` → `1700`。
- 仍未做真机验证；设置项与旧版一一对应，只是换了入口与控件，保存逻辑没动。

## [0.16.0dev] - 2026-12-20

### Added
- **视频详情页改三页分布**（对齐哔哩终端的 `VideoInfoActivity`）：简介 / 评论 / 相关三页并列，顶部分页条切换，只有当前页可见、也只有当前页吃滚轮。
  - 简介页：封面（点一下进全屏播放）+ 标题、UP 主、播放量、点赞 / 踩 / 收藏 / 分享 / 画质入口 + 播放状态。
  - 评论页与相关页单独滚动，翻页时才触发对应加载，不再塞进同一个滚动容器里抢高度。
- **菜单加"退出应用"**：主页菜单末项，点它 `finishAffinity()` 后 `moveTaskToBack()`。
- **播放器接入界面缩放**：新增 `PlayerUi.setDensityDpi()` 通道，主工程在拉起播放页（含离线播放）前把当前 `densityDpi` 档位传过去，播放器在 `attachBaseContext` 里重建 Context；设置页改 160/200/240/280 时播放页同步变化。
- **播放器接入 UI 库**：`player/` 以 `compileOnly` 依赖 `com.github.styisme:wear-uikit:v1.7.1`——圆屏留白改用 `UikitUi.applyRoundPadding`（缺库时退回旧 3% 算法）、顶栏与底部控制条套 `UikitUi.getPillBackground` 胶囊底、表冠拨动加 `HAPTIC_LIGHT` 轻震。
- 所有页面加 `UikitUi.applyEntryAnimation` 进场动画。

### Changed
- **主页顶栏不再兼"退出本页"**：去掉页码左侧的返回箭头，整条顶栏点击直接弹菜单（原来点哪都退出，容易误触）；内页行为不变。
- 播放器库升到 `notPipePlayer v0.4.0`。

### Notes
- 版本 `0.15.0dev` → `0.16.0dev`，`versionCode 1500` → `1600`。
- 仍未做真机验证；三页切换首次进入会各自加载一次。

## [0.12.0dev] - 2026-12-20

### Fixed
- **点播放报"无法播放该视频"**：ijk 这条路解不开时以前直接报错退出，现在会自动切到系统解码（`MediaPlayer`）接着放，不再一点就死。
  - ijk 现在会带 `User-Agent`（缺 UA 时多数 CDN 直接 403），`Referer` 只在目标是 B 站域名时才加（以前对所有地址都塞 `bilibili.com` 的 Referer）。
  - `analyzeduration` 从 100 提到 300，弱网/长描述流的探测更稳。
  - 连 `setDataSource` 都失败时也直接走系统解码，不让用户干等。
  - 两条内核共用同一套控制层（进度、倍速、循环、表冠、手势都不变），倍速在系统解码下走 API 23+ 的 `PlaybackParams`，低版本提示不支持。
- 报错信息带上 `what/extra` 与出错阶段（例如 `ijk 1/-10000`、`sys setDataSource`），并统一打到 logcat 的 `WatchPlayer` 标签，方便定位。

### Notes
- 版本 `0.11.1dev` → `0.12.0dev`，`versionCode 16` → `17`。
- 仍未做真机验证；若两条内核都失败，屏幕上会显示具体代码，请按 `WatchPlayer` 标签抓 logcat。

## [0.11.1dev] - 2026-12-20

### Changed
- **应用图标扁平化**：去掉原来红胶囊上的渐变与投影，改为纯色填充 + 粗体无衬线字（`not` 白色、`Pipe` 放在扁平红胶囊里）。
- **图标补齐多密度**：原来只有一张 96×96 放在 `drawable/`（等同 mdpi），高密度屏上被放大糊掉；现按 `drawable-mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi` 输出 48/72/96/144/192 五档，均从 1024px 母图 LANCZOS 缩出。

### Notes
- 版本 `0.11.0dev` → `0.11.1dev`，`versionCode 15` → `16`。纯图标改动，不动播放器与业务逻辑。

## [0.11.0dev] - 2026-12-20

### Changed
- **播放器换成哔哩终端移植版**（`player/` 完全重做，同源仓库 [styisme/notPipePlayer](https://github.com/styisme/notPipePlayer) v0.2.0）：
  - 内核从 `VideoView` / `MediaPlayer` 换成 **ijkplayer**：内置 `ijkplayer-java` 与 `libijkplayer.so` / `libijkffmpeg.so` / `libijksdl.so`（`armeabi-v7a`），沿用哔哩终端的整套 ijk 参数（`mediacodec`、`framedrop 4`、`start-on-prepared`、`soundtouch`、`reconnect`、15MB 缓冲等）。
  - `PlayerActivity` 按哔哩终端的 `PlayerActivity` 改写：surface/texture 双通道（`SDK < 26` 用 `TextureView`）、`changeVideoSize` 保留等比与**圆屏内接矩形**两套算法、双指缩放 1×–5× 与拖移（带边界钳制）、双击复位/播放暂停、长按临时 3×、250ms 进度定时器、`secondaryProgress` 缓冲显示。
  - 控制层改为 XML（`watch_player.xml`，由哔哩终端的 `activity_player.xml` 裁剪），含进度条、时间码、播放暂停、倍速面板（0.5×–3.0× 八档）、循环开关、音量提示；表冠仍为 ±5 秒。
  - 删除旧的自行实现 `PlayerControls` / `PlaybackSpeed`。

### Changed（许可）
- **LICENSE 由 MIT 改为 GNU GPL v3.0**。`player/` 是 GPL 代码的直接移植，链接它的应用必须整体按 GPL 分发；`README` / `NOTICE` / `docs/ATTRIBUTION.md` 已同步重写，逐项列出 BiliClient 的来源与取用范围。

### Notes
- 原生库只有 `armeabi-v7a`（哔哩终端仓库本身也只带这一套），纯 64 位设备无法运行；需要时得自己补编译 ijk。
- 版本 `0.10.1dev` → `0.11.0dev`，`versionCode 14` → `15`。
- 本版仍未在真机上验证播放（构建环境无 KVM，模拟器起不来）。

## [0.10.1dev] - 2026-12-19

### Changed
- **圆屏优化改为接手表 UI 库**（[styisme/wear-uikit](https://github.com/styisme/wear-uikit)，`com.github.styisme:wear-uikit:v1.7.1`，MIT）：
  - 圆屏判定走 `WearHardwareUtils.isRoundScreen`：应用内开关 → 库的手动设定（`UikitConfig.SHAPE_ROUND/SQUARE`）→ 系统 `WindowInsets.isRound`（API 28+）→ 宽高比兜底。比原来只看 `screenWidthDp/screenHeightDp` 稳，方屏 1:1 也不再误判。
  - 整页留白走 `UikitUi.applyRoundPadding`：圆屏左右各 24dp、方屏 12dp，开启下巴留白再给底部 32dp；原来那套"圆屏底部 +3% 屏高"的硬编码已删除。
  - 设置里的「圆屏适配」开关同时写应用偏好与 `UikitConfig`（`setScreenShape` / `setChinPaddingEnabled`），改完重进页面生效。
  - 列表横向留白归零：整页内缩已由库统一给，避免 24dp + 12dp 叠成 36dp。

### Added
- **滚轮滚动效果**（`ui/watch/WatchWheel`）：列表滚到中线处 1.0 缩放 / 不透明，滚出半屏衰减到 0.75 / 0.3，常量与库的 `UikitUi.applyWheelEffect` 一致；方屏与 `isLowPerf` 时自动关掉变形。
- 表冠每格一次轻震（`WearHardwareUtils.HAPTIC_LIGHT`，50ms 节流），与库的 `bindRotaryEncoder` 手感对齐。
- 视频页纵向滚动接库的 `WearHardwareUtils.bindRotaryEncoder`（120px/格 + 轻震），表冠在详情页也能滚动。

### Notes
- 新增依赖 `android.permission.VIBRATE`（由库的清单合入），用于表冠触感。
- 版本 `0.10.0dev` → `0.10.1dev`，`versionCode 13` → `14`。

## [0.10.0dev] - 2026-12-19

### Fixed
- **播放器放不了视频**：`0.8.0dev` 里把自绘控制层叠在页面内的 `VideoView` 上，实机上既起不来播、也没有可见的播放入口。这一版不再在视频页内联播放，播放整体交给独立的全屏播放页，绕开原来那套与 `video_frame` / `applyOpenCoreLayoutFix` / 全屏切换相互耦合的代码。

### Added
- **播放器独立成库**：新建仓库 **[styisme/notPipePlayer](https://github.com/styisme/notPipePlayer)**（MIT），只放播放页部分——
  - `PlayerActivity`：传 URL 直接起播，退出把当前进度放进结果回传；表冠转动 ±5 秒，返回 / 菜单 / 表冠主键（KEYCODE 285）退出。
  - `PlayerControls`：进度条 + 时间码、播放暂停、0.5×/0.75×/1×/1.25×/1.5×/2× 倍速、左上角关闭；单击显隐控制条（播放中 3.5 秒自动隐藏）、双击播放暂停、左右拖动 ±120 秒、长按临时 2×。
  - `PlayerIcons` 用 `Path` 现画图标，兼容 `minSdk 14`；`PlaybackSpeed` 把 API 23 的 `PlaybackParams` 隔离在独立类，避免低版本校验期 `VerifyError`。
  - 零依赖（只用 framework），五语种字符串。
- **视频页播放区只留封面**：`video_frame` 里的 `VideoView`、旧播放键、加载层全部收起，整块区域（封面 / 标题行 / 右上角全屏键）点了就走「解析 → 全屏播放」；返回后进度记在 `playerResumePosition`，下次点封面接着放。

### Changed
- 删除 `watch/player/WatchPlayerBar`（约 500 行，已由独立库取代），`VideoActivity` 移除了对应的表冠、生命周期与全屏回调。
- `settings.gradle` 增加 `include ':player'`，`app/build.gradle` 增加 `implementation project(':player')`；源码内联在 `player/`，与 notPipePlayer 仓库同源。
- 版本 `0.9.0dev` → `0.10.0dev`（新增功能升 MINOR），`versionCode 12` → `13`。

## [0.9.0dev] - 2026-12-19

### Added
- **数字本地化转换器**（`util/NumberText` + `util/NumberTextCore`）：同一份数值按当前界面语言输出当地写法，中文不再出现 `14K` 这种英文单位。
  - 中文：10000 起换成「万」，10^8 起换成「亿」，一位小数四舍五入——`14999 → 1.5万`、`123456789 → 1.2亿`；繁体自动用「萬 / 億」；9999.96 万会进位成「1亿」，不会出现「10000万」。
  - 其它语言：沿用原来的 K / M / B（俄语 тыс. / млн / млрд）。
  - 语言取自当前资源的 `Configuration`，应用内手动切语言后立刻跟着变（不读系统默认语言）。
  - 反向解析同一套单位：`1.4万`、`12K`、`1,234` 都能还原成数字。
- 全部计数显示改走这个出口：列表播放量、视频页的点赞/订阅/播放量、频道页订阅数、简介与频道弹窗，原先 `NumberFormat` 直接拼的地方也统一了。

### Changed
- 版本 `0.8.0dev` → `0.9.0dev`（新增功能升 MINOR），`versionCode 11` → `12`。

## [0.8.0dev] - 2026-12-19

### Added
- **自绘播放器控制层**（`watch/player/WatchPlayerBar`）：进度条、播放/暂停、倍速 0.5×/0.75×/1×/1.25×/1.5×/2×、全屏按钮、时间码，全部自己画，顶掉系统 `MediaController`（那个在手表上又大又点不准）。手势与表冠：
  - 单击画面显隐控制条（播放中 3.5 秒自动隐藏）；
  - 双击播放 / 暂停；
  - 左右拖动按屏幕宽度映射成 ±120 秒快进快退，松手才真 seek；
  - 长按临时 2×，松手恢复；
  - 表冠一格 ±5 秒。
- **主页右上角菜单**（`watch/WatchMenuView` + `WatchActivity.bindMenu()`）：主功能收进顶栏菜单，项为 首页 / 订阅 / 我的 / 搜索 / 设置，当前页高亮；菜单为半透明遮罩 + 圆角卡片，点空白关闭。

### Removed
- **主页的药丸分页条**：改为菜单后不再常驻一排 Tab（视频页的「相关 / 评论」仍用它）。
- **哔哩终端播放器里的 B 站专有部分不移植**：弹幕、投币、收藏/三连、分 P 列表、字幕烧录在 YouTube 侧没有对应接口，一行都没搬；画质切换保留，因为 Invidious 确实返回多档 itag。

### Changed
- 版本 `0.7.0dev` → `0.8.0dev`（新增功能升 MINOR），`versionCode 10` → `11`。

## [0.7.0dev] - 2026-12-19

### Added
- **界面语言：自动选择 + 手动选择**：新增 `watch/WatchLocale`，走 `AppCompatDelegate.setApplicationLocales`——API 33+ 用系统 per-app language，低版本由 appcompat 以同一套机制回退，minSdk 14 同样生效。
  - 设置页第一项为「跟随系统 / 简体中文 / 繁體中文 / English / Español / Русский」，选中即写入 `notpipe_watch` 的 `language` 键，`NotPipe` 启动时套回去（老系统不记忆 per-app 语言，必须自己存），改完页面自动重建、无需重启。
  - 「跟随系统」为默认值，等价于清空 per-app 语言，交回系统资源匹配（`zh-HK` 一类按系统规则落到 `zh-rTW` / `zh-rCN`）。
  - 选 English 时回落到默认资源包（默认包即英文），不额外维护 `values-en`。

### Fixed
- **默认资源包里的中文残留**：`watch_ui_*` 与 `video` 先前只写进了默认包且是中文，英文环境下会显示中文标签；本版默认包改回英文，并把 15 个词条补齐到 `zh-rCN` / `zh-rTW` / `es` / `ru` 四套翻译。

### Changed
- 版本 `0.6.1dev` → `0.7.0dev`（新增功能按语义化升 MINOR），`versionCode 9` → `10`。

## [0.6.1dev] - 2026-12-19

### Changed
- **许可改为 MIT，界面层改为独立实现**：v0.6.0dev 直接复用了哔哩终端（GPL-3.0）的 `BaseActivity`、主题/样式、10 个 drawable 与顶栏结构，导致整个工程只能按 GPL-3.0 发布。本版把这些文件全部删除并重写：
  - 新增 `watch/WatchActivity`（密度缩放、留白、顶栏、按键退出、圆屏排布拆成独立方法）、`watch/WatchClockView`（自绘 `Canvas` 时钟，半分钟刷新）、`watch/WatchPrefs`（类型化偏好封装，键名 `density` / `padding_x_percent` / `padding_y_percent` / `crown_step` / `round_screen`）。
  - 主题改为自写 `Theme.NotPipeWatch`，父级 `Theme.AppCompat.NoActionBar`。
  - 返回箭头改为自绘矢量 `ic_watch_back`；删除 10 个与哔哩终端逐字节相同的 drawable。
  - 已比对：本工程 868 个文件与哔哩终端**零字节级重复**；长代码行比对只剩 `onCreate(Bundle)`、`findViewById(...)` 一类通用写法。
- **去掉 material 依赖**：工程里没有任何 Material 组件，主题也不再依赖 `Theme.MaterialComponents`，现在唯一外部依赖是 `appcompat 1.6.1`。release 体积从 1.9MB 降到 1.1MB，debug 从 9.0MB 降到 3.3MB。
- **偏好文件名** `bili_terminal` → `notpipe_watch`。升级后设置会重置一次。

### Fixed
- **`isDestroyed()` 重写引起的退出判断冗余**：新基类里改用 `super.isDestroyed()` 做早退，避免对已销毁页面重复 `finish()`。

### Notes
- 仓库历史已重写为单条初始提交，v0.6.0dev 的提交与二进制从 GitHub 与 HiWear 一并撤下，当前 main 与全部 release 资产均为独立实现。
- 仍未真机验证（构建机无 `/dev/kvm`）。

## [0.6.0dev] - 2026-12-19

### Added
- **以哔哩终端为底座的新工程**：新建 `notPipeWatch`，业务代码整包迁入 `io.github.gohoski.notpipe`，底座代码落 `com.RobinNotBad.BiliClient`（`BaseActivity`、`TextClock`、`RotaryScrollView`、`SharedPreferencesUtil`）。
- **`view_top` 顶栏**：复刻 `activity_base.xml` 的 top 区（`@id/top`、`@id/pageName`、`TextClock`），五个页面统一 `<include>`，替换掉原先的 `WatchTopBar`。
- **三个手表件**：`WatchUi`（dp / 圆屏判定 / 列表留边 / 卡片背景）、`WatchTabStrip`（药丸分页）、`WatchList`（ListView + 表冠，读 `ui_rotatory_scroll`，默认 3×）。
- **设置页改为哔哩终端偏好项**：界面缩放（`density`）、横向边距（`paddingH/V_percent`）、表冠灵敏度（`ui_rotatory_scroll` / `ui_rotatory_enable`）、圆屏模式（`player_ui_round`），偏好文件 `bili_terminal`。
- **哔哩终端视觉资产**：`Theme.BiliClient`、`CardStyle` / `ButtonStyle` / `EditTextStyle` / `SwitchCompatStyle`、`arrow_back` 等图标、`#CC262626` 6dp 圆角卡片与 `#EBE0E2` 文字。

### Fixed
- **`accent` 色值位长错误**：写成 `#FFFBFB8787`（10 位），aapt2 报 `invalid color`，且错误行号指到 appcompat / core 的 `values.xml`，极易误判成依赖冲突。改为 `#FFFBFB87` / `#E6FBFB87`。
- **`biliclient_styles.xml` 里的非法文本行**：`#设置默认字体大小…` 这句裸注释混进了 `<style>`，已清掉。
- **缺失资源**：补 `dimen/linearlayout_divider`（`drawable/empty.xml` 依赖）、`string/video`（manifest 依赖），删掉与 `do_not_translate.xml` 重复的 `string/app_name`。
- **`cc.nnproject.json` 未随迁**：业务层 JSON 解析全挂，补拷 `cc/nnproject` 源码树（7 个类）。
- **`R` 包名残留**：`WatchUi` / `WatchTabStrip` 仍 `import com.RobinNotBad.BiliClient.R`，改为 `io.github.gohoski.notpipe.R`。
- **`onRetainNonConfigurationInstance` 编译失败**：activity 1.6+ 已把它改 final，`MainActivity` / `LoginActivity` 改用 `onRetainCustomNonConfigurationInstance()`，读取端 `getLastNonConfigurationInstance()` 不变。
- **AGP 8 默认关闭 `BuildConfig`**：`HttpClient` 引用 `BuildConfig` 报错，显式开 `buildFeatures { buildConfig true }`。
- **`R.id.topbar` 悬空**：布局已换成 `view_top`，五个页面的 `bindTopBar(R.id.topbar, …)` 与 `VideoActivity.toggleActionBar` 找不到 id。补 `values/ids.xml` 声明，全屏时改为隐藏 `R.id.top`。

### Notes
- 工具链：Gradle 8.10.2 + AGP 8.7.3 + JDK 17，compileSdk 33 / minSdk 14 / targetSdk 26。
- 依赖：`appcompat 1.6.1` + `material 1.5.0`。material 1.12 要求 minSdk 19，与哔哩终端的 minSdk 14 冲突，故不升。
- 产物：release 1.9MB（R8 + 资源收缩）、debug 9.0MB。均未做真机验证（构建机无 `/dev/kvm`）。
- 包名仍为 `io.github.gohoski.notpipe`，与官方 notPipe 不可共存。
