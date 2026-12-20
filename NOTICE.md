# 第三方组件声明

本仓库整体以 [GNU GPL v3.0](LICENSE) 发布：因为 `player/` 是哔哩终端播放器的移植版（GPL-3.0），链接它的整个应用必须同样按 GPL 分发。内部各组件来源如下：

| 组件 | 位置 | 许可 | 备注 |
| --- | --- | --- | --- |
| notPipe | 业务层 `io.github.gohoski.notpipe`（`api/` `auth/` `config/` `data/` `http/` `util/` `ui/` 与五个 Activity 的业务逻辑） | WTFPL v2 | 上游：https://github.com/gohoski/notPipe |
| 哔哩终端 BiliClient（`PlayerActivity` / `ScaleGestureDetector` / `ViewScaleGestureListener` / `activity_player.xml` / ijkplayer-java 与 ijk 原生库） | `player/`、`ijkplayer-java/`（同源仓库 [styisme/notPipePlayer](https://github.com/styisme/notPipePlayer)） | GPL-3.0 | 上游 https://github.com/huanli233/BiliClient ；已按手表裁剪，详见 `player` 仓库的 `docs/ATTRIBUTION.md` |
| wear-uikit（`org.uikit`，JitPack 依赖） | `com.github.styisme:wear-uikit:v1.7.1` | MIT | 圆屏判定/留白与滚轮滚动的来源，上游 https://github.com/styisme/wear-uikit |
| cc.nnproject.json | `cc/nnproject/json`（源码内联） | MIT | Copyright (c) 2022 Arman Jussupgaliyev，全文见 [LICENSE-NNJSON](LICENSE-NNJSON) |

界面层（`watch/`、`ui/watch/`、布局与 `values/` 资源、图标）为本工程自行实现；播放器为上游移植，二者边界见 [docs/ATTRIBUTION.md](docs/ATTRIBUTION.md)。

GPL-3.0 要求分发二进制时提供对应源码：本仓库即源码，改动请一并公开。
