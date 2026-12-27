# AuraApp 架构

AuraApp 是漫画/小说客户端。界面可以被插件和 AI 任意改，找内容、看内容、记进度的能力不会因此失效。

## 三层

| 层 | 位置 | 职责 |
|---|---|---|
| 核心 | `core/*`、`app/src/main/java/app/aura` | 数据源、账号、历史同步、下载、图片管线、阅读画布 |
| 统一接口 | Kotlin `host/ActionRegistry`，JS `js/sdk` | 每个动作只登记一次，界面、插件、AI 调的是同一份 |
| 可变层 | `js/pages`、`js/components`、插件 | 全部页面；每个模块都可在运行时被新源码替换 |

## 统一接口

- 原生侧只有一个 React Native 模块 `AuraHost`：`invoke(name, argsJson)`、`describe()`、事件 `aura`。
- 新能力在 `ActionRegistry` 登记名称、说明、参数和处理函数，不再新增桥接方法。
- JS 侧用 `aura.call(name, args)`、`aura.on(event, handler)`。纯界面动作（导航、弹层）由 JS 登记到同一张表。
- 数据源用字符串 id（`jm`、`bika`、`copy`、`<pluginId>.<key>`）和能力描述登记，不使用枚举。

## 可变层

- 出厂页面和组件都是带 id 的模块，例如 `page/detail`、`detail/chapters`。通过 `<Slot id="…"/>` 渲染。
- 出厂源码随包提供，AI 用 `ui.source` 读取，用 `ui.trial` 试运行，用 `ui.commit` 存成版本，用 `ui.rollback` 退回。
- 运行时 TSX 由 Sucrase 转换，再交给 Hermes 执行。模块只能 `import` `react`、`react-native`、`@aura/sdk` 和其他模块 id。
- 渲染报错时，该模块自动退回上一个可用版本，最终退回出厂版。启动时连续失败则进入安全模式，跳过所有修改和插件。

## 插件

插件是一个 `plugin.json` 加一个 TSX 入口，导出 `activate(aura)`。它能登记模块、页面、动作、事件监听和数据源。停用时，登记过的内容全部撤销。

插件与界面运行在同一个 JS 环境。权限声明用于告知用户和约束 SDK，不是安全沙箱。
