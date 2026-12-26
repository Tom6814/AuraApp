# 02. 总体架构草案

## 1. 架构目标

AuraApp 的架构必须同时满足六个约束：

1. Aura 模式与本地模式共享大部分 UI 和业务逻辑。
2. Aura 模式与本地模式共享同一套 JM/Bika/拷贝漫画直连数据面核心；Aura 服务端只承担控制面与跨设备能力，不作为默认图片/目录代理。
3. Android 优先，但核心边界能迁移到 Compose Multiplatform。
4. 低端设备低内存、低电量、低启动成本。
5. 插件系统未来能影响数据源、脚本逻辑、布局和功能，而不是事后硬改。
6. AI 看板娘能通过统一工具层调用能力，而不是直接散落调用 UI 或网络代码。

## 2. 推荐技术栈

| 层 | 推荐技术 | 说明 |
|---|---|---|
| UI | Jetpack Compose / Compose Multiplatform + Material 3 | Android 先行，平板/桌面预留 |
| 异步 | Kotlin Coroutines + Flow | 与 Compose/KMP 匹配 |
| 网络 | Ktor Client 或 OkHttp/Retrofit（Android 层） | 需评估 KMP 与底层控制能力；上游协议集中在 provider |
| 序列化 | kotlinx.serialization | KMP 友好 |
| 本地数据库 | Room（Android 先行）/ SQLDelight（若 KMP 共享优先） | 需在技术验证阶段拍板 |
| 设置存储 | DataStore / multiplatform-settings | 按平台抽象 |
| 图片 | Coil + 自定义 decoder/transformation | 阅读器关键路径 |
| 后台任务 | WorkManager（Android） | 下载、同步、清理 |
| Rust 绑定 | UniFFI / Gobley 或同类 Gradle 插件 | Kotlin 调 Rust |
| Rust 核心 | reqwest/rustls、image、zip、tokio 或可拆分同步核心 | 只放边界清晰的热点能力 |
| 安全存储 | Android Keystore + AES-GCM + DataStore/文件 | 不用明文存账号和 API Key |

## 3. 分层架构

```text
┌────────────────────────────────────────────────────────────┐
│ apps/android ( future: apps/desktop, apps/ios )             │
│  Compose UI、导航、系统能力、通知、分享、后台任务、应用锁      │
└────────────────────────────────────────────────────────────┘
                            │
┌────────────────────────────────────────────────────────────┐
│ feature modules                                            │
│  catalog / detail / reader / downloads / library / community│
│  settings / ai / mascot / plugins                           │
└────────────────────────────────────────────────────────────┘
                            │
┌────────────────────────────────────────────────────────────┐
│ core-domain                                                │
│  统一实体、用例、能力模型、错误模型、分页模型、权限模型         │
│  CatalogProvider / NovelProvider / AccountProvider          │
│  DownloadProvider / LibraryProvider / CommunityProvider     │
└────────────────────────────────────────────────────────────┘
              │                              │
┌─────────────────────────────┐  ┌────────────────────────────┐
│ provider-aura（控制面）      │  │ provider-local（数据面）    │
│  Aura auth/sync/community    │  │ 直连 JM/Bika/拷贝漫画漫画/小说/下载  │
│  MCP/server downloads        │  │ 上游账号态、缓存、反置乱     │
└─────────────────────────────┘  └────────────────────────────┘
              │                              │
┌────────────────────────────────────────────────────────────┐
│ core-data / core-storage                                   │
│  缓存、历史、书架、下载索引、阅读设置、插件状态、AI 会话        │
└────────────────────────────────────────────────────────────┘
                            │
┌────────────────────────────────────────────────────────────┐
│ rust-core                                                  │
│  图片反置乱/转码、CBZ/ZIP、下载流水线、协议热点、加密/签名     │
└────────────────────────────────────────────────────────────┘
```

## 4. 统一 Provider 模型

UI 和功能层不直接关心当前是 Aura 模式还是本地模式，只依赖统一接口：

