const path = require('path');
const {getDefaultConfig, mergeConfig} = require('@react-native/metro-config');

require('./scripts/generate-modules')();

module.exports = mergeConfig(getDefaultConfig(__dirname), {
  resolver: {
    extraNodeModules: {'@aura/sdk': path.join(__dirname, 'js/sdk')},
  },
});
