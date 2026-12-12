# Moji Fold · 墨记图标

应用内 75 类界面图形以 24 dp 网格绘制，端点与转角为圆角。常规线宽 1.9，强调线宽 2.35。颜色继承所在控件的 tint，不改各主题的颜色和交互区域。网站品牌与独立演示素材不属于本套图标。

旧的资源前缀是兼容接口，不再表示路径来源。保留这些名称，使 ToolIcon、直接引用资源的 Compose 组件和 View 同步切换。koboyo_* 和 lucide_* 为常规，phosphor_* 为强调；部分没有强调款的操作保留常规线宽。三项通用图形为 moji_copy、moji_folder、moji_receipt。阅读器按钮保留原有尺寸与横竖方向。

图形与语义映射的唯一编辑入口是 [tools/moji_icons.py](../tools/moji_icons.py) 中的 icons、reference_names 与 variants。修改后在根目录执行：

    python3 tools/moji_icons.py
    python3 tools/moji_icons.py --check

桌面标记以折页拼出 M，右下角为青玉圆点。自适应图层是 108 dp 视口，前景处于中央直径 66 dp 的安全区；Android 13 以上另有单色蒙版，通知使用纯白透明底。默认 mipmap-anydpi 提供独立的矢量回退，v26、v33 分别使用标准自适应与含单色图层的配置。应用最低 API 30，默认回退主要用于资源预览与非自适应消费方。
