# AuraApp

漫画和小说阅读客户端。Android 7 及以上可用，优先照顾 4 GB 内存以下的设备。

- **Aura 模式**：登录后和 JM-Aura 官方服务端同步阅读历史。离线时的进度会排队，联网后补传。
- **本地模式**：不经过 Aura 服务器，直接连接 JM、哔咔和拷贝漫画。
- **可以随便改**：全部页面都能在手机上由助手、插件或你自己改写，不需要重新编译。每次修改都有版本，出错自动退回，核心阅读不受影响。

## 文档

- [架构](docs/architecture.md)
- [编写界面模块和插件](docs/sdk.md)，例子在 [examples](examples)
- [产品需求](docs/01-requirements.md)
- [后端移动端 API 缺口](docs/06-backend-api-needs.md)、[官方服务端 API 需求](docs/09-official-server-api-request.md)
- [JM 水印清理](docs/10-watermark-removal.md)

## 目录

| 目录 | 内容 |
|---|---|
| `js/modules` | 出厂页面和组件，全部可以在运行时替换 |
| `js/core` | 模块版本、插件、助手、导航、主题 |
| `js/kit`、`js/sdk` | Material 3 组件和对外接口 |
| `js/shell` | 引导、导航容器、界面版本页，不可替换 |
| `app` | 动作表、下载、图片处理、阅读画布、看板娘 |
| `core/domain`、`core/provider-*` | 数据源、账号和历史同步 |

## 开发

需要 JDK 17 以上、Node 22.13 以上、Android SDK 37 和 NDK 28.2.13676358。

```sh
npm ci
npm run typecheck && npm test
./gradlew test :app:assembleDebug
npm start                      # debug 版从 Metro 加载界面
./gradlew :app:assembleRelease # 不依赖电脑，自带界面
```

如果系统设置了 `JDK_JAVA_OPTIONS`，原生构建会失败，请先取消它。
