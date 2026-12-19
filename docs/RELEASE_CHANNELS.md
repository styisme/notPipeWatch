# 发版与渠道刊登手册

**适用对象**：本仓库维护者，以及接手发版工作的 AI Agent。按此执行，不必再到渠道后台试错。

覆盖：版本号规则、签名约定、GitHub 发布、HiWear 刊登，以及本工程特有的坑。

---

## 1. 版本号与提交规范

- 语义化：修 bug 只升 PATCH，新增功能或文档升 MINOR，破坏兼容才升 MAJOR。
- `versionCode = 主 * 10000 + 次 * 100 + 修订`。当前 `0.10.0dev` → `versionCode 13`（dev 阶段沿用 notPipe 的递增序号，正式版起按公式重排）。
- 每个版本在 `CHANGELOG.md` 顶部加一条，含 Added / Fixed / Notes。
- 提交信息格式：`feat: …` / `fix: …` / `chore(release): 0.6.1dev — …`。

## 2. 签名

- 目前 `release` 用 `signingConfigs.debug`，**仅供侧载测试**，不能作为长期发行包：debug 证书一年一换，换证后老用户会报「签名不一致」无法覆盖安装。
- 正式发行前需要：生成专用 keystore → `app/build.gradle` 加 `signingConfigs.release` → 出包后 `apksigner verify --print-certs app-release.apk` 确认 DN 不是 `CN=Android Debug`。
- 包名 `io.github.gohoski.notpipe` 与官方 notPipe 相同，**不要**指望与官方版本互相覆盖。

## 3. 构建产物

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
export JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStore=/etc/ssl/certs/java/cacerts"
./gradlew :app:assembleRelease :app:assembleDebug
```

| 变体 | 体积 | 用途 |
| --- | --- | --- |
| `app-release.apk` | ~1.1MB | 发行 / 侧载 |
| `app-debug.apk` | ~3.3MB | 排障，可断点 |

发版前必查：`aapt2 dump badging app-release.apk | grep package` 的 `versionCode` / `versionName` 与 CHANGELOG 一致。

## 4. GitHub

```bash
git push origin main
gh release create v0.6.1dev \
  notPipeWatch-v0.6.1dev-release.apk \
  --title "v0.6.1dev" --notes-file CHANGELOG.md
```

- 资产名带版本号，便于脚本拼接。
- 本仓库暂无 CI（工具链需 JDK 17 + Gradle 8.10.2，且本机验证条件不足），发布前请本地构建并附 SHA-1。

## 5. HiWear（bbs.hiwear.net）

**只用技能脚本 `hiwear-forumcopilot`，不走浏览器表单。**

本资源：**resourceId `3794`**（`https://bbs.hiwear.net/resources/3794/`），分类 工具(16)、前缀 工具(5)，讨论帖 5925。

首次配置：`~/.hiwear/token`（资源 API 令牌，600 权限，只存令牌一行）；无令牌时降级用 `~/.hiwear/credentials.json`（会话账号，同为 600）。

```bash
SK=/home/user/.doubao/agent_mode/workspace/.user_skills/hiwear-forumcopilot

# 0. 看名下资源的当前版本与审核状态（找到 notPipe 的 resourceId）
python3 $SK/scripts/fwc.py apiList

# 1. 预检：只校验不落库
python3 $SK/scripts/fwc.py apiPublishVersion resourceId=<ID> versionString=0.6.1dev \
  title="0.6.1dev — 以哔哩终端为底座重构手表 UI" \
  description="一行一段的更新说明" \
  --upload ./notPipeWatch-0.6.1dev-release.apk --dry-run

# 2. 正式发版（去掉 --dry-run）
python3 $SK/scripts/fwc.py apiPublishVersion resourceId=<ID> versionString=0.6.1dev \
  title="…" description="…" --upload ./notPipeWatch-0.6.1dev-release.apk
```

- `idempotencyKey` 默认 `release-<版本号>`，重跑不会产生第二个版本。
- `resourceState` 决定是直接公开还是进审核，接口不能指定。
- **验证三件事**：`dryRun` 通过 → 回读 `getResourceDetail` 看 `versionString` → 下载核对体积
  `curl -sIL https://bbs.hiwear.net/resources/<ID>/version/<VID>/download | grep -i content-length`。

已知故障：

- `addResourceVersion` 服务端坏，任何参数都回 `result:false` 且无文案 —— 别用。
- `getResourceVersions` 偶发 `MySQL fetch error [2014]`，改用 `getResourceDetail` 的 `versions[]`。
- 带无效令牌与不带令牌返回同一个 `bearer_required`，排查看是否 Web 服务器剥掉了 `Authorization` 头，而不是反复改脚本。

### 5.1 建资源（只做一次）

`createResource` 必须有文件，且**不认 `file` / `externalDownloadUrl` / `external_download_url` / `attachmentId`**，只认 `attachmentKey`。正确顺序：

```bash
# 1. 先传包拿 groupId（= attachmentKey），type/id 用分类，不是资源
python3 $SK/scripts/fwc.py uploadAttachment type=resource_version id=16 \
  --file notPipeWatch-v0.6.1dev.apk --login
# → {"attachmentId":"8596","groupId":"24fab...","fileName":"…"}

# 2. 建资源，务必带 versionString
python3 $SK/scripts/fwc.py createResource categoryId=16 prefixId=5 title=notPipeWatch \
  versionString=0.6.1dev attachmentKey=<groupId> tagLine="…" description="<p>…</p>" --login
```

踩过的坑：

- **不带 `versionString` 会默认建出 `1.0`**，之后版本号只能递增，`0.6.1dev` 这类小版本永远发不上去（`version_not_increasing`）。我第一次就漏了这个参数，建出 `3792`（1.0）只能删掉重建（现为 `3794`）。
- `tagLine` 必填，缺了报「请输入有效的标签行」。
- 建完用 `apiCall resourceApiUpdate resourceId=<ID> customFields='{...}'` 补 架构 / 最低SDK / 资源来源 / 适配屏幕 四个字段（`reprint:"1"` 表示原创，必填）。
- 两次写操作之间服务端限流：轻则 5 秒，重则 48–50 秒，批量脚本要留 sleep，别连续猛跑。
- 本机到 `bbs.hiwear.net` 的 TLS 握手偶发超时（`_ssl.c:993: The handshake operation timed out`），与限流无关，重试即可。

## 6. 微思（WatchSend 商店）

本工程**未上架微思**。若将来要上：先查上一版是否过审，未过则等下个版本再提，不要叠加提交。
