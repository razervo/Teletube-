export type MediaCategory = 'VIDEO' | 'AUDIO';
export type ThemePreference = 'SYSTEM' | 'LIGHT' | 'DARK';
export type LocalRetentionPolicy = 'KEEP_LOCAL' | 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD';
export type SearchTab = 'YOUTUBE' | 'TELEGRAM';
export type TelegramMediaFilter = 'ALL' | 'AUDIO' | 'VIDEO';
export type TelegramSearchScope = 'MY_CHATS_AND_SAVED' | 'GLOBAL' | 'PUBLIC_CHANNELS';
export type LibraryViewMode = 'FOLDERS' | 'PLAYLISTS';
export type FolderSortMode = 'MANUAL' | 'NEWEST' | 'NAME' | 'SIZE';
export type DownloadJobSource = 'YOUTUBE_LINK' | 'TELEGRAM_MEDIA' | 'TELEGRAM_UPLOAD';
export type DownloadJobStatus = 'QUEUED' | 'RUNNING' | 'PAUSED' | 'VERIFYING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
export type UnifiedSearchFilter = 'ALL' | 'TOP_MATCH' | 'AUDIO' | 'VIDEO' | 'TELEGRAM' | 'YOUTUBE' | 'LIBRARY';
export type DeleteScope = 'LOCAL' | 'CLOUD' | 'BOTH';

export const UNIFIED_SEARCH_FILTERS: { id: UnifiedSearchFilter; label: string }[] = [
  { id: 'ALL', label: 'All' },
  { id: 'TOP_MATCH', label: 'Top Match' },
  { id: 'AUDIO', label: 'Audio' },
  { id: 'VIDEO', label: 'Video' },
  { id: 'TELEGRAM', label: 'Telegram' },
  { id: 'YOUTUBE', label: 'YouTube' },
  { id: 'LIBRARY', label: 'Library' },
];

