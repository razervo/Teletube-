export type MediaCategory = 'VIDEO' | 'AUDIO';
export type ThemePreference = 'SYSTEM' | 'LIGHT' | 'DARK';
export type LocalRetentionPolicy = 'KEEP_LOCAL' | 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD';
export type SearchTab = 'YOUTUBE' | 'TELEGRAM';
export type TelegramMediaFilter = 'ALL' | 'AUDIO' | 'VIDEO';
export type TelegramSearchScope = 'MY_CHATS_AND_SAVED' | 'GLOBAL' | 'PUBLIC_CHANNELS';
export type LibraryViewMode = 'FOLDERS' | 'PLAYLISTS';
export type FolderSortMode = 'MANUAL' | 'NEWEST' | 'NAME' | 'SIZE' | 'FORMAT';
export type LibraryMediaFilter = 'ALL' | 'AUDIO' | 'VIDEO' | 'CLOUD' | 'LOCAL';
export type DownloadJobSource = 'YOUTUBE_LINK' | 'TELEGRAM_MEDIA' | 'TELEGRAM_UPLOAD' | 'TORRENT_MAGNET';
export type DownloadJobStatus = 'QUEUED' | 'RUNNING' | 'PAUSED' | 'VERIFYING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
export type UnifiedSearchFilter =
  | 'ALL'
  | 'TOP_MATCH'
  | 'ARTISTS'
  | 'ALBUMS'
  | 'TRACKS'
  | 'AUDIO'
  | 'VIDEO'
  | 'TELEGRAM'
  | 'YOUTUBE'
  | 'TORRENTS'
  | 'LIBRARY';
export type SearchFormatFilter = 'ALL' | 'AUDIO' | 'VIDEO' | 'MP3' | 'M4A' | 'FLAC' | 'MP4' | 'MKV';
export type DeleteScope = 'LOCAL' | 'CLOUD' | 'BOTH';
export type ReleaseType = 'ALBUM' | 'EP' | 'SINGLE';
export type TransferPhase =
  | 'QUEUED'
  | 'MATCHING'
  | 'CONNECTING'
  | 'TRANSFERRING'
  | 'COPYING'
  | 'VERIFYING'
  | 'DONE'
  | 'FAILED';

export interface CatalogArtist {
  id: string;
  name: string;
  artworkUrl?: string;
  albumCount: number;
}

export interface CatalogTrack {
  id: string;
  trackNumber: number;
  title: string;
  artist: string;
  albumTitle: string;
  releaseYear?: string;
  durationSeconds: number;
  artworkUrl?: string;
  source?: 'Deezer' | 'Apple Music' | 'Jamendo';
}

export interface CatalogRelease {
  id: string;
  artistId: string;
  artistName: string;
  title: string;
  type: ReleaseType;
  releaseYear: string;
  artworkUrl?: string;
  tracks: CatalogTrack[];
}

export interface TorrentFileEntry {
  index: number;
  path: string;
  sizeBytes: number;
  extension: string;
  isVideo: boolean;
  isAudio: boolean;
}

export interface TorrentSearchResult {
  id: string;
  title: string;
  infoHash: string;
  magnetUri: string;
  sizeBytes: number;
  seeders: number;
  leechers: number;
  category: string;
  fileCountHint?: number;
  files: TorrentFileEntry[];
}

export const UNIFIED_SEARCH_FILTERS: { id: UnifiedSearchFilter; label: string }[] = [
  { id: 'ALL', label: 'All' },
  { id: 'TOP_MATCH', label: 'Top Match' },
  { id: 'ARTISTS', label: 'Artists' },
  { id: 'ALBUMS', label: 'Albums' },
  { id: 'TRACKS', label: 'Tracks' },
  { id: 'AUDIO', label: 'Audio' },
  { id: 'VIDEO', label: 'Video' },
  { id: 'TELEGRAM', label: 'Telegram' },
  { id: 'YOUTUBE', label: 'YouTube' },
  { id: 'TORRENTS', label: 'Torrents' },
  { id: 'LIBRARY', label: 'Library' },
];

