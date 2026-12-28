import {useEffect, useState} from 'react';
import {StatusBar, View} from 'react-native';
import {SafeAreaProvider} from 'react-native-safe-area-context';
import {call} from './core/actions';
import {boot, session} from './core/boot';
import {messageOf, record} from './core/journal';
import {useStore} from './core/store';
import {useTheme} from './core/theme';
import {TrialStage} from './core/trial';
import {Loading, Notice} from './kit';
import {Navigator} from './shell/Navigator';
import {AgeGate, Login, ModeChoice} from './shell/Onboarding';
import {PreviewBar, Toast} from './shell/Overlays';

let started: Promise<void> | null = null;

export default function App() {
  const {dark, colors} = useTheme();
  const [error, setError] = useState<string | null>(null);
  const [ready, setReady] = useState(false);
  const current = useStore(session);

  useEffect(() => {
    started ??= boot();
    started.then(() => setReady(true), reason => setError(messageOf(reason)));
  }, []);

  useEffect(() => {
    call('window.configure', {lightBars: !dark}).catch(error => record('window', error));
  }, [dark]);

  let content;
  if (error) content = <Notice icon="error-outline" title="Aura 没能启动" text={error} />;
  else if (!ready || !current) content = <Loading />;
  else if (!current.ageConfirmed) content = <AgeGate />;
  else if (!current.mode) content = <ModeChoice />;
  else if (current.mode === 'aura' && !current.user) content = <Login />;
  else content = <Navigator />;

  const centered = error || !ready || !current;
  return (
    <SafeAreaProvider>
      <StatusBar barStyle={dark ? 'light-content' : 'dark-content'} />
      <View style={{flex: 1, backgroundColor: colors.surface, justifyContent: centered ? 'center' : undefined}}>
        {content}
        {ready ? <TrialStage /> : null}
        <PreviewBar />
        <Toast />
      </View>
    </SafeAreaProvider>
  );
}
