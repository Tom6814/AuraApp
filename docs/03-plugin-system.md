# 03. 插件系统草案

## 1. 设计目标

用户已明确新的插件目标：

> 插件能力尽量最大、最自由，达到用户可以自己写脚本的程度。

因此 AuraApp 的插件系统不能只是主题包或 JSON 数据源，而应该把**脚本插件**作为一等能力来设计。

目标能力：

- 自定义数据源；
- 自定义搜索/详情/章节解析；
- 自定义页面区块和布局；
- 自定义阅读器动作；
- 自定义下载处理器；
- 自定义 AI 工具；
- 自定义自动化脚本；
- 自定义主题资源；
- 高性能图像/下载处理器；
- 未来可扩展整个软件的功能边界。

与此同时，安全不能靠“相信插件作者”，而要靠宿主架构保证：**自由能力 + 明确授权 + 隔离执行 + 可审计 + 可回滚**。

## 2. 总体原则

> 默认自由，敏感显式授权；不是一刀切禁止高风险能力，而是让高风险能力可见、可控、可撤销。

核心原则：

1. 插件脚本是正式产品能力，不是事后外挂；
2. 宿主所有暴露能力都通过稳定 Plugin API，而不是暴露内部实现；
3. 脚本不能直接碰宿主内存、账号密码、Cookie、AI API Key；
4. 网络、存储、账号、下载、AI、UI 等能力由宿主桥接并检查权限；
5. 插件崩溃、死循环、网络失败不能拖垮主 App；
6. 用户能查看插件权限、行为日志、网络域名和文件访问；
7. 插件可禁用、回滚、卸载并清理数据。

## 3. 插件形态

统一使用插件包：

```text
plugin.zip
├── manifest.json
├── main.js              # 脚本插件入口，可选
├── main.wasm            # WASM 插件入口，可选
├── README.md
├── assets/
├── themes/
└── migrations/
```

插件能力采用“双开放格式 + 宿主内置能力层”：

| 层 | 格式 | 定位 |
|---|---|---|
| 主脚本层 | JavaScript / QuickJS | 普通用户最易写的数据源、解析、页面动作、自动化、AI 工具 |
| 高性能安全层 | WASM | Rust、AssemblyScript、C/C++ 等语言编译成可移植插件，适合图像、解析、加解密等重计算 |
| 宿主内置层 | Host built-in Rust/核心模块 | 最高性能和最深系统能力；只随 App 自带分发，不开放第三方原生插件安装 |

JavaScript 仍是普通脚本作者的首选：用户熟悉度高，JSON/HTTP 数据处理自然，适合漫画站 API 和 HTML 解析，可通过 QuickJS 一类小型引擎嵌入。

WASM 是“插件不只是 JS”的主要答案。它允许插件作者使用多种语言，同时保持内存隔离和较清晰的能力边界。第一版可以把 WASM 作为高级格式逐步验证，不必和 JS 同时完整开放。

**第三方插件一律禁止执行 `.so`、APK 原生代码或任意本机二进制。**即使插件作者声明用途、用户手动同意，也不开放这条路径。插件需要通知、下载、图片处理、文件、网络、AI 或系统能力时，只能调用 App 提供的受控接口；接口负责权限检查、限流、审计、撤销和失败回退。Rust 仍然可以用于 AuraApp 自己内置的核心能力和自带插件，但这属于 App 代码，不是第三方可安装的原生插件。

## 4. Manifest 设计

```json
{
  "id": "dev.example.plugin",
  "name": "示例脚本插件",
  "version": "1.0.0",
  "type": "script",
  "hostApi": ">=1.0 <2.0",
  "minAppVersion": "0.1.0",
  "publisher": "example",
  "homepage": "https://example.com",
  "entry": "main.js",
  "permissions": [
    "network",
    "network.any_host",
    "source.register",
    "ui.contribute",
    "reader.actions",
    "download.control",
    "ai.tools"
  ],
  "trusted": false,
  "signature": null
}
```

字段要求：

- `hostApi` 用来避免插件和宿主版本不兼容；
- `permissions` 安装前必须展示；
- `trusted` 标记用户是否把该插件加入信任列表；
- `signature` 可先为空，但签名插件/插件仓库是未来方向；
- 未签名个人脚本也允许安装，但必须显示明显风险提示。


