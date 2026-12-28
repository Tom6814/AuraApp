# 编写界面模块和插件

代码用 TSX 写，保存后在手机上直接运行，不需要重新编译 App。可以导入：

- `react`、`react-native`（原生控件，没有 HTML 和 CSS）
- `@aura/sdk`
- `@aura/modules/<模块 id>`：渲染另一个模块现在生效的版本，等同于 `<Slot id="…" />`

不能导入其他包。

## 模块

模块是一个文件，用 `export default` 导出一个组件。id 写成 `类别/名字`。

- `page/<名字>` 是页面，`aura.open('<名字>', 参数)` 的参数就是它的属性。底栏页面没有属性。
- 其他模块由页面用 `<Slot id="…" 属性… />` 显示。保存同 id 的新版本就会替换它。
- 出错时自动退回上一个可用版本，所以不需要自己兜底。

```tsx
/** 详情页：开始阅读 */
import {aura, Button, type Comic} from '@aura/sdk';

export default function Actions({comic}: {comic: Comic}) {
  return <Button title="评论区" onPress={() => aura.toast(comic.title)} />;
}
```

## 数据和动作

- `useAction<T>(动作名, 参数, '刷新它的事件 可写多个')` 返回 `{data, error, loading, reload}`，用于读取。参数为 `null` 时先不请求。
- `usePages<T>(动作名, 参数)` 返回 `{items, hasMore, loading, error, loadMore, reload}`，用于分页列表。
- `aura.call(动作名, 参数)` 执行任何动作，返回 Promise。全部动作用 `aura.call('actions.list')` 查看。
- `useEvent(事件, 处理函数)`、`aura.on(事件, 处理函数)` 监听事件。
- `aura.open(页面, 参数)`、`aura.back()`、`aura.toast(文字)`、`aura.log(内容)`。
- `aura.storage.get(键, 默认值)`、`aura.storage.set(键, 值)` 保存自己的数据。

常用动作：`catalog.home/search/comic/comments/chapter`、`novels.list/search/get/chapter`、`history.list/save`、`favorites.list/set`、`downloads.list/add/pause/resume`、`sources.list`、`accounts.state`、`reader.settings/configure`、`theme.get/set`、`dock.get/set`、`nav.open/back/tab`。

打开阅读器：`aura.open('reader', {comic, chapterId, page?, chapters?})`，`page` 从 0 开始。

事件：`history.changed`、`favorites.changed`、`download.changed`、`accounts.changed`、`session.changed`、`mode.changed`、`sources.changed`、`plugins.changed`、`theme.changed`、`reader.settingsChanged`、`reader.volumeKey`、`nav.changed`、`module.failed`。翻页和读完一话从 `history.changed` 得到：`{comicId, chapterId, pageIndex, progress}`，`progress` 为 1 表示读完这一话。

类型：`Comic`、`ComicDetail`、`Chapter`、`Comment`、`History`、`Download`、`Novel`、`NovelDetail`、`SourceInfo`、`AccountState`、`ReaderSettings`。

## 组件

| 组件 | 主要属性 |
|---|---|
| `Screen` | `title` `back` `actions` `scroll` `onRefresh`；内含列表时用 `scroll={false}` |
| `Section` | `title` `action` |
| `Text` | `variant`：headline title subtitle body label caption；`color`：主题色名 |
| `Button` | `title` `icon` `kind`：filled tonal outlined text；`danger` `disabled` `onPress` |
| `IconButton` | `icon` `label`（必填，读屏用）`selected` `disabled` `onPress` |
| `Icon` | `name`：Material Icons 名称，如 favorite、menu-book；`size` `color` |
| `Card` `ListItem` | `ListItem`：`title` `subtitle` `icon` `leading` `trailing` `onPress` |
| `Chip` `Choices` | `Choices`：`options: {value, title}[]` `value` `onChange` |
| `Switch` `TextField` | `Switch`：`label` `value` `onChange`；`TextField`：`label` `error` 和 TextInput 的属性 |
| `Cover` | `uri` `ratio`（宽除以高）`contain`；显示网络图片都用它 |
| `Grid` | `items` `keyOf` `render` `columns` 或 `minWidth` `header` `footer` `onEnd` |
| `Sheet` `Confirm` | 底部弹层；`visible` `title` `onClose`，`Confirm` 还有 `text` `action` `onConfirm` |
| `Loading` `Notice` | `Notice`：`icon` `title` `text` `action` `onAction` |
| `PageView` | 原生漫画画布：`chapterKey` `pages` `mode` `initialPage` `jump` `onTap` `onPage` |
| `Mascot` | 看板娘，持续占用 GPU，不要放在阅读页 |

