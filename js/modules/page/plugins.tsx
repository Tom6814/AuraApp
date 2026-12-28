/** 插件 */
import {useState} from 'react';
import {View} from 'react-native';
import {aura, Button, Card, Confirm, Notice, Screen, Sheet, Switch, Text, useAction} from '@aura/sdk';

interface Summary {id: string; name: string; version: string; description: string; author?: string; permissions: string[]}
interface Plugin {manifest: Summary; enabled: boolean; running: boolean; error?: string; previous: string[]}
interface Candidate {text: string; manifest: Summary; trial: {ok: boolean; error?: string; registered: string[]}}

export default function Plugins() {
  const {data} = useAction<Plugin[]>('plugins.list', {}, 'plugins.changed');
  const [candidate, setCandidate] = useState<Candidate | null>(null);
  const [removing, setRemoving] = useState<Summary | null>(null);

  const pick = async () => {
    const file = await aura.call<{text: string} | null>('files.pick');
    if (!file) return;
    setCandidate({text: file.text, ...(await aura.call<Omit<Candidate, 'text'>>('plugins.inspect', {text: file.text}))});
  };

  return (
    <Screen title="插件" back={aura.back} actions={<Button kind="text" icon="add" title="安装" onPress={pick} />}>
      <View style={{paddingHorizontal: 16, gap: 12}}>
        {data?.map(({manifest, enabled, running, error, previous}) => (
          <Card key={manifest.id} style={{gap: 8}}>
            <View style={{flexDirection: 'row', alignItems: 'center', gap: 12}}>
              <View style={{flex: 1}}>
                <Text variant="subtitle">{manifest.name}</Text>
                <Text variant="caption" color="onSurfaceVariant">{manifest.version}{manifest.author ? ` · ${manifest.author}` : ''}</Text>
              </View>
              <Switch label={`启用${manifest.name}`} value={enabled} onChange={value => aura.call('plugins.enable', {id: manifest.id, enabled: value})} />
            </View>
            {manifest.description ? <Text color="onSurfaceVariant">{manifest.description}</Text> : null}
            {error ? <Text variant="caption" color="error">没能启动：{error}</Text> : enabled && !running ? <Text variant="caption" color="onSurfaceVariant">没有运行</Text> : null}
            <View style={{flexDirection: 'row', justifyContent: 'flex-end'}}>
              {previous.length ? <Button kind="text" title={`退回 ${previous[0]}`} onPress={() => aura.call('plugins.rollback', {id: manifest.id})} /> : null}
              <Button
                kind="text" title="分享"
                onPress={async () => aura.call('files.share', {name: `${manifest.id}.aura.json`, text: await aura.call('plugins.source', {id: manifest.id})})}
              />
              <Button kind="text" danger title="卸载" onPress={() => setRemoving(manifest)} />
            </View>
          </Card>
        ))}
        {data?.length === 0 ? (
          <Notice icon="extension" title="还没有插件" text="从 .aura.json 文件安装，或者直接让助手写一个。" action="去找助手" onAction={() => aura.open('chat')} />
        ) : null}
      </View>
      <Sheet visible={!!candidate} title={candidate?.manifest.name} onClose={() => setCandidate(null)}>
        {candidate ? (
          <View style={{paddingHorizontal: 20, gap: 12}}>
            {candidate.manifest.description ? <Text>{candidate.manifest.description}</Text> : null}
            {candidate.trial.ok ? <Text variant="caption" color="onSurfaceVariant">会添加：{candidate.trial.registered.join('、')}</Text> : <Text color="error">试运行失败：{candidate.trial.error}</Text>}
            {candidate.manifest.permissions.length ? <Text variant="caption" color="onSurfaceVariant">会用到：{candidate.manifest.permissions.join('、')}</Text> : null}
            <Text variant="caption" color="onSurfaceVariant">插件和 Aura 运行在一起，请只安装信得过的插件。</Text>
            <Button
              title="安装" disabled={!candidate.trial.ok}
              onPress={async () => {
                await aura.call('plugins.install', {text: candidate.text});
                setCandidate(null);
                aura.toast('已安装');
              }}
            />
          </View>
        ) : null}
      </Sheet>
      <Confirm
        visible={!!removing} title={`卸载“${removing?.name}”？`} text="它添加的内容和保存的数据都会删除。" action="卸载"
        onConfirm={() => aura.call('plugins.remove', {id: removing!.id})} onClose={() => setRemoving(null)}
      />
    </Screen>
  );
}
