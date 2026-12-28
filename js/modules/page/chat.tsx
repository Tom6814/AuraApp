/** 助手对话 */
import {useEffect, useState} from 'react';
import {FlatList, View} from 'react-native';
import {aura, Button, type ChatMessage, Chip, Confirm, Icon, IconButton, Loading, Mascot, Screen, Text, TextField, useAction, useSafeAreaInsets, useTheme} from '@aura/sdk';

const examples = ['把章节列表改成三列', '换成深蓝色，圆角小一点', '我上次看到哪了？'];

function Drafts({message}: {message: ChatMessage}) {
  const {colors, radius} = useTheme();
  const state = message.draftState ?? 'pending';
  const act = (name: string) => aura.call(`chat.${name}`, {id: message.id});
  const previewable = message.drafts!.some(draft => draft.kind === 'module');
  return (
    <View style={{marginTop: 10, padding: 14, gap: 10, borderRadius: radius.large, backgroundColor: colors.surfaceContainerHigh}}>
      {message.drafts!.map(draft => (
        <View key={`${draft.kind}:${draft.id}`} style={{flexDirection: 'row', gap: 10}}>
          <Icon name={draft.kind === 'plugin' ? 'extension' : 'dashboard-customize'} size={20} color="primary" />
          <View style={{flex: 1}}>
            <Text variant="label">{draft.title}</Text>
            <Text variant="caption" color="onSurfaceVariant">{draft.note}</Text>
            {draft.kind === 'plugin' && draft.manifest.permissions.length ? (
              <Text variant="caption" color="error">会用到：{draft.manifest.permissions.join('、')}</Text>
            ) : null}
          </View>
        </View>
      ))}
      {state === 'applied' ? (
        <Text variant="caption" color="onSurfaceVariant" onPress={() => aura.open('versions')}>已应用。可以在“界面版本”或“插件”里撤销。</Text>
      ) : state === 'dismissed' ? <Text variant="caption" color="onSurfaceVariant">已放弃</Text> : (
        <View style={{flexDirection: 'row', justifyContent: 'flex-end', gap: 4}}>
          <Button kind="text" title="放弃" onPress={() => act('dismiss')} />
          {previewable && state === 'pending' ? <Button kind="tonal" title="预览" onPress={() => act('preview')} /> : null}
          <Button title="应用" onPress={() => act('apply')} />
        </View>
      )}
    </View>
  );
}

function Message({message}: {message: ChatMessage}) {
  const {colors, radius} = useTheme();
  const mine = message.role === 'user';
  return (
    <View style={{alignSelf: mine ? 'flex-end' : 'stretch', maxWidth: mine ? '84%' : undefined, paddingHorizontal: 16, paddingVertical: 8}}>
      <View style={mine ? {paddingHorizontal: 16, paddingVertical: 10, borderRadius: radius.large, backgroundColor: colors.primaryContainer} : undefined}>
        <Text selectable color={mine ? 'onPrimaryContainer' : message.failed ? 'onSurfaceVariant' : 'onSurface'}>{message.text}</Text>
      </View>
      {message.drafts ? <Drafts message={message} /> : null}
      {message.undo ? (
        <Button kind="outlined" icon="undo" title={message.undo[0].label} onPress={() => aura.call('chat.undo', {id: message.id})} style={{alignSelf: 'flex-start', marginTop: 10}} />
      ) : null}
    </View>
  );
}

export default function Chat() {
  const {colors} = useTheme();
  const {bottom} = useSafeAreaInsets();
  const docked = useAction<{pages: string[]}>('dock.get').data?.pages.includes('chat') ?? true;
  const {data} = useAction<{messages: ChatMessage[]; activity: string | null}>('chat.state', {}, 'chat.changed');
  const {data: settings} = useAction<{configured: boolean}>('ai.settings', {}, 'nav.changed');
  const [text, setText] = useState('');
  const [clearing, setClearing] = useState(false);
  const [mascot, setMascot] = useState(false);
  const page = useAction<{page: string}>('nav.current', {}, 'nav.changed').data?.page;
  const messages = data?.messages ?? [];

  useEffect(() => {
    aura.storage.get('mascot', false).then(setMascot);
  }, [page]);

  const send = (value: string) => {
    if (!value.trim() || data?.activity) return;
    setText('');
    aura.call('chat.send', {text: value}).catch(error => aura.toast(error.message));
  };

  return (
    <Screen
      title="助手"
      scroll={false}
      actions={messages.length ? <IconButton icon="delete-sweep" label="清空对话" onPress={() => setClearing(true)} /> : null}>
      {mascot && page === 'chat' ? <Mascot speaking={data?.activity ? 0.4 : 0} style={{height: 180}} /> : null}
      <FlatList
        inverted={messages.length > 0}
        data={[...messages].reverse()}
        keyExtractor={message => String(message.id)}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={{paddingVertical: 8}}
        renderItem={({item}) => <Message message={item} />}
        ListHeaderComponent={
          data?.activity ? (
            <View style={{flexDirection: 'row', alignItems: 'center', gap: 8, paddingHorizontal: 16, paddingVertical: 12}}>
              <Icon name="more-horiz" color="primary" />
              <Text variant="caption" color="onSurfaceVariant" accessibilityLiveRegion="polite">{data.activity}</Text>
            </View>
          ) : undefined
        }
        ListEmptyComponent={
          !data ? <Loading /> : (
            <View style={{padding: 24, gap: 16}}>
              <Text variant="title">想看什么，或者想把 Aura 改成什么样？</Text>
              <Text color="onSurfaceVariant">可以聊作品、查进度，也可以直接说想怎么改界面。改动会先给你预览，随时能撤销。</Text>
              <View style={{gap: 8, alignItems: 'flex-start'}}>
                {examples.map(example => <Chip key={example} title={example} onPress={() => setText(example)} />)}
              </View>
            </View>
          )
        }
      />
      {settings && !settings.configured ? (
        <View style={{padding: 16, gap: 10}}>
          <Text variant="caption" color="onSurfaceVariant">还没有设置 AI 接口。不设置也不影响看漫画。</Text>
          <Button kind="tonal" title="去设置" onPress={() => aura.open('settings')} />
        </View>
      ) : (
        <View style={{flexDirection: 'row', alignItems: 'flex-end', gap: 4, paddingLeft: 16, paddingRight: 8, paddingTop: 8, paddingBottom: docked ? 8 : 8 + bottom, borderTopWidth: 1, borderTopColor: colors.outlineVariant}}>
          <View style={{flex: 1}}>
            <TextField multiline placeholder="说点什么" value={text} onChangeText={setText} style={{maxHeight: 120}} />
          </View>
          {data?.activity ? <IconButton icon="stop" label="停下" color="primary" onPress={() => aura.call('chat.stop')} />
            : <IconButton icon="send" label="发送" color="primary" disabled={!text.trim()} onPress={() => send(text)} />}
        </View>
      )}
      <Confirm visible={clearing} title="清空对话？" text="已经应用的界面修改和插件不受影响。" action="清空" onConfirm={() => aura.call('chat.clear')} onClose={() => setClearing(false)} />
    </Screen>
  );
}
