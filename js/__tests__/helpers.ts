import type {native as Native} from './setup';

export const native = (globalThis as any).__native as typeof Native;
