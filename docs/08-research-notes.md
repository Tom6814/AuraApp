# 08. 调研资料摘要

本文记录当前方案参考过的主要资料和得出的结论。外部链接内容可能变化，关键决策应以仓库内文档为准。

## 1. JM/Bika Android 客户端参考

### JMComicX

链接：<https://github.com/Sakura-TWT/JMComicX/>

可参考点：

- Kotlin + Jetpack Compose；
- `app -> core` 分层；
- 协议、动态线路、会话、图片处理与 UI 隔离；
- 网络故障、线路失效、会话过期、图片失败都有明确恢复路径；
- Android Keystore 凭据加密；
- 图片在 Bitmap 阶段按还原计划重组；
- 协议集中管理而不是散落页面。

对 AuraApp 的启发：

- 本地模式必须有独立 `core`，不能只是 UI 调接口；
- 线路、签名、解密、Cookie、错误恢复应集中在 provider-local；
- 阅读器是第一优先级，不是普通列表页的附属功能。

### jm-comic-android / YOMII

链接：<https://github.com/1976764/jm-comic-android>

可参考点：

- Kotlin + Compose + Chaquopy；
- 内嵌 Python `jmcomic` 库获取数据。

对 AuraApp 的启发：

- 内嵌 Python 虽然快，但会增加包体、内存、启动成本和维护复杂度；
- 与用户“低占用、轻量”的目标冲突，因此不建议走 Chaquopy 路线。

### jmcomic-next

链接：<https://github.com/HongShi2333/jmcomic-next>

可作为第三方 JM 客户端功能和交互对照，但 AuraApp 的定位不同：AuraApp 不是单纯直连客户端，还要承担 JM-Aura 服务端客户端与同步层。

## 2. Android 插件与动态代码安全

### Android 官方：Dynamic Code Loading

链接：<https://developer.android.google.cn/privacy-and-security/risks/dynamic-code-loading>

关键结论：

- 动态加载代码会引入高风险；
- 远程加载代码尤其危险，并可能违反应用商店政策；
- 官方建议除非有明确业务需要，否则避免动态代码加载；
- 如果必须加载，应使用可信来源、私有存储和完整性校验。

### OWASP MAS：Unsafe Dynamic Code Loading

链接：<https://mas.owasp.org/MASWE/MASVS-CODE/MASWE-0049/>

关键结论：

- 未校验来源和完整性的动态代码可导致宿主应用完全失陷；
- 插件可读取宿主账号、Cookie、API Key 和私有数据；
- 应避免动态代码，或至少做签名、可信来源、隔离与权限控制。

对 AuraApp 的启发：

- 插件第一优先级应是声明式主题/布局/数据源；
- 不能一开始开放任意 APK、DEX、远程 JS 执行；
- 如果未来支持代码插件，必须签名、权限声明、版本兼容、安装确认和回滚。

### Mihon/Tachiyomi 扩展模式

链接：<https://deepwiki.com/mihonapp/mihon/7-extension-system>

可参考点：

- APK 扩展模型适合漫画源生态；
- 有安装、发现、签名、来源注册、生命周期管理；
- 扩展不是简单“加载代码”，而是一套完整管理系统。

对 AuraApp 的启发：

- 如果未来做第三方数据源生态，工程量相当于一个完整插件平台，不是小功能；
- 第一阶段先内建插件化和声明式数据源更现实。

## 3. Compose / 多平台

### Material Design 3 in Compose

链接：<https://developer.android.com/develop/ui/compose/designsystems/material3>

关键结论：

- M3 主题由 color scheme、typography、shapes 组成；
- 自定义这些 token 会系统性影响组件；
- Android 12+ 可使用 dynamic color。

对 AuraApp 的启发：

- 皮肤系统不能只替换几个颜色，而要设计完整 token；
- 默认主题、动态取色、自定义主题可以共存，但必须有明确优先级。

### Kotlin / Compose Multiplatform

