import type {ComponentType} from 'react';
import {record} from './journal';
import {Boundary} from './Slot';
import {createStore, useStore} from './store';

export interface AreaItem {
  owner: string;
  id: string;
  component: ComponentType<any>;
}

/** Places where several plugins can add something side by side instead of replacing each other. */
export const areaNames = {
  'home/extras': '首页分区下方',
  'detail/extras': '漫画详情的章节上方，属性 {comic, detail}',
  'reader/extras': '阅读器工具栏，属性 {comic, chapter, page}',
  'settings/extras': '设置页底部',
  'more/extras': '“更多”页底部',
} as const;

const areas = createStore<Record<string, AreaItem[]>>({});

export function addToArea(name: string, item: AreaItem): () => void {
  if (!(name in areaNames)) throw new Error(`没有名为 ${name} 的区域。可用：${Object.keys(areaNames).join('、')}`);
  areas.set(all => ({...all, [name]: [...(all[name] ?? []), item]}));
  return () => areas.set(all => ({...all, [name]: (all[name] ?? []).filter(other => other !== item)}));
}

export function Area({name, ...props}: {name: keyof typeof areaNames} & Record<string, any>) {
  const items = useStore(areas)[name] ?? [];
  return (
    <>
      {items.map(({owner, id, component: Item}) => (
        <Boundary key={`${owner}:${id}`} onError={error => record(owner, error)} fallback={() => null}>
          <Item {...props} />
        </Boundary>
      ))}
    </>
  );
}
