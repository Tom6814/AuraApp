# 一切皆插件改造方案（调研 + 落地设计）

## 1. 调研结论

### DeepSeek Harness（dsh）的核心做法
dsh 构建在 Cordis 框架上，三个支柱：

1. **Context 服务容器**：一个服务占据稳定的 `ctx.<key>`（`ctx.llm`、`ctx.tools`、`ctx.sessions`），其他插件按键查找而不是 import 具体实现。模型适配器、工具注册表、会话日志、**甚至 agent 循环本身**都是插件，没有特权内核。
2. **类型化事件总线**：`emit`（广播）/ `waterfall`（可拦截中间件链）/ `parallel` / `serial`。想改行为就监听事件，不用改内核。
3. **可逆效应（reversible effects）**：插件注册的所有东西在卸载时自动回滚，不会留半注册状态。依赖用 `inject` 声明，加载顺序自动推导。

「产品形态是配置而非代码」：web / headless / CLI 只是不同的插件清单（profile）。

### 对我们的翻译
dsh 是 Node  CLI agent，我们是 Android Compose 应用，直接照搬不行。关键差异：**移动端插件不能直接贡献原生 UI 代码**（安全+性能+签名限制），所以移动端「一切皆插件」的正确形态是：

> **内核极薄 + 能力注册表 + 声明式 UI 渲染器 + 事件总线**。插件贡献的是「数据和声明」，内核负责安全地渲染和执行。

业界对照：VS Code 的 contribution points（菜单/命令/视图全是声明式注册）、Obsidian 插件 API、Tachiyomi 的 source 扩展（只解决了数据源，没解决 UI——正是我们现在的痛点）。

## 2. 现状病灶（为什么非改不可）

| 病灶 | 实证 |
|---|---|
| 每个界面能力都要手写接线 | 隐藏评论区开关、底栏显隐、动作按钮标题——全是逐个手写，测试 agent 每次都抓到「写了后端忘了接 UI」 |
| 插件是旁观者 | 脚本插件只能发通知/写日志，碰不到界面、阅读器、下载、上游数据 |
| AI 能力和插件能力脱节两套 | AI 补丁走一套，用户插件走一套 |
| 内建功能硬编码在内核 | 水印清理本应是「图片管线事件的一个监听者」，现在是硬编码开关 |

## 3. 目标架构

```
┌─ AuraKernel（薄内核，不可插件化只剩这些）─────────────┐
│  ServiceRegistry   服务注册表（按键查找）              │
│  EventBus          事件总线（emit/waterfall）          │
│  ContributionRegistry  贡献点注册表                   │
│  DeclarativeRenderer   声明式 UI → Compose MD3 渲染器 │
│  SandboxRuntime    JS 沙箱（现有 Rhino 演进）          │
│  权限代理           网络/通知/存储/导航按权限放行        │
└──────────────────────────────────────────────────┘
        ▲ 同一个 API，内建插件和第三方插件地位完全平等
┌─ 内建插件（built-in，可禁用可替换）──────────────────┐
│  source-jm / source-bika / source-copy  数据源       │
│  reader-chrome       阅读器工具栏/章节导航            │
│  library / downloads / history-sync                  │
│  theme-engine / layout-engine                        │
│  watermark-cleaner   图片管线事件监听者               │
│  ai-companion        AI 助手（也是普通插件！）         │
└──────────────────────────────────────────────────┘
┌─ 第三方插件（用户/社区）─────────────────────────────┐
│  皮肤 / 脚本 / 数据源 / 阅读器动作 / 首页区块...       │
└──────────────────────────────────────────────────┘
```

### 3.1 贡献点（Contribution Points）——解决「界面一个个支持」

插件 manifest 声明贡献，宿主通用渲染，**新能力零宿主代码**：

```json
{
  "contributes": {
    "pages": [{"id": "stats", "title": "统计", "entry": "pages/stats.js"}],
    "menuEntries": [{"page": "stats", "title": "统计", "icon": "chart"}],
    "homeSections": [{"id": "random10", "title": "随机十本", "entry": "sections/random.js"}],
    "detailModules": [{"id": "similar", "title": "相似推荐", "entry": "modules/similar.js"}],
    "readerActions": [{"id": "ocr", "title": "OCR 翻译", "icon": "translate"}],
    "settingsSections": [{"id": "plugin-settings", "title": "插件设置", "entry": "settings/main.js"}]
  }
}
```

宿主每个界面只写一次「渲染这个贡献点的所有注册项」，之后任何插件（包括 AI 写的）自动出现。

### 3.2 声明式 UI——插件的界面怎么画

脚本插件不碰 Compose，而是返回声明式组件树（JSON），内核的 DeclarativeRenderer 映射到 MD3 组件：