## 4.1 已实现的声明式皮肤包（aura.theme/v1）

第一版可安装的第三方插件是声明式皮肤包，格式为纯 JSON 或包含 `plugin.json` 的 ZIP：

```json
{
  "format": "aura.theme/v1",
  "id": "aura.example.aurora-theme",
  "name": "极光紫",
  "version": "1.0.0",
  "type": "Theme",
  "runtime": "Declarative",
  "hostApi": "2026.1",
  "publisher": "Aura 示例",
  "permissions": ["UiContribute"],
  "theme": {
    "primary": "#6E579C",
    "light": { "background": "#F5F1FA", "surface": "#FFFDFE" },
    "dark": { "background": "#16121D", "surface": "#1F1A29" }
  }
}
```

`theme.primary` 是必选主色种子，宿主会从它生成完整浅色/深色配色；`theme.light` / `theme.dark` 可选，用来按角色覆盖生成结果，允许的键：`primary`、`onPrimary`、`primaryContainer`、`onPrimaryContainer`、`secondary`、`secondaryContainer`、`tertiary`、`tertiaryContainer`、`background`、`surface`、`surfaceVariant`、`outline`。覆盖值与启用时的主色绑定：用户在设置里手动改成别的颜色后，覆盖自动失效，避免残留。

约束：

- 插件包最大 512 KiB，`plugin.json` 最大 128 KiB；
- `id` 只能使用小写字母、数字、点、下划线和短横线，且不能与内建插件冲突；
- 皮肤插件最多只能声明 `UiContribute` 权限，不涉及网络、账号、存储；
- 安装后默认不启用；用户打开开关时由宿主把 `theme.primary` 应用为自定义主色并生成完整配色，关闭或卸载时回到默认暖纸皮肤；
- 声明式皮肤包不包含任何可执行代码，是未来 JS/WASM 运行时之前验证“安装—授权—开关—日志—卸载”插件生命周期的安全切片。

示例见 `examples/plugins/aurora-theme.json`。

## 5. 权限模型

| 权限 | 说明 | 默认 |
|---|---|---|
| `network` | 可请求 manifest 声明域名 | 默认拒绝 |
| `network.any_host` | 可访问任意域名 | 单独高风险确认 |
| `storage.read` | 读取插件自己的文件/授权目录 | 可授权 |
| `storage.write` | 写入插件自己的目录/下载目录 | 可授权 |
| `source.register` | 注册数据源 | 核心能力 |
| `ui.contribute` | 注册页面/插槽/卡片/菜单 | 核心能力 |
| `reader.actions` | 注册阅读器动作/事件 | 可授权 |
| `download.control` | 创建、暂停、取消、处理下载 | 高风险确认 |
| `image.process` | 读取并生成阅读/下载图片的像素处理结果 | 高风险确认 |
| `model.local` | 使用插件随包或已下载的本地模型文件 | 可授权，需说明模型大小 |
| `library.read` | 读取本地书架/历史摘要 | 高风险确认 |
| `library.write` | 修改书架/历史 | 高风险确认 |
| `account.read` | 读取登录状态和非敏感账号标识 | 高风险确认 |
| `account.use` | 使用登录态调用上游接口 | 极高风险，逐项确认 |
| `ai.tools` | 向 AI 注册工具 | 高风险确认 |
| `ai.write_actions` | AI 工具可执行写操作 | 必须二次确认 |
| `system.notifications` | 发通知 | 可授权 |

原则：

- 不允许插件直接读取原始密码、Cookie、Token、AI API Key；
- `account.use` 只允许通过宿主代理调用，不暴露原始凭据；
- 网络请求经过宿主 HTTP bridge，便于限流、审计、超时和域名控制；
- 文件访问优先限制在插件 sandbox 目录。

## 6. 脚本宿主 API 初稿

插件 `main.js` 示例：

