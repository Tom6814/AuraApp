import type {CodegenTypes, TurboModule} from 'react-native';
import {TurboModuleRegistry} from 'react-native';

export interface Spec extends TurboModule {
  /** Every native action, as a JSON array of specs. */
  describe(): string;
  /** Runs an action. Arguments and result travel as JSON. */
  invoke(name: string, args: string): Promise<string>;
  /** Fires for every native event; the payload is JSON. */
  readonly onAuraEvent: CodegenTypes.EventEmitter<{name: string; payload: string}>;
}

export default TurboModuleRegistry.getEnforcing<Spec>('AuraHost');
