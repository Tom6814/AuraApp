import * as React from 'react';
import * as JsxRuntime from 'react/jsx-runtime';
import * as ReactNative from 'react-native';

export type Exports = Record<string, any>;

/** Turns TSX into runnable code. Throws a readable error for syntax mistakes. */
export function compile(source: string, name: string): (require: (id: string) => unknown) => Exports {
  // Loaded on first use: people who never change the UI never pay for it.
  const {transform} = require('sucrase') as typeof import('sucrase');
  const {code} = transform(source, {
    transforms: ['typescript', 'jsx', 'imports'],
    jsxRuntime: 'automatic',
    production: true,
    filePath: name,
  });
  // eslint-disable-next-line no-new-func
  const run = new Function('require', 'exports', 'module', `${code}\n//# sourceURL=${name}`);
  return requireModule => {
    const module = {exports: {} as Exports};
    run(requireModule, module.exports, module);
    return module.exports;
  };
}

/** Everything runtime code may import. */
export function createRequire(sdk: object, moduleById: (id: string) => unknown): (id: string) => unknown {
  return id => {
    switch (id) {
      case 'react':
        return React;
      case 'react/jsx-runtime':
        return JsxRuntime;
      case 'react-native':
        return ReactNative;
      case '@aura/sdk':
        return sdk;
    }
    if (id.startsWith('@aura/modules/')) return {__esModule: true, default: moduleById(id.slice('@aura/modules/'.length))};
    throw new Error(`不能导入 ${id}。可用：react、react-native、@aura/sdk、@aura/modules/<模块 id>`);
  };
}
