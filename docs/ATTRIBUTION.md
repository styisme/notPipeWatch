# 署名、许可与独立实现声明

本工程自 v0.11.0dev 起以 **GNU GPL v3.0** 发布（见 [LICENSE](../LICENSE)）。原因很直接：`player/` 是哔哩终端（BiliClient，GPL-3.0）播放器的**直接移植**，链接它的整个应用必须同样按 GPL 分发。界面层其余部分仍是本工程自行实现。下面把来源、许可和边界写清楚。

## 一、代码与资源的实际来源

| 部分 | 来源 | 许可 | 说明 |
| --- | --- | --- | --- |
| 业务层：`api/` `auth/` `config/` `data/` `http/` `util/` `ui/` 适配器、五个 Activity 的业务逻辑、播放与缓存 | [gohoski/notPipe](https://github.com/gohoski/notPipe) | **WTFPL v2** | 直接沿用其源码，WTFPL 允许任意使用、修改、再许可，因此可以并入任何许可的工程（保留署名） |
| JSON 解析 `cc/nnproject/json` | 随 notPipe 分发的第三方库，作者 Arman Jussupgaliyev | **MIT** | 源码内联，见 [LICENSE-NNJSON](../LICENSE-NNJSON) |
| 播放器 `player/` + `ijkplayer-java/` | 哔哩终端 BiliClient（上游 https://github.com/huanli233/BiliClient），同源仓库 [styisme/notPipePlayer](https://github.com/styisme/notPipePlayer) | **GPL-3.0** | `PlayerActivity`、`ScaleGestureDetector`、`ViewScaleGestureListener`、`activity_player.xml`、ijkplayer-java 与 ijk 原生库均为移植/原样复制，见下方第二节·五 |
| 手表界面层：`watch/WatchActivity`、`watch/WatchClockView`、`watch/WatchPrefs`、`ui/watch/*`、全部布局与 `values/` 资源、图标 | 本工程自行编写 | **GPL-3.0**（随整体分发） | 见下方第二节 |

## 二、界面层为什么是独立实现

早期版本曾把哔哩终端（BiliClient，GPL-3.0）的 `BaseActivity`、主题/样式、若干 drawable 拷进来改。这一层已在 v0.6.1dev 全部重写并删除原件，界面层现在没有上游代码：

- **基类**：`watch/WatchActivity` 重新设计——密度缩放、留白、顶栏、按键退出四件事拆成独立方法，圆屏排布改写为 `applyRoundLayout()`，不再有原工程的继承链与字段。
- **时钟**：`watch/WatchClockView` 是自绘 `View`（`Canvas.drawText` + 半分钟轮询），与原工程的 `TextClock` 无共同代码。
- **表冠**：滚动逻辑在 `ui/watch/WatchList`（继承 `ListView`，监听 `SOURCE_ROTARY_ENCODER`），原工程的 `RotaryScrollView` 已删除。
- **偏好**：`watch/WatchPrefs` 是类型化封装（`getInt/setInt/getBool/...`），键名改为 `density` / `padding_x_percent` / `padding_y_percent` / `crown_step` / `round_screen`。
- **资源**：主题改为自写的 `Theme.NotPipeWatch`（父级 `Theme.AppCompat.NoActionBar`，因此也把 `material` 依赖整个去掉了）；返回箭头是自绘矢量；配色与尺寸是功能性数值（纯黑底、6dp 圆角等），不属于可版权表达的范畴。
- **校验**：重写后对本工程 868 个文件与哔哩终端做了逐字节比对，**0 个文件相同**；再逐行比对长代码行，命中的全部是 `onCreate(Bundle)`、`findViewById(...)` 这类通用写法与清单里的标准声明。

## 二·五、播放器（`player/` 模块）—— 哔哩终端移植

- 播放页从本工程里抽出来，单独在 [styisme/notPipePlayer](https://github.com/styisme/notPipePlayer) 维护，本工程以 `project(':player')` 引用同一份源码（`player/` 目录）。
- **这一块是直接移植，不是重写**：`PlayerActivity` 取自哔哩终端的 `com.RobinNotBad.BiliClient.activity.player.PlayerActivity`（3105 行），保留其 ijk 选项、surface/texture 双通道、`changeVideoSize`（含圆屏内接矩形算法）、缩放手势、长按 3×、250ms 进度定时器与倍速面板，删除弹幕/字幕/画质/分P/互动/直播/听视频/电池等 B 站业务；`watch_player.xml` 由其 `activity_player.xml` 裁剪。
- `ScaleGestureDetector` / `ViewScaleGestureListener` 仅改包名；`ijkplayer-java` 补 `namespace` 后原样保留；三个 ijk 原生库（`armeabi-v7a`）二进制复制。
- 因此 `player/` 与依赖它的整个应用按 **GPL-3.0** 分发。逐项对照写在新仓库的 [ATTRIBUTION](https://github.com/styisme/notPipePlayer/blob/main/docs/ATTRIBUTION.md)。
- 历史说明：v0.1.0 的 notPipePlayer 曾是自行实现的 MIT 版本（`VideoView` + 自写控制层），v0.2.0 起按要求替换为上面的移植版本，MIT 声明随之作废。

## 二·六、手表 UI 库（`org.uikit`）

- 圆屏判定、整页留白与滚轮滚动来自作者自己的库 [styisme/wear-uikit](https://github.com/styisme/wear-uikit)（MIT），以 JitPack 依赖 `com.github.styisme:wear-uikit:v1.7.1` 引入，**不复制源码进本仓库**。
- 用到的是：`WearHardwareUtils.isRoundScreen`（圆屏判定）、`UikitUi.applyRoundPadding`（圆屏/方屏/下巴留白）、`WearHardwareUtils.bindRotaryEncoder`（ScrollView 的表冠滚动 + 轻震）、`WearHardwareUtils.vibrate`（列表的表冠轻震）、`UikitConfig`（屏幕形态与下巴开关）。
- 列表的滚轮变形（`ui/watch/WatchWheel`）是按库 `UikitUi.applyWheelEffect` 的同一组常量落地的——库那一份只吃 `ScrollView + LinearLayout`，本工程分页是 `ListView`，因此按同一曲线自行实现，不是拷贝。

## 三、致谢（设计灵感，非代码来源）

- **[哔哩终端 BiliClient](https://github.com/huanli233/BiliClient)**：本项目的"顶栏页码 + 表盘时钟 + 点顶栏返回 + 圆屏内缩 + 表冠滚动 + 纯黑卡片列表"这套交互形态，是照着它在手表上的实际观感做的。界面层代码是我们自己写的；**播放器则是直接移植它的实现**（见第二节·五），这也是本工程改为 GPL-3.0 的原因。
- **[notPipe](https://github.com/gohoski/notPipe)**：业务能力的全部来源，包括 Invidious / Piped / Yt2009 / TypeType 取流与播放器实现。

如果你的使用场景要求与哔哩终端完全一致的实现，请直接使用它的原始仓库（GPL-3.0）。

## 四、给二次分发者的提醒

1. 本工程整体为 GPL-3.0：`player/` 移植自哔哩终端，业务层含 notPipe 代码（WTFPL），JSON 部分含 MIT 代码（须保留 `LICENSE-NNJSON` 的版权声明）。三者兼容，但对外分发只能按 GPL-3.0。
2. 分发二进制时须同时提供对应源码（本仓库即源码）。把 `player/` 换成别的实现后，才可以考虑换回宽松许可——但那就不再有哔哩终端的播放器行为了。
3. 早期版本（≤ v0.10.1dev）标注为 MIT，其 `player/` 是自行实现；v0.11.0dev 起整体改为 GPL-3.0。
