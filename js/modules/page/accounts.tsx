/** 账号与模式 */
import {useState} from 'react';
import {View} from 'react-native';
import {type AccountState, aura, Button, Confirm, ListItem, Screen, Section, Sheet, type SourceInfo, Text, TextField, useAction} from '@aura/sdk';

function Account({source}: {source: SourceInfo}) {
  const {data: state} = useAction<AccountState>('accounts.state', {source: source.id}, 'accounts.changed');
  const [open, setOpen] = useState(false);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const linked = state?.state === 'linked';
  const status = !state ? '' : linked ? `已登录 ${state.username ?? ''}` : state.state === 'expired' ? '登录已过期' : source.accountRequired ? '登录后才能浏览' : '不登录也能浏览，登录后可以收藏';
  return (
    <>
      <ListItem
        title={source.title}
        subtitle={status}
        trailing={
          <View style={{flexDirection: 'row'}}>
            {state?.canCheckin ? (
              <Button
                kind="text" title="签到"
                onPress={async () => {
                  const result = await aura.call('accounts.checkin', {source: source.id});
                  aura.toast(result.message ?? (result.checkedIn ? '签到成功' : '今天已经签过了'));
                }}
              />
            ) : null}
            {linked ? <Button kind="text" title="退出" onPress={() => aura.call('accounts.unlink', {source: source.id})} />
              : <Button kind="tonal" title="登录" onPress={() => setOpen(true)} />}
          </View>
        }
      />
      <Sheet visible={open} title={`登录${source.title}`} onClose={() => setOpen(false)}>
        <View style={{paddingHorizontal: 20, gap: 14}}>
          <TextField label="用户名" value={username} onChangeText={setUsername} autoCapitalize="none" />
          <TextField label="密码" value={password} onChangeText={setPassword} secureTextEntry />
          <Text variant="caption" color="onSurfaceVariant">登录状态会加密保存在这台设备，密码不会保存。</Text>
          <Button
            title="登录" disabled={!username.trim() || !password}
            onPress={async () => {
              await aura.call('accounts.link', {source: source.id, username: username.trim(), password});
              setPassword('');
              setOpen(false);
            }}
          />
        </View>
      </Sheet>
    </>
  );
}

export default function Accounts() {
  const session = useAction<{mode: 'aura' | 'local'; user: string | null}>('app.session', {}, 'session.changed mode.changed').data;
  const sources = useAction<SourceInfo[]>('sources.list', {}, 'sources.changed').data?.filter(item => item.account) ?? [];
  const [leaving, setLeaving] = useState(false);
  const [switching, setSwitching] = useState(false);
  const other = session?.mode === 'aura' ? 'local' : 'aura';
  return (
    <Screen title="账号与模式" back={aura.back}>
      <ListItem
        icon={session?.mode === 'aura' ? 'cloud-queue' : 'phone-android'}
        title={session?.mode === 'aura' ? 'Aura 模式' : '本地模式'}
        subtitle={session?.mode === 'aura' ? `${session.user ?? ''} · 历史会同步到服务器` : '不经过 Aura 服务器'}
        trailing={<Button kind="tonal" title={other === 'aura' ? '改用 Aura' : '改用本地'} onPress={() => setSwitching(true)} />}
      />
      {session?.mode === 'aura' ? <ListItem icon="logout" title="退出 Aura 账号" onPress={() => setLeaving(true)} /> : null}
      <Section title="数据源账号">{sources.map(source => <Account key={source.id} source={source} />)}</Section>
      <Confirm
        visible={switching}
        title={other === 'aura' ? '改用 Aura 模式？' : '改用本地模式？'}
        text={other === 'aura'
          ? '需要登录 JM 账号，阅读历史会同步到服务器。本机已有的记录和下载都会保留。'
          : '不再连接 Aura 服务器，阅读历史只存在这台设备上。本机已有的记录和下载都会保留。'}
        action="切换"
        onConfirm={async () => {
          setSwitching(false);
          await aura.call('app.setMode', {mode: other});
        }}
        onClose={() => setSwitching(false)}
      />
      <Confirm
        visible={leaving} title="退出 Aura 账号？" text="本机的阅读历史和下载都会保留。" action="退出"
        onConfirm={() => aura.call('session.logout')} onClose={() => setLeaving(false)}
      />
    </Screen>
  );
}
