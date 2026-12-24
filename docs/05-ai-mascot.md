# 05. AI Agent 与看板娘设计

## 1. 已确认需求

- 用户自己填写 AI API Key；
- 看板娘/AI 不是普通陪聊，而是能调用工具；
- 用户可能问“这个本子有没有牛”，AI 应查询详情、标签、评论等证据后回答；
- Aura 模式可利用 JM-Aura 服务端 MCP；
- 本地模式需要一套本地等价工具层；
- 可以采用统一 Tool/Agent 抽象，不必第一版在移动端严格实现完整 MCP Server。

## 2. 推荐架构

```text
Mascot / Chat UI
      │
AI Conversation Controller
      │
Model Provider Adapter
  ├─ OpenAI-compatible
  ├─ Gemini（后续可选）
  ├─ Anthropic（后续可选）
  └─ Local model（后续可选）
      │
Tool Calling Orchestrator
      │
Aura Tool Registry
  ├─ Aura MCP/REST tools（Aura 模式）
  ├─ Local core tools（本地模式）
  ├─ Download/library/settings tools
  └─ Plugin-contributed tools（未来）
```

重点：**AI 不直接访问网络实现细节，也不直接操作 UI**。它只能通过工具注册表调用受权限约束的能力。

## 3. 工具分类

### 只读工具

默认可以开放给 AI，但仍要记录调用：

- `search_comics`：搜索漫画；
- `get_comic`：获取详情；
- `get_chapter_pages`：获取章节页表；
- `get_comments`：读取评论；
- `get_leaderboard`：排行榜；
- `get_random`：随机；
- `get_my_history`：读取历史；
- `get_my_favorites`：读取收藏；
- `search_novels` / `get_novel` / `get_novel_chapter`；
- `get_download_status`：读取下载状态；
- `get_local_library`：读取本地书架；
- `get_theme_info`：读取当前主题状态。

### 写操作工具

默认不应让模型自由执行，必须用户确认：

- `post_comment`：发评论；
- `set_favorite`：收藏/取消收藏；
- `create_download`：创建下载；
- `cancel_download`：取消下载；
- `delete_local_file`：删除本地文件；
- `change_settings`：修改设置；
- `login/logout`：账号操作。

建议 UI 在 AI 准备执行写操作时弹出确认卡：

```text
AI 想要执行：创建下载任务
目标：《xxx》第 1–12 话
预计流量：约 xxx MB
[允许一次] [本次会话允许] [拒绝]
```

## 4. “这个本子有没有牛”的回答策略

AI 不能凭模型印象直接回答。推荐流程：

1. 调用 `get_comic` 读取标题、作者、标签、简介；
2. 调用 `get_comments` 读取近期评论或高热评论；
3. 可选：读取章节文本/缩略图/用户指定的页；
4. 汇总证据；
5. 输出结论、置信度和证据来源。

示例输出结构：

```text
结论：大概率有 NTR 元素，置信度中等。

依据：
- 标签包含「NTR」「寝取られ」；
- 简介中出现……；
- 最近评论有 3 条提到“牛头人/纯爱勿入”。

不确定点：
- 我没有逐页检查全部画面；
- 评论可能包含剧透或误标。
```

如果证据不足，应回答“不确定”，而不是编。

## 5. 视觉分析

是否允许 AI 读取图片需要单独确认，因为它涉及：

- 流量和 API 成本显著增加；
- 用户隐私；
- 内容合规；
- 模型是否支持 vision；
- 图片上传给第三方 AI 服务。

推荐默认关闭。用户明确开启后才允许：

- 仅上传缩略图/压缩图；
- 每次显示将上传多少页；
- 支持“只用文字证据”模式；
- 明确提示图片会发送到用户配置的 AI 服务商。

## 6. API Provider 策略

第一版建议优先支持 **OpenAI-compatible Chat Completions / Responses 类接口**，因为许多服务都兼容：

- OpenAI；
- OpenRouter；
- DeepSeek；
- Moonshot/Kimi；
- 其他兼容代理。

后续可扩展：

- Gemini；
- Anthropic；
- 本地 llama.cpp / Ollama；
- JM-Aura 服务端统一转发（如果未来需要）。

设置字段建议：

```text
API Base URL
API Key
Model
是否支持视觉
温度
最大上下文
工具调用开关
```

API Key 必须加密保存，不写日志，不出现在诊断包中。

## 7. 本地“MCP”与 Aura MCP 的关系

JM-Aura 服务端已经有 MCP 工具，例如：

- 搜索漫画；
- 获取详情；
- 获取章节页表；
- 获取章节图；
- 获取评论；
- 收藏、历史；
- 小说搜索/阅读；
- 写评论（写操作默认关闭）。

Aura 模式可以直接适配服务端 MCP。但本地模式不建议在 Android 上强行启动一个完整 MCP Server。更合理的是：

```kotlin
interface AiToolProvider {
    suspend fun listTools(): List<AiToolDescriptor>
    suspend fun callTool(name: String, args: JsonObject): AiToolResult
}
```

然后分别实现：

- `AuraMcpToolProvider`：连接服务端 MCP；
- `LocalCoreToolProvider`：调用本地 provider/core；
- `PluginToolProvider`：未来插件贡献工具。

对外仍可使用 MCP 风格的 tool schema，未来在桌面版可以真正暴露标准 MCP Server。

## 8. 看板娘形态

用户口头提到“livliv”，大概率指 **Live2D**。这里必须先区分产品表现与授权风险。

### 方案 A：Live2D

优点：

- 最符合“看板娘”预期；
- 表情、动作、嘴型、视线互动生态成熟；
- 可加载社区模型。

风险：

- Live2D Cubism SDK 发布内容通常涉及 Publication License；
- 如果应用允许用户自行导入/扩展模型，可能接近 Expandable Application，需要额外确认授权；
- Android 集成、OpenGL/渲染生命周期、内存占用都更复杂；
- 模型资源本身也有版权和再分发限制。

### 方案 B：Rive

优点：

- Android Compose 支持较友好；
- runtime 更适合 App UI 交互动画；
- 授权和集成风险通常低于 Live2D；
- 可先做表情、待机动画、点击反馈。

缺点：

- 不是典型 VTuber Live2D 模型生态；
- 面部表情和二次元看板娘资源少。

### 方案 C：静态立绘 + 简单动效

优点：

- 成本最低；
- 低端机最稳；
- 可以先验证产品交互。

缺点：

- 表现力弱。

### 推荐路线

先抽象 `MascotRenderer`：

```kotlin
interface MascotRenderer {
    fun setEmotion(emotion: MascotEmotion)
    fun setSpeaking(speaking: Boolean)
    fun setVisible(visible: Boolean)
}
```

第一阶段用静态立绘/Rive 验证交互；确认 Live2D 授权路线后再接入 Live2D。这样不会把产品架构锁死。

## 9. 隐私与安全

- AI API Key 加密存储；
- 工具调用日志本地保存，可清理；
- 不上传账号密码、Cookie、服务器 token；
- 发送给 AI 的内容应按工具结果最小化；
- 视觉图片上传默认关闭；
- 写操作必须用户确认；
- 看板娘不应伪装成“官方鉴定”，回答要带证据和不确定性。