```js
function statsPage() {
  return {
    type: "column",
    children: [
      { type: "text", text: "本周读了 " + n + " 话", style: "titleLarge" },
      { type: "button", title: "刷新", onPress: "refresh" },
      { type: "comicRow", comics: list, onPress: "openComic" }
    ]
  }
}
```

受控组件集：column/row/text/button/image/comicCard/comicRow/list/input/switch/divider。安全元素（年龄确认、权限提示）不在组件集里——和原来白名单思路一致。

**边界（诚实声明）**：漫画阅读器主画布（缩放/手势/图片管线）保持原生不声明化，但工具栏按钮、覆盖层、章节动作走贡献点。全声明式会牺牲阅读性能，不值得。

### 3.3 服务与事件——插件能做什么

脚本插件可用的 `aura.*` 宿主 API 从 4 个扩到完整服务面：

| 服务 | 能力 | 权限门 |
|---|---|---|
| aura.log/notify/pref | （现有） | 通知需声明 |
| aura.catalog | 搜索/详情/章节/评论，走统一数据面 | CatalogRead |
| aura.library | 书架/历史/收藏读写 | LibraryWrite |
| aura.downloads | 排队/查询下载 | DownloadManage |
| aura.network | 受限 HTTP（域名白名单+速率限制） | NetworkAccess，高风险二次确认 |
| aura.navigation | 打开页面/漫画/章节 | 无 |
| aura.theme | 读当前主题/提交皮肤补丁 | UiContribute |
| aura.events | 订阅事件（见下） | 按事件类型 |

事件总线第一批：

```
reader/page-render      (waterfall，可替换/处理位图——水印插件搬到这里)
chapter/opened          (emit，统计/同步插件监听)
download/completed      (emit)
detail/visible          (emit)
home/refreshed          (emit)
plugin/action-invoked   (emit，审计)
```

### 3.4 插件生命周期与可逆性（学 Cordis 最关键的一点）

每个插件的注册全部记录为 effect 列表，**禁用/卸载时按逆序回滚**：贡献点摘除、事件监听解除、定时器清理、UI 立即消失。这直接解决我们已经有以及测试又抓到的「卸载后数据残留」类 bug——回滚是框架行为，不靠每个插件自觉。

## 4. AI 在新架构里的位置（变得简单且更强）

AI 不再是特权模块，而是**一个普通内建插件**，它的三个写工具变成对注册表的写操作：

- `write_theme` → 生成皮肤插件（同现在）
- `write_plugin` → 生成完整插件，但这次插件**能贡献页面/区块/动作**，能力放大一个数量级
- `write_layout` → 布局引擎插件的配置补丁
- 新增 `write_hook` → 事件监听器（如「每次看完一话提醒我休息」）
- 新增 `remove/patch_plugin` → 修改已有插件

因为贡献点是通用的，AI 写的插件自动出现在菜单/首页/详情/阅读器里——**不需要我再去手写接线**。这是「界面还得一个个支持」的根治。

## 5. 迁移路径（四期，每期独立可用可发布）

**第一期：内核地基 + 事件总线**（约 1 个session）
- ServiceRegistry + EventBus + ContributionRegistry 落地
- 现有 aura.log/notify/pref 不变，插件零破坏
- 水印清理迁移为 `reader/page-render` 监听者（第一个吃螃蟹的，验证事件链）
- 内建功能还不搬，但全部新代码走新架构

**第二期：声明式渲染器 + 菜单/页面贡献点**
- DeclarativeRenderer 受控组件集
- `pages` + `menuEntries` + `settingsSections` 三个贡献点上线
- demo：用纯脚本写一个「阅读统计」页面插件，零宿主代码
- AI 的 write_plugin 升级，能写带界面的插件

**第三期：界面贡献点全覆盖 + 内建插件化**
- homeSections / detailModules / readerActions 上线
- 哔咔随机 10 本改造成 homeSection 插件（示范内建功能搬迁）
- LayoutConfig 退役，布局引擎成为插件

**第四期：数据源插件化 + 服务面全开**
- JM/Bika/Copy 变成 source 插件（最大的搬迁，协议层不变只换注册方式）
- aura.catalog/network 等开放给第三方
- 社区插件可以写新数据源——这是插件生态的起点

不做的事：不把阅读器主画布声明化；不开放任意原生代码执行（红线保留）；节奏上大跃进不做，每期发布验证。

## 6. 风险与代价（诚实评估）

- 工程量大：四期合计大约 3-5 个集中 session，期间要保持现有功能不回归——每期结束都要全量回归。
- 声明式 UI 的表达力天花板：复杂自定义交互做不到，要靠扩充组件集逐步补。
- JS 沙箱性能：页面级插件每次渲染要跑 JS，需要缓存渲染结果+限制刷新频率。
- 数据源插件化（第四期）触动最核心链路，风险最高，所以放最后。