```kotlin
interface CatalogProvider {
    suspend fun capabilities(): ProviderCapabilities
    suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<ComicSummary>
    suspend fun comic(source: ContentSource, id: String): ComicDetail
    suspend fun chapter(source: ContentSource, id: String): ChapterDetail
}

interface NovelProvider {
    suspend fun list(source: ContentSource, page: Int): PagedResult<NovelSummary>
    suspend fun search(source: ContentSource, query: String, page: Int): PagedResult<NovelSummary>
    suspend fun novel(source: ContentSource, id: String): NovelDetail
    suspend fun chapter(source: ContentSource, id: String, language: String = "tw"): NovelChapter
}

interface AccountProvider {
    suspend fun state(source: ContentSource): UpstreamAccountState
    suspend fun bind(source: ContentSource, credentials: Credentials): UpstreamAccountState
    suspend fun favorites(source: ContentSource, page: Int): PagedResult<ComicSummary>
    suspend fun setFavorite(source: ContentSource, id: String, favorite: Boolean)
    suspend fun checkin(source: ContentSource): CheckinResult
}

interface LibraryProvider {
    suspend fun history(): List<ReadingHistory>
    suspend fun saveHistory(entry: ReadingHistory)
    suspend fun readerSettings(): ReaderSettings
    suspend fun saveReaderSettings(settings: ReaderSettings)
}

interface ClientProviderBundle {
    val mode: ClientMode
    val catalog: CatalogProvider
    val novel: NovelProvider
    val account: AccountProvider
    val library: LibraryProvider
    val aura: AuraControlPlane? // 本地模式为 null
}
```

每个接口返回能力标记，UI 根据能力显示/隐藏入口。例如：

```kotlin
data class ProviderCapabilities(
    val community: Boolean,
    val polls: Boolean,
    val novels: Boolean,
    val comments: Boolean,
    val favoriteFolders: Boolean,
    val serverDownloads: Boolean,
    val sync: Boolean,
)
```

### Aura Provider（控制面）

Aura 模式不是“所有请求都走服务端”。它应由两个 provider 组合而成：

- **数据面**：复用 `provider-local` 直连 JM/Bika/拷贝漫画，负责首页、搜索、详情、章节、阅读图片、本地下载和上游公开内容；
- **控制面**：连接固定官方 JM-Aura 服务端 `https://web2.jmco.cc`，负责 manifest/auth/refresh、阅读历史同步、阅读器设置同步、社区、投票、爱发电、AI/MCP 和服务器代下载任务。

设计约束：

- 不提供任意自建服务器切换，只连接固定官方服务端；
- 服务端 catalog/image proxy 保留为兼容与回退路径，不作为默认高性能路径；
- 直连上游会让上游/图床看到用户 IP，客户端应提供直连/代理策略或至少自动回退；
- Aura 登录采用“登录 JM 账号”流程：服务端验证 JM 上游凭据后自动创建/更新 Aura 用户投影；客户端不展示单独 Aura 注册流程；
- 选择 Aura 模式后必须先登录，成功前不得进入浏览、书架、下载、插件等功能；
- Aura 账号和 JM/哔咔/拷贝上游账号必须拆开建模，不能混为一个 `AccountProvider`；
- 服务器代下载任务和 App 本地下载任务是两套任务，不能在 UI/数据模型里混成一个列表；
- 需要补移动端 token、manifest、任务列表、批量同步等 API，详见 [06-backend-api-needs](06-backend-api-needs.md) 与 [09-official-server-api-request](09-official-server-api-request.md)。

### Local Provider（数据面）

- 直连 JM/Bika/拷贝漫画，复制 JM-Aura 服务端中的上游访问逻辑；
- 同时作为本地模式完整数据面和 Aura 模式默认数据面；
- 本地模式下用户直接登录 JM/Bika/拷贝，凭据只保存在本机并加密；
- Aura 模式下 JM 身份随登录自动可用；哔咔/拷贝优先继承服务端已有绑定，缺失或过期时再要求绑定/修复；
- 本地模式的历史、设置、书架、下载默认保存在本机；
- 不支持真正的共享社区/投票/服务端统计；
- AI 工具层调用本地工具实现。

## 5. Rust 核心的合理边界

不建议把整个客户端都写进 Rust，也不建议所有网络/状态都跨 FFI。推荐边界：

### 适合放入 Rust 的部分

