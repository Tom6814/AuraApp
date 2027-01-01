import {type ReactNode, useEffect, useState} from 'react';
import {Linking, View} from 'react-native';
import {useSafeAreaInsets} from 'react-native-safe-area-context';
import {call, on} from '../core/actions';
import {refreshSession} from '../core/boot';
import {Button, Card, Icon, Screen, Text, TextField} from '../kit';

function Frame({title, text, children}: {title: string; text: string; children: ReactNode}) {
  const {top} = useSafeAreaInsets();
  return (
    <Screen>
      <View style={{paddingTop: top + 72, paddingHorizontal: 24, gap: 12}}>
        <Text variant="label" color="primary">Aura</Text>
        <Text variant="headline">{title}</Text>
        <Text color="onSurfaceVariant">{text}</Text>
        <View style={{marginTop: 20, gap: 12}}>{children}</View>
      </View>
    </Screen>
  );
}

async function chooseMode(mode: 'aura' | 'local') {
  await call('app.setMode', {mode});
  await refreshSession();
}

export function AgeGate() {
  return (
    <Frame title="内容年龄确认" text="这里可能会出现成人向漫画、小说和讨论。请确认你已年满 18 岁，并愿意遵守所在地区的法律法规。">
      <Button
        title="我已年满 18 岁，继续"
        onPress={async () => {
          await call('app.confirmAge');
          await refreshSession();
        }}
      />
      <Text variant="caption" color="onSurfaceVariant" style={{textAlign: 'center'}}>如果不符合条件，请直接离开应用。</Text>
    </Frame>
  );
}

function Mode({icon, title, text, onPress}: {icon: string; title: string; text: string; onPress: () => unknown}) {
  return (
    <Card onPress={onPress} style={{flexDirection: 'row', alignItems: 'center', gap: 16, paddingVertical: 20}}>
      <Icon name={icon} size={28} color="primary" />
      <View style={{flex: 1, gap: 2}}>
        <Text variant="subtitle">{title}</Text>
        <Text variant="caption" color="onSurfaceVariant">{text}</Text>
      </View>
      <Icon name="chevron-right" />
    </Card>
  );
}

export function ModeChoice() {
  return (
    <Frame title="今天想怎么看？" text="之后可以随时在设置里换。">
      <Mode icon="cloud-queue" title="Aura 模式" text="登录后同步阅读历史，换设备也能接着看" onPress={() => chooseMode('aura')} />
      <Mode icon="phone-android" title="本地模式" text="不经过 Aura 服务器，直接连接漫画源，记录只存在这台设备" onPress={() => chooseMode('local')} />
    </Frame>
  );
}

export function Login() {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [waiting, setWaiting] = useState(false);
  const [oauthError, setOauthError] = useState('');
  const [showPassword, setShowPassword] = useState(false);

  useEffect(() => {
    if (!waiting) return;
    return on('session.oauth', payload => {
      setWaiting(false);
      if (payload?.ok) void refreshSession();
      else setOauthError(typeof payload?.error === 'string' ? payload.error : '授权登录失败，请重试');
    });
  }, [waiting]);

  return (
    <Frame
      title="登录 JM 账号"
      text="JM 就是「禁漫天堂」。推荐用浏览器授权登录：在 Aura 网页上确认后自动回到这里，密码不经过这台设备上的应用，服务器上已绑定的哔咔、拷贝账号也会自动登录。"
    >
      <Button
        title={waiting ? '等待浏览器授权…（没反应就点我重试）' : '用浏览器授权登录'}
        style={{marginTop: 8}}
        onPress={async () => {
          setOauthError('');
          setWaiting(true);
          try {
            const url = await call<string>('session.startOAuth');
            await Linking.openURL(url);
          } catch (error) {
            setWaiting(false);
            setOauthError(error instanceof Error ? error.message : '无法打开浏览器');
          }
        }}
      />
      {oauthError ? <Text variant="caption" color="error">{oauthError}</Text> : null}
      {waiting ? (
        <Text variant="caption" color="onSurfaceVariant">浏览器里登录并同意授权后会自动返回。如果浏览器停在了 Aura 首页，回到这里点按钮再试一次，第二次会直接到授权页。</Text>
      ) : null}
      <Button kind="text" title={showPassword ? '收起密码登录' : '用密码登录'} onPress={() => setShowPassword(v => !v)} />
      {showPassword ? (
        <>
          <Text variant="caption" color="onSurfaceVariant">
            密码只在登录时发送给 Aura 服务器，这台设备之后只保存登录令牌。
          </Text>
          <TextField label="JM 用户名" value={username} onChangeText={setUsername} autoCapitalize="none" autoComplete="username" />
          <TextField label="密码" value={password} onChangeText={setPassword} secureTextEntry autoComplete="password" />
          <Button
            title="登录"
            kind="tonal"
            disabled={!username.trim() || !password}
            onPress={async () => {
              await call('session.login', {username: username.trim(), password});
              await refreshSession();
            }}
          />
        </>
      ) : null}
      <Button kind="text" title="先不登录，用本地模式" onPress={() => chooseMode('local')} />
    </Frame>
  );
}