`onPress` 返回 Promise 时，按钮会自动显示进行中并提示错误。

`useTheme()` 返回 `{dark, colors, radius}`。颜色只用 `colors` 里的角色：primary、primaryContainer、secondaryContainer、tertiaryContainer、surface、surfaceContainerLow、surfaceContainer、surfaceContainerHigh、surfaceContainerHighest、outline、outlineVariant、error，以及对应的 `on…` 文字色。圆角用 `radius.small/medium/large/full`。`plainText(html)` 把上游的 HTML 转成文字。

按钮和可点区域至少 44 高。长列表用 `FlatList` 或 `Grid`，不要用 `map` 全部渲染。

## 插件

需要数据源、监听事件、新动作，或要一次改多处时写插件。插件文件是 JSON，扩展名 `.aura.json`：

```json
{
  "format": "aura.plugin/v2",
  "id": "reading-stats",
  "name": "阅读统计",
  "version": "1.0.0",
  "description": "记录读完的话数",
  "permissions": [],
  "main": "TSX 源码"
}
```

`main` 导出 `activate(aura)`。停用时，登记过的内容会自动撤销；返回一个函数可以做额外清理。

```tsx
import {Screen, Text, useAction} from '@aura/sdk';

export function activate(aura) {
  aura.on('history.changed', async entry => {
    if (entry.progress < 1) return;
    await aura.storage.set('finished', (await aura.storage.get('finished', 0)) + 1);
  });

  aura.action(
    {name: 'reading-stats.count', description: '读完的话数', effect: 'read', params: {}},
    () => aura.storage.get('finished', 0),
  );

  aura.module('page/reading-stats', () => {
    const {data} = useAction('reading-stats.count', {}, 'history.changed');
    return <Screen title="阅读统计"><Text>读完 {data ?? 0} 话</Text></Screen>;
  }, {title: '阅读统计', icon: 'insights'});
}
```

- `aura.module(id, 组件, {title, icon})`：新增或替换模块。`page/…` 会出现在“更多”里，也能放进底栏。
- `aura.area(区域, id, 组件)`：在共用区域加一块，不影响其他插件。区域：`home/extras`、`detail/extras`（属性 `comic` `detail`）、`reader/extras`（属性 `comic` `chapter` `page`）、`settings/extras`、`more/extras`。
- `aura.action(说明, 处理函数)`：名字以插件 id 开头。`effect` 为 `read`、`write` 或 `sensitive`。
- `aura.source({id, title, features}, 实现)`：数据源，id 写成 `插件id.名称`。实现返回与内建源相同的结构：`home()` 返回 `{sections: [{id, title, comics}]}`；`search({query, page})` 返回 `{items, page, hasMore}`；`comic({id})` 返回 `{summary, description, chapters, isFavorite}`；`chapter({id})` 返回 `{id, comicId, title, pages: [{index, imageUrl}]}`。可以用 `fetch` 请求网络。`features` 的键：comics、novels、account、writeComments、accountRequired。

敏感动作（登录、发评论、删除、调用 AI、分享文件等）要在 `permissions` 里写上动作名的前缀，例如 `ai`、`comments`、`files`。

插件和 Aura 运行在同一个环境里。权限用来说明插件会做什么，不是安全隔离，只安装信得过的插件。
