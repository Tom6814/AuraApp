import {useState} from 'react';
import {ScrollView, View} from 'react-native';
import {safeMode} from '../core/boot';
import {activate, commit, describeModule, listModules, moduleRevision, restoreAll, sourceOf} from '../core/modules';
import {goBack, openPage} from '../core/nav';
import {useStore} from '../core/store';
import {formatTime} from '../core/text';
import {useTheme} from '../core/theme';
import {showToast} from '../core/toast';
import {tryModule} from '../core/trial';
import {Button, Card, Confirm, Icon, ListItem, Screen, Section, Text, TextField} from '../kit';

/** Lists what can be changed and undoes any change. Kept outside the replaceable modules on purpose. */
export function Versions({id}: {id?: string}) {
  useStore(moduleRevision);
  return id ? <ModuleVersions id={id} /> : <Overview />;
}

function Overview() {
  const unsafe = useStore(safeMode);
  const [confirming, setConfirming] = useState(false);
  const modules = listModules();
  const changed = modules.filter(module => module.active !== null || module.broken);
  const row = (module: (typeof modules)[number]) => (
    <ListItem
      key={module.id}
      title={module.title}
      subtitle={module.broken ? `上次修改出错，已恢复原版：${module.broken}` : module.id}
      trailing={<Icon name="chevron-right" />}
      onPress={() => openPage('versions', {id: module.id})}
    />
  );
  return (
    <Screen title="界面版本" back={goBack}>
      {unsafe ? (
        <Card style={{margin: 16, gap: 4}}>
          <Text variant="subtitle">安全模式</Text>
          <Text color="onSurfaceVariant">Aura 连续两次没能正常启动，这次暂时停用了所有界面修改和插件。恢复有问题的那一项后重新打开即可。</Text>
        </Card>
      ) : null}
      <Section title="改过的" action={changed.length ? <Button kind="text" title="全部恢复原版" onPress={() => setConfirming(true)} /> : null}>
        {changed.length ? changed.map(row) : <Text color="onSurfaceVariant" style={{paddingHorizontal: 16}}>现在都是原版。</Text>}
      </Section>
      <Section title="全部模块">{modules.filter(module => !changed.includes(module)).map(row)}</Section>
      <Confirm
        visible={confirming}
        title="全部恢复原版？"
        text="改过的版本仍会保留，之后可以逐个切换回来。"
        action="恢复"
        danger={false}
        onConfirm={restoreAll}
        onClose={() => setConfirming(false)}
      />
    </Screen>
  );
}

function ModuleVersions({id}: {id: string}) {
  const {colors, radius} = useTheme();
  const module = describeModule(id);
  const [draft, setDraft] = useState<string | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const source = draft ?? sourceOf(id);
  const mark = (active: boolean) => <Icon name={active ? 'radio-button-checked' : 'radio-button-unchecked'} color={active ? 'primary' : 'outline'} />;

  const save = async () => {
    const result = await tryModule(id, draft!);
    if (!result.ok) {
      setProblem(result.errors.join('\n'));
      return;
    }
    await commit(id, draft!, '手动修改', 'user');
    setDraft(null);
    setProblem(null);
    showToast('已保存为新版本');
  };

  return (
    <Screen title={module.title} back={goBack}>
      <Text variant="caption" color="onSurfaceVariant" style={{paddingHorizontal: 16}}>{id}</Text>
      <Section title="版本">
        <ListItem title="原版" leading={mark(module.active === null)} onPress={() => activate(id, null)} />
        {[...module.versions].reverse().map(version => (
          <ListItem
            key={version.id}
            title={version.note || `版本 ${version.id}`}
            subtitle={`${version.author === 'ai' ? '助手' : '手动'} · ${formatTime(version.at)}`}
            leading={mark(module.active === version.id)}
            onPress={() => activate(id, version.id)}
          />
        ))}
      </Section>
      {source != null ? (
        <Section
          title="源码"
          action={
            draft === null ? <Button kind="text" title="编辑" onPress={() => setDraft(source)} /> : (
              <View style={{flexDirection: 'row'}}>
                <Button kind="text" title="放弃" onPress={() => {
                  setDraft(null);
                  setProblem(null);
                }} />
                <Button kind="text" title="试运行并保存" disabled={draft === sourceOf(id)} onPress={save} />
              </View>
            )
          }>
          {problem ? <Text color="error" style={{paddingHorizontal: 16, paddingBottom: 8}}>{problem}</Text> : null}
          <View style={{marginHorizontal: 16}}>
            {draft === null ? (
              <ScrollView horizontal style={{borderRadius: radius.medium, backgroundColor: colors.surfaceContainer}} contentContainerStyle={{padding: 12}}>
                <Text selectable variant="caption" style={{fontFamily: 'monospace'}}>{source}</Text>
              </ScrollView>
            ) : (
              <TextField multiline value={draft} onChangeText={setDraft} autoCapitalize="none" autoCorrect={false} spellCheck={false} style={{fontFamily: 'monospace', fontSize: 12, textAlignVertical: 'top'}} />
            )}
          </View>
        </Section>
      ) : null}
    </Screen>
  );
}