export function sanitizeFolderName(raw: string): string {
  return raw
    .replace(/[\\/:*?"<>|]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 64) || 'Playlist';
}

export interface OutputPreset {
  id: string;
  label: string;
  category: MediaCategory;
  extension: 'mp4' | 'mp3' | 'm4a';
}

export const OUTPUT_PRESETS: OutputPreset[] = [
  { id: 'audio_mp3_320', label: 'MP3 320', category: 'AUDIO', extension: 'mp3' },
  { id: 'audio_m4a', label: 'M4A Best', category: 'AUDIO', extension: 'm4a' },
  { id: 'video_1080p', label: '1080p MP4', category: 'VIDEO', extension: 'mp4' },
  { id: 'video_720p', label: '720p MP4', category: 'VIDEO', extension: 'mp4' },
  { id: 'video_480p', label: '480p MP4', category: 'VIDEO', extension: 'mp4' },
];

export interface FormatOption {
  id: string;
  label: string;
  extension: 'mp3' | 'm4a' | 'mp4';
  resolution: string;
  isVideo: boolean;
  approxBytes: number;
  presetId: string;
}

export interface SearchResultItem {
  id: string;
  title: string;
  channel: string;
  durationSeconds: number;
  thumbnail: string;
  url: string;
  isPlaylist?: boolean;
  playlistEntries?: { id: string; index: number; title: string; durationSeconds: number }[];
}

export interface TelegramAccountItem {
  id: string;
  displayName: string;
  username: string;
  maskedPhone: string;
}

export interface TelegramSearchItem {
  id: string;
  title: string;
  chatTitle: string;
  extension: 'mp3' | 'm4a' | 'mp4' | 'flac' | 'mkv';
  isVideo: boolean;
  durationSeconds: number;
  sizeBytes: number;
  isSavedMessages: boolean;
  isPublicChannel?: boolean;
  isDocumentMedia?: boolean;
  thumbnail?: string;
}

export interface MediaFolder {
  id: string;
  name: string;
  parentId: string | null;
  sortMode?: FolderSortMode;
  manualOrder: string[];
}

export interface CustomPlaylist {
  id: string;
  name: string;
  trackIds: string[];
}

export interface LibraryFileItem {
  id: string;
  name: string;
  extension: 'mp4' | 'mp3' | 'm4a';
  sizeBytes: number;
  durationSeconds: number;
  thumbnail?: string;
  folderId: string | null;
  inSavedMessages: boolean;
  isCloudOnly?: boolean;
  isOnlinePreview?: boolean;
  sourceLabel?: string;
  albumName?: string;
  displayPath?: string;
  cloudChannelTitle?: string;
  telegramPostUrl?: string;
  addedAt?: number;
}

export interface DownloadJob {
  id: string;
  source: DownloadJobSource;
  title: string;
  isVideo: boolean;
  extension: 'mp3' | 'm4a' | 'mp4';
  sizeBytes: number;
  bytesDownloaded?: number;
  bytesPerSec?: number;
  etaSeconds?: number;
  progress: number;
  status: DownloadJobStatus;
  statusLine: string;
  displayPath?: string;
  contentUri?: string;
  cloudChannelTitle?: string;
  telegramPostUrl?: string;
  thumbnail?: string;
  errorMessage?: string;
  targetFolderId: string | null;
  targetPlaylistId: string | null;
  subfolderName?: string;
  albumName?: string;
  linkedItemId?: string;
  completedAt?: number;
}

export interface SampleUpdateInfo {
  versionCode: number;
  versionName: string;
  abi: string;
  sizeBytes: number;
  sha256Short: string;
  changelog: string;
}

export const SAMPLE_UPDATE_INFO: SampleUpdateInfo = {
  versionCode: 13,
  versionName: '2.2.0',
  abi: 'arm64-v8a',
  sizeBytes: 38_400_000,
  sha256Short: '9f4c2b81…e7d3',
  changelog: 'Public update feed mirroring, mandatory release dialog with App Updates notifications, SHA-256 verification, and clearer error reporting.',
};

export const SAMPLE_DRONE_THUMB = '/src/assets/images/thumb_alpine_drone_1798225530215.jpg';
export const STUDIO_THUMB = '/src/assets/images/thumb_studio_session_1798225528278.jpg';
export const URBAN_THUMB = '/src/assets/images/thumb_urban_lofi_1798225527958.jpg';
export const HYBRID_ICON_PREVIEW = '/src/assets/images/teletube_obsidian_logo_1798381842675.jpg';

const ARTWORK_ACCENTS = [
  '#1E3A5F',
  '#1B4332',
  '#4A1D3D',
  '#3D2B1F',
  '#2B2D42',
  '#5C1F2B',
  '#134E4A',
  '#3B1E54',
];

export function accentColorForTitle(title: string): string {
  let hash = 0;
  for (let i = 0; i < title.length; i += 1) {
    hash = (hash * 31 + title.charCodeAt(i)) | 0;
  }
  return ARTWORK_ACCENTS[Math.abs(hash) % ARTWORK_ACCENTS.length];
}

export function buildFormatOptions(durationSeconds: number): FormatOption[] {
  const d = Math.max(30, durationSeconds || 210);
  return [
    { id: 'fmt_mp3_320', label: 'MP3 320 kbps', extension: 'mp3', resolution: 'Studio Audio', isVideo: false, approxBytes: d * 40_000, presetId: 'audio_mp3_320' },
    { id: 'fmt_m4a', label: 'M4A Best Audio', extension: 'm4a', resolution: 'AAC Audio', isVideo: false, approxBytes: d * 24_000, presetId: 'audio_m4a' },
    { id: 'fmt_mp4_1080', label: 'MP4 1080p HD', extension: 'mp4', resolution: '1080p', isVideo: true, approxBytes: d * 420_000, presetId: 'video_1080p' },
    { id: 'fmt_mp4_720', label: 'MP4 720p', extension: 'mp4', resolution: '720p', isVideo: true, approxBytes: d * 210_000, presetId: 'video_720p' },
    { id: 'fmt_mp4_480', label: 'MP4 480p Saver', extension: 'mp4', resolution: '480p', isVideo: true, approxBytes: d * 95_000, presetId: 'video_480p' },
  ];
}

export function buildYoutubeSearchResults(query: string): SearchResultItem[] {
  const clean = query.trim() || 'Late Night Synth';
  if (/playlist|list=/i.test(clean)) {
    return [
      {
        id: 'yt_pl_1',
        title: 'Rainy Tokyo Dusk — Full Ambient Playlist',
        channel: 'Kyoto Sound Archive',
        durationSeconds: 2680,
        thumbnail: URBAN_THUMB,
        url: clean,
        isPlaylist: true,
        playlistEntries: [
          { id: 'pe_1', index: 1, title: 'Shinjuku Rain Walk', durationSeconds: 245 },
          { id: 'pe_2', index: 2, title: 'Neon Train Reflections', durationSeconds: 268 },
          { id: 'pe_3', index: 3, title: 'Quiet Ramen Alley Tape', durationSeconds: 230 },
          { id: 'pe_4', index: 4, title: 'Midnight Balcony Loop', durationSeconds: 237 },
          { id: 'pe_5', index: 5, title: 'Vending Machine Glow', durationSeconds: 214 },
          { id: 'pe_6', index: 6, title: 'Subway Platform Drift', durationSeconds: 256 },
          { id: 'pe_7', index: 7, title: 'Shibuya Dawn Crossing', durationSeconds: 279 },
          { id: 'pe_8', index: 8, title: 'Rooftop Antenna Wind', durationSeconds: 242 },
          { id: 'pe_9', index: 9, title: 'Analog Tape Hiss #3', durationSeconds: 228 },
          { id: 'pe_10', index: 10, title: 'Last Express Outbound', durationSeconds: 261 },
        ],
      },
    ];
  }
  return [
    {
      id: 'yt_1',
      title: `${clean} (Live Studio Session)`,
      channel: 'Field & Tape Audio',
      durationSeconds: 222,
      thumbnail: STUDIO_THUMB,
      url: 'https://www.youtube.com/watch?v=teletube_1',
    },
    {
      id: 'yt_2',
      title: `${clean} — Aerial 4K Film`,
      channel: 'Northline Sessions',
      durationSeconds: 254,
      thumbnail: SAMPLE_DRONE_THUMB,
      url: 'https://www.youtube.com/watch?v=teletube_2',
    },
    {
      id: 'yt_3',
      title: `${clean} (Midnight Lo-Fi Edit)`,
      channel: 'Kyoto Sound Archive',
      durationSeconds: 198,
      thumbnail: URBAN_THUMB,
      url: 'https://www.youtube.com/watch?v=teletube_3',
    },
    {
      id: 'yt_4',
      title: `${clean} — Rooftop Acoustic Set`,
      channel: 'Analog Echo Live',
      durationSeconds: 318,
      thumbnail: STUDIO_THUMB,
      url: 'https://www.youtube.com/watch?v=teletube_4',
    },
  ];
}

export const INITIAL_ACCOUNTS: TelegramAccountItem[] = [
  {
    id: 'acc_main',
    displayName: 'Maya Patel',
    username: 'mayapatel',
    maskedPhone: '+1 ******842',
  },
];

export const SAMPLE_TELEGRAM_RESULTS: TelegramSearchItem[] = [
  {
    id: 'tg_1',
    title: 'After Hours Tape — Analog Drift',
    chatTitle: 'Saved Messages',
    extension: 'mp3',
    isVideo: false,
    durationSeconds: 234,
    sizeBytes: 9_400_000,
    isSavedMessages: true,
    isPublicChannel: false,
    thumbnail: STUDIO_THUMB,
  },
  {
    id: 'tg_2',
    title: 'Alpine Dawn 1080p Cut',
    chatTitle: 'Travel Clips Vault',
    extension: 'mp4',
    isVideo: true,
    durationSeconds: 184,
    sizeBytes: 62_800_000,
    isSavedMessages: false,
    isPublicChannel: false,
    thumbnail: SAMPLE_DRONE_THUMB,
  },
  {
    id: 'tg_3',
    title: 'Tokyo Midnight Rain Loop',
    chatTitle: 'Lo-Fi Radio HQ',
    extension: 'mp3',
    isVideo: false,
    durationSeconds: 268,
    sizeBytes: 11_100_000,
    isSavedMessages: false,
    isPublicChannel: true,
    thumbnail: URBAN_THUMB,
  },
  {
    id: 'tg_4',
    title: 'Modular Synth Jam #14',
    chatTitle: 'Analog Synth Club',
    extension: 'mp4',
    isVideo: true,
    durationSeconds: 310,
    sizeBytes: 148_500_000,
    isSavedMessages: false,
    isPublicChannel: true,
    thumbnail: STUDIO_THUMB,
  },
  {
    id: 'tg_5',
    title: 'Velvet Horizon (Lossless Master)',
    chatTitle: 'Hi-Res Music Archive',
    extension: 'flac',
    isVideo: false,
    durationSeconds: 256,
    sizeBytes: 34_200_000,
    isSavedMessages: false,
    isPublicChannel: true,
    isDocumentMedia: true,
    thumbnail: URBAN_THUMB,
  },
  {
    id: 'tg_6',
    title: 'Kyoto Rain Walk — 4K Ambience',
    chatTitle: 'Ambient Cinema Vault',
    extension: 'mkv',
    isVideo: true,
    durationSeconds: 420,
    sizeBytes: 214_000_000,
    isSavedMessages: false,
    isPublicChannel: true,
    isDocumentMedia: true,
    thumbnail: SAMPLE_DRONE_THUMB,
  },
  {
    id: 'tg_7',
    title: 'Midnight Rhodes Session Take 2',
    chatTitle: 'Late Night Vinyl Hub',
    extension: 'flac',
    isVideo: false,
    durationSeconds: 288,
    sizeBytes: 29_800_000,
    isSavedMessages: false,
    isPublicChannel: true,
    isDocumentMedia: true,
    thumbnail: STUDIO_THUMB,
  },
  {
    id: 'tg_8',
    title: 'Glacier Sunrise Acoustic Film',
    chatTitle: 'Live Session Channel',
    extension: 'mp4',
    isVideo: true,
    durationSeconds: 205,
    sizeBytes: 76_400_000,
    isSavedMessages: false,
    isPublicChannel: true,
    thumbnail: SAMPLE_DRONE_THUMB,
  },
];

export const INITIAL_FOLDERS: MediaFolder[] = [
  { id: 'fld_music', name: 'Music', parentId: null, sortMode: 'MANUAL', manualOrder: [] },
  { id: 'fld_night', name: 'Late Night', parentId: 'fld_music', sortMode: 'MANUAL', manualOrder: ['file_synth', 'file_rain'] },
  { id: 'fld_films', name: 'Films', parentId: null, sortMode: 'MANUAL', manualOrder: ['alp_1'] },
];

export const INITIAL_PLAYLISTS: CustomPlaylist[] = [
  {
    id: 'pl_focus',
    name: 'Focus & Night Drive',
    trackIds: ['file_synth', 'file_rain', 'alp_1'],
  },
  {
    id: 'pl_aerials',
    name: 'Visual Reels',
    trackIds: ['alp_1'],
  },
  {
    id: 'pl_commute',
    name: 'Morning Commute',
    trackIds: ['file_warm', 'file_synth'],
  },
];

export const INITIAL_ITEMS: LibraryFileItem[] = [
  {
    id: 'file_synth',
    name: 'Analog Synth Session (Live).mp3',
    extension: 'mp3',
    sizeBytes: 14_620_000,
    durationSeconds: 222,
    thumbnail: STUDIO_THUMB,
    folderId: 'fld_night',
    inSavedMessages: true,
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/41',
    displayPath: 'Downloads/TeleTube/Analog Synth Session (Live).mp3',
    addedAt: Date.now() - 86_400_000 * 2,
  },
  {
    id: 'file_rain',
    name: 'Tokyo Side Street Rain Loop.m4a',
    extension: 'm4a',
    sizeBytes: 11_250_000,
    durationSeconds: 268,
    thumbnail: URBAN_THUMB,
    folderId: 'fld_night',
    inSavedMessages: true,
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/38',
    isCloudOnly: true,
    sourceLabel: 'TeleTube Cloud',
    displayPath: 'TeleTube Cloud',
    addedAt: Date.now() - 86_400_000 * 4,
  },
  {
    id: 'alp_1',
    name: 'Misty Pine Valley at Dawn.mp4',
    extension: 'mp4',
    sizeBytes: 38_400_000,
    durationSeconds: 184,
    thumbnail: SAMPLE_DRONE_THUMB,
    folderId: 'fld_films',
    inSavedMessages: true,
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/42',
    displayPath: 'Downloads/TeleTube/Misty Pine Valley at Dawn.mp4',
    addedAt: Date.now() - 86_400_000,
  },
  {
    id: 'file_warm',
    name: 'Warm Cassette Rhodes.mp3',
    extension: 'mp3',
    sizeBytes: 8_940_000,
    durationSeconds: 196,
    thumbnail: STUDIO_THUMB,
    folderId: null,
    inSavedMessages: true,
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/44',
    displayPath: 'Downloads/TeleTube/Warm Cassette Rhodes.mp3',
    addedAt: Date.now() - 3_600_000 * 6,
  },
];

export const INITIAL_DOWNLOAD_JOBS: DownloadJob[] = [
  {
    id: 'dl_done_1',
    source: 'YOUTUBE_LINK',
    title: 'Analog Synth Session (Live)',
    isVideo: false,
    extension: 'mp3',
    sizeBytes: 14_620_000,
    bytesDownloaded: 14_620_000,
    bytesPerSec: 0,
    etaSeconds: 0,
    progress: 100,
    status: 'COMPLETED',
    statusLine: 'Saved to Downloads/TeleTube/Analog Synth Session (Live).mp3',
    displayPath: 'Downloads/TeleTube/Analog Synth Session (Live).mp3',
    contentUri: 'content://media/external/downloads/1042',
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/41',
    thumbnail: STUDIO_THUMB,
    targetFolderId: 'fld_night',
    targetPlaylistId: 'pl_focus',
    linkedItemId: 'file_synth',
    completedAt: Date.now() - 3_600_000 * 3,
  },
  {
    id: 'dl_done_2',
    source: 'TELEGRAM_MEDIA',
    title: 'Misty Pine Valley at Dawn',
    isVideo: true,
    extension: 'mp4',
    sizeBytes: 38_400_000,
    bytesDownloaded: 38_400_000,
    bytesPerSec: 0,
    etaSeconds: 0,
    progress: 100,
    status: 'COMPLETED',
    statusLine: 'Saved to Downloads/TeleTube/Misty Pine Valley at Dawn.mp4',
    displayPath: 'Downloads/TeleTube/Misty Pine Valley at Dawn.mp4',
    contentUri: 'content://media/external/downloads/1048',
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/42',
    thumbnail: SAMPLE_DRONE_THUMB,
    targetFolderId: 'fld_films',
    targetPlaylistId: 'pl_aerials',
    linkedItemId: 'alp_1',
    completedAt: Date.now() - 3_600_000 * 14,
  },
];

export function formatFileSize(bytes: number): string {
  if (!bytes || bytes <= 0) return 'Stream';
  const mb = bytes / (1024 * 1024);
  if (mb >= 1024) return `${(mb / 1024).toFixed(2)} GB`;
  if (mb >= 1) return `${mb.toFixed(1)} MB`;
  return `${Math.round(bytes / 1024)} KB`;
}

export function formatSpeed(bytesPerSec?: number): string {
  if (!bytesPerSec || bytesPerSec <= 0) return '';
  const mb = bytesPerSec / (1024 * 1024);
  if (mb >= 1) return `${mb.toFixed(1)} MB/s`;
  return `${Math.round(bytesPerSec / 1024)} KB/s`;
}

export function formatEta(seconds?: number): string {
  if (seconds === undefined || seconds < 0) return '';
  if (seconds >= 60) return `${Math.floor(seconds / 60)}m ${seconds % 60}s left`;
  return `${seconds}s left`;
}

export function formatDuration(seconds: number): string {
  const total = Math.max(0, Math.floor(seconds));
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
}
