const files = new Map<string, string>();
const mockSpecs = [
  ['storage.read', 'read'], ['storage.write', 'sensitive'], ['storage.keys', 'read'], ['theme.systemColor', 'read'],
  ['catalog.comic', 'read'], ['history.list', 'read'], ['downloads.list', 'read'], ['downloads.add', 'write'],
  ['accounts.state', 'read'], ['comments.post', 'sensitive'], ['sources.register', 'sensitive'], ['sources.unregister', 'sensitive'],
  ['sources.respond', 'sensitive'], ['ai.complete', 'sensitive'], ['favorites.set', 'write'],
].map(([name, effect]) => ({name, effect, description: '', params: {}}));

type Native = (args: any) => unknown;

/** Stands in for the native side. Tests add answers with `native.answers`. */
export const native = {
  calls: [] as {name: string; args: any}[],
  answers: {} as Record<string, Native>,
  files,
  emit: (_name: string, _payload: unknown) => {},
  reset() {
    this.calls = [];
    files.clear();
    this.answers = {
      'storage.read': ({key}) => files.get(key) ?? null,
      'storage.write': ({key, value}) => void (value == null ? files.delete(key) : files.set(key, value)),
      'storage.keys': ({prefix}) => [...files.keys()].filter(key => key.startsWith(prefix)),
      'history.list': () => [],
      'downloads.list': () => [],
      'accounts.state': () => ({state: 'unlinked'}),
    };
  },
};
native.reset();
(globalThis as any).__native = native;

jest.mock('../specs/NativeAuraHost', () => ({
  __esModule: true,
  default: {
    describe: () => JSON.stringify(mockSpecs),
    invoke: async (name: string, text: string) => {
      const host = (globalThis as any).__native;
      const args = JSON.parse(text);
      host.calls.push({name, args});
      return JSON.stringify({value: (await host.answers[name]?.(args)) ?? null});
    },
    onAuraEvent: (listener: (event: {name: string; payload: string}) => void) => {
      (globalThis as any).__native.emit = (name: string, payload: unknown) => listener({name, payload: JSON.stringify(payload)});
    },
  },
}));
jest.mock('react-native-safe-area-context', () => require('react-native-safe-area-context/jest/mock').default);
