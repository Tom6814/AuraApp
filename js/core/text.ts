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

/** Translates transport and upstream jargon into something a reader can act on. */
export function humanError(raw: string): string {
  if (!raw) return raw;
  if (/HTTP 429|访问频繁|太频繁/.test(raw)) return '请求太密集，服务器让我们慢一点，等几秒再试';
  if (/HTTP 5\d\d/.test(raw)) return '服务器在忙，正在自动换线路，稍后再试';
  if (/HTTP 403|Forbidden/i.test(raw)) return '服务器拒绝了这次访问，可能需要重新登录';
  if (/HTTP 404/.test(raw)) return '内容不存在或已经被移除';
  if (/timed? ?out|超时/i.test(raw)) return '连接超时，检查网络后重试';
  if (/UnknownHost|ECONNREFUSED|ENOTFOUND|网络不可达|Network is unreachable/i.test(raw)) return '连不上服务器，检查网络或代理设置';
  if (/SSL|certificate|证书/i.test(raw)) return '安全连接失败，检查系统时间或网络代理';
  if (/禁漫娘/.test(raw)) return '触发了上游的防护，稍后自动重试';
  return raw;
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
