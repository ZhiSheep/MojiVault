# UI 参考

## FlClash 与 Prism UI

- [FlClash README](https://github.com/concord-net/FlClash/blob/deba70d80d2af509171f9c6465de9d14719f0399/README.md#L34-L35) — Material You 配色及 Apple 风格交互。
- [仪表盘卡片](https://github.com/concord-net/FlClash/blob/deba70d80d2af509171f9c6465de9d14719f0399/lib/views/dashboard/widgets/card.dart#L58-L81) — 分层色面、连续圆角和按压反馈。
- [Prism UI 玻璃着色器](https://github.com/chen08209/prism_ui/blob/cae9a43572bddb9b20b9350ef7fde3f434a758c7/shaders/liquid_glass.frag#L469-L491) — 背景采样、模糊、边缘折射。
- [Prism UI 导航](https://github.com/chen08209/prism_ui/blob/cae9a43572bddb9b20b9350ef7fde3f434a758c7/lib/navigation_dock.dart#L255-L275) — 可移动的选中透镜。
- [Prism UI 渲染降级](https://github.com/chen08209/prism_ui/blob/cae9a43572bddb9b20b9350ef7fde3f434a758c7/lib/liquid_glass.dart#L1627-L1648) — 无法捕获背景时的色膜和细边处理。

上面的项目用于研究界面结构与交互，采用 GPL-3.0。本项目的 Android 界面使用自己的原生实现。

## 图标

- [Koboyo Icons](https://koboyo.com/icons/) 用于固定界面图标，SVG 转为 Android VectorDrawable 并随主题着色；具体使用范围和限制见[官方许可](https://koboyo.com/icons/license)。应用不提供其图标挑选或导出功能。
- [Lucide](https://github.com/lucide-icons/lucide/tree/0.468.0/icons) v0.468.0，ISC，用于 Koboyo 中缺少合适图形的回退。SVG 转为 Android VectorDrawable，并保留许可声明。
- [Simple Icons](https://github.com/simple-icons/simple-icons/tree/15.16.0) v15.16.0，CC0。所含品牌图形保留各自品牌识别，具体许可见应用资源。
- 应用通知来源优先使用 Android 系统提供的实际图标。
- 知识库网页优先显示实际站点图标，无法获取时回退通用地球图标；密码库等其他位置使用本地品牌或语义分类图形。

## 材质

信息卡和文字使用具有明确对比度的主题色。悬浮导航、短时浮层和工具栏使用玻璃材质的色膜、渐变边缘及圆角。选择状态使用移动透镜形状。Android 12 及以上设备在支持硬件加速时，通过 RenderNode 对悬浮导航覆盖的同窗口滚动内容进行小范围采样，并以 RenderEffect 完成背景模糊。Android 11、软件渲染及高对比度环境使用主题化静态玻璃底色。详情与阅读工具栏使用色膜和轮廓，具体实现见 `Glass.java`。

## 原生 View 组件调研

- [BlurView 4.0.0](https://github.com/Dimezis/BlurView/tree/version-4.0.0) 使用 Android View 体系，支持动态背景模糊，Apache-2.0。
- [Liquid Glass Android](https://github.com/opiumfive/Liquid-glass-android/tree/835f0c4dd33867ef36c42160e71e12c316e497ce) 使用原生 View、AGSL 与低版本渲染降级，MIT。项目当前没有正式 Release。
- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) 提供 Compose Multiplatform 玻璃效果，Apache-2.0。

墨记目前混合使用 Compose 内容与原生 View 容器。悬浮导航在 Android 13 及以上可对模糊后的真实背层执行边缘折射。折射着色器改编自 Liquid Glass Android，MIT 许可随应用提供。着色器不可用时回退为动态模糊；Android 11、软件渲染或高对比度使用原有静态材质。

1.3.1 的快捷操作、日期、网页阅读器、通知详情和配置管理菜单采用统一的锚定玻璃浮层，支持返回键及点击外部关闭。日期选择保留独立的居中日历布局，支持按年、月及日期选择。可以安全采样的同窗口内容使用实时模糊及折射；安全窗口和网页内容不做背景采样，使用高对比度静态玻璃底色。

## 时间记录与首页

研究了 App Store 中 [Countdown Day](https://apps.apple.com/us/app/countdown-day-widget-timer/id1128078431) 和 [Countdown](https://apps.apple.com/cn/app/countdown-%E5%80%92%E8%AE%A1%E6%97%B6/id6768804877) 的日期排版和信息层级。墨记使用自己的黑白灰配色、图标和原生控件；不包含这些产品的素材。

时间记录使用独立日期表，只存本机。所有进行中记录使用紧凑的同等级条目，按到期时间排序；可选择全天或具体时分。单次到期进入历史，重复事项展示下次时间，历史中的每次到期按原始日期推算并分批展示。旧版日期升级后按全天保留；全天以本地日期结束作为到期时间，具体时间按设备当前时区计算。

时间记录使用主题化底色，列表和详情不再使用图片背景；旧版图片引用与文件保留。应用桌面图标采用层叠卡片设计，适配 Android 自适应图标和主题图标。

「主题外观」分别保存界面风格和深浅颜色：系统玻璃使用柔和的层次与浮层，黑白极简使用平面色、较小圆角和细线。密码库和通知等页面的安全窗口保护不受风格切换影响。

倒计时数字使用稳定宽度的排版，详情以短距离位移和淡入淡出呈现，系统关闭动画时保持静态。创建系统日历事件使用 Android 的 `ACTION_INSERT`，不请求日历读写权限；事件和提醒需在日历应用确认保存，后续变更也由用户在日历中管理。

页面切换、浮动按钮与菜单使用统一的短时缓出动效；侧滑返回可中途撤销，并在松手后执行。所有这些效果遵循系统动画设置。时间页只在可见时更新，并按所展示的精度安排刷新；通知监听保留原有记录行为，不会因看板关闭而持续刷新界面。

1.5 的顶部控件只呈现当前范围和常用操作：知识库范围直接显示所选类型，密码库保留账号及历史两个主入口，备份和安全设置放入上下文菜单。首页的截图导入与历史密码合并为紧凑快捷按钮。空通知不绘制无意义的空图表，出现记录后才显示分布。

可从系统分享面板将文字或网页送到知识库；内容先进入编辑页，须由用户确认保存。纯网址及单行标题加网址作为网页处理，其他文字保留为笔记。网址重复时打开已有记录，知识库未加密且独立于密码库备份的提示在分享编辑页可见。

## 阅读与通用控件验收

- 在浅色、深色及放大字体下检查首页、密码库、通知、知识库、微信读书和 RSS 搜索框。清空、提交、焦点及密码库的私密输入策略应保持有效。分段控件应跟随系统动画开关。
- RSS 最多 20 个直达 HTTPS 源，手动刷新时每批最多请求 3 个源。每个源保留最近 60 篇及稍后读，缓存上限 1,800 篇。仅显示订阅源提供的文字，正文截取前 3,500 字符，更长内容请打开原文。
- 在测试包 1.7.6 保存稍后读和未读文章后覆盖安装 1.7.7，检查离线读取、日期、搜索、批量确认与单篇阅读位置。检查无效源、断网和刷新期间切换已读状态。删除来源同时删除它的稍后读。
- 在项目根目录执行 `python3 tests/run-feed-cache.py` 检查 SQLite 索引、状态隔离和失败回滚。该测试比较内存中的合成数据，不代表手机端耗时。
- 连接已安装测试版的 Android 设备后执行 `sh tests/profile-preview.sh 30`。手动执行相同阅读路径，记录启动类别、总帧数、卡顿帧比例、帧耗时分位数和前后内存。比较版本时保持设备、刷新率和文章数一致，冷启动和热启动分别比较。脚本只重置测试应用的帧统计。

### RSS 回归用例

首页搜索可将关键词传入 RSS 阅读页，只检索本机已缓存的标题和正文。刷新按来源与文章网址合并。单源失败时保留该源缓存，已读、稍后读和正在阅读的文章在合并时保留。不同窗口使用旧快照写入时会中止写入并尝试重新加载。阅读页不使用服务器的 RSS 数据库备份接口。

设置 `MOJI_FEED_CLASSES` 指向编译得到的 Kotlin classes 目录，`MOJI_KOTLIN_STDLIB` 与 `MOJI_TEST_JSON_JAR` 分别指向 Kotlin 标准库和 JVM 版 org.json。运行 `sh tests/run-feed-jvm.sh` 检查旧缓存解析、多源部分失败、状态保留、筛选及版本冲突。设备上的实际文件迁移、列表返回位置和键盘操作需另行验收。
