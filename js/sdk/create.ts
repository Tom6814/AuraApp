import type {Aura} from '../core/aura';

/** The SDK object runtime code receives: the same exports, with its own `aura`. */
export function createSdk(aura: Aura): object {
  const shared = require('./index') as typeof import('./index');
  const {createSdk: _internal, ...exported} = shared;
  return {...exported, aura};
}
