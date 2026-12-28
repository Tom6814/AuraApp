/** 更多 */
import {Area, aura, ListItem, Screen, Section, useAction} from '@aura/sdk';

const builtIn = ['library', 'downloads', 'chat'];
const titles: Record<string, [string, string]> = {
  library: ['书架', 'collections-bookmark'], downloads: ['下载', 'download'], chat: ['助手', 'chat-bubble-outline'],
};
const system = ['home', 'search', 'detail', 'reader', 'novel', 'novel-reader', 'more', 'settings', 'accounts', 'plugins'];

export default function More() {
  const session = useAction<{mode: string; user: string | null; version: string}>('app.session', {}, 'session.changed mode.changed nav.changed').data;
  const dock = useAction<{pages: string[]}>('dock.get', {}, 'nav.changed').data?.pages ?? [];
  const modules = useAction<{id: string; title: string}[]>('modules.list', {}, 'plugins.changed nav.changed').data ?? [];
  const pages = modules.filter(item => item.id.startsWith('page/')).map(item => ({name: item.id.slice(5), title: item.title}));
  const extra = pages.filter(page => !system.includes(page.name) && !dock.includes(page.name));
  return (
    <Screen title="更多">
      <ListItem
        icon="account-circle"
        title={session?.mode === 'aura' ? session.user ?? 'Aura' : '本地模式'}
        subtitle={session?.mode === 'aura' ? 'Aura 模式，阅读历史会同步' : '记录只存在这台设备'}
        onPress={() => aura.open('accounts')}
      />
      {extra.map(page => (
        <ListItem
          key={page.name} icon={titles[page.name]?.[1] ?? 'extension'}
          title={builtIn.includes(page.name) ? titles[page.name][0] : page.title} onPress={() => aura.open(page.name)}
        />
      ))}
      <Section title="自定义">
        <ListItem icon="palette" title="外观与阅读" subtitle="颜色、底栏、翻页方式" onPress={() => aura.open('settings')} />
        <ListItem icon="extension" title="插件" subtitle="新页面、新功能和新数据源" onPress={() => aura.open('plugins')} />
        <ListItem icon="history" title="界面版本" subtitle="查看、修改或撤销对界面的改动" onPress={() => aura.open('versions')} />
      </Section>
      <Area name="more/extras" />
    </Screen>
  );
}
