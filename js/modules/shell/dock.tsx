/** 底栏 */
import {Pressable, View} from 'react-native';
import {aura, Icon, Text, useAction, useSafeAreaInsets, useTheme} from '@aura/sdk';

const known: Record<string, [string, string]> = {
  home: ['首页', 'explore'],
  library: ['书架', 'collections-bookmark'],
  downloads: ['下载', 'download'],
  chat: ['助手', 'chat-bubble-outline'],
  more: ['更多', 'more-horiz'],
};

export default function Dock({pages, current}: {pages: string[]; current: string}) {
  const {colors} = useTheme();
  const {bottom} = useSafeAreaInsets();
  const {data: modules} = useAction<{id: string; title: string; icon?: string}[]>('modules.list', {}, 'plugins.changed');
  return (
    <View style={{flexDirection: 'row', paddingTop: 8, paddingBottom: bottom + 8, backgroundColor: colors.surfaceContainer}}>
      {pages.map(page => {
        const module = modules?.find(item => item.id === `page/${page}`);
        const [title, icon] = known[page] ?? [module?.title ?? page, module?.icon ?? 'extension'];
        const active = page === current;
        return (
          <Pressable
            key={page}
            accessibilityRole="tab"
            accessibilityLabel={title}
            accessibilityState={{selected: active}}
            onPress={() => aura.call('nav.tab', {page})}
            style={{flex: 1, minHeight: 52, alignItems: 'center', gap: 4}}>
            <View style={{width: 56, height: 30, borderRadius: 15, alignItems: 'center', justifyContent: 'center', backgroundColor: active ? colors.secondaryContainer : 'transparent'}}>
              <Icon name={icon} size={22} color={active ? 'onSecondaryContainer' : 'onSurfaceVariant'} />
            </View>
            <Text variant="caption" color={active ? 'onSurface' : 'onSurfaceVariant'} numberOfLines={1}>{title}</Text>
          </Pressable>
        );
      })}
    </View>
  );
}
