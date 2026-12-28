import {registerAction} from './actions';
import {createStore} from './store';

export const toast = createStore<{id: number; text: string} | null>(null);
let next = 1;

export function showToast(text: string): void {
  toast.set({id: next++, text});
}

export function registerToast(): void {
  registerAction({name: 'ui.toast', description: '在底部显示一句短提示', effect: 'write', params: {text: '内容'}}, ({text}) =>
    showToast(String(text)),
  );
}
