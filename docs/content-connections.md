# 微信读书连接

通过 [微信读书官方 Skill](https://github.com/Tencent/WeChatReading) 文档中的 Agent API Gateway 读取书架、笔记本、划线、想法和阅读进度。笔记本按官方游标分页，书签只显示数量；电子书与有声书分别处理，文章收藏入口不包含文章内容。同一章节、同一范围的划线与想法在详情中合并展示，无法确认关联的内容保持独立。保存到知识库是用户主动执行的操作。

微信读书 Key 使用 Android Keystore AES-GCM 加密保存在本机，只发往微信读书官方网关；禁止自动重定向。书架和划线只在前台按需获取，不创建常驻服务或后台轮询；封面只从腾讯域名加载，最多同时请求四张，离开视图时取消请求。

此前的音乐功能已移除。升级后启动应用会清除该功能保存在本机的连接配置和隔离的登录网页数据，不影响微信读书凭据或普通浏览器数据。

[Agent Skill](https://agentskills.io/specification) 是供智能体读取的说明、资源和可选脚本；[MCP](https://modelcontextprotocol.io/specification/2025-11-25/basic/transports) 定义工具连接协议。不同服务的工具、授权方式和数据结构仍需要分别适配；官方提供 Skill 或 MCP 不等于可直接在 Android 中安装使用。

`tests/run-content-connections-android.sh` 使用伪造响应测试微信读书请求、笔记本游标分页、划线与想法匹配、阅读进度、MCP 基础传输、本机凭据加密及旧连接数据清理。真实账号数据需用户自行连接后验证。