链接：<https://kotlinlang.org/compose-multiplatform/>

关键结论：

- Compose Multiplatform 已可用于移动和桌面生产场景；
- Android/iOS/desktop 的代码共享可行性较高，但平台能力仍需抽象。

对 AuraApp 的启发：

- 可以预留多平台，但第一版不应为了全平台牺牲 Android 体验；
- WorkManager、Keystore、通知、文件系统等仍应放在 Android platform 层。

## 4. Rust ↔ Kotlin 集成

### Gobley / UniFFI

链接：<https://gobley.dev/docs/gradle-plugins/uniffi/>

关键结论：

- 可以通过 Gradle 插件构建 Rust 库并生成 Kotlin 绑定；
- Android/iOS/KMP 都有集成路径；
- 需要处理 ABI、异步、对象生命周期和平台构建链。

对 AuraApp 的启发：

- Rust 核心可做，但必须先做小型 proof-of-concept；
- FFI 边界越大，维护成本越高；
- 图片/压缩包/下载流水线这种边界清晰的能力最适合先迁移。

## 5. Live2D / Rive

### Live2D SDK License

链接：<https://www.live2d.com/en/sdk/license/>

关键结论：

- 开发验证可免费开始；
- 发布使用 SDK 的内容通常需要 Publication License；
- 个人和小规模企业可能有豁免，但 Expandable Application 等情况需单独确认；
- 发布前至少需要考虑协议流程。

对 AuraApp 的启发：

- Live2D 不能当作“随便加一个库”处理；
- 如果用户可导入模型或应用可扩展，授权问题更复杂；
- 需要先做 `MascotRenderer` 抽象，避免锁定。

### Rive Android

链接：<https://rive.app/docs/runtimes/android/android>

关键结论：

- Rive 有面向 Compose 的新 API；
- 更贴近 App UI 动画和交互；
- 可作为看板娘低风险替代方案。

## 6. JM-Aura 代码调研结论

仓库：<https://github.com/Tom6814/JM-Aura>

关键文件：

- `server-rs/src/jm.rs`：JM 动态域名、token、AES 解密、缓存、single-flight；
- `server-rs/src/bika.rs`：哔咔签名、认证、请求封装；
- `server-rs/src/img.rs`：图片抓取、反置乱、缩放、缓存；
- `server-rs/src/api/mcp.rs`：服务端 MCP 工具；
- `frontend-react/src/components/DscImage.tsx`：Web 端本机反置乱经验；
- `frontend-react/src/pages/Reader.tsx`：连续滚动阅读器和设置；
- `frontend-react/src/pages/Downloads.tsx`：下载任务管理现状。

结论：

- JM-Aura 服务端是 AuraApp 本地模式最好的协议参考；
- 但服务端高并发缓存模型不能直接照搬到手机；
- 移动端更需要取消、断点、省电、磁盘预算和生命周期感知。

## 7. Devin-watch Liquid Glass 调研结论

仓库：<https://github.com/Tom6814/Devin-watch>

关键结论：

- Liquid Glass 实现改编自 Glisse，MIT license；
- Android 14+ 可走 RuntimeShader/GPU；
- Android 14 以下有 CPU fallback，但低端机成本高；
- 可用于 AuraApp，但必须做质量分级和使用范围限制。

## 8. 当前最重要的调研判断

1. AuraApp 不应做“WebView 套壳”，否则无法实现本地模式、插件、阅读器性能和 AI 工具层。
2. 不应内嵌 Python 爬虫库，虽然快但违背低占用目标。
3. 不应一开始开放任意代码插件，安全问题会反噬整个项目。
4. Rust 有价值，但应放在高性能核心，而不是强行替代 Kotlin 产品层。
5. Liquid Glass 可以作为差异化视觉，但必须按设备能力降级。
6. Live2D 是产品吸引力，也是授权/性能风险，必须先抽象并确认许可路径。
