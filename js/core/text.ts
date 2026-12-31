import {decodeHTML} from 'entities';

/** Width divided by height of a comic cover. */
export const coverRatio = 0.72;

/** Turns the HTML fragments upstreams return into readable text. */
export function plainText(raw: string): string {
  const text = raw
    .replace(/<\s*(br|\/p|\/div)\s*\/?>/gi, '\n')
    .replace(/<[^>]*>/g, '');
  return decodeHTML(text)
    .replace(/\u00a0/g, ' ')
    .replace(/\r/g, '')
    .replace(/[ \t]+\n/g, '\n')
    .replace(/\n{3,}/g, '\n\n')
    .trim();
}

/** 刚刚 / 5 分钟前 / 昨天 / 12-27 */
export function formatTime(at: number, now = Date.now()): string {
  const minutes = Math.floor((now - at) / 60_000);
  if (minutes < 1) return '刚刚';
  if (minutes < 60) return `${minutes} 分钟前`;
  const date = new Date(at);
  const days = Math.round((new Date(now).setHours(0, 0, 0, 0) - new Date(at).setHours(0, 0, 0, 0)) / 86_400_000);
  if (days === 0) return `${Math.floor(minutes / 60)} 小时前`;
  if (days === 1) return '昨天';
  if (days < 7) return `${days} 天前`;
  const day = `${date.getMonth() + 1}-${date.getDate()}`;
  return date.getFullYear() === new Date(now).getFullYear() ? day : `${date.getFullYear()}-${day}`;
}