```js
aura.plugin.register({
  async activate(ctx) {
    ctx.sources.register({
      id: 'example',
      name: '示例源',
      capabilities: { search: true, chapters: true },
      async search({ query, page }) {
        const res = await ctx.http.get(`https://example.com/search?q=${encodeURIComponent(query)}&page=${page}`)
        return ctx.parsers.json(res.body, {
          list: '$.items',
          id: 'id',
          title: 'title',
          cover: 'cover'
        })
      }
    })

    ctx.reader.registerAction({
      id: 'export-current-chapter',
      title: '导出当前章节',
      async run({ chapter }) {
        await ctx.downloads.exportChapter(chapter.id, { format: 'cbz' })
      }
    })

    ctx.ai.registerTool({
      name: 'example_lookup',
      description: '查询示例源额外信息',
      kind: 'read',
      inputSchema: {
        type: 'object',
        properties: { id: { type: 'string' } },
        required: ['id']
      },
      async call({ id }) {
        return { id, source: 'example' }
      }
    })
  },

  async deactivate(ctx) {
    await ctx.disposeAll()
  }
})
```

## 7. Host Bridge 能力分组

### `ctx.http`

- `get/post/put/delete`；
- headers/cookies 只能使用插件自己保存的数据；
- 超时、重试、限流、缓存策略由宿主控制；
- 记录域名、大小、耗时和失败原因；
- `network.any_host` 未授权时只能访问 manifest 声明域名。

### `ctx.sources`

- 注册搜索源；
- 注册详情解析；
- 注册章节/图片解析；
- 注册分类、排行、筛选；
- 可声明能力，UI 动态展示。

### `ctx.ui`

- 注册路由页面；
- 注册首页 section；
- 注册详情页 action；
- 注册设置页 section；
- 注册菜单项；
- 第一版 UI 使用声明式组件树，不允许脚本直接操作 Compose 内部对象。

### `ctx.reader`

- 注册阅读器动作；
- 监听章节打开/翻页/进度事件；
- 提供预加载/书签/导出等操作；
- 不允许无授权读取整张图片位图。

### `ctx.downloads`

- 创建下载任务；
- 注册自定义 artifact processor；
- 导出 CBZ/ZIP/TXT/EPUB；
- 查询/暂停/取消任务；
- 不能绕过用户存储限制。

### `ctx.images`

- 注册阅读图片处理器；
- 注册下载 artifact processor；
- 输入输出以宿主管理的像素 buffer/文件引用传递，不让脚本任意扫描存储；
- 支持声明 `reading`、`download`、`export` 等执行场景；
- 高风险图像处理建议走 WASM 或宿主内置处理器，不用 JS 做整图像素循环；
- 处理失败必须能回退原图，不能导致阅读或下载失败。

### `ctx.ai`

- 注册 AI 工具；
- 声明读/写类型；
- 声明是否需要用户确认；
- 返回结构化 JSON；
- AI 调用插件工具也走权限检查。

### `ctx.storage`

- 插件私有 KV；
- 插件私有文件目录；
- 数据导出/清理；
- 不提供主 App 全量文件访问。

### `ctx.log`

- 插件调试日志；
- 用户可在插件详情页查看；
- 日志自动脱敏，不能写 token/password。

## 8. 隔离和稳定性

脚本运行必须满足：

- 独立执行上下文；
- CPU 执行超时；
- 异步任务可取消；
- 内存上限；
- 网络并发上限；
- 文件大小上限；
- 崩溃不影响主 UI；
- 异常时展示插件错误页而不是闪退；
- 插件死循环时宿主可强制终止。

建议所有脚本调用都在 coroutine/worker 边界外再包一层 runtime timeout，不能只依赖协程取消，因为脚本引擎内部可能不配合取消。

## 9. 自由和安全的平衡

为了做到“最大自由”，以下能力可以开放，但必须明确授权：

- 任意域名网络访问；
- 使用登录态请求上游；
- 读取历史/书架；
- 控制下载；
- 处理阅读和下载图片；
- 向 AI 暴露工具；
- 修改插件私有数据；
- 注册深度阅读器动作。

以下能力原则上不开放原始形式：

- 明文密码；
- 原始 Cookie/Token；
- AI API Key；
- 其他插件私有数据；
- 主 App 内部数据库任意读写；
- 无限制文件系统访问。

如果未来确实需要更高权限，应该通过“受信插件 + 单独授权 + 签名/审计”的机制，而不是直接暴露全部内部 API。

## 10. 插件 UI 设计约束

脚本插件的 UI 第一版不直接执行 Compose 代码，而是使用声明式组件树：

```js
ctx.ui.registerPage({
  id: 'example-page',
  title: '示例页',
  render: {
    type: 'column',
    children: [
      { type: 'text', text: 'Hello plugin' },
      { type: 'button', text: '刷新', action: 'refresh' }
    ]
  },
  actions: {
    async refresh() {
      return { toast: '已刷新' }
    }
  }
})
```

原因：

- 避免脚本直接破坏 Compose 状态；
- 便于主题适配；
- 便于权限和布局约束；
- 未来可以升级成更自由的 UI DSL。

## 11. 插件界面体验

用户已明确：插件界面要尽量简洁易用，小白只需要管开关和授权。

因此插件 UI 分两层：

### 小白模式（默认）

插件管理采用两级页面，不把全部权限塞在一个界面里。

#### 插件列表页

列表页只显示：

- 插件名称、图标、作者、简介；
- 风险级别；
- 每个插件的总开关。

总开关语义必须明确：

- 关闭后停止该插件全部脚本、网络任务、UI 贡献、AI 工具和下载处理；
- 即使曾授予权限，关闭总开关后也不能继续使用；
- 重新打开后按已授权权限恢复。

#### 插件详情页

点击某个插件后进入详情页，显示：

- 它声明了哪些功能；
- 权限逐项开关；
- 白话权限说明；
- 网络域名和请求统计；
- 运行日志和错误信息；
- AI 工具调用记录；
- 存储占用；
- 卸载/清理数据入口。

权限文案不能使用纯技术术语。例如：

| 技术权限 | 小白文案 |
|---|---|
| `network` | 这个插件可以访问它需要的网站 |
| `network.any_host` | 这个插件可以访问任意网站 |
| `library.read` | 这个插件可以查看你的书架和阅读记录 |
| `download.control` | 这个插件可以创建和管理下载任务 |
| `image.process` | 这个插件可以处理你阅读或下载的图片 |
| `account.use` | 这个插件可以代表你使用已登录账号操作 |
| `ai.tools` | AI 可以调用这个插件提供的功能 |

安装确认应类似：

```text
安装「示例源插件」？

