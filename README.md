# AuraApp

JM-Aura 的双模式跨平台客户端：既能连接自建 **JM-Aura 服务端**，也能在**本地模式**下直连 JM/Bika。

> 当前阶段：需求与架构设计。尚未开始实现客户端代码。

## 核心方向

- **Aura 模式**：客户端连接 JM-Aura 服务端，使用服务端账号、同步、社区、投票、统计与 MCP 能力。
- **本地模式**：客户端不经过 JM-Aura，直接访问 JM/Bika；用户自由登录自己的上游账号。
- **Android 优先，多平台预留**：优先落地 Android，架构按 Kotlin Multiplatform / Compose Multiplatform 预留桌面与 iOS 扩展空间。
- **轻量低占用**：目标尽量支持 Android 7（API 24），重点照顾 4GB 内存以下设备。
- **Kotlin + Rust 混合架构**：Kotlin/Compose 负责产品、UI 与系统能力；Rust 负责边界清晰的高性能核心。
- **插件化预留**：皮肤、数据源、布局、功能扩展、AI 工具都从第一天纳入架构设计。
- **AI 看板娘**：用户自填 API Key；AI 不只是聊天，而是能通过受权限约束的工具查询和操作客户端能力。

## 文档

1. [需求确认与开放问题](docs/01-requirements.md)
2. [总体架构草案](docs/02-architecture.md)
3. [插件系统草案](docs/03-plugin-system.md)
4. [皮肤、主题与液态玻璃评估](docs/04-liquid-glass-and-theming.md)
5. [AI Agent 与看板娘设计](docs/05-ai-mascot.md)
6. [JM-Aura 后端移动端 API 缺口](docs/06-backend-api-needs.md)
7. [实施路线图](docs/07-roadmap.md)
8. [调研资料摘要](docs/08-research-notes.md)

## 当前最重要的开放问题

- 是否接受“本地模式无法真正复刻 Aura 社区、投票、统计和爱发电权益”这一能力边界？
- 是否允许为 Aura 模式补移动端专用后端 API？
- AI 第一版是否以 OpenAI-compatible API 为主？
- 看板娘使用 Live2D，还是先采用授权风险更低的 Rive/静态立绘方案？
- 插件系统最终开放到声明式配置、脚本，还是签名代码插件？

## 法律与合规提示

本项目计划作为第三方客户端，与 JMComic、哔咔漫画及其关联方无隶属、合作、授权或官方认可关系。应用本身不存储、不分发漫画内容；内容由用户主动访问的第三方服务提供。首次启动应提供 18+ 确认与免责声明。
