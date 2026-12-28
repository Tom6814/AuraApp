import {plainText} from '../core/text';

test('upstream HTML becomes readable text', () => {
  expect(plainText('<p>&mdash;&mdash;你好&hellip;</p><p>A&nbsp;&amp;&#x4E00;&ldquo;好&rdquo;</p>')).toBe('——你好…\nA &一“好”');
  expect(plainText('&unknown; a < b')).toBe('&unknown; a < b');
});
