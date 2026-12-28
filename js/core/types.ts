/** The shapes returned by native actions. Kept in step with data/JsonCodec.kt. */
export type SourceId = string;

export interface SourceInfo {
  id: SourceId;
  title: string;
  comics: boolean;
  novels: boolean;
  account: boolean;
  writeComments: boolean;
  checkin: boolean;
  accountRequired: boolean;
  owner: string | null;
}
export interface Comic {
  id: string;
  source: SourceId;
  title: string;
  coverUrl: string | null;
  author: string | null;
  tags: string[];
}
export interface HomeSection {
  id: string;
  title: string;
  comics: Comic[];
}
export interface Chapter {
  id: string;
  title: string;
  index: number;
}
export interface ComicDetail {
  summary: Comic;
  description: string | null;
  chapters: Chapter[];
  isFavorite: boolean | null;
}
export interface Comment {
  id: string;
  author: string;
  content: string;
  createdAt: string | null;
  likes: number;
  replyCount: number;
  replies: Comment[];
}
export interface ChapterPage {
  index: number;
  imageUrl: string;
  scrambleId: number | null;
  photoId: string | null;
  localPath?: string;
}
export interface ChapterDetail {
  id: string;
  comicId: string;
  title: string;
  pages: ChapterPage[];
}
export interface Novel {
  id: string;
  source: SourceId;
  title: string;
  coverUrl: string | null;
  author: string | null;
  category: string | null;
}
export interface NovelDetail {
  summary: Novel;
  description: string | null;
  chapters: Chapter[];
}
export interface NovelChapter {
  id: string;
  novelId: string | null;
  title: string;
  content: string;
}
export interface Paged<T> {
  items: T[];
  page: number;
  hasMore: boolean;
}
export interface AccountState {
  source: SourceId;
  state: 'linked' | 'unlinked' | 'expired';
  username: string | null;
  accountRequired: boolean;
  canFavorite: boolean;
  canComment: boolean;
  canCheckin: boolean;
  expiredReason: string | null;
}
export interface History {
  source: SourceId;
  comicId: string;
  chapterId: string | null;
  pageIndex: number;
  updatedAt: number;
  comicTitle: string | null;
  chapterTitle: string | null;
  chapterIndex: number;
  coverUrl: string | null;
  progress: number;
}
export type PageMode = 'webtoon' | 'ltr' | 'rtl';
export interface ReaderSettings {
  pageMode: PageMode;
  volumeKeys: boolean;
  preloadPages: number;
  removeWatermark: boolean;
}
export interface Download {
  key: string;
  source: SourceId;
  comicId: string;
  comicTitle: string;
  coverUrl: string | null;
  chapterId: string;
  chapterTitle: string;
  chapterIndex: number;
  pageCount: number;
  doneCount: number;
  status: 'queued' | 'running' | 'paused' | 'done' | 'failed';
  error: string | null;
  updatedAt: number;
}
export interface AppState {
  version: string;
  mode: 'aura' | 'local' | null;
  ageConfirmed: boolean;
}
