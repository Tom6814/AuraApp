import {createStore} from './store';

export interface JournalEntry {
  at: number;
  /** Module id, plugin id or subsystem the problem came from. */
  source: string;
  level: 'error' | 'log';
  message: string;
}

/** Recent problems, readable by users and AI. */
export const journal = createStore<JournalEntry[]>([]);

export function messageOf(error: unknown): string {
  return error instanceof Error ? error.message || error.name : String(error);
}

export function record(source: string, error: unknown, level: JournalEntry['level'] = 'error'): void {
  const message = messageOf(error).slice(0, 1000);
  journal.set(entries => [{at: Date.now(), source, level, message}, ...entries].slice(0, 200));
}
