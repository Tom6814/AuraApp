/** 设置：外观、阅读和 AI */
import {useEffect, useState} from 'react';
import {Pressable, View} from 'react-native';
import {Area, aura, Button, Choices, Icon, IconButton, ListItem, type ReaderSettings, Screen, Section, Switch, Text, TextField, useAction, useTheme} from '@aura/sdk';

const seeds = [['暖纸', '#8F5541'], ['蔷薇', '#99465F'], ['抹茶', '#5C7446'], ['雾蓝', '#486A8A'], ['藤紫', '#6E579C'], ['石墨', '#535862']];
const pageNames: Record<string, string> = {home: '首页', library: '书架', downloads: '下载', chat: '助手', more: '更多'};
const hidden = ['search', 'detail', 'reader', 'novel', 'novel-reader', 'more'];

function Appearance() {
  const {colors} = useTheme();
  const {data: theme, reload} = useAction<{seed: string; mode: 'system' | 'light' | 'dark'}>('theme.get', {}, 'theme.changed');
  const {data: wallpaper} = useAction<string | null>('theme.systemColor');
  const [custom, setCustom] = useState('');
  const set = (change: Record<string, unknown>) => aura.call('theme.set', change).then(reload);
  const options = wallpaper ? [...seeds, ['跟随壁纸', 'system']] : seeds;
  return (
    <Section title="外观">
      <Choices
        options={[{value: 'system', title: '跟随系统'}, {value: 'light', title: '浅色'}, {value: 'dark', title: '深色'}]}
        value={theme?.mode ?? 'system'} onChange={mode => void set({mode})}
      />
      <View style={{flexDirection: 'row', flexWrap: 'wrap', paddingHorizontal: 12, paddingTop: 16, rowGap: 12}}>
        {options.map(([name, seed]) => (
          <Pressable key={seed} accessibilityRole="radio" accessibilityLabel={name} accessibilityState={{selected: theme?.seed === seed}} onPress={() => set({seed})} style={{width: 64, alignItems: 'center', gap: 6}}>
            <View style={{width: 44, height: 44, borderRadius: 22, alignItems: 'center', justifyContent: 'center', backgroundColor: seed === 'system' ? wallpaper! : seed, borderWidth: theme?.seed === seed ? 3 : 0, borderColor: colors.onSurface}}>
              {theme?.seed === seed ? <Icon name="check" size={20} color="surfaceContainerLowest" /> : null}
            </View>
            <Text variant="caption" color="onSurfaceVariant" numberOfLines={1}>{name}</Text>
          </Pressable>
        ))}
      </View>
      <View style={{flexDirection: 'row', gap: 8, paddingHorizontal: 16, paddingTop: 16}}>
        <View style={{flex: 1}}><TextField placeholder="自定义颜色，如 #6E579C" value={custom} onChangeText={setCustom} autoCapitalize="characters" maxLength={7} /></View>
        <Button kind="tonal" title="使用" disabled={!/^#?[0-9a-f]{6}$/i.test(custom)} onPress={() => set({seed: `#${custom.replace('#', '')}`})} />
      </View>
    </Section>
  );
}

function DockSettings() {
  const {data, reload} = useAction<{pages: string[]}>('dock.get');
  const modules = useAction<{id: string; title: string}[]>('modules.list', {}, 'plugins.changed').data ?? [];
  const pages = data?.pages.filter(page => page !== 'more') ?? [];
  const all = modules.filter(item => item.id.startsWith('page/')).map(item => ({page: item.id.slice(5), title: item.title}));
  const rest = all.filter(({page}) => !pages.includes(page) && !hidden.includes(page));
  const set = (next: string[]) => aura.call('dock.set', {pages: next}).then(reload);
  const name = (page: string) => pageNames[page] ?? all.find(item => item.page === page)?.title ?? page;
  const move = (index: number, step: number) => {
    const next = [...pages];
    [next[index], next[index + step]] = [next[index + step], next[index]];
    return set(next);
  };
  return (
    <Section title="底栏">
      {pages.map((page, index) => (
        <ListItem
          key={page} title={name(page)}
          trailing={
            <View style={{flexDirection: 'row'}}>
              <IconButton icon="arrow-upward" label={`上移${name(page)}`} disabled={index === 0} onPress={() => move(index, -1)} />
              <IconButton icon="arrow-downward" label={`下移${name(page)}`} disabled={index === pages.length - 1} onPress={() => move(index, 1)} />
              <IconButton icon="remove-circle-outline" label={`移除${name(page)}`} disabled={pages.length === 1} onPress={() => set(pages.filter(item => item !== page))} />
            </View>
          }
        />
      ))}
      {rest.map(({page}) => (
        <ListItem key={page} title={name(page)} subtitle="未放入底栏" trailing={<IconButton icon="add-circle-outline" label={`添加${name(page)}`} disabled={pages.length >= 4} onPress={() => set([...pages, page])} />} />
      ))}
    </Section>
  );
}

function Reading() {
  const {data} = useAction<ReaderSettings>('reader.settings', {}, 'reader.settingsChanged');
  const set = (change: Partial<ReaderSettings>) => aura.call('reader.configure', change);
  if (!data) return null;
  return (
    <Section title="阅读">
      <Choices
        options={[{value: 'webtoon', title: '竖向滚动'}, {value: 'ltr', title: '从左到右'}, {value: 'rtl', title: '从右到左'}]}
        value={data.pageMode} onChange={pageMode => void set({pageMode})}
      />
      <ListItem title="音量键翻页" trailing={<Switch label="音量键翻页" value={data.volumeKeys} onChange={volumeKeys => set({volumeKeys})} />} />
      <ListItem title="清理 JM 水印" subtitle="翻开新页时会多花一点时间" trailing={<Switch label="清理 JM 水印" value={data.removeWatermark} onChange={removeWatermark => set({removeWatermark})} />} />
    </Section>
  );
}

function Assistant() {
  const {data} = useAction<{endpoint: string; model: string; configured: boolean}>('ai.settings');
  const [endpoint, setEndpoint] = useState('');
  const [model, setModel] = useState('');
  const [apiKey, setApiKey] = useState('');
  const [mascot, setMascot] = useState(false);
  useEffect(() => {
    if (!data) return;
    setEndpoint(data.endpoint);
    setModel(data.model);
  }, [data]);
  useEffect(() => {
    aura.storage.get('mascot', false).then(setMascot);
  }, []);
  return (
    <Section title="助手">
      <View style={{paddingHorizontal: 16, gap: 14}}>
        <Text variant="caption" color="onSurfaceVariant">支持 OpenAI 兼容的接口。Key 加密保存在这台设备，界面修改和插件都读不到它。</Text>
        <TextField label="接口地址" value={endpoint} onChangeText={setEndpoint} autoCapitalize="none" keyboardType="url" />
        <TextField label="模型" value={model} onChangeText={setModel} autoCapitalize="none" />
        <TextField label="API Key" value={apiKey} onChangeText={setApiKey} secureTextEntry autoCapitalize="none" placeholder={data?.configured ? '已保存，留空则不修改' : ''} />
        <Button
          title="保存" style={{alignSelf: 'flex-end'}}
          onPress={async () => {
            await aura.call('ai.configure', {endpoint, model, ...(apiKey ? {apiKey} : {})});
            setApiKey('');
            aura.toast('已保存');
          }}
        />
      </View>
      <ListItem
        title="显示看板娘" subtitle="只在聊天页出现，会多用一些内存"
        trailing={<Switch label="显示看板娘" value={mascot} onChange={value => {
          setMascot(value);
          return aura.storage.set('mascot', value);
        }} />}
      />
    </Section>
  );
}

function About() {
  const {data: session} = useAction<{version: string}>('app.session');
  const {data: crash, reload} = useAction<string | null>('diagnostics.crash');
  return (
    <Section title="关于">
      <ListItem title="版本" subtitle={session?.version} />
      {crash ? (
        <ListItem
          title="上次崩溃的报告" subtitle={crash.slice(0, 120)}
          trailing={
            <View style={{flexDirection: 'row'}}>
              <IconButton icon="share" label="分享报告" onPress={() => aura.call('files.share', {name: 'aura-crash.txt', text: crash})} />
              <IconButton icon="delete-outline" label="清除报告" onPress={() => aura.call('diagnostics.clearCrash').then(reload)} />
            </View>
          }
        />
      ) : null}
    </Section>
  );
}

export default function Settings() {
  return (
    <Screen title="外观与阅读" back={aura.back}>
      <Appearance />
      <DockSettings />
      <Reading />
      <Assistant />
      <Area name="settings/extras" />
      <About />
    </Screen>
  );
}
