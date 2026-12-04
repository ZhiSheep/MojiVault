# 阅读与音乐：连接方式

## 已实现

- 微信读书：通过 [官方 Skill 文档](https://github.com/Tencent/WeChatReading) 中的 Agent API Gateway 读取书架、划线、想法和阅读进度。电子书与有声书分别处理；书签内容不在当前接口中提供。保存到知识库是用户主动执行的操作。
- 网易云音乐：默认由手机直接通过 HTTPS 请求网易云，不需要自行部署 MCP。无需登录即可搜索；通过网易云网页登录并验证账号后可分页查看自己的歌单，点击歌曲或歌单会打开网易云的链接。读取采用社区兼容协议，参考 [Melodia](https://github.com/rinchao0721/Melodia)（MIT 许可，许可文本随应用附带），不是网易公开的 Android SDK，服务端变动、限制或登录方式变化都可能使其不可用。不能直接读取已安装的网易云 App 或系统浏览器的登录状态；仍需联网。
- 原有自定义 HTTPS MCP Streamable HTTP 连接作为可选的其他连接方式保留。适配器识别 `music_search` 和 `get_user_library`。示例 [netease-music-mcp](https://github.com/YuanYeYouTao/netease-music-mcp) 是第三方项目，需用户自行部署和授权。
- MCP 的 JSON-RPC 握手、会话、工具发现和调用与音乐数据适配分开。当前支持 2025-03-26、2025-06-18、2025-11-25 的 Streamable HTTP，以及服务返回的 JSON 或 SSE 响应；不支持 stdio、2026-07-28 或 OAuth 授权流程，不执行未列出的工具。

微信读书 Key、网易云登录凭据与 MCP 地址及可选令牌使用 Android Keystore AES-GCM 加密保存在本机。网易云登录页面使用隔离的 WebView 数据目录，不注入 JavaScript 桥，不读取密码；仅在登录页面处于前台时检查会话，结束时清除 WebView 的登录 Cookie。微信读书 Key 只发往微信读书官方网关，网易云凭据只用于网易云固定域名，MCP 令牌只发往用户指定的 HTTPS 服务器；禁止自动重定向。书架、划线与音乐结果只在前台按需获取，不创建常驻服务或后台轮询。

## Skill 与 MCP 的区别

[Agent Skill](https://agentskills.io/specification) 是供智能体读取的说明、资源和可选脚本，并不自动提供 Android 上可调用的服务。[MCP](https://modelcontextprotocol.io/specification/2025-11-25/basic/transports) 定义连接和工具调用协议，但各服务的工具名、参数、数据结构与授权仍需要独立适配。

[网易云官方 Skill](https://github.com/NetEase/skills) 依赖 Node.js 的 `ncm-cli`，需要开放平台 appId/privateKey 与用户登录；它不是一个直接可在 Android 内运行的 MCP 服务。当前应用不会安装该 CLI 或部署服务器。

## 验证

`tests/run-content-connections-android.sh` 在隔离模拟器上使用伪造响应测试微信读书请求和分页、阅读进度、MCP 会话与工具分页、网易云直连接口的数据解析、凭据过滤及本机加密。匿名歌曲搜索另行使用实际网易云网络接口验证。没有用户账号时，不能验证实际登录、个人歌单或服务端对该账号的限制。
