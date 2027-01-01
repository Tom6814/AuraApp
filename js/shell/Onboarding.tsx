import {type ReactNode, useState} from 'react';
import {View} from 'react-native';
import {useSafeAreaInsets} from 'react-native-safe-area-context';
import {call} from '../core/actions';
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
  return (
    <Frame
      title="登录 JM 账号"
      text="JM 就是「禁漫天堂」。Aura 用 JM 账号作为统一账号，第一次登录会自动准备好 Aura 账号；还没有 JM 账号的话，需要先在 JM 官方应用或网站注册一个。登录只发生在 Aura 服务器上，之后这台设备只保存登录令牌，不保存密码。"
    >
      <TextField label="JM 用户名" value={username} onChangeText={setUsername} autoCapitalize="none" autoComplete="username" />
      <TextField label="密码" value={password} onChangeText={setPassword} secureTextEntry autoComplete="password" />
      <Button
        title="登录"
        disabled={!username.trim() || !password}
        style={{marginTop: 8}}
        onPress={async () => {
          await call('session.login', {username: username.trim(), password});
          await refreshSession();
        }}
      />
      <Button kind="text" title="先不登录，用本地模式" onPress={() => chooseMode('local')} />
    </Frame>
  );
}
