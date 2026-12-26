# AuraApp

JM-Aura 的双模式跨平台客户端：两种模式共享本地直连 JM/Bika/拷贝漫画的数据面核心；Aura 模式额外连接固定的官方服务端获取账号、同步和社区能力。

> 当前阶段：项目骨架与技术验证。产品需求、架构和官方服务端 API 需求仍在迭代。

## 核心方向

- **Aura 模式**：首页、搜索、详情、阅读和本地下载默认仍走客户端本地直连核心；固定官方 JM-Aura 服务端只承担 Aura 账号、历史/设置同步、社区、投票、统计、MCP 与服务器代下载等控制面能力。
- **本地模式**：客户端不经过 JM-Aura，直接访问 JM/Bika/拷贝漫画；用户自由登录自己的上游账号。
- **Android 优先，多平台预留**：优先落地 Android，架构按 Kotlin Multiplatform / Compose Multiplatform 预留桌面与 iOS 扩展空间。
- **轻量低占用**：目标尽量支持 Android 7（API 24），重点照顾 4GB 内存以下设备。
- **Kotlin + Rust 混合架构**：Kotlin/Compose 负责产品、UI 与系统能力；Rust 负责边界清晰的高性能核心。
- **脚本插件系统**：用户可编写 JavaScript 插件扩展数据源、布局、功能、AI 工具和自动化；WASM 面向多语言高性能插件；第三方插件禁止执行 `.so`/APK 原生代码，系统能力只通过宿主受控接口提供。
- **AI 看板娘**：用户自填 API Key；AI 不只是聊天，而是能通过受权限约束的工具调用网页版已有能力；看板娘按 Livliv 方向设计。

## 文档

1. [需求确认与开放问题](docs/01-requirements.md)
2. [总体架构草案](docs/02-architecture.md)
3. [插件系统草案](docs/03-plugin-system.md)
4. [皮肤、主题与液态玻璃评估](docs/04-liquid-glass-and-theming.md)
5. [AI Agent 与看板娘设计](docs/05-ai-mascot.md)
6. [JM-Aura 后端移动端 API 缺口](docs/06-backend-api-needs.md)
7. [实施路线图](docs/07-roadmap.md)
8. [调研资料摘要](docs/08-research-notes.md)
9. [给官方服务端的专用 API 需求](docs/09-official-server-api-request.md)
10. [JM 水印清理与插件化图像处理](docs/10-watermark-removal.md)

## 当前最重要的开放问题

- 是否接受“本地模式无法真正复刻 Aura 社区、投票、统计和爱发电权益”这一能力边界？
- AI 第一版是否以 OpenAI-compatible API 为主？
- Livliv 在 Android 上采用 WebGL/WebView 容器、原生桥接，还是先静态降级？
- 插件脚本 runtime 具体采用 QuickJS 还是其他轻量 JS 引擎？

## 当前项目骨架

- `app/`：Android Compose 空壳，包含 18+ 确认、Aura/本地模式选择和能力边界展示；
- `core/domain/`：统一实体、Provider 接口和能力模型；
- `core/provider-aura/`：官方 Aura 服务端控制面 Provider 骨架与本地数据面组合；
- `core/provider-local/`：本地直连上游数据面实现（Aura/本地两种模式共用）；已包含 JM/哔咔/拷贝漫画与 JM 小说的搜索、详情、章节协议初版、JM 加密传输、哔咔签名传输与拷贝漫画官方客户端身份回退；
- `core/plugin-api/`：插件 manifest、权限、贡献点和宿主生命周期接口；
- `rust/aura-core/`：Rust 高性能核心起点，目前实现并测试 JM 图片分块数、像素行反置乱、水印模板解析/检测和透明反叠加；
- `.github/workflows/ci.yml`：Android Debug 构建与 Rust 测试 CI。

本地构建：

```bash
./gradlew :app:assembleDebug
cargo test --manifest-path rust/aura-core/Cargo.toml
```

## 法律与合规提示

本项目计划作为第三方客户端，与 JMComic、哔咔漫画及其关联方无隶属、合作、授权或官方认可关系。应用本身不存储、不分发漫画内容；内容由用户主动访问的第三方服务提供。首次启动应提供 18+ 确认与免责声明。
