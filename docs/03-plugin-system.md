# 03. 插件系统草案

## 1. 设计原则

用户已经明确：插件未来可能影响数据源、界面布局、功能扩展，甚至影响整个软件。因此插件系统不能事后补丁式添加，必须从第一版架构就预留。

但同时，Android 官方和移动安全实践都不鼓励应用运行时加载不可信远程代码。任意代码插件可以获得宿主 App 的账号、Cookie、API Key、下载内容和文件访问能力，风险极高。因此推荐路线是：

> **声明式优先，内建插件化先行，受信代码插件后置。**

## 2. 插件能力分层

| 层级 | 类型 | 推荐形态 | 影响范围 | 安全等级 |
|---|---|---|---|---|
| L0 | 内建功能模块 | 编译进 App，但走插件 API | 小说、社区、投票、AI、下载、设置 | 最高 |
| L1 | 主题/皮肤包 | JSON/ZIP 声明式资源 | 颜色、字体、形状、背景、模糊、图标 | 高 |
| L2 | 布局插件 | 声明式插槽/配置 | 首页区块、详情页区块、阅读器工具条 | 较高 |
| L3 | 数据源插件 | 声明式 HTTP/解析规则 | 搜索、列表、详情、章节、图片 | 中等 |
| L4 | 脚本插件 | 沙箱脚本（如 Lua/JS，需谨慎评估） | 复杂数据源、转换逻辑、简单自动化 | 中低 |
| L5 | 代码插件 | 签名 Kotlin/Android 插件 | 新页面、新下载器、深度功能 | 低，必须受信 |
| L6 | AI 工具插件 | 工具 schema + 权限模型 | AI 可调用的新工具 | 取决于权限 |

## 3. 推荐落地节奏

### 第一阶段：内建插件化

第一版不急于开放第三方插件，而是先把 App 自己的功能写成“插件”：

- `feature-community`
- `feature-novel`
- `feature-downloads`
- `feature-ai`
- `feature-mascot`
- `feature-votes`
- `theme-default`
- `theme-glass`

目的不是形式主义，而是验证：

- 插件注册机制；
- 能力声明；
- 启停生命周期；
- 设置贡献点；
- 导航贡献点；
- 数据源贡献点；
- AI 工具贡献点；
- 权限模型。

### 第二阶段：主题包和用户自定义

优先开放安全收益最高的插件类型：

- 主题色；
- 深色/浅色/AMOLED；
- 字体；
- 圆角和形状；
- 背景图片；
- 背景模糊、透明度、遮罩；
- 液态玻璃强度；
- 图标包；
- 阅读器配色和间距。

主题包建议使用 ZIP：

```text
theme.zip
├── theme.json
├── cover.png
├── background.jpg
├── fonts/
└── icons/
```

`theme.json` 示例：

```json
{
  "id": "aura.warm-paper",
  "name": "Aura 暖纸",
  "version": "1.0.0",
  "hostApi": ">=1.0 <2.0",
  "colors": {
    "primary": "#825500",
    "surface": "#F7EEDD"
  },
  "background": {
    "image": "background.jpg",
    "blur": 16,
    "scrim": 0.35
  },
  "glass": {
    "enabled": true,
    "quality": "auto"
  }
}
```

### 第三阶段：布局贡献点

不是所有布局都适合开放。推荐先定义固定插槽：

- 首页 sections；
- 详情页 actions；
- 阅读器 toolbar actions；
- 设置页 sections；
- 下载页 actions；
- AI 工具列表；
- 看板娘快捷动作。

布局插件第一版只允许声明“在哪个插槽显示什么”，不允许任意执行代码。

### 第四阶段：数据源插件

数据源插件是用户最期待但风险也最高的部分。推荐先做声明式规则：

```json
{
  "id": "example.source",
  "name": "示例源",
  "version": "0.1.0",
  "hostApi": ">=1.0 <2.0",
  "baseUrl": "https://example.com",
  "search": {
    "method": "GET",
    "path": "/search?q={query}&page={page}",
    "list": "$.items",
    "id": "id",
    "title": "title",
    "cover": "cover"
  }
}
```

