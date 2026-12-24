# 09. 给官方服务端的 AuraApp 专用 API 需求

> 这份文档用于和 JM-Aura 服务端协调。Aura 模式不是“用户随便填写一个自建服务器”，而是连接一个固定的官方服务端；服务端地址后续由项目维护者配置进客户端。

## 1. 目标

为 AuraApp 提供稳定、移动友好、可版本演进的专用客户端 API，而不是让 Android 客户端直接照搬 Web 前端的接口使用方式。

架构边界已经调整为混合模式：

- **数据面**：首页、搜索、详情、章节页表、阅读图片和 App 本地下载默认由客户端本地直连 JM/Bika，Aura 模式与本地模式共用这套核心；
- **控制面**：Aura 服务端负责 Aura 账号、历史/设置同步、社区、投票、统计、爱发电、AI/MCP 和服务器代下载任务；
- **回退路径**：服务端 catalog/image proxy 仍应保留，用于上游不可直连、图片防盗链失败或用户主动选择代理模式；
- **上游账号**：Aura 账号、JM 上游账号、哔咔上游账号是三层不同身份，绑定/代理策略需要专门设计，不能混为一个登录态。

需要解决四类问题：

1. **移动端认证**：不依赖浏览器 Cookie 语义；
2. **能力协商**：客户端能知道服务端版本、功能开关和兼容要求；
3. **同步与服务器代下载**：阅读记录、设置、服务器下载任务能跨设备恢复；App 本地下载不经过 Aura 服务端；
4. **AI 工具层完整性**：AI 可以调用网页版支持的评论、收藏、搜索、阅读、社区等能力，而不是只能聊天。

## 2. 基本原则

- 所有接口保持 `{st,msg,data}` 或统一的新 envelope，不要混用多套错误结构；
- 新接口应向后兼容，不能破坏现有 Web 前端；
- 客户端版本、服务端版本、API 版本都必须显式可追踪；
- 写操作要有明确权限和错误码；
- 大文件下载必须适合移动网络；
- 服务端可以小统计，但统计内容需要可审计、可关闭，并提前告知客户端；
- 服务端 API 默认聚焦控制面，不把高带宽目录/图片流量重新拉回服务端；
- 直连上游与代理回退策略必须在 manifest 或能力模型中显式表达。

## 3. P0：必须优先提供

### 3.1 客户端 manifest

```http
GET /api/client/manifest
```

用于客户端启动时判断能力。

建议返回：

```json
{
  "st": 1001,
  "data": {
    "server": "jm-aura",
    "serverVersion": "3.x",
    "apiVersion": 1,
    "minClientVersion": "0.1.0",
    "officialClient": true,
    "time": 1798090000,
    "sources": ["jm", "bika"],
    "features": {
      "community": true,
      "polls": true,
      "novels": true,
      "comments": true,
      "favorites": true,
      "checkin": true,
      "serverDownloads": true,
      "catalogProxyFallback": true,
      "imageProxyFallback": true,
      "sync": true,
      "mcp": true,
      "mcpWrite": false,
      "afdian": true
    },
    "auth": {
      "bearer": true,
      "refreshToken": true,
      "oauth": true
    },
    "limits": {
      "batchSyncMaxItems": 200,
      "downloadMaxConcurrentTasks": 3
    }
  }
}
```

### 3.2 移动端登录和刷新 token

当前登录主要面向浏览器 Cookie。移动端需要：

```http
POST /api/client/auth/login
POST /api/client/auth/refresh
POST /api/client/auth/logout
GET /api/client/auth/me
```

登录返回：

```json
{
  "st": 1001,
  "data": {
    "accessToken": "...",
    "refreshToken": "...",
    "expiresIn": 604800,
    "user": {
      "username": "...",
      "isAdmin": false,
      "createdAt": 0
    }
  }
}
```

要求：

- access token 可用于 `Authorization: Bearer ...`；
- refresh token 只用于刷新，必须旋转刷新且服务端只存哈希/不可逆派生值；
- logout 可撤销当前设备；
- 登录请求允许附带非敏感设备信息（设备名、平台、App 版本、客户端生成 deviceId）；
- 未来最好能查看/撤销多个登录设备，但第一版只需要撤销当前设备；
- 不要只在 `Set-Cookie` 中隐式返回会话。

### 3.3 服务器代下载任务列表

这里的接口只表示**服务器代下载任务**，不能和 App 本地下载任务混成一个列表。App 本地下载由客户端直连数据面完成，不经过 Aura 服务端。

