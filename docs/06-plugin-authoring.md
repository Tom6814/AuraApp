# AuraApp 插件开发指南

> 面向插件作者（人类或 AI）。脚本插件是沙箱 JavaScript，ZIP 内含 `plugin.json` + `main.js`。

## 快速开始

最小插件结构：

```
my-plugin.zip
├── plugin.json   # 清单
└── main.js       # 脚本
```

```json
{
  "id": "me.demo",
  "name": "我的插件",
  "version": "1.0.0",
  "type": "Script",
  "main": "main.js",
  "format": "aura.script/v1",
  "runtime": "JavaScript",
  "hostApi": "2026.1",
  "entry": "main.js",
  "permissions": ["Network", "SystemNotifications"],
  "contributes": {}
}
```

可用权限：`SystemNotifications` `Network` `NetworkAnyHost` `UiContribute` `ReaderActions` `SourceRegister` `LibraryRead`。高危权限（账号/AI 写入）不开放给脚本。

## 贡献点（contributes）：界面零接线

在 manifest 里声明，宿主自动渲染：

| 键 | 效果 |
|---|---|
| `pages` | 整页 `[{id,title,level}]`，level=top 进 dock 候选/显示底栏，sub 为副页面 |
| `menuEntries` | 「更多」菜单项 `[{id,title,page,level}]` |
| `dockEntries` | 底栏项 `[{id,title,page}]` |
| `homeSections` | 首页区块 `[{id,title}]` |
| `detailModules` | 详情页模块 `[{id,title}]` |
| `readerActions` | 阅读器动作按钮 `[{id,title}]` |
| `settingsSections` | 设置页区块 `[{id,title}]` |
| `pageOverrides` | 整页替换 `[{page:"detail",order}]`——顶替内建页面，禁用即恢复 |
| `sources` | 新数据源 `[{id,name}]` |

## 界面契约：声明式组件树

页面/区块函数返回 JSON 组件树，内核渲染为 MD3：

- 页面：`page_<id>()` 返回树（id 里非字母数字转下划线）
- 区块：`block_<id>()` 返回树
- 整页替换：`override_<pageKey>(contextJson)` 返回树
- 事件：统一进 `onEvent(action, payload)`；输入事件 `input:<key>`、开关 `switch:<key>`

组件集：`column` `row` `text` `button` `textButton` `input` `switch` `image` `card` `divider` `spacer` `progress`。
按钮带 `action` 字段；image 带 `url`/`width`/`height`。

## 宿主接口（aura.*）

```js
aura.log(msg)                    // 插件日志
aura.notify(title, body)         // 系统通知（需 SystemNotifications）
aura.setPref(key, value)         // 私有存储
aura.getPref(key)
aura.history()                   // 阅读历史数组
aura.openPage(pageId)            // 打开本插件页面
aura.httpGet(url)                // GET 请求（需 Network 权限）
aura.catalogSearch(payloadJson)  // 搜索内建三源
aura.catalogHome(payloadJson)
aura.wasmLoad(key, base64)       // 加载 WASM 模块（T1 二进制）
aura.wasmCall(payloadJson)       // 调用 WASM 导出函数
```

## 数据源插件契约

`contributes.sources` 声明后实现四个函数（第一个参数永远是 sourceKey）：

```js
function source_home(sourceKey)          // → [{id,title,comics:[{id,title,coverUrl,author,tags[]}]}]
function source_search(sourceKey, query, page)  // → [comic…]
function source_detail(sourceKey, id)    // → {title,author,description,coverUrl,tags,chapters:[{id,title}]}
function source_chapter(sourceKey, chapterId)   // → {pages:["https://…"]}
```

完整示例见 `examples/plugins/demo-source/`（配套 mock 上游）与 `examples/plugins/reading-stats/`（界面类全能力演示）。

## 安全边界

- 纯 JVM 沙箱：无 Java 类访问、无文件系统、无原生二进制（Android 系统级也禁止）
- WASM 是二进制能力的合法载体：内存沙箱隔离、接近原生速度
- 卸载/禁用即精确撤销一切注册（fiber 账本），不留残余