适合 JSON API 或结构简单站点。复杂站点可能需要脚本，但脚本插件必须另做威胁模型和沙箱。

### 第五阶段：受信代码插件

只有当声明式系统确实不够用时，再考虑：

- 只安装签名插件；
- 插件签名与发布者白名单；
- 安装前展示权限；
- 不允许远程静默更新代码；
- 高权限插件需要用户显式确认；
- 失败可回滚；
- 插件崩溃不能拖垮主 App。

## 4. 插件 Manifest

所有插件统一使用 manifest：

```json
{
  "id": "dev.example.plugin",
  "name": "示例插件",
  "version": "1.0.0",
  "type": "theme|layout|source|feature|ai-tool",
  "hostApi": ">=1.0 <2.0",
  "minAppVersion": "0.1.0",
  "publisher": "example",
  "homepage": "https://example.com",
  "permissions": [
    "network",
    "storage.read",
    "ui.contribute",
    "ai.tools"
  ],
  "entry": "plugin.json",
  "signature": "..."
}
```

## 5. 权限模型初稿

| 权限 | 说明 | 默认 |
|---|---|---|
| `network` | 插件可发起网络请求 | 默认拒绝 |
| `network.any_host` | 可访问任意域名 | 高风险，单独确认 |
| `storage.read` | 读取应用允许范围内的文件 | 默认拒绝 |
| `storage.write` | 写入下载/缓存目录 | 默认拒绝 |
| `account.read` | 读取登录状态/账号标识 | 高风险 |
| `account.use` | 使用账号凭据调用接口 | 极高风险，原则上不给第三方 |
| `reader.hooks` | 阅读器事件/动作 | 可授权 |
| `ui.contribute` | 注册 UI 插槽 | 可授权 |
| `download.control` | 创建/控制下载任务 | 需确认 |
| `ai.tools` | 向 AI 暴露工具 | 需逐项确认 |
| `ai.write_actions` | AI 可执行写操作 | 必须二次确认 |

## 6. 插件宿主核心接口

示意接口：

```kotlin
interface AuraPlugin {
    val manifest: PluginManifest
    fun register(registry: PluginRegistry)
}

interface PluginRegistry {
    fun registerRoute(route: RouteContribution)
    fun registerSettingsSection(section: SettingsContribution)
    fun registerReaderAction(action: ReaderActionContribution)
    fun registerSourceProvider(provider: SourceProviderContribution)
    fun registerAiTool(tool: AiToolContribution)
    fun registerTheme(theme: ThemeContribution)
}
```

宿主侧必须有：

- API 版本检查；
- 权限检查；
- 插件启停；
- 异常隔离；
- 插件日志；
- 依赖冲突处理；
- 卸载清理；
- 数据迁移策略。

## 7. 对整体架构的影响

插件系统会影响这些基础设计：

1. 导航不能直接写死，需要路由注册表；
2. 设置页不能写死，需要设置贡献点；
3. 首页不能写死，需要 section 编排；
4. 阅读器不能写死按钮，需要 action registry；
5. 数据源不能只枚举 `jm/bika`，需要 source registry；
6. AI 工具不能写死数组，需要 tool registry；
7. 主题不能只支持 light/dark，需要 theme tokens；
8. 下载器不能只认识内置章节格式，需要 download artifact 抽象。

因此即使第一版没有第三方插件，也必须先把这些 registry 做出来。

## 8. 不建议第一版做的事

- 不建议第一版支持远程下载并执行任意 APK/DEX/JS；
- 不建议把宿主全部内部 API 暴露给插件；
- 不建议允许插件默认读取账号密码、Cookie 或 AI API Key；
- 不建议没有签名/权限模型就开放第三方功能插件；
- 不建议一开始做插件市场，先本地导入即可。
