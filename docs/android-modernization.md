# 安卓技术路线与兼容性记录

核查日期：2026-12-03。此文只记录适用于墨记的官方技术方向与待验证项，不表示列出的功能均已实现。

## 当前基线

- 当前构建使用 `compileSdk 37.1`、`targetSdk 35`、Gradle 9.6.0、Android Gradle 插件 9.4.0、Compose 编译插件 2.2.10 和 Compose BOM 2026.11.01。新版工具链构建与 lint 已通过；Android 17 软件模拟器已验证部分页面和笔记覆盖升级，真机性能和完整功能回归仍待验证。设备系统版本、编译 SDK 和目标 SDK 是不同概念；升级编译 SDK 不等于升级目标 SDK。
- 主要业务页面的界面已迁移至 Compose；现有数据库、密码库、通知监听、网页和备份业务实现继续沿用。系统 WebView、系统选择器和对话框以及玻璃窗口绘制仍通过原生接口互操作；需继续验证生命周期、状态恢复、返回手势及无障碍。[Google 渐进迁移指南](https://developer.android.com/develop/ui/compose/migrate/strategy)
- Google 于 2026 年 5 月宣布 Compose First：其所替代的 `android.widget` 等传统控件仅维护关键修复，但 Google 没有计划弃用或移除 View；`android.view` 基础设施仍受支持。[官方说明](https://developer.android.com/blog/posts/android-ui-development-is-compose-first)

## 下一步优先级

1. **迁移质量和性能**：继续检查主题、字体放大、焦点、滑动与可访问性。Android 17 隔离模拟器已验证时间记录、合成通知、密码库历史与主密码、合成截图识别和本地加密备份恢复；网页内容联网、截图原图删除确认及局域网 WebDAV 仍待验证。采用 Macrobenchmark 和应用专属 Baseline Profile，分别对冷启动、知识库列表、时间记录及通知页面进行设备测量；不能以软件模拟器结果声称真机性能提升。[性能指南](https://developer.android.com/develop/ui/compose/performance) · [Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview)
2. **系统返回手势**：当前应用清单禁用 `enableOnBackInvokedCallback`，并自行识别屏幕边缘滑动。迁移到系统预测返回前，应逐页处理知识库未保存编辑、弹窗、密码库、网页历史和退出，以及两侧手势冲突；只有完成回归后才切换。[预测返回指南](https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture)
3. **Android 17 目标版本升级**：升级 `targetSdk` 至 37 需另做兼容性工作，不能只改数字。局域网 WebDAV/NAS 访问需检查 Android 17 的 `ACCESS_LOCAL_NETWORK` 运行时权限或合适的系统设备选择方式；验证公开 HTTPS、现有加密备份及局域网恢复。还应检查大屏可调整尺寸、输入法、内存限制和系统权限变化。[Android 17 行为变更](https://developer.android.com/about/versions/17/behavior-changes-17)
4. **隐私与通知兼容**：现有密码库、截图识别及通知详情的 `FLAG_SECURE` 策略应随迁移保留并验证；Android 17 对旧的 Content Capture 禁用方式有所调整。Android 15 起系统可能对未受信通知监听器隐藏含一次性验证码的通知正文，Android 17 对短信 OTP 有进一步限制；不能承诺一定能记录完整验证码。[Android 17 变更](https://developer.android.com/about/versions/17/behavior-changes-17) · [Android 15 通知保护](https://developer.android.com/about/versions/15/behavior-changes-all)
5. **新版 Compose 工具链**：2026-11 稳定版 Compose 1.13 / BOM `2026.11.01` 新增渐进模糊与形状能力，官方要求 Kotlin 2.2 或更高版本及 `compileSdk 37.1`。项目已切换相关工具链并完成构建实验，仍须完成升级后设备回归、启动和滚动性能检查；不要仅为追新启用高开销效果。[官方发布说明](https://developer.android.com/blog/posts/jetpack-compose-november-2026-release)

## 可评估的后续功能

- **AI 操作入口**：Android AppFunctions 可让获得授权的系统助手调用应用声明的功能，适合研究用户此前提出的规则操作。虽然 Jetpack 库已有稳定版本，官方总览仍将整体集成标为实验预览；与 Gemini 连接需要 Connected Apps Platform 开发者预览，跨应用调用受权限约束。应先设计用户可见的规则预览与确认，并避免默认向外提供密码或通知原文；当前不视作已实现。[AppFunctions 总览](https://developer.android.com/ai/appfunctions) · [Jetpack 发布记录](https://developer.android.com/jetpack/androidx/releases/appfunctions)
- **桌面倒计时组件**：若将来需要显示在 Android 启动器，可评估 Jetpack Glance。桌面组件由系统宿主更新，不能假定支持应用内的连续逐秒动画；位图和后台执行也有系统限制。[Glance 指南](https://developer.android.com/develop/ui/compose/glance/create-app-widget)
- **密码自动填充**：若将来希望墨记成为系统密码提供方，可单独评估 Android Autofill 与 Credential Manager Provider。它涉及用户授权、密码暴露边界和设备兼容性，不是 Compose 迁移的自动结果。[Credential Provider 指南](https://developer.android.com/identity/sign-in/credential-provider)
