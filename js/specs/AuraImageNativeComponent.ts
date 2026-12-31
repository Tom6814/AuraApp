import type {CodegenTypes, HostComponent, ViewProps} from 'react-native';
import {codegenNativeComponent} from 'react-native';

export interface NativeProps extends ViewProps {
  uri?: string;
  resizeMode?: CodegenTypes.WithDefault<'cover' | 'contain', 'cover'>;
  onImageError?: CodegenTypes.DirectEventHandler<Readonly<{message: string}>>;
}

export default codegenNativeComponent<NativeProps>('AuraImage') as HostComponent<NativeProps>;
