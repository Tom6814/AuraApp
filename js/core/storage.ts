import {call} from './actions';

export async function readJson<T>(key: string, fallback: T): Promise<T> {
  const text = await call<string | null>('storage.read', {key});
  if (text == null) return fallback;
  try {
    return JSON.parse(text) as T;
  } catch {
    return fallback;
  }
}

export function writeJson(key: string, value: unknown): Promise<void> {
  return call('storage.write', {key, value: value === undefined ? null : JSON.stringify(value)});
}
