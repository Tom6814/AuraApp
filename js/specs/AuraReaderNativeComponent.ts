import type {CodegenTypes, HostComponent, ViewProps} from 'react-native';
import {codegenNativeComponent} from 'react-native';

export interface NativeProps extends ViewProps {
  /** JSON: {key, pages, initialPage, mode, removeWatermark}. */
  document?: string;
  /** JSON: {page, nonce}. */
  jump?: string;
  /** Reader surface color behind pages, e.g. "#151110". */
  readerBackground?: string;
  onReaderTap?: CodegenTypes.DirectEventHandler<Readonly<{x: CodegenTypes.Double; y: CodegenTypes.Double}>>;
  onReaderPage?: CodegenTypes.DirectEventHandler<Readonly<{page: CodegenTypes.Int32}>>;
}

export default codegenNativeComponent<NativeProps>('AuraReader') as HostComponent<NativeProps>;
