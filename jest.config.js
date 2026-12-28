require('./scripts/generate-modules')();

module.exports = {
  preset: '@react-native/jest-preset',
  testMatch: ['**/js/__tests__/**/*.test.ts?(x)'],
  moduleNameMapper: {'^@aura/sdk$': '<rootDir>/js/sdk'},
  setupFiles: ['<rootDir>/js/__tests__/setup.ts'],
  transformIgnorePatterns: ['node_modules/(?!(@react-native|react-native|@react-native-community|@material)/)'],
};