现在 Web 端需要自己用 localStorage 记 task_id，移动端无法跨设备恢复。必须提供：

```http
GET /api/client/downloads/tasks?status=all&page=1&size=20
GET /api/client/downloads/tasks/{taskId}
DELETE /api/client/downloads/tasks/{taskId}
```

任务字段建议：

```json
{
  "id": "...",
  "source": "jm",
  "type": "comic_zip",
  "status": "running",
  "progress": 0.42,
  "title": "...",
  "comicId": "...",
  "createdAt": 0,
  "updatedAt": 0,
  "expiresAt": 0,
  "fileSize": 0,
  "error": null
}
```

如果短期不想新增 `/api/client/downloads`，也可以在现有 `/api/v2/{source}/download/tasks` 下补列表，但客户端更建议统一入口。

### 3.4 下载文件 Range / 断点续传

```http
GET /api/client/downloads/tasks/{taskId}/file
```

要求：

- 支持 `Range`；
- 返回 `Accept-Ranges: bytes`；
- 正确返回 `206 Partial Content`；
- 文件内容稳定时提供 `ETag` 或 `Last-Modified`；
- 错误时不要把 HTML/JSON 错误混进文件流。

### 3.5 上游账号绑定与身份模型

服务端已确认第一版采用“读操作直连、上游写操作默认由服务端代理”的混合方案，并利用现有事实模型简化 JM 层：

1. **Aura 是聚合身份**：负责同步、社区、投票、爱发电、服务器代下载和 MCP 权限；
2. **JM 上游身份随 Aura 登录自动可用**：第一版 `Aura 账号 = JM 上游身份`，不再虚构独立 JM 绑定流程；
3. **哔咔是独立上游账号体系**：读取 Aura 用户已经保存的绑定；网页端已绑定时，App 不得要求重复绑定；
4. **只有从未绑定或凭据失效时才出现绑定/修复流程**；已绑定用户的收藏、评论、签到等写操作由服务端代理，用户无感知；
5. **高级用户完全本地直连上游**属于可选增强，不属于第一版必要流程。

接口建议：

```http
GET /api/client/upstream-accounts
POST /api/client/upstream-accounts/{source}/bind
DELETE /api/client/upstream-accounts/{source}
```

第一版语义：

- `GET` 返回 `jm` 与 `bika` 两项，含 `linked/unlinked/expired`、脱敏用户名、能力范围和过期原因；
- `jm` 通常随 Aura 登录自动 linked，不需要单独 bind；
- `bika` 支持 bind/delete，但只用于“从未绑定”或“绑定过期需要更新”；
- `copy` 第一版不返回或返回 `accountRequired:false`；
- 永不返回密码、Cookie、上游 token 或 refresh token；
- MCP/AI 写工具必须使用 Aura 登录用户对应的服务端身份执行，不得 fallback 到公共账号以用户名义写操作。

## 4. P1：同步接口

### 4.1 阅读历史批量同步

```http
GET /api/client/sync/history?since=0
POST /api/client/sync/history/batch
```

唯一键第一版采用 `(source, comicId)`，表示“这部作品的最新阅读位置”；item 内仍包含当前 `chapterId` 和 `pageIndex`。

批量写入项：

```json
{
  "items": [
    {
      "clientMutationId": "uuid",
      "source": "jm",
      "comicId": "...",
      "chapterId": "...",
      "pageIndex": 12,
      "progress": 0.6,
      "updatedAt": 1798090000
    }
  ]
}
```

第一版客户端不发送 `deleted`；未来如支持删除，再使用 tombstone。冲突规则采用 last-write-wins by `updatedAt`，服务端必须返回最终状态。`progress` 明确为 `0..1` 浮点，表示章节内进度；`pageIndex` 仍单独保留。

返回需要明确每条是否成功，以及服务端最终状态：

```json
{
  "results": [
    {
      "clientMutationId": "uuid",
      "accepted": true,
      "serverUpdatedAt": 1798090001,
      "conflict": false
    }
  ]
}
```

### 4.2 阅读器设置同步

```http
GET /api/client/sync/reader-settings
PUT /api/client/sync/reader-settings
```

需要包含版本或更新时间，用于冲突处理。第一版采用客户端全量提交、服务端字段白名单校验，不做复杂 partial merge：

```json
{
  "settings": {},
  "updatedAt": 1798090000,
  "revision": 12
}
```

### 4.3 书架/收藏同步状态

上游收藏已经存在，但客户端还需要知道：

- 上游收藏是否成功；
- Aura 服务端是否保存了额外元数据；
- 本地书架是否要和云端书架区分。

