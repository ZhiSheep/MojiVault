# 墨记 · Android 视觉规范

保留现有外观编号及偏好值：系统玻璃、黑白极简、苹果灵感、炭黑工作台、曜黑章节、象牙潮汐、珊瑚韵律。每款独立支持深浅模式。默认曜黑的白色是操作色，不用品牌徽记颜色替代。内容图、书封、照片和小票纸张保留自身色彩。

## 从角色选色，不从截图取色

DesignTokens.java 是 Java View 与 Compose 共同的、不依赖 Android 的配色源。Ui 负责系统栏及 View 桥接，MojiTheme 负责 Compose、Material 和偏好监听。下表的色值只展示曜黑；代码中应按语义取用。

| 角色 | 深色 | 浅色 | 用途 |
| --- | --- | --- | --- |
| background | #000000 | #F2F2F4 | 页面和系统栏 |
| surface | #17171A | #FFFFFF | 内容卡片、弹层 |
| raised | #2E2E31 | #E6E6EA | 输入框、次操作 |
| tint | #3D3C41 | #D2D2D7 | 轻选中态，配 foreground |
| foreground | #FFFFFF | #111113 | 标题、数值、正文 |
| muted | #B8B7BC | #5E5D63 | 描述、辅助说明 |
| tertiary | #99989E | #66656C | 小型辅助信息；不叠加透明度 |
| action / onAction | #FFFFFF / #000000 | #111113 / #FFFFFF | 实心按钮 / 按钮标签 |

相较 DESIGN.md 的参考稿，三级文字已为小字对比度调整。装饰分割线用 line，不能充当边界提示的唯一线索。文本按钮用 accent，实心按钮明确配对 action 与 onAction；例如珊瑚色实心按钮必须使用深色文字。状态信息用 success、warning、danger，同时提供文字或图形说明，尤其在曜黑与象牙的单色界面。不要仅靠颜色传递选中或删除状态。

## 信息层级和布局

- MojiTheme.type 提供 pageTitle 32/38、sectionTitle 17/24、rowTitle 16/22、body 15/22、caption 13/18、metric 32/36（字号/行高，sp）。数字启用等宽数字特性，中文使用系统回退。组件应允许系统字体放大，长内容换行。
- MojiTheme.space 提供 page 20、card 16、group 12、item 8、tight 4、touch 48（dp）。touch 是最小点击范围，不是图标尺寸。
- 圆角用 MojiTheme.corner 或 Ui.cornerRadius；曜黑采用 5、10、13、19、22、24、30dp 阶梯，保留工作台的 12dp 上限。不要把品牌图标的圆角模式直接复制到卡片。
- 对高频列表避免重新构造主题；颜色、排版和形状由主题缓存。新页面无需额外读取 appearance 偏好。

## 验证

执行 `sh tests/run-design-tokens.sh`，检查七种风格 × 两种明暗下，九类文字与页面、卡片、控件的组合，加上主按钮和轻选中态，共 406 对不透明 sRGB 前景/背景，阈值 4.5:1。测试不覆盖图片、渐变、透明度、禁用态或实际布局。发布前仍要在测试设备切换全部风格、放大字体，检查对话框、输入框、系统栏、按钮、长标题和返回后刷新。
