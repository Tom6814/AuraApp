# 06. JM-Aura 后端移动端 API 缺口

AuraApp 可以只使用 JM-Aura 当前 API 做出基础 Aura 模式，但为了移动端体验、可靠性和后续同步，建议补一组小型、向后兼容的客户端 API。

> 更新：Aura 模式已改为混合架构，目录/图片/App 本地下载默认由客户端直连上游，服务端 API 聚焦控制面。本文保留为背景资料；与服务端协调时以 [09-official-server-api-request](09-official-server-api-request.md) 为准。

## 1. 当前后端已有能力

JM-Aura 当前已有：

- 站点登录、退出、在线人数；
- JM/Bika 搜索、分类、排行、详情、章节；
- 收藏、点赞、评论、签到、注册等上游能力；
- 阅读历史与阅读器设置；
- 漫画 ZIP 下载任务、小说导出任务；
- 社区帖子、点赞、评论；
- 投票；
- 屏蔽规则；
- 爱发电绑定；
- MCP/OAuth；
- 图片代理和章节图代理。

这些足够支撑一个“能用”的 Aura 模式。

## 2. 主要缺口

### 2.1 客户端 manifest / capability negotiation

当前没有统一的客户端入口告诉 App：

- 服务端版本；
- API 版本；
- 功能开关；
- 支持的 source；
- MCP 是否开启；
- 写操作是否开启；
- 下载是否可用；
- 爱发电是否配置；
- 最低支持客户端版本；
- 服务器时间和公告版本。

建议新增：

```http
GET /api/client/manifest
```

示例响应：

```json
{
  "st": 1001,
  "data": {
    "server": "jm-aura",
    "serverVersion": "3.0.0",
    "apiVersion": 1,
    "minClientVersion": "0.1.0",
    "sources": ["jm", "bika"],
    "features": {
      "community": true,
      "polls": true,
      "novels": true,
      "serverDownloads": true,
      "mcp": true,
      "mcpWrite": false,
      "afdian": true
    },
    "auth": {
      "bearer": true,
      "basic": true,
      "oauth": true
    },
    "time": 1798080000
  }
}
```

### 2.2 移动端 token 登录

当前 `/api/site/login` 主要通过 Set-Cookie 建立会话。Android 可以解析 Cookie，但这不是最佳移动端体验，尤其涉及：

- 后台下载；
- 多服务器配置；
- token 过期/刷新；
- 退出单设备；
- 用户查看登录设备。

建议新增：

```http
POST /api/client/login
```

返回：

```json
{
  "st": 1001,
  "data": {
    "accessToken": "...",
    "refreshToken": "...",
    "expiresIn": 604800,
    "user": {
      "username": "...",
      "isAdmin": false
    }
  }
}
```

或者最小改动：在现有登录响应 data 里额外返回当前 session id，并明确 Bearer token 语义。长期更推荐 refresh token。

### 2.3 下载任务列表

当前漫画/小说下载任务只能按 task_id 查询。Web 端把 task_id 存在 localStorage，这在移动端会造成：

- 换设备看不到任务；
- 清掉 App 数据后丢失任务；
- 无法统一恢复服务器任务；
- 本地模式与 Aura 模式任务模型不一致。

建议新增：

```http
GET /api/v2/{source}/download/tasks
GET /api/v2/{source}/novel/export/tasks
```

支持：

- 状态过滤；
- 分页；
- 按创建时间排序；
- 返回任务公开字段；
- 可选返回文件大小、过期时间、是否可下载。

### 2.4 下载文件 Range / 断点续传

当前下载文件接口是流式返回，但没有明确 Range 支持。移动网络下 ZIP 大文件容易中断。

建议：

- 支持 `Range` 请求；
- 返回 `Accept-Ranges: bytes`；
- 正确返回 `206 Partial Content`；
- 文件名/ETag/Last-Modified 稳定。

### 2.5 批量同步接口

阅读历史和设置已有单点接口，但移动端离线后重新联网需要批量同步。

建议新增：

```http
GET /api/aura/sync/state
POST /api/aura/sync/history/batch
POST /api/aura/sync/settings/batch
```

同步模型至少包含：

- client mutation id；
- updated_at；
- deleted；
- conflict resolution 规则；
- batch 上限。

### 2.6 本地书架同步（可选）

如果 Aura 模式想同步“本地书架/下载目录元数据”，需要新增一张客户端相关的同步表或 JSON shard。这个不是第一必须，但插件和离线书架成熟后会有价值。

### 2.7 进度推送/低频率轮询优化

第一版可以轮询。后续为了降低移动端耗电，可考虑：

- SSE；
- WebSocket；
- FCM/统一推送（私用场景意义不大）。

这不是 MVP 必需。

### 2.8 更明确的错误模型

当前 API 多为 `{st,msg,data}`，但有些错误依赖文本。建议新增或约定：

```json
{
  "st": 1006,
  "error": {
    "code": "rate_limited",
    "retryAfter": 20,
    "message": "请求过快",
    "details": {}
  }
}
```

移动端特别需要区分：

- 未登录；
- 登录过期；
- 权限不足；
- 上游失败；
- 服务器限流；
- 服务器维护；
- 客户端版本过低；
- 功能未开启；
- 网络错误。

## 3. 优先级建议

| 优先级 | 接口 | 原因 |
|---|---|---|
| P0 | `/api/client/manifest` | 所有客户端能力协商基础 |
| P0 | 移动端 token 登录 | 登录稳定性基础 |
| P0 | 下载任务列表 | 当前无法可靠恢复任务 |
| P1 | Range 下载 | 大文件移动网络体验 |
| P1 | 批量历史/设置同步 | 离线后同步必需 |
| P2 | 错误码规范化 | 提升恢复能力，但可渐进 |
| P2 | 书架同步 | 等本地书架模型稳定后做 |
| P3 | SSE/WebSocket 进度 | 非 MVP 必需 |

## 4. 向后兼容策略

所有新增接口都应是增量式的：

- 不改变现有 Web 前端行为；
- 新客户端先请求 manifest；
- manifest 不存在时回退到 legacy API；
- 新字段缺失时使用默认值；
- 功能按 `features` 开关显示。

## 5. 本地模式不受这些缺口影响

本地模式直连 JM/Bika，因此不依赖这些 Aura API。但统一 Provider 层需要知道哪些能力来自服务端，哪些能力来自本地。manifest 能显著简化这个判断。
