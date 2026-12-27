export type MediaCategory = 'VIDEO' | 'AUDIO';
export type ThemePreference = 'SYSTEM' | 'LIGHT' | 'DARK';
export type LocalRetentionPolicy = 'KEEP_LOCAL' | 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD';
export type SearchTab = 'YOUTUBE' | 'TELEGRAM';
export type TelegramMediaFilter = 'ALL' | 'AUDIO' | 'VIDEO';
export type TelegramSearchScope = 'MY_CHATS_AND_SAVED' | 'GLOBAL';
export type LibraryViewMode = 'FOLDERS' | 'PLAYLISTS';
export type DownloadJobSource = 'YOUTUBE_LINK' | 'TELEGRAM_MEDIA' | 'TELEGRAM_UPLOAD';
export type DownloadJobStatus = 'QUEUED' | 'RUNNING' | 'PAUSED' | 'VERIFYING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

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

export interface TelegramSearchItem {
  id: string;
  title: string;
  chatTitle: string;
  extension: 'mp3' | 'm4a' | 'mp4';
  isVideo: boolean;
  durationSeconds: number;
  sizeBytes: number;
  isSavedMessages: boolean;
  thumbnail?: string;
}

export interface MediaFolder {
  id: string;
  name: string;
  parentId: string | null;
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
}

export interface DownloadJob {
  id: string;
  source: DownloadJobSource;
  title: string;
  isVideo: boolean;
  extension: 'mp3' | 'm4a' | 'mp4';
  sizeBytes: number;
  progress: number;
  status: DownloadJobStatus;
  statusLine: string;
  targetFolderId: string | null;
  targetPlaylistId: string | null;
  linkedItemId?: string;
}

export const SAMPLE_DRONE_THUMB = '/src/assets/images/thumb_alpine_drone_1798225530215.jpg';
export const STUDIO_THUMB = '/src/assets/images/thumb_studio_session_1798225528278.jpg';
export const URBAN_THUMB = '/src/assets/images/thumb_urban_lofi_1798225527958.jpg';
export const HYBRID_ICON_PREVIEW = '/src/assets/images/teletube_obsidian_logo_1798381842675.jpg';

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
        durationSeconds: 980,
        thumbnail: URBAN_THUMB,
        url: clean,
        isPlaylist: true,
        playlistEntries: [
          { id: 'pe_1', index: 1, title: 'Shinjuku Rain Walk', durationSeconds: 245 },
          { id: 'pe_2', index: 2, title: 'Neon Train Reflections', durationSeconds: 268 },
          { id: 'pe_3', index: 3, title: 'Quiet Ramen Alley Tape', durationSeconds: 230 },
          { id: 'pe_4', index: 4, title: 'Midnight Balcony Loop', durationSeconds: 237 },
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
    thumbnail: SAMPLE_DRONE_THUMB,
  },
  {
    id: 'tg_3',
    title: 'Tokyo Midnight Rain Loop',
    chatTitle: 'Lo-Fi Archive',
    extension: 'mp3',
    isVideo: false,
    durationSeconds: 268,
    sizeBytes: 11_100_000,
    isSavedMessages: false,
    thumbnail: URBAN_THUMB,
  },
  {
    id: 'tg_4',
    title: 'Modular Synth Jam #14',
    chatTitle: 'Saved Messages',
    extension: 'mp4',
    isVideo: true,
    durationSeconds: 310,
    sizeBytes: 148_500_000,
    isSavedMessages: true,
    thumbnail: STUDIO_THUMB,
  },
];

export const INITIAL_FOLDERS: MediaFolder[] = [
  { id: 'fld_music', name: 'Music', parentId: null, manualOrder: [] },
  { id: 'fld_night', name: 'Late Night', parentId: 'fld_music', manualOrder: ['file_synth', 'file_rain'] },
  { id: 'fld_films', name: 'Films', parentId: null, manualOrder: ['alp_1'] },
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
    isCloudOnly: true,
  },
  {
    id: 'alp_1',
    name: 'Misty Pine Valley at Dawn.mp4',
    extension: 'mp4',
    sizeBytes: 38_400_000,
    durationSeconds: 184,
    thumbnail: SAMPLE_DRONE_THUMB,
    folderId: 'fld_films',
    inSavedMessages: false,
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
  },
];

export function formatFileSize(bytes: number): string {
  if (!bytes || bytes <= 0) return 'Stream';
  const mb = bytes / (1024 * 1024);
  if (mb >= 1024) return `${(mb / 1024).toFixed(2)} GB`;
  if (mb >= 1) return `${mb.toFixed(1)} MB`;
  return `${Math.round(bytes / 1024)} KB`;
}

export function formatDuration(seconds: number): string {
  const total = Math.max(0, Math.floor(seconds));
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
}