- JM 图片反置乱与裁剪重组；
- 图片转码、缩放、格式识别；
- CBZ/ZIP/EPUB/TXT 生成与读取；
- 下载流水线的磁盘写入、校验、断点状态；
- JM/Bika 协议中的签名、AES、动态域名解析等热点逻辑；
- 大文件处理与内存敏感路径。

### 不建议第一版放入 Rust 的部分

- Compose/UI 状态；
- Android 通知、权限、WorkManager；
- AI 对话编排；
- 插件宿主；
- 高频增删改的小型业务对象；
- 需要平台能力的密钥/Keystore 操作。

### 可复用的 JM-Aura 服务端经验

JM-Aura 当前 Rust 后端已经有以下成熟实现，可作为 AuraApp 的协议参考和部分逻辑迁移来源：

- JM token、AES 解密、动态域名服务、域名测速/故障切换；
- 哔咔签名、认证、API 基础请求；
- 拷贝漫画镜像域名轮换、官方客户端伪装回退、章节分组与图片顺序解析；
- JM 图片反置乱算法、缩略图、JPEG/PNG 转码；
- 上游缓存、single-flight、SWR 思想；
- MCP 工具清单和调用语义。

但服务端实现不能直接照搬，因为手机端的生命周期、内存预算、取消语义、后台限制和存储模型完全不同。

## 6. 下载架构

### 本地下载流水线

```text
章节列表
  → DownloadPlanner 计算页面任务
  → WorkManager/前台服务调度
  → 网络抓取（受限并发）
  → Rust 反置乱/转码（必要时）
  → 原子写入临时文件
  → 完成后更新 Room/索引
  → 可选导出 CBZ/ZIP/TXT/EPUB
```

必须具备：

- 任务状态机：queued/downloading/paused/failed/completed/cancelled；
- 断点续传或至少页面级断点；
- 网络类型与电量约束；
- 存储空间预算与自动清理；
- 页面级失败重试；
- 下载过程中不阻塞在线阅读。

## 7. 阅读器性能策略

低端机优先，阅读器不能简单“全部加载”。

- 只保留视口附近页面的解码 Bitmap；
- 预加载下几张，但限制并发和内存；
- 大图按屏幕宽度 downsampling；
- 长条图分页/切片渲染，避免单张巨型 Bitmap；
- 阅读器不启用液态玻璃实时折射背景；
- 设置内存预算，低端机自动降低缓存和预取；
- 本地模式反置乱尽量零拷贝，避免 Rust/Kotlin 间重复复制大图。

建议初始性能预算（待实测校准）：

| 场景 | 目标 |
|---|---|
| 冷启动到首页 | 中端机 < 1.5s，低端机 < 2.5s |
| 浏览页常驻内存 | 尽量 < 250MB |
| 阅读器常驻内存 | 尽量 < 350MB，低端机更低 |
| 图片缓存 | 可配置，默认有硬上限 |
| 后台下载 | 不明显影响前台滚动帧率 |

## 8. 模块建议

```text
AuraApp/
├── apps/
│   └── android/
├── core/
│   ├── domain/
│   ├── data/
│   ├── storage/
│   ├── network/
│   └── plugin-api/
├── providers/
│   ├── aura/
│   └── local/
├── rust/
│   └── aura-core/
├── features/
│   ├── catalog/
│   ├── detail/
│   ├── reader/
│   ├── downloads/
│   ├── library/
│   ├── community/
│   ├── settings/
│   ├── ai/
│   └── mascot/
└── plugins/
    ├── theme-api/
    ├── source-api/
    └── builtin/
```

第一版可以把部分模块合在一个 Gradle module 中，但包边界和依赖方向必须按这个结构预留。

## 9. 技术验证清单

在正式铺开 UI 前先做 4 个 proof-of-concept：

1. Rust 反置乱库能被 Android Kotlin 调用，输入输出大图不发生多次复制；
2. 本地模式 JM/Bika 登录、搜索、详情、章节页表能跑通；
3. Liquid Glass 在 API 24/低端设备上有明确降级路径；
4. Compose Multiplatform 模块拆分不会阻碍 Android 使用 WorkManager、Coil、Keystore。
