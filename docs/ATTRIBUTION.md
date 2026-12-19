# 署名、许可与独立实现声明

本工程以 **MIT** 发布（见 [LICENSE](../LICENSE)）。为了让 MIT 站得住，界面层是**独立实现**的，没有引入任何 GPL 代码。下面把来源、许可和边界写清楚。

## 一、代码与资源的实际来源

| 部分 | 来源 | 许可 | 说明 |
| --- | --- | --- | --- |
| 业务层：`api/` `auth/` `config/` `data/` `http/` `util/` `ui/` 适配器、五个 Activity 的业务逻辑、播放与缓存 | [gohoski/notPipe](https://github.com/gohoski/notPipe) | **WTFPL v2** | 直接沿用其源码，WTFPL 允许任意使用、修改、再许可，因此可以并入 MIT 工程（保留署名） |
| JSON 解析 `cc/nnproject/json` | 随 notPipe 分发的第三方库，作者 Arman Jussupgaliyev | **MIT** | 源码内联，见 [LICENSE-NNJSON](../LICENSE-NNJSON) |
| 手表界面层：`watch/WatchActivity`、`watch/WatchClockView`、`watch/WatchPrefs`、`ui/watch/*`、全部布局与 `values/` 资源、图标 | 本工程自行编写 | **MIT** | 见下方第二节 |

## 二、界面层为什么是独立实现

早期版本曾把哔哩终端（BiliClient，GPL-3.0）的 `BaseActivity`、主题/样式、若干 drawable 拷进来改，导致整个工程只能按 GPL-3.0 发布。为了能合法地用 MIT 发布，这一层已在 v0.6.1dev 全部重写并删除原件：

- **基类**：`watch/WatchActivity` 重新设计——密度缩放、留白、顶栏、按键退出四件事拆成独立方法，圆屏排布改写为 `applyRoundLayout()`，不再有原工程的继承链与字段。
- **时钟**：`watch/WatchClockView` 是自绘 `View`（`Canvas.drawText` + 半分钟轮询），与原工程的 `TextClock` 无共同代码。
- **表冠**：滚动逻辑在 `ui/watch/WatchList`（继承 `ListView`，监听 `SOURCE_ROTARY_ENCODER`），原工程的 `RotaryScrollView` 已删除。
- **偏好**：`watch/WatchPrefs` 是类型化封装（`getInt/setInt/getBool/...`），键名改为 `density` / `padding_x_percent` / `padding_y_percent` / `crown_step` / `round_screen`。
- **资源**：主题改为自写的 `Theme.NotPipeWatch`（父级 `Theme.AppCompat.NoActionBar`，因此也把 `material` 依赖整个去掉了）；返回箭头是自绘矢量；配色与尺寸是功能性数值（纯黑底、6dp 圆角等），不属于可版权表达的范畴。
- **校验**：重写后对本工程 868 个文件与哔哩终端做了逐字节比对，**0 个文件相同**；再逐行比对长代码行，命中的全部是 `onCreate(Bundle)`、`findViewById(...)` 这类通用写法与清单里的标准声明。

## 二·五、播放器（`player/` 模块）

- 播放页从本工程里抽出来，单独在 [styisme/notPipePlayer](https://github.com/styisme/notPipePlayer) 维护，本工程以 `project(':player')` 引用同一份源码（`player/` 目录）。
- 交互（单击显隐、双击暂停、拖动 seek、长按 2×、表冠 ±5 秒、倍速档位）参考哔哩终端在手表上的观感自行设计；`PlayerActivity` / `PlayerControls` / `PlayerIcons` / `PlaybackSpeed` 全部为本项目自行编写，没有一行来自 BiliClient，也没有复制其布局或图片资源（图标用 `Path` 现画，无 drawable 文件）。
- 单独成库的理由写在新仓库的 [ATTRIBUTION](https://github.com/styisme/notPipePlayer/blob/main/docs/ATTRIBUTION.md)：GPL 跟着代码走，"换个仓库"并不能洗掉许可，所以这里只能是重写而不是搬运。

## 二·六、手表 UI 库（`org.uikit`）

- 圆屏判定、整页留白与滚轮滚动来自作者自己的库 [styisme/wear-uikit](https://github.com/styisme/wear-uikit)（MIT），以 JitPack 依赖 `com.github.styisme:wear-uikit:v1.7.1` 引入，**不复制源码进本仓库**。
- 用到的是：`WearHardwareUtils.isRoundScreen`（圆屏判定）、`UikitUi.applyRoundPadding`（圆屏/方屏/下巴留白）、`WearHardwareUtils.bindRotaryEncoder`（ScrollView 的表冠滚动 + 轻震）、`WearHardwareUtils.vibrate`（列表的表冠轻震）、`UikitConfig`（屏幕形态与下巴开关）。
- 列表的滚轮变形（`ui/watch/WatchWheel`）是按库 `UikitUi.applyWheelEffect` 的同一组常量落地的——库那一份只吃 `ScrollView + LinearLayout`，本工程分页是 `ListView`，因此按同一曲线自行实现，不是拷贝。

## 三、致谢（设计灵感，非代码来源）

- **[哔哩终端 BiliClient](https://github.com/huanli233/BiliClient)**：本项目的"顶栏页码 + 表盘时钟 + 点顶栏返回 + 圆屏内缩 + 表冠滚动 + 纯黑卡片列表"这套交互形态，是照着它在手表上的实际观感做的。我们保留了这种形态的设计思路，但**没有使用它的任何源代码、布局或资源文件**。
- **[notPipe](https://github.com/gohoski/notPipe)**：业务能力的全部来源，包括 Invidious / Piped / Yt2009 / TypeType 取流与播放器实现。

如果你的使用场景要求与哔哩终端完全一致的实现，请直接使用它的原始仓库（GPL-3.0）。

## 四、给二次分发者的提醒

1. 本工程的业务层含 notPipe 代码（WTFPL），JSON 部分含 MIT 代码（须保留 `LICENSE-NNJSON` 的版权声明）。
2. 如果你想再次改回"直接复用哔哩终端的界面代码"，请把许可整体切回 GPL-3.0，MIT 与 GPL 代码不能混在一个 MIT 工程里。
3. 仓库历史上曾存在 GPL 派生版本（v0.6.0dev 及其之前的提交）。这些提交与二进制已在 v0.6.1dev 时**从仓库历史与发布渠道中移除**，当前 main 与全部 release 资产均为独立实现。
