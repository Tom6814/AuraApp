import {useCallback, useEffect, useRef, useState} from 'react';
import {call, on} from './actions';
import type {Paged} from './types';
import {humanError} from './text';

const cache = new Map<string, unknown>();
const CACHE_SIZE = 60;

function remember(key: string, value: unknown): void {
  cache.delete(key);
  cache.set(key, value);
  if (cache.size > CACHE_SIZE) cache.delete(cache.keys().next().value!);
}

/** Drops remembered results, for example after switching account or mode. */
export function clearQueries(prefix = ''): void {
  for (const key of [...cache.keys()]) if (key.startsWith(prefix)) cache.delete(key);
}

export interface Query<T> {
  data: T | undefined;
  error: string | null;
  loading: boolean;
  reload: () => void;
}

/** Runs a read action. Pass `null` as args to wait; `refreshOn` reruns it when an event fires. */
export function useAction<T>(name: string, args: Record<string, unknown> | null = {}, refreshOn = ''): Query<T> {
  const key = args && `${name}:${JSON.stringify(args)}`;
  const [turn, setTurn] = useState(0);
  const [state, setState] = useState<{key: string | null; data?: T; error: string | null; done: boolean}>({
    key: null, error: null, done: false,
  });
  const current = state.key === key ? state : {key, data: key ? (cache.get(key) as T | undefined) : undefined, error: null, done: false};

  useEffect(() => {
    if (!key) return;
    let stale = false;
    call<T>(name, JSON.parse(key.slice(name.length + 1))).then(
      data => {
        remember(key, data);
        if (!stale) setState({key, data, error: null, done: true});
      },
      error => {
        if (!stale) setState({key, data: cache.get(key) as T | undefined, error: humanError(error.message), done: true});
      },
    );
    return () => {
      stale = true;
    };
  }, [name, key, turn]);

  const reload = useCallback(() => {
    setState(previous => ({...previous, error: null, done: false}));
    setTurn(n => n + 1);
  }, []);

  useEffect(() => {
    const stops = refreshOn.split(' ').filter(Boolean).map(event => on(event, () => setTurn(n => n + 1)));
    return () => stops.forEach(stop => stop());
  }, [refreshOn]);

  return {data: current.data, error: current.error, loading: !!key && !current.done, reload};
}

export interface PagedQuery<T> extends Omit<Query<T[]>, 'data'> {
  items: T[];
  hasMore: boolean;
  loadMore: () => void;
}

/** Loads pages one after another for endless lists. */
export function usePages<T extends {id: string}>(name: string, args: Record<string, unknown> | null): PagedQuery<T> {
  const key = args && `${name}:${JSON.stringify(args)}`;
  const empty = {items: [] as T[], page: 0, hasMore: true, loading: false, error: null as string | null};
  const [state, setState] = useState(empty);
  const session = useRef(0);
  const busy = useRef(false);

  const load = useCallback(
    async (page: number, id: number) => {
      if (!key || busy.current) return;
      busy.current = true;
      setState(previous => ({...previous, loading: true, error: null}));
      try {
        const result = await call<Paged<T>>(name, {...JSON.parse(key.slice(name.length + 1)), page});
        if (session.current !== id) return;
        setState(previous => {
          // Upstreams shift items between pages while new ones are published.
          const known = new Set(previous.items.map(item => item.id));
          const fresh = result.items.filter(item => !known.has(item.id));
          return {items: [...previous.items, ...fresh], page, hasMore: result.hasMore && fresh.length > 0, loading: false, error: null};
        });
      } catch (error) {
        if (session.current === id) setState(previous => ({...previous, loading: false, error: humanError((error as Error).message)}));
      } finally {
        if (session.current === id) busy.current = false;
      }
    },
    [name, key],
  );

  const reload = useCallback(() => {
    session.current += 1;
    busy.current = false;
    setState(empty);
    void load(1, session.current);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [load]);

  useEffect(() => {
    reload();
    return () => {
      session.current += 1;
    };
  }, [reload]);

  return {
    items: state.items,
    hasMore: state.hasMore,
    loading: !!key && (state.loading || (state.page === 0 && !state.error)),
    error: state.error,
    reload,
    loadMore: () => {
      if (state.hasMore && !state.loading && state.page > 0) void load(state.page + 1, session.current);
    },
  };
}

export function useEvent(event: string, handler: (payload: any) => void): void {
  const latest = useRef(handler);
  latest.current = handler;
  useEffect(() => on(event, payload => latest.current(payload)), [event]);
}
