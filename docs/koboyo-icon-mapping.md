# 界面图标映射

固定界面图标由 `ToolIcon` 映射。Koboyo 图标在本地转换为 Android VectorDrawable；不提供图标挑选或导出。未找到合适图形时保留 Lucide。网站品牌图标与应用桌面图标不在此表范围。

| glyph | 来源 | 源文件 slug |
| --- | --- | --- |
| `app-window` | Koboyo | `app-window` |
| `arrow` | Koboyo | `arrow-right` |
| `back` | Koboyo | `arrow-left` |
| `backup` | Koboyo | `cloud-upload` |
| `bell` | Koboyo | `bell` |
| `book-open` | Koboyo | `book-open` |
| `book-open-text` | Koboyo | `book-open` |
| `calendar-days` | Koboyo | `calendar-days` |
| `coffee` | Koboyo | `coffee` |
| `bookmark` | Koboyo | `bookmark` |
| `bookmark-check` | Koboyo | `bookmark-check` |
| `briefcase` | Koboyo | `briefcase` |
| `chart-no-axes-combined` | Koboyo | `chart-no-axes-combined` |
| `check` | Koboyo | `check` |
| `chevron-down` | Koboyo | `chevron-down` |
| `chevron-up` | Koboyo | `chevron-up` |
| `circle-check` | Koboyo | `circle-check` |
| `circle-help` | Lucide（回退） | `circle-help` |
| `clapperboard` | Koboyo | `clapperboard` |
| `clock` | Koboyo | `clock` |
| `time` | Koboyo | `clock` |
| `close` | Koboyo | `x` |
| `cloud` | Koboyo | `cloud` |
| `code-xml` | Koboyo | `code-xml` |
| `compass` | Koboyo | `compass` |
| `config` | Koboyo | `code-xml` |
| `credit-card` | Koboyo | `credit-card` |
| `download` | Koboyo | `download` |
| `ellipsis` | Lucide（回退） | `ellipsis` |
| `eye` | Koboyo | `eye` |
| `eye-off` | Koboyo | `eye-off` |
| `file-code-2` | Lucide（回退） | `file-code-2` |
| `file-json` | Lucide（回退） | `file-json` |
| `forward` | Koboyo | `chevron-right` |
| `gamepad-2` | Koboyo | `gamepad-2` |
| `globe` | Lucide（回退） | `globe` |
| `gift` | Koboyo | `gift` |
| `grid` | Lucide（回退） | `layout-grid` |
| `history` | Lucide（回退） | `history` |
| `heart` | Koboyo | `heart` |
| `home` | Koboyo | `house` |
| `image-plus` | Koboyo | `image-plus` |
| `images` | Koboyo | `images` |
| `inbox` | Koboyo | `inbox` |
| `key-round` | Koboyo | `key-round` |
| `lock` | Koboyo | `lock-keyhole` |
| `lock-keyhole` | Koboyo | `lock-keyhole` |
| `mail` | Koboyo | `mail` |
| `map-pin` | Koboyo | `map-pin` |
| `menu` | Koboyo | `menu` |
| `message-circle` | Koboyo | `message-circle` |
| `music-2` | Koboyo | `music-2` |
| `newspaper` | Koboyo | `newspaper` |
| `palette` | Lucide（回退） | `palette` |
| `plane` | Koboyo | `plane` |
| `panels-top-left` | Koboyo | `panels-top-left` |
| `pen-tool` | Koboyo | `pen-tool` |
| `plus` | Koboyo | `plus` |
| `scan` | Koboyo | `scan-line` |
| `scan-text` | Koboyo | `scan-text` |
| `search` | Koboyo | `search` |
| `server` | Koboyo | `server` |
| `settings` | Koboyo | `sliders-horizontal` |
| `settings-2` | Koboyo | `settings-2` |
| `shield` | Koboyo | `shield-check` |
| `shield-check` | Koboyo | `shield-check` |
| `shopping-bag` | Koboyo | `shopping-bag` |
| `star` | Koboyo | `star` |
| `trash-2` | Koboyo | `trash-2` |
| `upload` | Koboyo | `upload` |
| `user-round` | Koboyo | `user-round` |
| `user-round-check` | Koboyo | `user-round-check` |
| `vault` | Koboyo | `key-round` |
| `waypoints` | Koboyo | `waypoints` |
| `web` | Lucide（回退） | `globe` |
| `wifi` | Koboyo | `wifi` |
| 未知 glyph | Lucide（回退） | `circle-help` |

常用按钮中首页使用 `house`、通知使用 `bell`、密码库使用 `key-round`、搜索使用 `search`；保存通常为文字按钮，确认图标使用 `check`。Koboyo 的 `grid` 图形并非四宫格，`braces` 图形并非代码大括号，`globe` 图形在小尺寸细节过密，因此分别保留 Lucide 或选择合适的简化图形。

网页工具栏、知识库搜索等直接引用的资源：`search`（搜索）、`bookmark` / `bookmark-check`（收藏及已收藏）、`pencil`（编辑）、`x`（关闭）、`arrow-right`（打开网址）。地址栏小地球与更多菜单维持原有资源，以保证小尺寸辨识度。
