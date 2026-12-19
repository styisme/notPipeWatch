# 第三方组件声明

本仓库整体以 [MIT](LICENSE) 发布，其中包含的第三方组件仍按其自身许可分发：

| 组件 | 位置 | 许可 | 备注 |
| --- | --- | --- | --- |
| notPipe | 业务层 `io.github.gohoski.notpipe`（`api/` `auth/` `config/` `data/` `http/` `util/` `ui/` 与五个 Activity 的业务逻辑） | WTFPL v2 | 上游：https://github.com/gohoski/notPipe |
| 播放器库 `player/`（`PlayerActivity` / `PlayerControls` / `PlayerIcons` / `PlaybackSpeed`） | 本工程自行实现，同源仓库 [styisme/notPipePlayer](https://github.com/styisme/notPipePlayer) | MIT | 交互形态参考哔哩终端，未包含其代码 |
| wear-uikit（`org.uikit`，JitPack 依赖） | `com.github.styisme:wear-uikit:v1.7.1` | MIT | 圆屏判定/留白与滚轮滚动的来源，上游 https://github.com/styisme/wear-uikit |
| cc.nnproject.json | `cc/nnproject/json`（源码内联） | MIT | Copyright (c) 2022 Arman Jussupgaliyev，全文见 [LICENSE-NNJSON](LICENSE-NNJSON) |

界面层（`watch/`、`ui/watch/`、布局与 `values/` 资源、图标）为本工程自行实现，见 [docs/ATTRIBUTION.md](docs/ATTRIBUTION.md)。