它可以：
- 搜索和读取示例网站内容
- 访问 example.com

它还请求：
- 创建下载任务（高风险）
- 让 AI 调用它提供的工具

[允许并安装] [只安装，不授予高风险权限] [取消]
```

### 高级模式

高级用户/开发者才能看到：

- 权限完整列表；
- 脚本源码；
- 插件日志；
- 网络域名和请求统计；
- 文件访问统计；
- AI 工具调用记录；
- 插件版本和 hostApi 兼容性；
- 调试控制台；
- 手动重新加载；
- 数据清理和迁移工具。

### 默认策略

- 插件必须在 manifest 中声明权限，宿主逐项展示；
- 插件列表页必须有总开关，且总开关优先于所有细粒度权限；
- 用户可以在插件详情页对每个权限单独允许/拒绝；
- 网络权限应展示具体域名；任意网络访问必须单独确认；
- 安装后默认不启用高风险权限；
- 用户不清楚时可以选择“推荐设置”；
- 高风险权限需要逐项确认；
- `.so`、APK 原生代码和任意本机二进制一律禁止，不因为用户同意而开放；
- 关闭插件后必须停止脚本执行和网络任务；
- 撤销权限后，插件继续运行时只能使用剩余权限；
- 卸载时明确询问是否删除插件数据。

## 12. 落地节奏

### 阶段 P0：宿主插件地基

- PluginManifest；
- PluginRegistry；
- 权限模型；
- 插件启停；
- 错误隔离；
- 路由/设置/阅读器/数据源/AI 工具/图像处理贡献点；
- 内建功能先走插件 API；
- 内建插件可被用户关闭、禁用、卸载并自动回退宿主默认行为。

### 阶段 P1：本地脚本插件

- JavaScript runtime 嵌入；
- 本地 ZIP 导入；
- `ctx.http` / `ctx.storage` / `ctx.log`；
- 数据源注册；
- 插件详情、权限确认、日志页；
- 插件禁用/卸载。

### 阶段 P2：WASM 与高性能插件验证

- WASM runtime 技术验证；
- 内存、CPU、宿主 API 能力边界；
- 图像处理/解析类 WASM 插件原型；
- 宿主系统能力接口扩展机制（通知、下载、图片、存储、AI 等）；
- WASM 插件的 ABI 稳定性、版本兼容和撤销机制；
- 内建 JM 水印清理插件落地。

### 阶段 P3：UI 与阅读器扩展

- 声明式 UI DSL；
- 首页/详情/设置插槽；
- 阅读器动作；
- 下载处理器；
- AI 工具注册。

### 阶段 P4：插件生态

- 插件仓库/manifest index；
- 签名与发布者信任；
- 版本更新和兼容性检查；
- 回滚；
- 用户脚本编辑器/调试控制台；
- 远程仓库可选。

## 13. 对整体架构的影响

插件系统会影响这些基础设计：

1. 导航不能直接写死，需要路由注册表；
2. 设置页不能写死，需要设置贡献点；
3. 首页不能写死，需要 section 编排；
4. 阅读器不能写死按钮，需要 action registry；
5. 数据源不能只枚举 `jm/bika/copy`，需要 source registry；
6. AI 工具不能写死数组，需要 tool registry；
7. 主题不能只支持 light/dark，需要 theme tokens；
8. 下载器不能只认识内置章节格式，需要 download artifact 抽象；
9. 网络层不能散落各处，需要统一 HTTP bridge；
10. 存储层不能给插件直接数据库句柄，需要 capability-based API；
11. 图像阅读/下载管线不能写死单个反置乱步骤，需要 processor registry。

因此即使第一版还没有插件市场，也必须先把这些 registry 和 sandbox 边界做出来。

## 14. 明确不建议的事

- 不支持无提示静默安装/更新插件；
- 不允许插件读取账号密码、Cookie、Token、AI API Key 原文；
- 不允许插件绕过权限直接访问宿主数据库；
- 不允许脚本无限 CPU/内存/网络占用；
- 不把“用户信任”替代为唯一安全措施。

## 15. 当前结论

插件系统目标已从“声明式优先、脚本谨慎”调整为：

> **脚本插件是一等能力。AuraApp 以 JavaScript/QuickJS 服务普通脚本作者，以 WASM 服务多语言高性能插件；第三方插件禁止执行 `.so`/APK 原生代码/任意本机二进制，系统能力只能通过宿主受控接口获得。Rust 用于 App 自带核心能力和内建插件，所有高风险能力都通过权限、审计、隔离和回滚控制。去水印作为第一个自带内建插件验证这条链路。**

## 4.2 aura.script/v1 —— 脚本插件（沙箱 JavaScript）

首个可执行插件格式，运行在 Rhino 纯 JVM 解释沙箱中，**不打包、不执行任何原生代码**：

- ZIP 包：必须包含 `plugin.json` 和 `main.js`；manifest ≤128 KiB，脚本 ≤64 KiB，整包 ≤512 KiB。
- 清单字段：`format=aura.script/v1`、`type=Script`、`runtime=JavaScript`、`hostApi=2026.1`、可选 `actions`（字符串数组，显示为插件页动作按钮）、`description`。
- 权限白名单：当前只允许声明 `SystemNotifications`；其他权限声明会被拒绝安装。
- 沙箱约束：ClassShutter 全拒（脚本触碰不到任何 Java 类）、解释模式、指令数上限（死循环会被终止）、无网络/文件/反射能力。
- 宿主接口 `aura.*`（全部经宿主侧权限强制校验）：
  - `aura.log(message)` —— 写入插件页可见的脚本日志（保留最近 50 条）；
  - `aura.notify(title, body)` —— 系统通知，需要 `SystemNotifications` 权限；
  - `aura.setPref(key, value)` / `aura.getPref(key)` —— 插件私有键值存储（与其他插件隔离）。
- 脚本入口：定义 `function onAction(action)`；用户在插件详情页点击动作按钮时以动作名调用。

示例见 `examples/plugins/demo-script/`。
