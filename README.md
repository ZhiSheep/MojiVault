# 墨记 · MojiVault

墨记是一个原生 Android 个人工具箱。密码库、通知助手、网页收藏和配置中心均可独立使用，无需登录账号。

- 密码库使用本地加密存储，支持可选主密码验证、截图识别、历史密码、模糊查找和版本对比。
- 备份可使用加密文件或 HTTPS WebDAV，恢复时验证备份口令。
- 通知助手经系统授权后按应用记录内容或数量，可查看日期、来源和通知时间线。
- 网页收藏提供本机搜索和独立阅读页。
- 配置中心支持 JSON 规则导入、导出、文件绑定和应用记录。

## 开发

需要 JDK 17、Android SDK 35 和 Gradle Wrapper（仓库已包含）。最低运行 Android 11（API 30）。

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

发布使用独立保管的签名证书。签名私钥、密钥口令、真实数据、WebDAV 凭据、本地构建缓存和生成的 APK 不进入 Git 历史。更新已安装的发行版时须使用同一个签名证书。

## 设计

支持五套主题。常用操作使用本地矢量图标，第三方网站图标仅使用资源中已包含的品牌图标或通用图标。图标不依赖远程 favicon 请求。相关设计和第三方许可见 [UI 参考](docs/ui-reference.md) 及应用的 `assets/licenses`。

## 工程结构

- `app/src/main/java/app/moji/vault` — 原生界面和各功能模块。
- `app/src/main/res` — 主题、矢量图标和图片资源。
- `app/src/main/assets` — 规则规范和第三方许可。