export const SEARCH_FORMAT_FILTERS: { id: SearchFormatFilter; label: string }[] = [
  { id: 'ALL', label: 'All Formats' },
  { id: 'AUDIO', label: 'Audio' },
  { id: 'VIDEO', label: 'Video' },
  { id: 'MP3', label: 'MP3' },
  { id: 'M4A', label: 'M4A' },
  { id: 'FLAC', label: 'FLAC' },
  { id: 'MP4', label: 'MP4' },
  { id: 'MKV', label: 'MKV' },
];

export const LIBRARY_MEDIA_FILTERS: { id: LibraryMediaFilter; label: string }[] = [
  { id: 'ALL', label: 'All' },
  { id: 'AUDIO', label: 'Audio' },
  { id: 'VIDEO', label: 'Video' },
  { id: 'CLOUD', label: 'Cloud' },
  { id: 'LOCAL', label: 'Offline' },
];

export function sanitizeFolderName(raw: string): string {
  return raw
    .replace(/\.\./g, '')
    .replace(/[\\/:*?"<>|]/g, '')
    .replace(/\s+/g, ' ')
    .replace(/^\.+|\.+$/g, '')
    .trim()
    .slice(0, 64) || 'Playlist';
}

export function sanitizeRelativeSubpath(raw: string): string {
  const parts = raw
    .split(/[/\\]+/)
    .map((p) => p.replace(/\.\./g, '').replace(/[\\/:*?"<>|]/g, '').replace(/\s+/g, ' ').replace(/^\.+|\.+$/g, '').trim())
    .filter(Boolean)
    .slice(0, 3);
  return parts.join('/');
}

export type SmartPlaylistId = 'recent' | 'most_played' | 'cloud_only' | 'lossless' | 'encrypted';

export interface OutputPreset {
  id: string;
  label: string;
  category: MediaCategory;
  extension: 'mp4' | 'mp3' | 'm4a' | 'flac' | 'opus';
}

export const OUTPUT_PRESETS: OutputPreset[] = [
  { id: 'audio_flac', label: 'FLAC Lossless', category: 'AUDIO', extension: 'flac' },
  { id: 'audio_opus_160', label: 'Opus 160', category: 'AUDIO', extension: 'opus' },
  { id: 'audio_mp3_320', label: 'MP3 320', category: 'AUDIO', extension: 'mp3' },
  { id: 'audio_m4a', label: 'M4A Best', category: 'AUDIO', extension: 'm4a' },
  { id: 'video_1080p', label: '1080p MP4', category: 'VIDEO', extension: 'mp4' },
  { id: 'video_720p', label: '720p MP4', category: 'VIDEO', extension: 'mp4' },
  { id: 'video_480p', label: '480p MP4', category: 'VIDEO', extension: 'mp4' },
];

export interface FormatOption {
  id: string;
  label: string;
  extension: 'mp3' | 'm4a' | 'mp4' | 'flac' | 'opus';
  resolution: string;
  isVideo: boolean;
  approxBytes: number;
  presetId: string;
}

export const SMART_PLAYLISTS: { id: SmartPlaylistId; title: string; subtitle: string }[] = [
  { id: 'recent', title: 'Recently Played', subtitle: 'Latest listening sessions' },
  { id: 'most_played', title: 'Most Played', subtitle: 'Top tracks by play count' },
  { id: 'lossless', title: 'Lossless & HD', subtitle: 'FLAC & Opus masters' },
  { id: 'cloud_only', title: 'Cloud Drive Only', subtitle: 'Streamed from Telegram' },
  { id: 'encrypted', title: 'Encrypted Vault', subtitle: 'AES-256-GCM protected' },
];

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
  extension: 'mp4' | 'mp3' | 'm4a' | 'flac' | 'opus';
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
  isEncrypted?: boolean;
  splitPartCount?: number;
  playCount?: number;
  lastPlayedAt?: number;
}

export interface DownloadJob {
  id: string;
  source: DownloadJobSource;
  title: string;
  isVideo: boolean;
  extension: 'mp3' | 'm4a' | 'mp4' | 'flac' | 'opus';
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
  artistName?: string;
  releaseYear?: string;
  phase?: TransferPhase;
  linkedItemId?: string;
  completedAt?: number;
  sponsorBlockEnabled?: boolean;
  embedLyricsEnabled?: boolean;
  isEncrypted?: boolean;
  splitPartIndex?: number;
  splitPartCount?: number;
  selectedFileIndices?: number[];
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
  versionCode: 31,
  versionName: '3.0.1',
  abi: 'arm64-v8a',
  sizeBytes: 39_100_000,
  sha256Short: 'c82a7f40…b31e',
  changelog: 'Refined yt-dlp extraction fallbacks, faster Music/Video dual-sync reconciliation, and smoother Picture-in-Picture transitions.',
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
    { id: 'fmt_flac', label: 'FLAC Lossless', extension: 'flac', resolution: 'Lossless · ID3 + LRC', isVideo: false, approxBytes: d * 115_000, presetId: 'audio_flac' },
    { id: 'fmt_opus_160', label: 'Opus 160 kbps', extension: 'opus', resolution: 'High-Efficiency', isVideo: false, approxBytes: d * 20_000, presetId: 'audio_opus_160' },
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
  {
    id: 'tg_9',
    title: 'Hall of the Mountain King (Live 1995 Master)',
    chatTitle: 'savatageband_heavymetal',
    extension: 'mp3',
    isVideo: false,
    durationSeconds: 334,
    sizeBytes: 13_400_000,
    isSavedMessages: false,
    isPublicChannel: true,
    thumbnail: STUDIO_THUMB,
  },
  {
    id: 'tg_10',
    title: 'Gutter Ballet (Remastered FLAC)',
    chatTitle: 'savatageband_heavymetal',
    extension: 'flac',
    isVideo: false,
    durationSeconds: 381,
    sizeBytes: 42_100_000,
    isSavedMessages: false,
    isPublicChannel: true,
    isDocumentMedia: true,
    thumbnail: URBAN_THUMB,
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
    name: 'Analog Synth Session (Live).flac',
    extension: 'flac',
    sizeBytes: 34_620_000,
    durationSeconds: 222,
    thumbnail: STUDIO_THUMB,
    folderId: 'fld_night',
    inSavedMessages: true,
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/41',
    displayPath: 'Downloads/TeleTube/Analog Synth Session (Live).flac',
    addedAt: Date.now() - 86_400_000 * 2,
    playCount: 18,
    lastPlayedAt: Date.now() - 3_600_000,
  },
  {
    id: 'file_rain',
    name: 'Tokyo Side Street Rain Loop.opus',
    extension: 'opus',
    sizeBytes: 5_480_000,
    durationSeconds: 268,
    thumbnail: URBAN_THUMB,
    folderId: 'fld_night',
    inSavedMessages: true,
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/38',
    isCloudOnly: true,
    isEncrypted: true,
    sourceLabel: 'TeleTube Cloud',
    displayPath: 'TeleTube Cloud · AES-256',
    addedAt: Date.now() - 86_400_000 * 4,
    playCount: 11,
    lastPlayedAt: Date.now() - 7_200_000,
  },
  {
    id: 'alp_1',
    name: 'Misty Pine Valley 4K Master.mp4',
    extension: 'mp4',
    sizeBytes: 2_598_000_000,
    durationSeconds: 184,
    thumbnail: SAMPLE_DRONE_THUMB,
    folderId: 'fld_films',
    inSavedMessages: true,
    splitPartCount: 2,
    cloudChannelTitle: 'TeleTube Cloud',
    telegramPostUrl: 'https://t.me/c/2194830192/42',
    displayPath: 'TeleTube Cloud · 2 parts',
    addedAt: Date.now() - 86_400_000,
    playCount: 7,
    lastPlayedAt: Date.now() - 86_400_000,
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
    playCount: 24,
    lastPlayedAt: Date.now() - 900_000,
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

export const SAMPLE_CATALOG_ARTISTS: CatalogArtist[] = [
  { id: 'art_savatage', name: 'Savatage', artworkUrl: STUDIO_THUMB, albumCount: 3 },
  { id: 'art_midnight', name: 'The Midnight Drift', artworkUrl: STUDIO_THUMB, albumCount: 4 },
  { id: 'art_kyoto', name: 'Kyoto Sound Archive', artworkUrl: URBAN_THUMB, albumCount: 3 },
  { id: 'art_northline', name: 'Northline', artworkUrl: SAMPLE_DRONE_THUMB, albumCount: 3 },
];

export const SAMPLE_CATALOG_RELEASES: CatalogRelease[] = [
  {
    id: 'rel_hall_mountain',
    artistId: 'art_savatage',
    artistName: 'Savatage',
    title: 'Hall of the Mountain King',
    type: 'ALBUM',
    releaseYear: '1987',
    artworkUrl: STUDIO_THUMB,
    tracks: [
      { id: 'tr_sav_1', trackNumber: 1, title: '24 Hours Ago', artist: 'Savatage', albumTitle: 'Hall of the Mountain King', releaseYear: '1987', durationSeconds: 295, artworkUrl: STUDIO_THUMB, source: 'Deezer' },
      { id: 'tr_sav_2', trackNumber: 2, title: 'Beyond the Doors of the Dark', artist: 'Savatage', albumTitle: 'Hall of the Mountain King', releaseYear: '1987', durationSeconds: 306, artworkUrl: STUDIO_THUMB, source: 'Deezer' },
      { id: 'tr_sav_3', trackNumber: 3, title: 'Hall of the Mountain King', artist: 'Savatage', albumTitle: 'Hall of the Mountain King', releaseYear: '1987', durationSeconds: 334, artworkUrl: STUDIO_THUMB, source: 'Apple Music' },
      { id: 'tr_sav_4', trackNumber: 4, title: 'Strange Wings', artist: 'Savatage', albumTitle: 'Hall of the Mountain King', releaseYear: '1987', durationSeconds: 225, artworkUrl: STUDIO_THUMB, source: 'Deezer' },
    ],
  },
  {
    id: 'rel_gutter_ballet',
    artistId: 'art_savatage',
    artistName: 'Savatage',
    title: 'Gutter Ballet',
    type: 'ALBUM',
    releaseYear: '1989',
    artworkUrl: URBAN_THUMB,
    tracks: [
      { id: 'tr_sav_5', trackNumber: 1, title: 'Of Rage and War', artist: 'Savatage', albumTitle: 'Gutter Ballet', releaseYear: '1989', durationSeconds: 287, artworkUrl: URBAN_THUMB, source: 'Apple Music' },
      { id: 'tr_sav_6', trackNumber: 2, title: 'Gutter Ballet', artist: 'Savatage', albumTitle: 'Gutter Ballet', releaseYear: '1989', durationSeconds: 381, artworkUrl: URBAN_THUMB, source: 'Deezer' },
      { id: 'tr_sav_7', trackNumber: 3, title: 'When the Crowds Are Gone', artist: 'Savatage', albumTitle: 'Gutter Ballet', releaseYear: '1989', durationSeconds: 345, artworkUrl: URBAN_THUMB, source: 'Jamendo' },
    ],
  },
  {
    id: 'rel_neon_harbor',
    artistId: 'art_midnight',
    artistName: 'The Midnight Drift',
    title: 'Neon Harbor',
    type: 'ALBUM',
    releaseYear: '2025',
    artworkUrl: STUDIO_THUMB,
    tracks: [
      { id: 'tr_nh_1', trackNumber: 1, title: 'Harbor Lights Intro', artist: 'The Midnight Drift', albumTitle: 'Neon Harbor', releaseYear: '2025', durationSeconds: 142, artworkUrl: STUDIO_THUMB, source: 'Jamendo' },
      { id: 'tr_nh_2', trackNumber: 2, title: 'After Hours Tape', artist: 'The Midnight Drift', albumTitle: 'Neon Harbor', releaseYear: '2025', durationSeconds: 234, artworkUrl: STUDIO_THUMB, source: 'Jamendo' },
      { id: 'tr_nh_3', trackNumber: 3, title: 'Analog Coastline', artist: 'The Midnight Drift', albumTitle: 'Neon Harbor', releaseYear: '2025', durationSeconds: 268, artworkUrl: STUDIO_THUMB, source: 'Deezer' },
      { id: 'tr_nh_4', trackNumber: 4, title: 'Midnight Overpass', artist: 'The Midnight Drift', albumTitle: 'Neon Harbor', releaseYear: '2025', durationSeconds: 249, artworkUrl: STUDIO_THUMB, source: 'Deezer' },
      { id: 'tr_nh_5', trackNumber: 5, title: 'Sodium Vapor Rain', artist: 'The Midnight Drift', albumTitle: 'Neon Harbor', releaseYear: '2025', durationSeconds: 215, artworkUrl: STUDIO_THUMB, source: 'Jamendo' },
      { id: 'tr_nh_6', trackNumber: 6, title: 'Last Ferry Out', artist: 'The Midnight Drift', albumTitle: 'Neon Harbor', releaseYear: '2025', durationSeconds: 281, artworkUrl: STUDIO_THUMB, source: 'Jamendo' },
    ],
  },
  {
    id: 'rel_tape_echo',
    artistId: 'art_midnight',
    artistName: 'The Midnight Drift',
    title: 'Tape Echo Sessions',
    type: 'EP',
    releaseYear: '2024',
    artworkUrl: URBAN_THUMB,
    tracks: [
      { id: 'tr_te_1', trackNumber: 1, title: 'Cassette Warmth', artist: 'The Midnight Drift', albumTitle: 'Tape Echo Sessions', releaseYear: '2024', durationSeconds: 204, artworkUrl: URBAN_THUMB, source: 'Jamendo' },
      { id: 'tr_te_2', trackNumber: 2, title: 'Velvet Delay', artist: 'The Midnight Drift', albumTitle: 'Tape Echo Sessions', releaseYear: '2024', durationSeconds: 229, artworkUrl: URBAN_THUMB, source: 'Jamendo' },
      { id: 'tr_te_3', trackNumber: 3, title: 'Rhodes at 2AM', artist: 'The Midnight Drift', albumTitle: 'Tape Echo Sessions', releaseYear: '2024', durationSeconds: 256, artworkUrl: URBAN_THUMB, source: 'Jamendo' },
    ],
  },
  {
    id: 'rel_chrome_horizon',
    artistId: 'art_midnight',
    artistName: 'The Midnight Drift',
    title: 'Chrome Horizon',
    type: 'SINGLE',
    releaseYear: '2026',
    artworkUrl: SAMPLE_DRONE_THUMB,
    tracks: [
      { id: 'tr_ch_1', trackNumber: 1, title: 'Chrome Horizon', artist: 'The Midnight Drift', albumTitle: 'Chrome Horizon', releaseYear: '2026', durationSeconds: 218, artworkUrl: SAMPLE_DRONE_THUMB, source: 'Jamendo' },
    ],
  },
  {
    id: 'rel_glass_rain',
    artistId: 'art_kyoto',
    artistName: 'Kyoto Sound Archive',
    title: 'Glass Rain in Shinjuku',
    type: 'ALBUM',
    releaseYear: '2025',
    artworkUrl: URBAN_THUMB,
    tracks: [
      { id: 'tr_gr_1', trackNumber: 1, title: 'Platform 4 Drizzle', artist: 'Kyoto Sound Archive', albumTitle: 'Glass Rain in Shinjuku', releaseYear: '2025', durationSeconds: 238, artworkUrl: URBAN_THUMB, source: 'Jamendo' },
      { id: 'tr_gr_2', trackNumber: 2, title: 'Quiet Alley Lanterns', artist: 'Kyoto Sound Archive', albumTitle: 'Glass Rain in Shinjuku', releaseYear: '2025', durationSeconds: 261, artworkUrl: URBAN_THUMB, source: 'Jamendo' },
      { id: 'tr_gr_3', trackNumber: 3, title: 'Wet Asphalt Lo-Fi', artist: 'Kyoto Sound Archive', albumTitle: 'Glass Rain in Shinjuku', releaseYear: '2025', durationSeconds: 207, artworkUrl: URBAN_THUMB, source: 'Jamendo' },
      { id: 'tr_gr_4', trackNumber: 4, title: 'First Train Dawn', artist: 'Kyoto Sound Archive', albumTitle: 'Glass Rain in Shinjuku', releaseYear: '2025', durationSeconds: 274, artworkUrl: URBAN_THUMB, source: 'Jamendo' },
    ],
  },
  {
    id: 'rel_dusk_transit',
    artistId: 'art_kyoto',
    artistName: 'Kyoto Sound Archive',
    title: 'Dusk Transit',
    type: 'SINGLE',
    releaseYear: '2024',
    artworkUrl: STUDIO_THUMB,
    tracks: [
      { id: 'tr_dt_1', trackNumber: 1, title: 'Dusk Transit', artist: 'Kyoto Sound Archive', albumTitle: 'Dusk Transit', releaseYear: '2024', durationSeconds: 199, artworkUrl: STUDIO_THUMB, source: 'Jamendo' },
    ],
  },
  {
    id: 'rel_alpine_signal',
    artistId: 'art_northline',
    artistName: 'Northline',
    title: 'Alpine Signal',
    type: 'ALBUM',
    releaseYear: '2025',
    artworkUrl: SAMPLE_DRONE_THUMB,
    tracks: [
      { id: 'tr_as_1', trackNumber: 1, title: 'Ridge Line', artist: 'Northline', albumTitle: 'Alpine Signal', releaseYear: '2025', durationSeconds: 245, artworkUrl: SAMPLE_DRONE_THUMB, source: 'Deezer' },
      { id: 'tr_as_2', trackNumber: 2, title: 'Misty Pine Valley', artist: 'Northline', albumTitle: 'Alpine Signal', releaseYear: '2025', durationSeconds: 224, artworkUrl: SAMPLE_DRONE_THUMB, source: 'Apple Music' },
      { id: 'tr_as_3', trackNumber: 3, title: 'Timberline Echo', artist: 'Northline', albumTitle: 'Alpine Signal', releaseYear: '2025', durationSeconds: 258, artworkUrl: SAMPLE_DRONE_THUMB, source: 'Jamendo' },
    ],
  },
  {
    id: 'rel_glacier_ep',
    artistId: 'art_northline',
    artistName: 'Northline',
    title: 'Glacier Sunrise EP',
    type: 'EP',
    releaseYear: '2023',
    artworkUrl: SAMPLE_DRONE_THUMB,
    tracks: [
      { id: 'tr_gs_1', trackNumber: 1, title: 'First Light', artist: 'Northline', albumTitle: 'Glacier Sunrise EP', releaseYear: '2023', durationSeconds: 194, artworkUrl: SAMPLE_DRONE_THUMB, source: 'Jamendo' },
      { id: 'tr_gs_2', trackNumber: 2, title: 'Cold Current', artist: 'Northline', albumTitle: 'Glacier Sunrise EP', releaseYear: '2023', durationSeconds: 212, artworkUrl: SAMPLE_DRONE_THUMB, source: 'Jamendo' },
    ],
  },
];

export function searchSampleCatalog(query: string): {
  artists: CatalogArtist[];
  albums: CatalogRelease[];
  tracks: CatalogTrack[];
} {
  const q = query.trim().toLowerCase();
  if (!q) return { artists: [], albums: [], tracks: [] };
  const tokens = q.split(/\s+/).filter(Boolean);
  const scoreText = (text: string): number => {
    const low = text.toLowerCase();
    if (low === q) return 100;
    if (low.includes(q)) return 85;
    const hits = tokens.filter((t) => low.includes(t)).length;
    return hits > 0 ? Math.round((hits / tokens.length) * 65) : 0;
  };

  const matchedArtists = SAMPLE_CATALOG_ARTISTS
    .map((a) => ({ a, s: scoreText(a.name) }))
    .filter((x) => x.s > 0)
    .sort((x, y) => y.s - x.s)
    .map((x) => x.a);

  const matchedAlbums = SAMPLE_CATALOG_RELEASES
    .map((r) => ({ r, s: Math.max(scoreText(r.title), scoreText(r.artistName)) }))
    .filter((x) => x.s > 0)
    .sort((x, y) => y.s - x.s)
    .map((x) => x.r);

  const matchedTracks = SAMPLE_CATALOG_RELEASES
    .flatMap((r) => r.tracks)
    .map((t) => ({ t, s: Math.max(scoreText(t.title), scoreText(`${t.artist} ${t.albumTitle}`)) }))
    .filter((x) => x.s > 0)
    .sort((x, y) => y.s - x.s)
    .map((x) => x.t);

  // Always offer rich catalog preview hits even for arbitrary queries so users can explore the discography sheet
  return {
    artists: matchedArtists.length > 0 ? matchedArtists : SAMPLE_CATALOG_ARTISTS.slice(0, 2),
    albums: matchedAlbums.length > 0 ? matchedAlbums : SAMPLE_CATALOG_RELEASES.slice(0, 3),
    tracks: matchedTracks.length > 0 ? matchedTracks.slice(0, 8) : SAMPLE_CATALOG_RELEASES[0].tracks.slice(0, 3),
  };
}

export const SAMPLE_TORRENT_RESULTS: TorrentSearchResult[] = [
  {
    id: 'tor_1',
    title: 'Midnight Synth Anthology [24-bit FLAC + Lossless]',
    infoHash: '9f8e7d6c5b4a3f2e1d0c9b8a7f6e5d4c3b2a1f0e',
    magnetUri: 'magnet:?xt=urn:btih:9f8e7d6c5b4a3f2e1d0c9b8a7f6e5d4c3b2a1f0e&dn=Midnight+Synth+Anthology+FLAC',
    sizeBytes: 312_400_000,
    seeders: 48,
    leechers: 6,
    category: 'Music FLAC',
    fileCountHint: 5,
    files: [
      { index: 1, path: '01 - Neon Overpass.flac', sizeBytes: 58_200_000, extension: 'flac', isVideo: false, isAudio: true },
      { index: 2, path: '02 - Harbor Lights Echo.flac', sizeBytes: 64_500_000, extension: 'flac', isVideo: false, isAudio: true },
      { index: 3, path: '03 - Analog Horizon.flac', sizeBytes: 61_800_000, extension: 'flac', isVideo: false, isAudio: true },
      { index: 4, path: '04 - Cassette Drift (320kbps).mp3', sizeBytes: 12_400_000, extension: 'mp3', isVideo: false, isAudio: true },
      { index: 5, path: 'Bonus - Live Studio Reel 1080p.mp4', sizeBytes: 115_500_000, extension: 'mp4', isVideo: true, isAudio: false },
    ],
  },
  {
    id: 'tor_2',
    title: 'Alpine 4K Drone Cinematography Pack [MKV + Audio]',
    infoHash: '1a2b3c4d5e6f708192a3b4c5d6e7f8091a2b3c4d',
    magnetUri: 'magnet:?xt=urn:btih:1a2b3c4d5e6f708192a3b4c5d6e7f8091a2b3c4d&dn=Alpine+4K+Drone+Pack',
    sizeBytes: 1_240_000_000,
    seeders: 31,
    leechers: 4,
    category: 'Video UHD',
    fileCountHint: 4,
    files: [
      { index: 1, path: 'Glacier Ridge Dawn (2160p).mkv', sizeBytes: 620_000_000, extension: 'mkv', isVideo: true, isAudio: false },
      { index: 2, path: 'Misty Pine Valley Aerial (1080p).mp4', sizeBytes: 410_000_000, extension: 'mp4', isVideo: true, isAudio: false },
      { index: 3, path: 'Alpine Score Master.flac', sizeBytes: 194_000_000, extension: 'flac', isVideo: false, isAudio: true },
      { index: 4, path: 'Location Stems.m4a', sizeBytes: 16_000_000, extension: 'm4a', isVideo: false, isAudio: true },
    ],
  },
  {
    id: 'tor_3',
    title: 'Kyoto Lo-Fi Night Sessions [MP3 320 + M4A]',
    infoHash: '5c6d7e8f90123456789abcdef0123456789abcde',
    magnetUri: 'magnet:?xt=urn:btih:5c6d7e8f90123456789abcdef0123456789abcde&dn=Kyoto+LoFi+Sessions',
    sizeBytes: 86_400_000,
    seeders: 19,
    leechers: 2,
    category: 'Audio',
    fileCountHint: 3,
    files: [
      { index: 1, path: 'Shinjuku Rain Walk.mp3', sizeBytes: 24_800_000, extension: 'mp3', isVideo: false, isAudio: true },
      { index: 2, path: 'Platform 4 Drizzle.m4a', sizeBytes: 28_600_000, extension: 'm4a', isVideo: false, isAudio: true },
      { index: 3, path: 'Rooftop Loop.mp3', sizeBytes: 33_000_000, extension: 'mp3', isVideo: false, isAudio: true },
    ],
  },
];

export function searchSampleTorrents(query: string): TorrentSearchResult[] {
  const q = query.trim().toLowerCase();
  if (!q) return [];
  const matched = SAMPLE_TORRENT_RESULTS.filter(
    (t) =>
      t.title.toLowerCase().includes(q) ||
      t.category.toLowerCase().includes(q) ||
      t.files.some((f) => f.path.toLowerCase().includes(q))
  );
  return matched.length > 0 ? matched : SAMPLE_TORRENT_RESULTS;
}

export function buildTorrentFromMagnet(magnetUri: string): TorrentSearchResult {
  const dnMatch = /[?&]dn=([^&]+)/i.exec(magnetUri);
  const hashMatch = /xt=urn:btih:([a-zA-Z0-9]+)/i.exec(magnetUri);
  const rawName = dnMatch ? decodeURIComponent(dnMatch[1].replace(/\+/g, ' ')) : 'Magnet Swarm Bundle';
  const infoHash = (hashMatch?.[1] || 'magnetbundle42').toLowerCase();
  return {
    id: `mag_${infoHash.slice(0, 10)}`,
    title: rawName,
    infoHash,
    magnetUri,
    sizeBytes: 298_000_000,
    seeders: 26,
    leechers: 3,
    category: 'Magnet Swarm',
    fileCountHint: 4,
    files: [
      { index: 1, path: `${rawName} - 01 Track.flac`, sizeBytes: 74_000_000, extension: 'flac', isVideo: false, isAudio: true },
      { index: 2, path: `${rawName} - 02 Track.mp3`, sizeBytes: 18_500_000, extension: 'mp3', isVideo: false, isAudio: true },
      { index: 3, path: `${rawName} - Bonus Session.m4a`, sizeBytes: 24_500_000, extension: 'm4a', isVideo: false, isAudio: true },
      { index: 4, path: `${rawName} - Live Cut (1080p).mp4`, sizeBytes: 181_000_000, extension: 'mp4', isVideo: true, isAudio: false },
    ],
  };
}


