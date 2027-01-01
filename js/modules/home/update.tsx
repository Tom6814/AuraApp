/** 新版本检查：每天一次，去 GitHub Releases 看有没有更新的包。 */
import {useEffect, useState} from 'react';
import {Linking} from 'react-native';
import {aura, Notice, useAction} from '@aura/sdk';

interface ReleaseInfo {tag: string; url: string;}

function parse(tag: string): number[] {
  const match = tag.replace(/^v/, '').match(/(\d+)\.(\d+)\.(\d+)(?:[.-]alpha[.-]?(\d+))?/);
  if (!match) return [0, 0, 0, 0];
  return [Number(match[1]), Number(match[2]), Number(match[3]), Number(match[4] ?? 0)];
}

function newer(candidate: string, current: string): boolean {
  const a = parse(candidate);
  const b = parse(current);
  for (let index = 0; index < 4; index += 1) {
    if (a[index] !== b[index]) return a[index] > b[index];
  }
  return false;
}

async function check(current: string): Promise<ReleaseInfo | null> {
  const cached = await aura.storage.get<{at: number; release: ReleaseInfo | null}>('update-check', {at: 0, release: null});
  if (Date.now() - cached.at < 24 * 60 * 60 * 1000) {
    return cached.release && newer(cached.release.tag, current) ? cached.release : null;
  }
  try {
    const response = await fetch('https://api.github.com/repos/Tom6814/AuraApp/releases?per_page=1', {
      headers: {Accept: 'application/vnd.github+json'},
    });
    const list = (await response.json()) as Array<{tag_name: string; html_url: string}>;
    const first = list[0];
    const release = first ? {tag: first.tag_name, url: first.html_url} : null;
    await aura.storage.set('update-check', {at: Date.now(), release});
    return release && newer(release.tag, current) ? release : null;
  } catch {
    return null;
  }
}

export default function UpdateHint() {
  const session = useAction<{version: string}>('app.session').data;
  const [release, setRelease] = useState<ReleaseInfo | null>(null);
  useEffect(() => {
    if (session?.version) check(session.version).then(setRelease);
  }, [session?.version]);
  if (!release) return null;
  return (
    <Notice
      icon="system-update" title={`发现新版本 ${release.tag}`} text="漫画源的修复和新功能都在新版本里。"
      action="去下载" onAction={() => Linking.openURL(release.url)}
    />
  );
}
