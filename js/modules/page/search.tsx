/** 搜索 */
import {useEffect, useState} from 'react';
import {Pressable, View} from 'react-native';
import {
  aura, Button, Chip, Choices, type Comic, Cover, Grid, Icon, Loading, Notice, type Novel, Screen, Slot, type SourceInfo, Text, TextField, useAction, usePages,
} from '@aura/sdk';

type Kind = 'comics' | 'novels';

export default function Search({source: initialSource, query: initialQuery = ''}: {source?: string; query?: string}) {
  const [text, setText] = useState(initialQuery);
  const [query, setQuery] = useState(initialQuery);
  const [source, setSource] = useState(initialSource ?? 'jm');
  const [kind, setKind] = useState<Kind>('comics');
  const [recent, setRecent] = useState<string[]>([]);
  const sources = useAction<SourceInfo[]>('sources.list', {}, 'sources.changed').data ?? [];
  const current = sources.find(item => item.id === source);
  const shown: Kind = current && !current[kind] ? (current.comics ? 'comics' : 'novels') : kind;
  const args = query ? {source, query} : null;
  const comics = usePages<Comic>('catalog.search', shown === 'comics' ? args : null);
  const novels = usePages<Novel>('novels.search', shown === 'novels' ? args : null);
  const result = shown === 'comics' ? comics : novels;

  useEffect(() => {
    aura.storage.get<string[]>('recent-searches', []).then(setRecent);
  }, []);

  const search = (value: string) => {
    const next = value.trim();
    setText(next);
    setQuery(next);
    if (!next) return;
    const list = [next, ...recent.filter(item => item !== next)].slice(0, 12);
    setRecent(list);
    aura.storage.set('recent-searches', list);
  };

  const footer = !query ? null : result.loading ? <Loading /> : result.error ? (
    <Notice icon="cloud-off" title="搜索没有成功" text={result.error} action="重试" onAction={result.reload} />
  ) : result.items.length === 0 ? <Notice icon="search-off" title="没有找到" text="换个关键词，或者换个数据源试试。" /> : null;

  const header = (
    <View style={{gap: 12, paddingBottom: 8}}>
      <View style={{paddingHorizontal: 16}}>
        <TextField
          autoFocus={!initialQuery}
          placeholder="漫画、小说、作者或标签"
          returnKeyType="search"
          value={text}
          onChangeText={setText}
          onSubmitEditing={() => search(text)}
        />
      </View>
      <Choices options={sources.map(item => ({value: item.id, title: item.title}))} value={source} onChange={setSource} />
      {current?.comics && current.novels ? (
        <Choices options={[{value: 'comics', title: '漫画'}, {value: 'novels', title: '小说'}]} value={shown} onChange={setKind} />
      ) : null}
      {!query && recent.length ? (
        <View style={{paddingHorizontal: 16, paddingTop: 8, gap: 8}}>
          <View style={{flexDirection: 'row', alignItems: 'center'}}>
            <Text variant="label" color="onSurfaceVariant" style={{flex: 1}}>最近搜过</Text>
            <Button
              kind="text"
              title="清空"
              onPress={() => {
                setRecent([]);
                return aura.storage.set('recent-searches', []);
              }}
            />
          </View>
          <View style={{flexDirection: 'row', flexWrap: 'wrap', gap: 8}}>
            {recent.map(item => (
              <View key={item} style={{flexDirection: 'row', alignItems: 'center', gap: 2}}>
                <Chip title={item} onPress={() => search(item)} />
                <Pressable
                  accessibilityRole="button"
                  accessibilityLabel={`删除搜索记录${item}`}
                  hitSlop={8}
                  onPress={() => {
                    const next = recent.filter(value => value !== item);
                    setRecent(next);
                    aura.storage.set('recent-searches', next);
                  }}
                  style={{width: 28, height: 28, alignItems: 'center', justifyContent: 'center'}}>
                  <Icon name="close" size={16} color="onSurfaceVariant" />
                </Pressable>
              </View>
            ))}
          </View>
        </View>
      ) : null}
    </View>
  );

  return (
    <Screen title="搜索" back={aura.back} scroll={false}>
      {shown === 'comics' ? (
        <Grid
          items={query ? comics.items : []} keyOf={item => item.id} header={header} footer={footer} onEnd={comics.loadMore}
          render={comic => <Slot id="component/comic-card" comic={comic} />}
        />
      ) : (
        <Grid
          items={query ? novels.items : []} keyOf={item => item.id} header={header} footer={footer} onEnd={novels.loadMore}
          render={novel => (
            <Pressable accessibilityRole="button" onPress={() => aura.open('novel', {novel})} style={{gap: 6}}>
              <Cover uri={novel.coverUrl} />
              <Text variant="caption" numberOfLines={2} style={{minHeight: 34}}>{novel.title}</Text>
            </Pressable>
          )}
        />
      )}
    </Screen>
  );
}