第一版可以只代理上游收藏；长期建议明确 Aura 书架模型。

## 5. AI 工具层需要的 API / MCP 完整性

用户已确认：AI 工具层允许调用“网页版支持的任何东西”，包括评论在内的能力。服务端需要保证 AI 能安全地使用这些能力。

### 5.1 工具清单

```http
GET /api/client/ai/tools
```

返回工具 schema、权限、是否写操作、是否需要用户确认：

```json
{
  "tools": [
    {
      "name": "search_comics",
      "kind": "read",
      "description": "搜索漫画",
      "inputSchema": {},
      "requiresConfirmation": false
    },
    {
      "name": "create_comment",
      "kind": "write",
      "description": "发布评论",
      "inputSchema": {},
      "requiresConfirmation": true
    }
  ]
}
```

### 5.2 工具调用

```http
POST /api/mcp
```

客户端同意 MCP 作为唯一实际执行面，`/api/client/ai/tools` 只做移动友好的只读投影，避免两套协议漂移。需要补充：

- 工具清单版本；
- 读写分类；
- 确认要求；
- 返回结构化 error；
- 速率限制；
- 审计日志。

### 5.3 至少覆盖的网页版能力

读能力：

- 搜索漫画/小说；
- 漫画详情；
- 章节列表；
- 章节页表；
- 章节图片信息；
- 评论读取；
- 排行榜；
- 分类/筛选；
- 随机漫画；
- 收藏列表；
- 阅读历史；
- 服务器下载任务；
- 社区帖子读取；
- 投票读取。

写能力：

- 登录/退出；
- 收藏/取消收藏；
- 点赞；
- 发布评论；
- 删除自己的评论（若上游支持）；
- 签到；
- 阅读历史写入；
- 阅读器设置写入；
- 创建下载任务；
- 删除下载任务；
- 社区发帖/评论/点赞；
- 投票。

写能力不要求全部默认开放给 AI，但 API 应该存在权限开关；客户端 UI 会再次要求用户确认。

## 6. 统一错误模型

建议所有客户端专用接口返回结构化错误：

```json
{
  "st": 1006,
  "error": {
    "code": "rate_limited",
    "message": "请求过快",
    "retryAfter": 20,
    "details": {}
  }
}
```

移动端至少需要区分：

- `unauthorized`：未登录；
- `token_expired`：token 过期；
- `forbidden`：权限不足；
- `upstream_failed`：JM/Bika 上游失败；
- `rate_limited`：限流；
- `maintenance`：服务器维护；
- `client_upgrade_required`：客户端版本过低；
- `feature_disabled`：功能未开启；
- `not_found`；
- `conflict`；
- `invalid_request`。

## 7. 统计与隐私

用户同意 Aura 模式可做少量统计，但需要服务端协调。建议统计接口独立：

```http
POST /api/client/telemetry/events
```

原则：

- 第一版不做客户端主动 telemetry 上报；manifest 初期可返回 `telemetry:false`；
- 默认只统计匿名聚合事件；
- 不上传漫画标题、搜索词、API Key、账号密码、阅读页内容；
- 提供关闭开关；
- manifest 中声明统计版本和字段；
- 服务端保留数据周期明确。

## 8. 建议实施顺序

| 优先级 | 内容 | 原因 |
|---|---|---|
| P0 | manifest | 客户端所有能力判断入口 |
| P0 | token 登录/刷新 | 移动端认证基础 |
| P0 | 下载任务列表 | 任务恢复刚需 |
| P0 | Range 下载 | 移动网络大文件刚需 |
| P1 | 历史批量同步 | Aura 模式核心价值 |
| P1 | 阅读器设置同步 | Aura 模式核心价值 |
| P1 | AI 工具清单和统一调用 | 支撑 AI Agent |
| P2 | 结构化错误码 | 可渐进补齐，但越早越好 |
| P2 | 设备管理 | 安全和账号体验 |
| P3 | SSE/WebSocket 进度 | 可先用轮询替代 |

## 9. 客户端可接受的过渡方案

如果服务端短期无法一次完成，客户端可以按以下顺序适配：

1. 先用现有 Cookie/Bearer 登录 + legacy API 做 Aura 基础模式；
2. manifest 不存在时禁用新能力；
3. 下载任务列表不存在时只在本地记录 task_id；
4. 无 Range 时不支持断点续传，只支持整文件重下；
5. AI 先使用现有 MCP 工具，等新工具清单上线后切换。

但这些只是过渡，不应成为长期设计。
