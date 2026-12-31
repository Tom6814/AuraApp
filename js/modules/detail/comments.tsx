/** 详情页：评论 */
import {useState} from 'react';
import {View} from 'react-native';
import {
  type AccountState, aura, Button, type Comic, type Comment, IconButton, Loading, plainText, Section, Text, TextField, useAction, usePages, useTheme,
} from '@aura/sdk';

export default function Comments({comic}: {comic: Comic}) {
  const {colors} = useTheme();
  const {items, loading, error, hasMore, loadMore, reload} = usePages<Comment>('catalog.comments', {source: comic.source, id: comic.id});
  const {data: account} = useAction<AccountState>('accounts.state', {source: comic.source}, 'accounts.changed');
  const [text, setText] = useState('');
  const [target, setTarget] = useState<Comment | null>(null);

  const post = async () => {
    await aura.call('comments.post', {source: comic.source, id: comic.id, content: text.trim(), replyTo: target?.id});
    setText('');
    setTarget(null);
    aura.toast('评论已发出');
    reload();
  };

  return (
    <Section title="评论">
      <View style={{paddingHorizontal: 16, gap: 16}}>
        {account?.canComment ? (
          <View style={{gap: 8}}>
            {target ? (
              <View style={{flexDirection: 'row', alignItems: 'center'}}>
                <Text variant="caption" color="onSurfaceVariant" style={{flex: 1}}>回复 {target.author}</Text>
                <IconButton icon="close" label="取消回复" onPress={() => setTarget(null)} />
              </View>
            ) : null}
            <TextField multiline placeholder="说点什么" value={text} onChangeText={setText} />
            {text.trim() ? <Button kind="tonal" title="发表" onPress={post} style={{alignSelf: 'flex-end'}} /> : null}
          </View>
        ) : null}
        {items.map(comment => (
          <View key={comment.id} style={{gap: 4}}>
            <View style={{flexDirection: 'row', gap: 8}}>
              <Text variant="label" color="primary" style={{flex: 1}} numberOfLines={1}>{comment.author}</Text>
              <Text variant="caption" color="onSurfaceVariant">{comment.createdAt}</Text>
            </View>
            <Text selectable>{plainText(comment.content)}</Text>
            {comment.replies.map(reply => (
              <Text key={reply.id} variant="caption" color="onSurfaceVariant" style={{paddingLeft: 12, borderLeftWidth: 2, borderLeftColor: colors.outlineVariant}}>
                {reply.author}：{plainText(reply.content)}
              </Text>
            ))}
            {account?.canComment ? (
              <Text variant="caption" color="primary" onPress={() => setTarget(comment)} style={{paddingVertical: 6}}>回复</Text>
            ) : null}
          </View>
        ))}
        {loading ? <Loading /> : null}
        {!loading && !items.length ? <Text color="onSurfaceVariant">{error ? '评论暂时取不到。' : '还没有评论。'}</Text> : null}
        {hasMore && items.length && !loading ? <Button kind="text" title="更多评论" onPress={loadMore} style={{alignSelf: 'center'}} /> : null}
      </View>
    </Section>
  );
}
