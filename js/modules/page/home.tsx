/** 首页 */
import {useEffect, useState} from 'react';
import {FlatList, Pressable, View} from 'react-native';
import {
  type AccountState, Area, aura, Choices, type HomeSection, Icon, Loading, Notice, Screen, Section, Slot, type SourceInfo, Text, useAction, useSafeAreaInsets, useTheme,
} from '@aura/sdk';

export default function Home() {
  const {colors} = useTheme();
  const {top} = useSafeAreaInsets();
  const [source, setSource] = useState('jm');
  const sources = useAction<SourceInfo[]>('sources.list', {}, 'sources.changed').data?.filter(item => item.comics) ?? [];
  const current = sources.find(item => item.id === source) ?? sources[0];
  const account = useAction<AccountState>('accounts.state', current ? {source: current.id} : null, 'accounts.changed');
  const needsLogin = current?.accountRequired && account.data?.state !== 'linked';
  const {data, error, loading, reload} = useAction<HomeSection[]>(
    'catalog.home', current && !needsLogin ? {source: current.id} : null, 'accounts.changed',
  );

  useEffect(() => {
    aura.storage.get('home-source', 'jm').then(setSource);
  }, []);

  const choose = (id: string) => {
    setSource(id);
    aura.storage.set('home-source', id);
  };

  return (
    <Screen onRefresh={reload}>
      <View style={{paddingTop: top + 12, paddingHorizontal: 16}}>
        <Pressable
          accessibilityRole="search"
          accessibilityLabel="搜索"
          onPress={() => aura.open('search', {source: current?.id})}
          style={{height: 52, borderRadius: 26, paddingHorizontal: 18, flexDirection: 'row', alignItems: 'center', gap: 12, backgroundColor: colors.surfaceContainerHigh}}>
          <Icon name="search" />
          <Text color="onSurfaceVariant">漫画、小说、作者或标签</Text>
        </Pressable>
      </View>
      <Slot id="home/update" />
      <Slot id="home/continue" />
      <Choices style={{marginTop: 16}} options={sources.map(item => ({value: item.id, title: item.title}))} value={current?.id ?? ''} onChange={choose} />
      {needsLogin && !account.loading ? (
        <Notice icon="lock-outline" title={`${current.title}需要登录`} text="登录后才能浏览和搜索。" action="去登录" onAction={() => aura.open('accounts')} />
      ) : null}
      {data?.map(section => (
        <Section key={section.id} title={section.title}>
          <FlatList
            horizontal
            data={section.comics}
            keyExtractor={comic => comic.id}
            showsHorizontalScrollIndicator={false}
            initialNumToRender={4}
            windowSize={5}
            contentContainerStyle={{paddingHorizontal: 16, gap: 12}}
            renderItem={({item}) => <Slot id="component/comic-card" comic={item} width={112} />}
          />
        </Section>
      ))}
      {loading && !data && !needsLogin ? <Loading /> : null}
      {error && !data ? <Notice icon="cloud-off" title="暂时连不上" text={error} action="重试" onAction={reload} /> : null}
      <Area name="home/extras" />
    </Screen>
  );
}
