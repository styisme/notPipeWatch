# AI 生成说明

本项目（**notPipeWatch**）是 notPipe 的手表分支，**以哔哩终端（BiliClient）为底座**重构。整个迁移过程中大量使用大型语言模型（LLM）辅助生成代码与文档。

本说明界定 AI 与人类在项目中的实际贡献与责任边界。

相关文档导航：[README](../README.md) | [CHANGELOG](../CHANGELOG.md) | [署名与许可](ATTRIBUTION.md) | [使用指南](USER_GUIDE_zh.md)。

---

## 🤖 AI 深度参与的部分

- **整包迁移与包结构重排**：把 notPipe 的 `api/` `auth/` `config/` `data/` `http/` `util/` 与五个 Activity 搬到 `io.github.gohoski.notpipe` 下，把哔哩终端的 `BaseActivity`、`TextClock`、`RotaryScrollView`、`SharedPreferencesUtil` 落到 `com.RobinNotBad.BiliClient` 下，并把两套 `res/`（含 `values-es` / `values-ru` / `values-zh-rCN` / `values-zh-rTW`）合并成一套。
- **UI 范式移植**：抽取 `activity_base.xml` 的 top 区为 `view_top.xml`，脚本批量把五个布局里的 `WatchTopBar` 换成 `<include>`；按哔哩终端的 `dimen` 节奏（6dp 边距 / 2dp 列表间距 / 6dp 圆角）重写 `colors.xml` 与 `dimens.xml`。
- **新写三个手表件**：`WatchUi`、`WatchTabStrip`、`WatchList`。
- **设置页改造**：删掉 wear-uikit 的"外观"分区，换成哔哩终端的四项偏好（缩放 / 边距 / 表冠灵敏度 / 圆屏）。
- **全部文档**：README（中英）、CHANGELOG、本文件、署名说明、使用指南、发版手册。

## 🧹 许可返工（v0.6.1dev）

第一版把哔哩终端（GPL-3.0）的基类、主题样式、drawable 直接拷进来，整个工程就只能按 GPL-3.0 发布。为了能合法改成 MIT，这一层在 v0.6.1dev 全部重写：

- 重写 `WatchActivity` / `WatchClockView` / `WatchPrefs`，新写 `Theme.NotPipeWatch`（父级 `Theme.AppCompat.NoActionBar`）与自绘矢量箭头；
- 删除 `com/RobinNotBad/**` 全部 4 个类、3 个 `biliclient_*.xml`、10 个逐字节相同的 drawable；
- 顺带把 `material` 依赖整个去掉，release 从 1.9MB 掉到 1.1MB；
- 用脚本做了两道校验：868 个文件与哔哩终端**零字节级重复**；长代码行比对只剩通用写法。

## 🧑‍💻 人类参与的部分

- **方向拍板**：第一版把 wear-uikit 内嵌进 notPipe 重写 UI（分支 `styisme/notPipe#watch-ui`，已出包），被否；明确要求"**把哔哩终端为基础改造**"，并在澄清中选定"以 BiliClient 仓库为底座"。
- **验收与排障**：真机安装、崩溃日志回传、UI 偏差指正。
- **发布决策**：是否公开仓库、是否上渠道、版本号与包名取舍。

---

## 🕳️ 本次踩到的坑（供后人避雷）

1. **aapt2 的 `invalid color` 会把行号指到依赖库**：我写的 `#FFFBFB8787` 是 10 位色值，aapt2 却报在 `appcompat-1.6.1/res/values/values.xml:13` 与 `core-1.9.0/.../values.xml:3`。用 `aapt2 compile` 单独编 appcompat / core 都通过，才定位到是自己的 `colors.xml`。**排查口诀：单独编依赖库，能过就是自己的 values 有问题。**
2. **`<style>` 里混入裸注释**：`biliclient_styles.xml` 里有一行 `#设置默认字体大小…`，是我从 `styles.xml` 抄样式时把注释也抄进去了，`#` 开头不是合法 XML 注释。
3. **`cc.nnproject.json` 是源码不是依赖**：notPipe 没在 `build.gradle` 里声明任何依赖，JSON 库以 `cc/nnproject` 源码树存在。只迁 `io/github/...` 会导致 40 多个 `package does not exist`。
4. **`onRetainNonConfigurationInstance` 在 activity 1.6+ 变 final**：原来在 `AppCompatActivity` 下能 override，换到 AndroidX 新版直接编译失败，要改用 `onRetainCustomNonConfigurationInstance()`。
5. **AGP 8 默认不生成 `BuildConfig`**：老工程里 `BuildConfig.DEBUG` 随处可见，升级后必须显式开 `buildFeatures { buildConfig true }`。
6. **material 版本把 minSdk 顶上去**：material 1.12 要求 minSdk 19。想保住哔哩终端的 minSdk 14，只能停在 1.5.0 + compileSdk 33。
7. **Gradle 僵尸锁**：多次出现 `Timeout waiting to lock ... Owned by PID`，解决是 `pkill -f GradleDaemon` + 删 `~/.gradle/caches/modules-2/modules-2.lock` 与 `journal-1/journal-1.lock`。
8. **JDK 17 的 truststore 不可用**：报 `PKIX path building failed`，加 `JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts"` 才能联网解析依赖。

---

## ⚠️ 未完成 / 未验证

- 构建机无 `/dev/kvm`，模拟器起不来，**没有任何运行时验证**。已做的只有：资源链接、Java 编译、`aapt2 dump badging`、五个页面 `findViewById` 与布局 id 的静态核对（`MainActivity` 里 7 个"缺失" id 经核实在 `header_search` / `item_channel_strip` / `item_history` 子布局里）。
- release 包（R8）未做功能回归。
