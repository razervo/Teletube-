import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  BarChart3,
  Bell,
  Check,
  CheckSquare,
  ChevronDown,
  ChevronRight,
  Cloud,
  CloudUpload,
  Copy,
  Download,
  DownloadCloud,
  ExternalLink,
  File,
  FileAudio,
  Film,
  Filter,
  Folder,
  FolderOpen,
  FolderPlus,
  GripVertical,
  HardDrive,
  Headphones,
  History,
  Info,
  Library,
  Link2,
  ListMusic,
  Loader2,
  ListEnd,
  Lock,
  LockOpen,
  Maximize2,
  Minimize2,
  MoreHorizontal,
  MoreVertical,
  Music2,
  Pause,
  Pencil,
  PictureInPicture2,
  Play,
  PlayCircle,
  Plus,
  Radio,
  RefreshCw,
  Repeat,
  Repeat1,
  RotateCcw,
  RotateCw,
  Search,
  Send,
  Settings,
  Share2,
  Shield,
  ShieldCheck,
  Shuffle,
  SkipBack,
  SkipForward,
  Sliders,
  Smartphone,
  Square,
  Sun,
  Timer,
  Trash2,
  Volume2,
  X,
  Zap,
} from 'lucide-react';
import { TeleTubeLogo } from './TeleTubeLogo';
import {
  accentColorForTitle,
  buildFormatOptions,
  buildTorrentFromMagnet,
  buildYoutubeSearchResults,
  CatalogArtist,
  CatalogRelease,
  CatalogTrack,
  CustomPlaylist,
  DeleteScope,
  DownloadJob,
  FolderSortMode,
  formatDuration,
  formatEta,
  formatFileSize,
  formatSpeed,
  FormatOption,
  INITIAL_ACCOUNTS,
  INITIAL_DOWNLOAD_JOBS,
  INITIAL_FOLDERS,
  INITIAL_ITEMS,
  INITIAL_PLAYLISTS,
  LIBRARY_MEDIA_FILTERS,
  LibraryFileItem,
  LibraryMediaFilter,
  LibraryViewMode,
  LocalRetentionPolicy,
  MediaFolder,
  OUTPUT_PRESETS,
  ReleaseType,
  SAMPLE_CATALOG_RELEASES,
  SAMPLE_DRONE_THUMB,
  SAMPLE_TELEGRAM_RESULTS,
  SAMPLE_TORRENT_RESULTS,
  SAMPLE_UPDATE_INFO,
  STUDIO_THUMB,
  sanitizeFolderName,
  sanitizeRelativeSubpath,
  SEARCH_FORMAT_FILTERS,
  SearchFormatFilter,
  SearchResultItem,
  searchSampleCatalog,
  searchSampleTorrents,
  SMART_PLAYLISTS,
  SmartPlaylistId,
  TelegramAccountItem,
  TelegramSearchItem,
  ThemePreference,
  TorrentSearchResult,
  TransferPhase,
  UNIFIED_SEARCH_FILTERS,
  UnifiedSearchFilter,
} from '../data/sampleMedia';

type BottomTab = 'search' | 'library' | 'player' | 'settings';
type SearchSegment = 'discover' | 'downloads';
type VideoAspectMode = 'Fit' | 'Fill' | 'Zoom';
type AuthPhase = 'phone' | 'otp' | 'ready';
type AudioStageTab = 'art' | 'lyrics' | 'queue' | 'eq';

interface EngineComponentRow {
  id: string;
  name: string;
  version: string;
  detail: string;
  status: 'Up to date' | 'Checking…' | 'Updating…' | 'Updated';
}

const DEFAULT_ENGINE_COMPONENTS: EngineComponentRow[] = [
  { id: 'ytdlp', name: 'yt-dlp Extractor', version: '0.18.1 runtime', detail: 'Multi-client + SponsorBlock', status: 'Up to date' },
  { id: 'ffmpeg', name: 'FFmpeg & FFprobe', version: '0.18.1 bundle', detail: 'FLAC / Opus / ID3 muxing', status: 'Up to date' },
  { id: 'aria2c', name: 'aria2c Accelerator', version: '0.18.1 bundle', detail: 'Multi-stream parallel fetch', status: 'Up to date' },
  { id: 'tdlib', name: 'TDLib Cloud', version: '0.1.7', detail: 'Telegram Drive & sync index', status: 'Up to date' },
  { id: 'media3', name: 'Media3 ExoPlayer', version: '1.5.1', detail: 'Gapless, DSP & PiP playback', status: 'Up to date' },
];

const EQ_PRESETS: Record<string, { label: string; bands: number[]; bass: number }> = {
  FLAT: { label: 'Flat', bands: [0, 0, 0, 0, 0], bass: 0 },
  BASS: { label: 'Bass', bands: [0.75, 0.45, 0, 0.1, 0.2], bass: 0.7 },
  VOCAL: { label: 'Vocal', bands: [-0.2, 0.15, 0.55, 0.4, 0.1], bass: 0.1 },
  ROCK: { label: 'Rock', bands: [0.5, 0.2, -0.15, 0.35, 0.55], bass: 0.35 },
  ELECTRONIC: { label: 'Electronic', bands: [0.65, 0.3, -0.1, 0.45, 0.65], bass: 0.6 },
  LATE_NIGHT: { label: 'Late Night', bands: [0.25, 0.15, 0.05, -0.15, -0.25], bass: 0.2 },
};

const EQ_LABELS = ['60Hz', '230Hz', '910Hz', '3.6kHz', '14kHz'];
const CACHE_LIMIT_OPTIONS_MB = [100, 250, 500, 1024, 2048];

const SAMPLE_SYNCED_LYRICS = [
  { t: 0, text: 'City lights dissolve behind the glass' },
  { t: 18, text: 'Quiet frequencies drift through the rain' },
  { t: 36, text: 'Every midnight echo slows down time' },
  { t: 56, text: 'Keep the signal warm until the dawn' },
  { t: 78, text: 'Shadows trace the skyline out of reach' },
  { t: 102, text: 'Nothing left to chase when melodies stay' },
  { t: 128, text: 'Streaming through the clouds without a pause' },
  { t: 158, text: 'Holding onto chords that fade away' },
];

const HISTORY_STORAGE_KEY = 'teletube_preview_downloads_v2';

export function DevicePreview() {
  // Multi-account Telegram OTP state
  const [accounts, setAccounts] = useState<TelegramAccountItem[]>(INITIAL_ACCOUNTS);
  const [activeAccountId, setActiveAccountId] = useState<string>(INITIAL_ACCOUNTS[0].id);
  const [authPhase, setAuthPhase] = useState<AuthPhase>('ready');
  const [isAddingAccount, setIsAddingAccount] = useState(false);
  const [phoneInput, setPhoneInput] = useState('');
  const [otpDigits, setOtpDigits] = useState<string[]>(['', '', '', '', '']);
  const [authError, setAuthError] = useState('');
  const [authSubmitting, setAuthSubmitting] = useState(false);
  const otpRefs = useRef<(HTMLInputElement | null)[]>([]);
  const searchInputRef = useRef<HTMLInputElement | null>(null);

  // 4-tab navigation (merged Search & Downloads hub) + zero-jump history stack
  const [activeTab, setActiveTab] = useState<BottomTab>('search');
  const [tabHistory, setTabHistory] = useState<BottomTab[]>([]);
  const [searchSegment, setSearchSegment] = useState<SearchSegment>('discover');
  const [themePref, setThemePref] = useState<ThemePreference>('DARK');
  const mainViewportRef = useRef<HTMLDivElement | null>(null);
  const libraryScrollPositions = useRef<Record<string, number>>({});

  // Unified Search state (Saved + Telegram joined/public channels + Web + Torrents)
  const [query, setQuery] = useState('');
  const [searchFilter, setSearchFilter] = useState<UnifiedSearchFilter>('ALL');
  const [searchFormatFilter, setSearchFormatFilter] = useState<SearchFormatFilter>('ALL');
  const [recentSearches, setRecentSearches] = useState<string[]>([
    'Midnight Synth Anthology',
    'The Midnight Drift',
    'Kyoto Lo-Fi',
  ]);
  const [isSearching, setIsSearching] = useState(false);
  const [simulateTgError, setSimulateTgError] = useState(false);
  const [tgSearchError, setTgSearchError] = useState<string | null>(null);
  const [publicChannelsScanned, setPublicChannelsScanned] = useState(0);
  const [tgVisibleCount, setTgVisibleCount] = useState(4);
  const [tgLoadingMore, setTgLoadingMore] = useState(false);
  const [engineOutdatedPrompt, setEngineOutdatedPrompt] = useState<string | null>(null);
  const [engineUpdating, setEngineUpdating] = useState(false);
  const [selectedTgIds, setSelectedTgIds] = useState<string[]>([]);
  const [selectedYtIds, setSelectedYtIds] = useState<string[]>([]);
  const [selectedSearchCatalogIds, setSelectedSearchCatalogIds] = useState<string[]>([]);
  const [batchYtFmt, setBatchYtFmt] = useState<'flac' | 'opus' | 'mp3_320' | 'm4a' | 'mp4_720' | 'mp4_1080'>('mp3_320');
  const [batchFilterKeyword, setBatchFilterKeyword] = useState('');
  const [batchHideDownloaded, setBatchHideDownloaded] = useState(false);
  const [batchMinDurSec, setBatchMinDurSec] = useState(0);
  const [openSearchMenuKey, setOpenSearchMenuKey] = useState<string | null>(null);
  const [playlistTargetSearch, setPlaylistTargetSearch] = useState<
    | { kind: 'tg'; item: TelegramSearchItem }
    | { kind: 'yt'; item: SearchResultItem }
    | { kind: 'cat'; item: CatalogTrack }
    | null
  >(null);
  const [searchNewPlaylistName, setSearchNewPlaylistName] = useState('');
  const torrentFileInputRef = useRef<HTMLInputElement | null>(null);
  const [torrentSheet, setTorrentSheet] = useState<{
    result: TorrentSearchResult;
    loading: boolean;
    selectedIndices: number[];
    targetFolderId: string | null;
    uploadToCloud: boolean;
  } | null>(null);

  // Preview & File Selection sheet
  const [previewTarget, setPreviewTarget] = useState<SearchResultItem | null>(null);
  const [previewLoading, setPreviewLoading] = useState(false);
  const [selectedFormatId, setSelectedFormatId] = useState('fmt_mp3_320');
  const [selectedEntryIds, setSelectedEntryIds] = useState<string[]>([]);
  const [previewFolderId, setPreviewFolderId] = useState<string | null>(null);
  const [previewPlaylistId, setPreviewPlaylistId] = useState<string | null>(null);

  // Artist Discography sheet state
  const [selectedArtist, setSelectedArtist] = useState<CatalogArtist | null>(null);
  const [discographyType, setDiscographyType] = useState<ReleaseType>('ALBUM');
  const [expandedReleaseId, setExpandedReleaseId] = useState<string | null>(null);
  const [selectedCatalogTrackIds, setSelectedCatalogTrackIds] = useState<string[]>([]);
  const [discographyFormat, setDiscographyFormat] = useState<'mp3_320' | 'm4a' | 'mp3_192'>('mp3_320');

  // Library state (Minimal list-only file manager)
  const [libraryMode, setLibraryMode] = useState<LibraryViewMode | 'SMART' | 'INSIGHTS'>('FOLDERS');
  const [libraryMediaFilter, setLibraryMediaFilter] = useState<LibraryMediaFilter>('ALL');
  const [selectedSmartPlaylist, setSelectedSmartPlaylist] = useState<SmartPlaylistId>('recent');
  const [cloudLastSyncAt, setCloudLastSyncAt] = useState<number>(() => Date.now() - 120_000);
  const [isCloudSyncing, setIsCloudSyncing] = useState(false);
  const [currentFolderId, setCurrentFolderId] = useState<string | null>(null);
  const [activePlaylistId, setActivePlaylistId] = useState<string | null>(null);
  const [folders, setFolders] = useState<MediaFolder[]>(INITIAL_FOLDERS);
  const [rootOrder, setRootOrder] = useState<string[]>(['file_warm']);
  const [rootSortMode, setRootSortMode] = useState<FolderSortMode>('MANUAL');
  const [playlists, setPlaylists] = useState<CustomPlaylist[]>(INITIAL_PLAYLISTS);
  const [items, setItems] = useState<LibraryFileItem[]>(INITIAL_ITEMS);
  const [libraryFilter, setLibraryFilter] = useState('');
  const [menuItemId, setMenuItemId] = useState<string | null>(null);
  const [moveSheetItem, setMoveSheetItem] = useState<LibraryFileItem | null>(null);
  const [playlistSheetItem, setPlaylistSheetItem] = useState<LibraryFileItem | null>(null);
  const [renameDialogItem, setRenameDialogItem] = useState<LibraryFileItem | null>(null);
  const [renameText, setRenameText] = useState('');
  const [deleteDialogTarget, setDeleteDialogTarget] = useState<{ item: LibraryFileItem; jobId?: string } | null>(null);
  const [createDialog, setCreateDialog] = useState<'folder' | 'playlist' | null>(null);
  const [createName, setCreateName] = useState('');
  const [showLibraryAddMenu, setShowLibraryAddMenu] = useState(false);
  const [externalCloudSynced, setExternalCloudSynced] = useState(false);
  const [selectionMode, setSelectionMode] = useState(false);
  const [selectedItemIds, setSelectedItemIds] = useState<string[]>([]);
  const [folderMenuId, setFolderMenuId] = useState<string | null>(null);
  const [renameFolderTarget, setRenameFolderTarget] = useState<MediaFolder | null>(null);
  const [renameFolderText, setRenameFolderText] = useState('');
  const [fileDetailsItem, setFileDetailsItem] = useState<LibraryFileItem | null>(null);
  const [bulkMoveIds, setBulkMoveIds] = useState<string[] | null>(null);
  const [bulkPlaylistIds, setBulkPlaylistIds] = useState<string[] | null>(null);
  const [bulkDeleteIds, setBulkDeleteIds] = useState<string[] | null>(null);
  const [openFolderModal, setOpenFolderModal] = useState<{ name: string; path: string; itemCount: number } | null>(null);
  const addFileInputRef = useRef<HTMLInputElement | null>(null);
  const addFolderInputRef = useRef<HTMLInputElement | null>(null);
  const uploadCloudInputRef = useRef<HTMLInputElement | null>(null);
  const [dragIdx, setDragIdx] = useState<number | null>(null);

  // Persistent Downloads history + live queue
  const [jobs, setJobs] = useState<DownloadJob[]>(() => {
    try {
      const saved = window.localStorage.getItem(HISTORY_STORAGE_KEY);
      if (saved) {
        const parsed = JSON.parse(saved) as DownloadJob[];
        if (Array.isArray(parsed) && parsed.length > 0) return parsed;
      }
    } catch {
      // ignore storage errors
    }
    return INITIAL_DOWNLOAD_JOBS;
  });
  const [openFileModal, setOpenFileModal] = useState<DownloadJob | null>(null);
  const [historyMenuJobId, setHistoryMenuJobId] = useState<string | null>(null);

  // Player state
  const [currentItem, setCurrentItem] = useState<LibraryFileItem | null>(INITIAL_ITEMS[0]);
  const [queue, setQueue] = useState<LibraryFileItem[]>(INITIAL_ITEMS);
  const [isPlaying, setIsPlaying] = useState(false);
  const [progressSec, setProgressSec] = useState(42);
  const [speed, setSpeed] = useState(1);
  const [sleepTimerMin, setSleepTimerMin] = useState<number | null>(null);
  const [playerSpeedMenuOpen, setPlayerSpeedMenuOpen] = useState(false);
  const [playerSleepMenuOpen, setPlayerSleepMenuOpen] = useState(false);
  const [playerMoreMenuOpen, setPlayerMoreMenuOpen] = useState(false);
  const [shuffle, setShuffle] = useState(false);
  const [autoRadio, setAutoRadio] = useState(true);
  const [repeatMode, setRepeatMode] = useState<'off' | 'all' | 'one'>('off');
  const [audioStageTab, setAudioStageTab] = useState<AudioStageTab>('art');
  const [eqEnabled, setEqEnabled] = useState(false);
  const [eqPresetKey, setEqPresetKey] = useState('FLAT');
  const [eqBands, setEqBands] = useState<number[]>([0, 0, 0, 0, 0]);
  const [bassBoost, setBassBoost] = useState(0);
  const [gaplessEnabled, setGaplessEnabled] = useState(true);
  const [crossfadeSec, setCrossfadeSec] = useState(0);
  const [skipSilenceEnabled, setSkipSilenceEnabled] = useState(false);
  const [normalizeLoudnessEnabled, setNormalizeLoudnessEnabled] = useState(false);
  const [videoHud, setVideoHud] = useState<{ label: string; pct: number } | null>(null);
  const [videoBrightness, setVideoBrightness] = useState(85);
  const [videoVolume, setVideoVolume] = useState(70);
  const [videoAspectMode, setVideoAspectMode] = useState<VideoAspectMode>('Fit');
  const [videoTouchLocked, setVideoTouchLocked] = useState(false);
  const [audioOnlyMode, setAudioOnlyMode] = useState(false);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [isPip, setIsPip] = useState(false);
  const [queueDragIdx, setQueueDragIdx] = useState<number | null>(null);
  const miniSwipeStartX = useRef<number | null>(null);
  const artSwipeStartX = useRef<number | null>(null);
  const queueSwipeStartX = useRef<Record<string, number>>({});
  const [playbackError, setPlaybackError] = useState<string | null>(null);
  const [lastPreviewRetry, setLastPreviewRetry] = useState<(() => void) | null>(null);

  // Settings
  const [autoUpload, setAutoUpload] = useState(true);
  const [cloudConnected, setCloudConnected] = useState(true);
  const [retention, setRetention] = useState<LocalRetentionPolicy>('KEEP_LOCAL');
  const [cacheLimitMb, setCacheLimitMb] = useState(500);
  const [cacheUsedMb, setCacheUsedMb] = useState(142);
  const [artLyricsCacheMb, setArtLyricsCacheMb] = useState(28);
  const [stagingTempMb, setStagingTempMb] = useState(14);
  const [askBeforeDownload, setAskBeforeDownload] = useState(false);
  const [autoUpdateEnginesOnWifi, setAutoUpdateEnginesOnWifi] = useState(true);
  const [engineComponents, setEngineComponents] = useState<EngineComponentRow[]>(DEFAULT_ENGINE_COMPONENTS);
  const [wifiOnly, setWifiOnly] = useState(false);
  const [maxConcurrent, setMaxConcurrent] = useState(3);
  const [defaultPresetId, setDefaultPresetId] = useState('audio_mp3_320');
  const [sponsorBlockEnabled, setSponsorBlockEnabled] = useState(true);
  const [embedLyricsEnabled, setEmbedLyricsEnabled] = useState(true);
  const [autoSplitEnabled, setAutoSplitEnabled] = useState(true);
  const [encryptCloudDefault, setEncryptCloudDefault] = useState(false);
  const [encryptPassphrase, setEncryptPassphrase] = useState('');
  const [updateMsg, setUpdateMsg] = useState<string | null>(null);
  const [updatePhase, setUpdatePhase] = useState<
    | 'idle'
    | 'checking'
    | 'available'
    | 'downloading'
    | 'verifying'
    | 'permission'
    | 'ready'
    | 'installed'
    | 'error'
    | 'download_error'
  >('idle');
  const [updateErrorMsg, setUpdateErrorMsg] = useState<string | null>(null);
  const [showUpdateNotification, setShowUpdateNotification] = useState(false);
  const [showMandatoryUpdateDialog, setShowMandatoryUpdateDialog] = useState(false);
  const [updateProgress, setUpdateProgress] = useState(0);
  const [toast, setToast] = useState<string | null>(null);

  const isDark = themePref !== 'LIGHT';

  useEffect(() => {
    try {
      window.localStorage.setItem(HISTORY_STORAGE_KEY, JSON.stringify(jobs.slice(0, 40)));
    } catch {
      // ignore quota errors
    }
  }, [jobs]);

  const showToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast((cur) => (cur === msg ? null : cur)), 2600);
  };

  const extractTelegramHandle = (raw: string): string | null => {
    const t = raw.trim();
    if (t.startsWith('@') && !t.includes(' ')) {
      return t.slice(1).trim().length >= 3 ? t.slice(1).trim() : null;
    }
    const m = t.match(/^(?:https?:\/\/)?(?:www\.)?(?:t\.me|telegram\.me)\/(?:s\/)?([A-Za-z0-9_]{3,})/i);
    if (!m) return null;
    const h = m[1];
    if (/^(c|joinchat)$/i.test(h)) return null;
    return h;
  };

  const extractWebMediaUrl = (raw: string): string | null => {
    const t = raw.trim();
    if (!t) return null;
    const full = t.match(/https?:\/\/[^\s<>'"]+/i);
    if (full) return full[0].replace(/[.,)\];]+$/, '');
    const shortMatch = t.match(
      /(?:^|\s)((?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be|open\.spotify\.com|soundcloud\.com|instagram\.com|tiktok\.com)\/[^\s<>'"]+)/i
    );
    return shortMatch ? `https://${shortMatch[1].replace(/[.,)\];]+$/, '')}` : null;
  };

  // Simulated real-time Telegram channel search status (supports t.me/ channel links!)
  useEffect(() => {
    const trimmed = query.trim();
    const tgHandle = extractTelegramHandle(trimmed);
    const webUrl = extractWebMediaUrl(trimmed);
    setSelectedTgIds([]);
    setSelectedYtIds([]);
    setSelectedSearchCatalogIds([]);
    setOpenSearchMenuKey(null);
    if (!trimmed || (webUrl && !tgHandle)) {
      setIsSearching(false);
      setTgSearchError(null);
      setPublicChannelsScanned(0);
      return;
    }
    setIsSearching(true);
    setTgSearchError(null);
    setTgVisibleCount(4);
    const timer = window.setTimeout(() => {
      setIsSearching(false);
      if (simulateTgError) {
        setTgSearchError('Telegram rate limit reached (FLOOD_WAIT). Tap Retry.');
        setPublicChannelsScanned(0);
      } else {
        setPublicChannelsScanned(tgHandle ? 14 : trimmed.length >= 2 ? 11 : 0);
      }
    }, 260);
    return () => window.clearTimeout(timer);
  }, [query, simulateTgError]);

  // Dual-lane real-time parallel transfer engine (~180ms ticks for smooth progress bars + live MB/s)
  useEffect(() => {
    const hasWork = jobs.some(
      (j) => j.status === 'QUEUED' || j.status === 'RUNNING' || j.status === 'VERIFYING'
    );
    if (!hasWork) return;
    const timer = window.setInterval(() => {
      setJobs((prev) => {
        const queuedUploadsToAdd: DownloadJob[] = [];
        let activeDl = prev.filter(
          (j) => j.source !== 'TELEGRAM_UPLOAD' && (j.status === 'RUNNING' || j.status === 'VERIFYING')
        ).length;
        let activeUl = prev.filter(
          (j) => j.source === 'TELEGRAM_UPLOAD' && (j.status === 'RUNNING' || j.status === 'VERIFYING')
        ).length;

        const nextJobs = prev.map((job) => {
          const isUpload = job.source === 'TELEGRAM_UPLOAD';

          if (job.status === 'QUEUED') {
            if (!isUpload && activeDl < 3) {
              activeDl += 1;
              return {
                ...job,
                status: 'RUNNING' as const,
                phase: (job.artistName ? 'MATCHING' : 'CONNECTING') as TransferPhase,
                progress: Math.max(job.progress, 2),
                statusLine: job.artistName ? 'Matching best audio source…' : 'Connecting…',
              };
            }
            if (isUpload && activeUl < 3) {
              activeUl += 1;
              return {
                ...job,
                status: 'RUNNING' as const,
                phase: 'CONNECTING' as TransferPhase,
                progress: Math.max(job.progress, 3),
                statusLine: 'Connecting to TeleTube Cloud…',
              };
            }
            return job;
          }

          if (job.status === 'RUNNING') {
            // Brief smart-match phase for catalog downloads
            if (job.phase === 'MATCHING' && job.progress < 10) {
              return {
                ...job,
                progress: job.progress + 5,
                statusLine: 'Matched official audio · starting download…',
              };
            }
            const baseStep = isUpload ? 14 + Math.random() * 10 : 6.5 + Math.random() * 7;
            const next = Math.min(100, job.progress + baseStep);
            const downloaded = Math.round((job.sizeBytes * next) / 100);
            const speedBps = isUpload
              ? Math.round(7_200_000 + Math.random() * 5_200_000)
              : Math.round(4_200_000 + Math.random() * 5_400_000);
            const remaining = Math.max(0, job.sizeBytes - downloaded);
            const eta = speedBps > 0 ? Math.ceil(remaining / speedBps) : 0;

            if (next >= 100) {
              return {
                ...job,
                progress: 100,
                bytesDownloaded: job.sizeBytes,
                bytesPerSec: 0,
                etaSeconds: 0,
                status: 'VERIFYING' as const,
                phase: (isUpload ? 'VERIFYING' : 'COPYING') as TransferPhase,
                statusLine: isUpload
                  ? 'Confirming with TeleTube Cloud…'
                  : 'Saving to Downloads/TeleTube…',
              };
            }
            return {
              ...job,
              phase: 'TRANSFERRING' as TransferPhase,
              progress: next,
              bytesDownloaded: downloaded,
              bytesPerSec: speedBps,
              etaSeconds: eta,
              statusLine: isUpload
                ? `Uploading to TeleTube Cloud · ${Math.round(next)}%`
                : `Downloading · ${Math.round(next)}%`,
            };
          }

          if (job.status === 'VERIFYING') {
            if (isUpload) {
              const postUrl = `https://t.me/c/2194830192/${50 + Math.floor(Math.random() * 200)}`;
              setItems((cur) =>
                cur.map((it) =>
                  it.id === job.linkedItemId
                    ? {
                        ...it,
                        inSavedMessages: true,
                        cloudChannelTitle: 'TeleTube Cloud',
                        telegramPostUrl: postUrl,
                        isCloudOnly: retention === 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD',
                      }
                    : it
                )
              );
              setCloudLastSyncAt(Date.now());
              showToast(`Uploaded to TeleTube Cloud`);
              return {
                ...job,
                status: 'COMPLETED' as const,
                phase: 'DONE' as TransferPhase,
                progress: 100,
                bytesDownloaded: job.sizeBytes,
                bytesPerSec: 0,
                etaSeconds: 0,
                cloudChannelTitle: 'TeleTube Cloud',
                telegramPostUrl: postUrl,
                completedAt: Date.now(),
                statusLine:
                  retention === 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD'
                    ? 'Verified in TeleTube Cloud · local copy deleted'
                    : 'Verified & synced to TeleTube Cloud',
              };
            }

            const fileName = `${job.title}.${job.extension}`;
            const safeSub = job.subfolderName ? sanitizeRelativeSubpath(job.subfolderName) : '';
            const displayPath = safeSub
              ? `Downloads/TeleTube/${safeSub}/${fileName}`
              : `Downloads/TeleTube/${fileName}`;
            const contentUri = `content://media/external/downloads/${1050 + Math.floor(Math.random() * 800)}`;
            const newItemId = job.linkedItemId || `file_${Date.now()}_${Math.floor(Math.random() * 1000)}`;
            const newItem: LibraryFileItem = {
              id: newItemId,
              name: fileName,
              extension: job.extension,
              sizeBytes: job.sizeBytes,
              durationSeconds: 218,
              thumbnail: job.thumbnail,
              folderId: job.targetFolderId,
              inSavedMessages: false,
              albumName: job.albumName,
              displayPath,
              addedAt: Date.now(),
            };
            setItems((cur) => (cur.some((i) => i.displayPath === displayPath) ? cur : [newItem, ...cur]));
            if (job.targetPlaylistId) {
              setPlaylists((pls) =>
                pls.map((pl) =>
                  pl.id === job.targetPlaylistId && !pl.trackIds.includes(newItem.id)
                    ? { ...pl, trackIds: [...pl.trackIds, newItem.id] }
                    : pl
                )
              );
            }

            if (autoUpload) {
              queuedUploadsToAdd.push({
                id: `ul_${Date.now()}_${Math.floor(Math.random() * 10000)}`,
                source: 'TELEGRAM_UPLOAD',
                title: job.title,
                isVideo: job.isVideo,
                extension: job.extension,
                sizeBytes: job.sizeBytes,
                bytesDownloaded: 0,
                bytesPerSec: 0,
                etaSeconds: 2,
                progress: 0,
                status: 'QUEUED',
                phase: 'QUEUED',
                statusLine: 'Queued for TeleTube Cloud',
                displayPath,
                thumbnail: job.thumbnail,
                targetFolderId: job.targetFolderId,
                targetPlaylistId: null,
                subfolderName: job.subfolderName,
                albumName: job.albumName,
                artistName: job.artistName,
                releaseYear: job.releaseYear,
                linkedItemId: newItemId,
              });
            } else {
              showToast(`Saved ${fileName}`);
            }

            return {
              ...job,
              status: 'COMPLETED' as const,
              phase: 'DONE' as TransferPhase,
              progress: 100,
              bytesDownloaded: job.sizeBytes,
              bytesPerSec: 0,
              etaSeconds: 0,
              displayPath,
              contentUri,
              completedAt: Date.now(),
              linkedItemId: newItemId,
              statusLine: autoUpload ? 'Saved locally · uploading to Cloud' : `Saved to ${displayPath}`,
            };
          }
          return job;
        });

        return queuedUploadsToAdd.length > 0 ? [...queuedUploadsToAdd, ...nextJobs] : nextJobs;
      });
    }, 180);
    return () => window.clearInterval(timer);
  }, [jobs, autoUpload, retention]);

  // Interactive in-app APK updater flow
  useEffect(() => {
    if (updatePhase === 'downloading') {
      const timer = window.setInterval(() => {
        setUpdateProgress((p) => {
          const next = Math.min(100, p + 14);
          if (next >= 100) {
            setUpdatePhase('verifying');
          }
          return next;
        });
      }, 240);
      return () => window.clearInterval(timer);
    }
    if (updatePhase === 'verifying') {
      const timer = window.setTimeout(() => {
        setUpdatePhase('permission');
      }, 900);
      return () => window.clearTimeout(timer);
    }
  }, [updatePhase]);

  // Player ticker
  useEffect(() => {
    if (!isPlaying || !currentItem) return;
    const timer = window.setInterval(() => {
      setProgressSec((p) => {
        const dur = currentItem.durationSeconds || 210;
        if (p + speed >= dur) {
          if (repeatMode === 'one') return 0;
          const idx = queue.findIndex((i) => i.id === currentItem.id);
          if (repeatMode === 'all' || (idx >= 0 && idx < queue.length - 1)) {
            const nextIdx = shuffle
              ? Math.floor(Math.random() * queue.length)
              : (idx + 1) % queue.length;
            setCurrentItem(queue[nextIdx]);
            return 0;
          }
          setIsPlaying(false);
          return dur;
        }
        return p + speed;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [isPlaying, currentItem, speed, repeatMode, shuffle, queue]);

  const effectiveSearchKeyword = useMemo(() => {
    const tgHandle = extractTelegramHandle(query);
    if (tgHandle) return tgHandle.replace(/_/g, ' ');
    return query.trim();
  }, [query]);

  const detectedWebUrl = useMemo(() => {
    const trimmed = query.trim();
    if (extractTelegramHandle(trimmed)) return null;
    return extractWebMediaUrl(trimmed);
  }, [query]);

  const isNonTelegramUrl = Boolean(detectedWebUrl);

  const savedMatches = useMemo(() => {
    const q = effectiveSearchKeyword.toLowerCase();
    if (!q || isNonTelegramUrl) return [];
    return items.filter((i) => i.name.toLowerCase().includes(q));
  }, [items, effectiveSearchKeyword, isNonTelegramUrl]);

  const tgAllMatches = useMemo(() => {
    const rawTrimmed = query.trim();
    const tgHandle = extractTelegramHandle(rawTrimmed);
    const q = (tgHandle || effectiveSearchKeyword).toLowerCase();
    if (!q || isNonTelegramUrl || tgSearchError) return [];
    const tokens = q.split(/[\s_]+/).filter((t) => t.length >= 3);
    const filtered = SAMPLE_TELEGRAM_RESULTS.filter(
      (t) =>
        t.title.toLowerCase().includes(q) ||
        t.chatTitle.toLowerCase().includes(q) ||
        tokens.some((tok) => t.chatTitle.toLowerCase().includes(tok) || t.title.toLowerCase().includes(tok))
    );
    return filtered.length > 0 ? filtered : SAMPLE_TELEGRAM_RESULTS;
  }, [query, effectiveSearchKeyword, isNonTelegramUrl, tgSearchError]);

  const tgMatches = useMemo(
    () => tgAllMatches.slice(0, tgVisibleCount),
    [tgAllMatches, tgVisibleCount]
  );
  const tgHasMore = tgVisibleCount < tgAllMatches.length;

  const webMatches = useMemo(() => {
    if (detectedWebUrl) {
      const list = buildYoutubeSearchResults(detectedWebUrl);
      return [{ ...list[0], id: `url_${detectedWebUrl.length}_${detectedWebUrl.slice(-8)}`, url: detectedWebUrl }];
    }
    const q = effectiveSearchKeyword;
    if (!q) return [];
    return buildYoutubeSearchResults(q);
  }, [detectedWebUrl, effectiveSearchKeyword]);

  const torrentMatches = useMemo(() => {
    const trimmed = query.trim();
    if (!trimmed) return [];
    if (/^magnet:\?/i.test(trimmed)) {
      return [buildTorrentFromMagnet(trimmed)];
    }
    if (isNonTelegramUrl) return [];
    return searchSampleTorrents(effectiveSearchKeyword);
  }, [query, effectiveSearchKeyword, isNonTelegramUrl]);

  const catalogMatches = useMemo(() => {
    const q = effectiveSearchKeyword;
    if (!q || isNonTelegramUrl || /^magnet:\?/i.test(query.trim())) return { artists: [], albums: [], tracks: [] };
    return searchSampleCatalog(q);
  }, [effectiveSearchKeyword, isNonTelegramUrl, query]);

  type RankedEntry =
    | { kind: 'ARTIST'; key: string; score: number; isVideo: boolean; isAudio: boolean; extensions: string[]; item: CatalogArtist }
    | { kind: 'ALBUM'; key: string; score: number; isVideo: boolean; isAudio: boolean; extensions: string[]; item: CatalogRelease }
    | { kind: 'CATALOG_TRACK'; key: string; score: number; isVideo: boolean; isAudio: boolean; extensions: string[]; item: CatalogTrack }
    | { kind: 'TORRENT'; key: string; score: number; isVideo: boolean; isAudio: boolean; extensions: string[]; item: TorrentSearchResult }
    | { kind: 'LIBRARY'; key: string; score: number; isVideo: boolean; isAudio: boolean; extensions: string[]; item: LibraryFileItem }
    | { kind: 'TELEGRAM'; key: string; score: number; isVideo: boolean; isAudio: boolean; extensions: string[]; item: TelegramSearchItem }
    | { kind: 'YOUTUBE'; key: string; score: number; isVideo: boolean; isAudio: boolean; extensions: string[]; item: SearchResultItem };

  const rankedEntries = useMemo<RankedEntry[]>(() => {
    const q = effectiveSearchKeyword.toLowerCase();
    if (!q) return [];
    const tokens = q.split(/\s+/).filter(Boolean);
    const scoreText = (title: string, extra = '', boost = 0) => {
      const t = title.toLowerCase();
      const e = extra.toLowerCase();
      let s = boost;
      if (t === q) s += 120;
      else if (t.startsWith(q)) s += 85;
      else if (t.includes(q)) s += 65;
      for (const tok of tokens) {
        if (t.includes(tok)) s += 20;
        else if (e.includes(tok)) s += 8;
      }
      return s;
    };
    const list: RankedEntry[] = [
      ...catalogMatches.artists.map((item) => ({
        kind: 'ARTIST' as const,
        key: `art_${item.id}`,
        score: scoreText(item.name, '', 26),
        isVideo: false,
        isAudio: true,
        extensions: ['mp3', 'flac', 'm4a'],
        item,
      })),
      ...catalogMatches.albums.map((item) => ({
        kind: 'ALBUM' as const,
        key: `alb_${item.id}`,
        score: scoreText(item.title, item.artistName, 22),
        isVideo: false,
        isAudio: true,
        extensions: ['mp3', 'flac', 'm4a'],
        item,
      })),
      ...catalogMatches.tracks.map((item) => ({
        kind: 'CATALOG_TRACK' as const,
        key: `ctr_${item.id}`,
        score: scoreText(item.title, `${item.artist} ${item.albumTitle}`, 20),
        isVideo: false,
        isAudio: true,
        extensions: ['mp3', 'flac', 'm4a'],
        item,
      })),
      ...torrentMatches.map((item) => ({
        kind: 'TORRENT' as const,
        key: `tor_${item.id}`,
        score: scoreText(item.title, item.category, 14) + Math.min(20, Math.floor(item.seeders / 3)),
        isVideo: item.files.some((f) => f.isVideo),
        isAudio: item.files.some((f) => f.isAudio),
        extensions: Array.from(new Set(item.files.map((f) => f.extension.toLowerCase()))),
        item,
      })),
      ...savedMatches.map((item) => ({
        kind: 'LIBRARY' as const,
        key: `lib_${item.id}`,
        score: scoreText(item.name.replace(/\.[^.]+$/, ''), item.albumName || item.sourceLabel || '', 18),
        isVideo: item.extension === 'mp4',
        isAudio: item.extension !== 'mp4',
        extensions: [item.extension.toLowerCase()],
        item,
      })),
      ...tgMatches.map((item) => ({
        kind: 'TELEGRAM' as const,
        key: `tg_${item.id}`,
        score: scoreText(item.title, item.chatTitle, item.isSavedMessages ? 12 : 4),
        isVideo: item.isVideo,
        isAudio: !item.isVideo,
        extensions: [item.extension.toLowerCase()],
        item,
      })),
      ...webMatches.map((item) => ({
        kind: 'YOUTUBE' as const,
        key: `yt_${item.id}`,
        score: scoreText(item.title, item.channel, 6),
        isVideo: true,
        isAudio: true,
        extensions: ['mp3', 'm4a', 'flac', 'mp4'],
        item,
      })),
    ];
    return list.sort((a, b) => b.score - a.score);
  }, [effectiveSearchKeyword, catalogMatches, torrentMatches, savedMatches, tgMatches, webMatches]);

  const showCatalogCarousels =
    searchFilter === 'ALL' &&
    searchFormatFilter === 'ALL' &&
    (catalogMatches.artists.length > 0 || catalogMatches.albums.length > 0);

  const filteredRankedEntries = useMemo(() => {
    const bySource = (() => {
      switch (searchFilter) {
        case 'TOP_MATCH':
          return rankedEntries.slice(0, 6);
        case 'ARTISTS':
          return rankedEntries.filter((e) => e.kind === 'ARTIST');
        case 'ALBUMS':
          return rankedEntries.filter((e) => e.kind === 'ALBUM');
        case 'TRACKS':
          return rankedEntries.filter((e) => e.kind === 'CATALOG_TRACK');
        case 'AUDIO':
          return rankedEntries.filter((e) => e.isAudio);
        case 'VIDEO':
          return rankedEntries.filter((e) => e.isVideo);
        case 'TELEGRAM':
          return rankedEntries.filter((e) => e.kind === 'TELEGRAM');
        case 'YOUTUBE':
          return rankedEntries.filter((e) => e.kind === 'YOUTUBE');
        case 'TORRENTS':
          return rankedEntries.filter((e) => e.kind === 'TORRENT');
        case 'LIBRARY':
          return rankedEntries.filter((e) => e.kind === 'LIBRARY');
        default:
          return showCatalogCarousels
            ? rankedEntries.filter((e) => e.kind !== 'ARTIST' && e.kind !== 'ALBUM')
            : rankedEntries;
      }
    })();

    return bySource.filter((e) => {
      switch (searchFormatFilter) {
        case 'ALL':
          return true;
        case 'AUDIO':
          return e.isAudio;
        case 'VIDEO':
          return e.isVideo;
        case 'MP3':
          return e.extensions.includes('mp3');
        case 'M4A':
          return e.extensions.includes('m4a');
        case 'FLAC':
          return e.extensions.includes('flac');
        case 'MP4':
          return e.extensions.includes('mp4');
        case 'MKV':
          return e.extensions.includes('mkv');
        default:
          return true;
      }
    });
  }, [rankedEntries, searchFilter, searchFormatFilter, showCatalogCarousels]);

  const activeAccount = accounts.find((a) => a.id === activeAccountId) || accounts[0];
  const activeJobs = jobs.filter(
    (j) => j.status === 'RUNNING' || j.status === 'QUEUED' || j.status === 'VERIFYING'
  );
  const pausedJobs = jobs.filter((j) => j.status === 'PAUSED');
  const failedJobs = jobs.filter((j) => j.status === 'FAILED');
  const historyJobs = jobs.filter(
    (j) => j.status === 'COMPLETED' || j.status === 'FAILED' || j.status === 'CANCELLED'
  );
  const activeCount = activeJobs.length;

  const transferTelemetry = useMemo(() => {
    const runningDownloads = activeJobs.filter((j) => j.source !== 'TELEGRAM_UPLOAD' && j.status === 'RUNNING');
    const runningUploads = activeJobs.filter((j) => j.source === 'TELEGRAM_UPLOAD' && j.status === 'RUNNING');
    const downloadBytesPerSec = runningDownloads.reduce((s, j) => s + (j.bytesPerSec || 0), 0);
    const uploadBytesPerSec = runningUploads.reduce((s, j) => s + (j.bytesPerSec || 0), 0);
    return {
      activeDownloadCount: runningDownloads.length,
      activeUploadCount: runningUploads.length,
      downloadBytesPerSec,
      uploadBytesPerSec,
      autoBoostActive: runningDownloads.length > 0 || runningUploads.length > 0,
    };
  }, [activeJobs]);

  const breadcrumbs = useMemo(() => {
    const trail: MediaFolder[] = [];
    let cur = folders.find((f) => f.id === currentFolderId);
    const seen = new Set<string>();
    while (cur && !seen.has(cur.id)) {
      seen.add(cur.id);
      trail.push(cur);
      cur = folders.find((f) => f.id === cur?.parentId);
    }
    return trail.reverse();
  }, [currentFolderId, folders]);

  const activeFolder = folders.find((f) => f.id === currentFolderId);
  const activeSortMode: FolderSortMode = activeFolder?.sortMode || rootSortMode;

  const currentFolderItems = useMemo(() => {
    const q = libraryFilter.trim().toLowerCase();
    const order = activeFolder?.manualOrder || rootOrder;
    const raw = items.filter((i) => {
      if (i.folderId !== currentFolderId) return false;
      if (q && !i.name.toLowerCase().includes(q)) return false;
      const isVid = i.extension === 'mp4';
      switch (libraryMediaFilter) {
        case 'AUDIO':
          return !isVid;
        case 'VIDEO':
          return isVid;
        case 'CLOUD':
          return i.inSavedMessages || Boolean(i.isCloudOnly);
        case 'LOCAL':
          return !i.isCloudOnly;
        default:
          return true;
      }
    });
    if (activeSortMode === 'NEWEST') return [...raw].sort((a, b) => (b.addedAt || 0) - (a.addedAt || 0));
    if (activeSortMode === 'NAME') return [...raw].sort((a, b) => a.name.localeCompare(b.name));
    if (activeSortMode === 'SIZE') return [...raw].sort((a, b) => b.sizeBytes - a.sizeBytes);
    if (activeSortMode === 'FORMAT') {
      return [...raw].sort(
        (a, b) => a.extension.localeCompare(b.extension) || a.name.localeCompare(b.name)
      );
    }
    return [...raw].sort((a, b) => {
      const ia = order.indexOf(a.id);
      const ib = order.indexOf(b.id);
      return (ia === -1 ? 999 : ia) - (ib === -1 ? 999 : ib);
    });
  }, [items, currentFolderId, libraryFilter, libraryMediaFilter, activeFolder, rootOrder, activeSortMode]);

  const childFolders = useMemo(() => {
    const q = libraryFilter.trim().toLowerCase();
    return folders.filter(
      (f) => f.parentId === currentFolderId && (!q || f.name.toLowerCase().includes(q))
    );
  }, [folders, currentFolderId, libraryFilter]);

  const formatOptions: FormatOption[] = previewTarget
    ? buildFormatOptions(previewTarget.durationSeconds)
    : [];

  const smartPlaylistItems = useMemo(() => {
    switch (selectedSmartPlaylist) {
      case 'recent':
        return [...items].sort((a, b) => (b.lastPlayedAt || b.addedAt || 0) - (a.lastPlayedAt || a.addedAt || 0));
      case 'most_played':
        return [...items].sort((a, b) => (b.playCount || 0) - (a.playCount || 0));
      case 'lossless':
        return items.filter((i) => i.extension === 'flac' || i.extension === 'opus');
      case 'cloud_only':
        return items.filter((i) => i.isCloudOnly || i.inSavedMessages);
      case 'encrypted':
        return items.filter((i) => Boolean(i.isEncrypted));
      default:
        return items;
    }
  }, [items, selectedSmartPlaylist]);

  const storageAnalytics = useMemo(() => {
    const localDownloadsBytes = items
      .filter((i) => !i.isCloudOnly)
      .reduce((sum, i) => sum + i.sizeBytes, 0);
    const cloudTotalBytes = items
      .filter((i) => i.inSavedMessages || i.isCloudOnly)
      .reduce((sum, i) => sum + i.sizeBytes, 0);
    const encryptedCloudBytes = items
      .filter((i) => i.isEncrypted)
      .reduce((sum, i) => sum + i.sizeBytes, 0);
    const splitItemsCount = items.filter((i) => (i.splitPartCount || 0) > 1).length;
    const totalPlays = items.reduce((sum, i) => sum + (i.playCount || 0), 0);
    const totalListenSec = items.reduce(
      (sum, i) => sum + (i.playCount || 0) * Math.min(i.durationSeconds || 180, 240),
      0
    );
    const topTracks = [...items]
      .sort((a, b) => (b.playCount || 0) - (a.playCount || 0))
      .slice(0, 4);
    return {
      localDownloadsBytes,
      cloudTotalBytes,
      encryptedCloudBytes,
      splitItemsCount,
      totalPlays,
      totalListenSec,
      topTracks,
      totalCacheMb: cacheUsedMb + artLyricsCacheMb + stagingTempMb,
    };
  }, [items, cacheUsedMb, artLyricsCacheMb, stagingTempMb]);

  // Keep Downloads tab genuinely synced with real Library & Cloud files only
  useEffect(() => {
    setJobs((prev) => {
      let changed = false;
      const next: DownloadJob[] = [];
      for (const job of prev) {
        if (job.status !== 'COMPLETED' || !job.linkedItemId) {
          next.push(job);
          continue;
        }
        const match = items.find((it) => it.id === job.linkedItemId);
        if (!match) {
          changed = true;
          continue;
        }
        const syncLabel =
          match.inSavedMessages && !match.isCloudOnly
            ? 'Synced · Device + Cloud'
            : match.isCloudOnly
            ? 'Cloud Only'
            : 'Device Only';
        if (job.statusLine !== syncLabel) {
          changed = true;
          next.push({ ...job, statusLine: syncLabel });
        } else {
          next.push(job);
        }
      }
      return changed ? next : prev;
    });
  }, [items]);

  const handleSmartEngineRepair = () => {
    if (engineUpdating) return;
    setEngineUpdating(true);
    setUpdateMsg('Checking & repairing yt-dlp, FFmpeg & aria2c…');
    setEngineComponents((prev) =>
      prev.map((c) => (c.id === 'ytdlp' ? { ...c, status: 'Checking…' } : c))
    );
    window.setTimeout(() => {
      setEngineComponents((prev) =>
        prev.map((c) => (c.id === 'ytdlp' ? { ...c, status: 'Updating…' } : c))
      );
      window.setTimeout(() => {
        setEngineComponents((prev) =>
          prev.map((c) =>
            c.id === 'ytdlp' ? { ...c, status: 'Updated', version: '0.18.1 runtime (latest)' } : c
          )
        );
        setEngineUpdating(false);
        setUpdateMsg('All extraction & media engines verified up to date.');
        showToast('Engines updated & verified');
      }, 650);
    }, 450);
  };

  const triggerCloudSync = (silent = false) => {
    if (isCloudSyncing) return;
    setIsCloudSyncing(true);
    window.setTimeout(() => {
      let nextItems = items;
      let pulledExternal = false;
      if (!externalCloudSynced) {
        const extItem: LibraryFileItem = {
          id: 'tg_ext_channel_01',
          name: 'Night Drive (Uploaded via Telegram).mp3',
          extension: 'mp3',
          sizeBytes: 6_420_000,
          durationSeconds: 214,
          thumbnail: INITIAL_ITEMS[0]?.thumbnail,
          folderId: null,
          inSavedMessages: true,
          isCloudOnly: true,
          sourceLabel: 'TeleTube Cloud',
          cloudChannelTitle: 'TeleTube Cloud',
          displayPath: 'TeleTube Cloud',
          telegramPostUrl: 'https://t.me/c/2194830192/299',
          addedAt: Date.now(),
        };
        if (!items.some((i) => i.id === extItem.id)) {
          nextItems = [extItem, ...items];
          setItems(nextItems);
          pulledExternal = true;
        }
        setExternalCloudSynced(true);
      }
      setIsCloudSyncing(false);
      setCloudLastSyncAt(Date.now());
      if (!silent) {
        const devOnly = nextItems.filter((i) => !i.isCloudOnly && !i.inSavedMessages).length;
        const cldCount = nextItems.filter((i) => i.inSavedMessages || i.isCloudOnly).length;
        showToast(
          pulledExternal
            ? `Synced · 1 new Telegram Cloud upload found`
            : `Synced · ${devOnly} device · ${cldCount} cloud`
        );
      }
    }, 450);
  };

  useEffect(() => {
    if (activeTab === 'library') {
      triggerCloudSync(true);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeTab]);

  const handleLocalFilePicked = (file: File | undefined, uploadToCloud: boolean) => {
    if (!file) return;
    const rawExt = file.name.split('.').pop()?.toLowerCase() || 'mp3';
    const ext: LibraryFileItem['extension'] =
      rawExt === 'mp4' || rawExt === 'm4a' || rawExt === 'flac' || rawExt === 'opus'
        ? rawExt
        : 'mp3';
    const newId = `local_${Date.now()}`;
    const newItem: LibraryFileItem = {
      id: newId,
      name: file.name,
      extension: ext,
      sizeBytes: file.size || 4_200_000,
      durationSeconds: 198,
      thumbnail: INITIAL_ITEMS[0]?.thumbnail,
      folderId: currentFolderId,
      inSavedMessages: false,
      isCloudOnly: false,
      displayPath: `Downloads/TeleTube/${file.name}`,
      addedAt: Date.now(),
    };
    setItems((prev) => [newItem, ...prev]);
    if (uploadToCloud) {
      const uploadJob: DownloadJob = {
        id: `up_${Date.now()}`,
        source: 'TELEGRAM_UPLOAD',
        title: file.name.replace(/\.[^.]+$/, ''),
        isVideo: ext === 'mp4',
        extension: ext,
        sizeBytes: newItem.sizeBytes,
        bytesDownloaded: 0,
        bytesPerSec: 0,
        etaSeconds: 0,
        progress: 4,
        status: 'QUEUED',
        phase: 'CONNECTING',
        statusLine: 'Queued for TeleTube Cloud…',
        displayPath: newItem.displayPath,
        cloudChannelTitle: 'TeleTube Cloud',
        targetFolderId: currentFolderId,
        targetPlaylistId: null,
        linkedItemId: newId,
      };
      setJobs((prev) => [uploadJob, ...prev]);
      showToast(`Added ${file.name} & queued for Telegram Cloud`);
    } else {
      showToast(`Added ${file.name} to Library`);
    }
  };

  const handleLocalFolderPicked = (fileList: FileList | null) => {
    if (!fileList || fileList.length === 0) return;
    const supportedExts = new Set(['mp3', 'm4a', 'flac', 'opus', 'ogg', 'wav', 'mp4', 'mkv', 'webm']);
    const filesArr = Array.from(fileList).filter((f) => {
      const ext = f.name.split('.').pop()?.toLowerCase() || '';
      return supportedExts.has(ext) || f.type.startsWith('audio/') || f.type.startsWith('video/');
    });
    if (filesArr.length === 0) {
      showToast('No supported audio or video files found in that folder');
      return;
    }

    const updatedFolders = [...folders];
    const ensureFolder = (name: string, parentId: string | null): string => {
      const clean = sanitizeFolderName(name);
      const existing = updatedFolders.find(
        (f) => f.parentId === parentId && f.name.toLowerCase() === clean.toLowerCase()
      );
      if (existing) return existing.id;
      const id = `fld_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      updatedFolders.push({
        id,
        name: clean,
        parentId,
        sortMode: 'MANUAL',
        manualOrder: [],
      });
      return id;
    };

    let rootLabel = 'Imported Folder';
    const importedItems: LibraryFileItem[] = [];
    filesArr.forEach((f, idx) => {
      const rel = (f as File & { webkitRelativePath?: string }).webkitRelativePath || f.name;
      const parts = rel.split('/').filter(Boolean);
      const dirParts = parts.length > 1 ? parts.slice(0, -1) : ['Imported Folder'];
      if (idx === 0) rootLabel = sanitizeFolderName(dirParts[0] || 'Imported Folder');

      let targetFolderId = currentFolderId;
      dirParts.forEach((seg) => {
        targetFolderId = ensureFolder(seg, targetFolderId);
      });

      const rawExt = f.name.split('.').pop()?.toLowerCase() || 'mp3';
      const ext: LibraryFileItem['extension'] =
        rawExt === 'mp4' || rawExt === 'm4a' || rawExt === 'flac' || rawExt === 'opus'
          ? rawExt
          : 'mp3';

      importedItems.push({
        id: `local_${Date.now()}_${idx}`,
        name: f.name,
        extension: ext,
        sizeBytes: f.size || 3_800_000,
        durationSeconds: 205,
        thumbnail: INITIAL_ITEMS[0]?.thumbnail,
        folderId: targetFolderId,
        albumName: dirParts[dirParts.length - 1],
        inSavedMessages: false,
        isCloudOnly: false,
        displayPath: `Downloads/TeleTube/${rel}`,
        addedAt: Date.now() + idx,
      });
    });

    setFolders(updatedFolders);
    setItems((prev) => [...importedItems, ...prev]);
    showToast(`Imported ${importedItems.length} file${importedItems.length === 1 ? '' : 's'} into "${rootLabel}"`);
  };

  const toggleSelectItem = (itemId: string) => {
    setSelectionMode(true);
    setSelectedItemIds((prev) =>
      prev.includes(itemId) ? prev.filter((id) => id !== itemId) : [...prev, itemId]
    );
  };

  const openLibraryFolderDialog = (folderId: string | null) => {
    const f = folderId ? folders.find((x) => x.id === folderId) : null;
    const pathTrail = (() => {
      const chain: string[] = [];
      let cur = folderId;
      const seen = new Set<string>();
      while (cur && !seen.has(cur)) {
        seen.add(cur);
        const found = folders.find((x) => x.id === cur);
        if (!found) break;
        chain.unshift(found.name);
        cur = found.parentId;
      }
      return chain.length ? `Downloads/TeleTube/${chain.join('/')}` : 'Downloads/TeleTube';
    })();
    const count = items.filter((i) => i.folderId === folderId).length;
    setOpenFolderModal({
      name: f?.name || 'Downloads Root',
      path: pathTrail,
      itemCount: count,
    });
  };

  const renderSourceDotBadge = (item: LibraryFileItem) => {
    const isSynced = !item.isCloudOnly && item.inSavedMessages;
    const isCloud = Boolean(item.isCloudOnly && item.inSavedMessages);
    const label = isSynced ? 'Synced' : isCloud ? 'Cloud' : 'Device';
    const dotClass = isSynced
      ? 'bg-[#1DB954]'
      : isCloud
      ? 'bg-[#2AABEE]'
      : isDark
      ? 'bg-[#787886]'
      : 'bg-[#8E8E99]';
    const textClass = isSynced
      ? 'text-[#1DB954]'
      : isCloud
      ? 'text-[#2AABEE]'
      : mutedText;
    return (
      <span className={`inline-flex shrink-0 items-center gap-1 text-[10px] font-medium ${textClass}`}>
        <span className={`h-1.5 w-1.5 rounded-full ${dotClass}`} />
        {label}
      </span>
    );
  };

  // --- Handlers ---

  const submitPhone = () => {
    if (phoneInput.replace(/\D/g, '').length < 7) {
      setAuthError('Include country code and valid digits.');
      return;
    }
    setAuthError('');
    setAuthSubmitting(true);
    window.setTimeout(() => {
      setAuthSubmitting(false);
      setOtpDigits(['', '', '', '', '']);
      setAuthPhase('otp');
      window.setTimeout(() => otpRefs.current[0]?.focus(), 80);
    }, 240);
  };

  const verifyOtpCode = (code: string) => {
    if (code.length < 5) {
      setAuthError('Enter the 5-digit code (demo: 12345).');
      return;
    }
    setAuthError('');
    setAuthSubmitting(true);
    window.setTimeout(() => {
      setAuthSubmitting(false);
      if (isAddingAccount) {
        const digits = phoneInput.replace(/\D/g, '');
        const tail = digits.slice(-3) || '901';
        const newAcc: TelegramAccountItem = {
          id: `acc_${Date.now()}`,
          displayName: `Account ${accounts.length + 1}`,
          username: `teletube_${accounts.length + 1}`,
          maskedPhone: `+1 ******${tail}`,
        };
        setAccounts((prev) => [...prev, newAcc]);
        setActiveAccountId(newAcc.id);
        setIsAddingAccount(false);
        showToast(`Added ${newAcc.displayName}`);
      }
      setAuthPhase('ready');
      setActiveTab('search');
    }, 260);
  };

  const handleOtpChange = (index: number, raw: string) => {
    const digit = raw.replace(/\D/g, '').slice(-1);
    const next = [...otpDigits];
    next[index] = digit;
    setOtpDigits(next);
    if (digit && index < 4) {
      otpRefs.current[index + 1]?.focus();
    }
    const joined = next.join('');
    if (joined.length === 5) {
      window.setTimeout(() => verifyOtpCode(joined), 120);
    }
  };

  const openPreview = (res: SearchResultItem) => {
    setPreviewTarget(res);
    setPreviewLoading(true);
    const presetToFmt: Record<string, string> = {
      audio_flac: 'fmt_flac',
      audio_opus_160: 'fmt_opus_160',
      audio_mp3_320: 'fmt_mp3_320',
      audio_m4a: 'fmt_m4a',
      video_1080p: 'fmt_mp4_1080',
      video_720p: 'fmt_mp4_720',
      video_480p: 'fmt_mp4_480',
    };
    setSelectedFormatId(presetToFmt[defaultPresetId] || 'fmt_mp3_320');
    setBatchFilterKeyword('');
    setBatchHideDownloaded(false);
    setBatchMinDurSec(0);
    setSelectedEntryIds(res.playlistEntries ? res.playlistEntries.map((e) => e.id) : []);
    setPreviewFolderId(currentFolderId);
    setPreviewPlaylistId(null);
    window.setTimeout(() => setPreviewLoading(false), 260);
  };

  const downloadYoutubeBatch = () => {
    const chosen = webMatches.filter((w) => selectedYtIds.includes(w.id));
    if (chosen.length === 0) return;
    const isVideo = batchYtFmt === 'mp4_720' || batchYtFmt === 'mp4_1080';
    const ext: DownloadJob['extension'] = isVideo
      ? 'mp4'
      : batchYtFmt === 'flac'
      ? 'flac'
      : batchYtFmt === 'opus'
      ? 'opus'
      : batchYtFmt === 'm4a'
      ? 'm4a'
      : 'mp3';
    const newJobs: DownloadJob[] = chosen.map((w, i) => ({
      id: `ytb_${Date.now()}_${i}`,
      source: 'YOUTUBE_LINK',
      title: w.title,
      isVideo,
      extension: ext,
      sizeBytes: Math.max(
        4_500_000,
        w.durationSeconds * (isVideo ? 220_000 : ext === 'flac' ? 140_000 : ext === 'opus' ? 21_000 : 40_000)
      ),
      bytesDownloaded: 0,
      bytesPerSec: 0,
      etaSeconds: 4,
      progress: 4,
      status: 'RUNNING',
      statusLine: sponsorBlockEnabled ? 'Skipping sponsors · 4%' : 'Downloading… 4%',
      thumbnail: w.thumbnail,
      targetFolderId: currentFolderId,
      targetPlaylistId: null,
      sponsorBlockEnabled,
      embedLyricsEnabled,
      isEncrypted: encryptCloudDefault,
    }));
    setJobs((prev) => [...newJobs, ...prev]);
    setSelectedYtIds([]);
    setActiveTab('search');
    setSearchSegment('downloads');
    showToast(`Queued ${chosen.length} ${ext.toUpperCase()} download${chosen.length === 1 ? '' : 's'}`);
  };

  const handleQuickOrPopupDownload = (res: SearchResultItem) => {
    if (askBeforeDownload || res.isPlaylist) {
      openPreview(res);
      return;
    }
    const preset = OUTPUT_PRESETS.find((p) => p.id === defaultPresetId) || OUTPUT_PRESETS[2];
    const isVideo = preset.category === 'VIDEO';
    const d = Math.max(30, res.durationSeconds || 210);
    const approxBytes = d * (isVideo ? 210_000 : preset.extension === 'flac' ? 115_000 : preset.extension === 'opus' ? 20_000 : 40_000);
    const newJob: DownloadJob = {
      id: `ytq_${Date.now()}`,
      source: 'YOUTUBE_LINK',
      title: res.title.replace(/\s*\(.+\)$/, ''),
      isVideo,
      extension: preset.extension,
      sizeBytes: approxBytes,
      bytesDownloaded: 0,
      bytesPerSec: 0,
      etaSeconds: 4,
      progress: 4,
      status: 'RUNNING',
      statusLine: sponsorBlockEnabled ? `One-tap ${preset.label} · SponsorBlock` : `One-tap ${preset.label}`,
      thumbnail: res.thumbnail,
      targetFolderId: currentFolderId,
      targetPlaylistId: null,
      sponsorBlockEnabled,
      embedLyricsEnabled,
      isEncrypted: encryptCloudDefault,
    };
    setJobs((prev) => [newJob, ...prev]);
    setActiveTab('search');
    setSearchSegment('downloads');
    showToast(`Queued ${preset.label} (fixed preset)`);
  };

  const navigateToTab = (target: BottomTab) => {
    if (activeTab === target) return;
    setTabHistory((prev) => [...prev.filter((t) => t !== activeTab), activeTab].slice(-8));
    setActiveTab(target);
  };

  const openFolderPreservingScroll = (nextFolderId: string | null) => {
    if (mainViewportRef.current) {
      libraryScrollPositions.current[`fld_${currentFolderId || 'root'}`] = mainViewportRef.current.scrollTop;
    }
    setCurrentFolderId(nextFolderId);
    window.requestAnimationFrame(() => {
      if (mainViewportRef.current) {
        mainViewportRef.current.scrollTop = libraryScrollPositions.current[`fld_${nextFolderId || 'root'}`] || 0;
      }
    });
  };

  const canGoBack = Boolean(
    showMandatoryUpdateDialog ||
      torrentSheet ||
      selectedArtist ||
      previewTarget ||
      openFileModal ||
      openFolderModal ||
      bulkMoveIds ||
      bulkPlaylistIds ||
      bulkDeleteIds ||
      moveSheetItem ||
      playlistSheetItem ||
      renameDialogItem ||
      deleteDialogTarget ||
      fileDetailsItem ||
      selectionMode ||
      (activeTab === 'library' &&
        (libraryFilter ||
          (libraryMode === 'FOLDERS' && currentFolderId !== null) ||
          (libraryMode === 'PLAYLISTS' && activePlaylistId !== null) ||
          libraryMode !== 'FOLDERS')) ||
      (activeTab === 'player' && (isFullscreen || audioStageTab !== 'art')) ||
      (activeTab === 'search' && searchSegment === 'downloads') ||
      tabHistory.length > 0 ||
      activeTab !== 'search'
  );

  const handlePreviewBack = () => {
    if (showMandatoryUpdateDialog) {
      setShowMandatoryUpdateDialog(false);
      return;
    }
    if (torrentSheet) {
      setTorrentSheet(null);
      return;
    }
    if (selectedArtist) {
      setSelectedArtist(null);
      return;
    }
    if (previewTarget) {
      setPreviewTarget(null);
      return;
    }
    if (openFileModal) {
      setOpenFileModal(null);
      return;
    }
    if (openFolderModal) {
      setOpenFolderModal(null);
      return;
    }
    if (bulkMoveIds) {
      setBulkMoveIds(null);
      return;
    }
    if (bulkPlaylistIds) {
      setBulkPlaylistIds(null);
      return;
    }
    if (bulkDeleteIds) {
      setBulkDeleteIds(null);
      return;
    }
    if (moveSheetItem) {
      setMoveSheetItem(null);
      return;
    }
    if (playlistSheetItem) {
      setPlaylistSheetItem(null);
      return;
    }
    if (renameDialogItem) {
      setRenameDialogItem(null);
      return;
    }
    if (deleteDialogTarget) {
      setDeleteDialogTarget(null);
      return;
    }
    if (fileDetailsItem) {
      setFileDetailsItem(null);
      return;
    }
    if (selectionMode) {
      setSelectionMode(false);
      setSelectedItemIds([]);
      return;
    }
    if (activeTab === 'library') {
      if (libraryFilter) {
        setLibraryFilter('');
        return;
      }
      if (libraryMode === 'FOLDERS' && currentFolderId !== null) {
        const cur = folders.find((f) => f.id === currentFolderId);
        openFolderPreservingScroll(cur?.parentId ?? null);
        return;
      }
      if (libraryMode === 'PLAYLISTS' && activePlaylistId !== null) {
        setActivePlaylistId(null);
        return;
      }
      if (libraryMode !== 'FOLDERS') {
        setLibraryMode('FOLDERS');
        return;
      }
    }
    if (activeTab === 'player') {
      if (isFullscreen) {
        setIsFullscreen(false);
        return;
      }
      if (audioStageTab !== 'art') {
        setAudioStageTab('art');
        return;
      }
    }
    if (activeTab === 'search' && searchSegment === 'downloads') {
      setSearchSegment('discover');
      return;
    }
    if (tabHistory.length > 0) {
      const prev = tabHistory[tabHistory.length - 1];
      setTabHistory((h) => h.slice(0, -1));
      setActiveTab(prev);
      return;
    }
    if (activeTab !== 'search') {
      setActiveTab('search');
    }
  };

  const inspectTorrentResult = (result: TorrentSearchResult) => {
    setTorrentSheet({
      result,
      loading: true,
      selectedIndices: result.files.map((f) => f.index),
      targetFolderId: currentFolderId,
      uploadToCloud: autoUpload,
    });
    window.setTimeout(() => {
      setTorrentSheet((cur) => (cur ? { ...cur, loading: false } : null));
    }, 320);
  };

  const inspectMagnetUri = (magnet: string) => {
    const built = buildTorrentFromMagnet(magnet);
    inspectTorrentResult(built);
  };

  const handleTorrentFilePicked = (file: File | undefined) => {
    if (!file) return;
    const baseName = file.name.replace(/\.torrent$/i, '');
    const custom: TorrentSearchResult = {
      id: `tor_file_${Date.now()}`,
      title: baseName,
      infoHash: 'localfile01928374655647382910abcdef1234',
      magnetUri: `magnet:?xt=urn:btih:localfile01928374655647382910&dn=${encodeURIComponent(baseName)}`,
      sizeBytes: 248_600_000,
      seeders: 22,
      leechers: 3,
      category: 'Local .torrent',
      fileCountHint: 4,
      files: [
        { index: 1, path: `${baseName} - 01 Opening.flac`, sizeBytes: 62_400_000, extension: 'flac', isVideo: false, isAudio: true },
        { index: 2, path: `${baseName} - 02 Studio Take.mp3`, sizeBytes: 14_200_000, extension: 'mp3', isVideo: false, isAudio: true },
        { index: 3, path: `${baseName} - 03 Encore.m4a`, sizeBytes: 22_000_000, extension: 'm4a', isVideo: false, isAudio: true },
        { index: 4, path: `${baseName} - Live Cut (1080p).mp4`, sizeBytes: 150_000_000, extension: 'mp4', isVideo: true, isAudio: false },
      ],
    };
    inspectTorrentResult(custom);
  };

  const confirmTorrentSheetDownload = () => {
    if (!torrentSheet) return;
    const chosenFiles = torrentSheet.result.files.filter((f) =>
      torrentSheet.selectedIndices.includes(f.index)
    );
    if (chosenFiles.length === 0) return;

    const totalSize = chosenFiles.reduce((s, f) => s + f.sizeBytes, 0);
    const primary = chosenFiles[0];
    const cleanExt: DownloadJob['extension'] =
      primary.extension === 'mp4' ||
      primary.extension === 'mkv' ||
      primary.extension === 'm4a' ||
      primary.extension === 'flac' ||
      primary.extension === 'opus'
        ? (primary.extension === 'mkv' ? 'mp4' : primary.extension)
        : 'mp3';

    const newJob: DownloadJob = {
      id: `torjob_${Date.now()}`,
      source: 'TORRENT_MAGNET',
      title: `${torrentSheet.result.title} (${chosenFiles.length} file${chosenFiles.length === 1 ? '' : 's'})`,
      isVideo: chosenFiles.some((f) => f.isVideo) && !chosenFiles.every((f) => f.isAudio),
      extension: cleanExt,
      sizeBytes: totalSize,
      bytesDownloaded: 0,
      bytesPerSec: 0,
      etaSeconds: 5,
      progress: 4,
      status: 'RUNNING',
      statusLine: `aria2c --select-file=${torrentSheet.selectedIndices.join(',')} · ${torrentSheet.result.seeders} seeds`,
      thumbnail: chosenFiles.some((f) => f.isVideo) ? SAMPLE_DRONE_THUMB : STUDIO_THUMB,
      targetFolderId: torrentSheet.targetFolderId,
      targetPlaylistId: null,
      cloudChannelTitle: torrentSheet.uploadToCloud ? 'TeleTube Cloud' : undefined,
      selectedFileIndices: torrentSheet.selectedIndices,
    };

    setJobs((prev) => [newJob, ...prev]);
    setTorrentSheet(null);
    navigateToTab('search');
    setSearchSegment('downloads');
    showToast(`aria2c fetching ${chosenFiles.length} selected file${chosenFiles.length === 1 ? '' : 's'}`);
  };

  const submitOmnibox = () => {
    const trimmed = query.trim();
    if (!trimmed) return;
    setRecentSearches((prev) => [trimmed, ...prev.filter((x) => x.toLowerCase() !== trimmed.toLowerCase())].slice(0, 6));
    if (/^magnet:\?/i.test(trimmed)) {
      inspectMagnetUri(trimmed);
      return;
    }
    if (extractTelegramHandle(trimmed)) {
      setSearchFilter('ALL');
      return;
    }
    const webUrl = extractWebMediaUrl(trimmed);
    if (webUrl) {
      const list = buildYoutubeSearchResults(webUrl);
      openPreview({ ...list[0], url: webUrl });
    }
  };

  const playMedia = (item: LibraryFileItem, list?: LibraryFileItem[]) => {
    setPlaybackError(null);
    const now = Date.now();
    const updatedItem = { ...item, playCount: (item.playCount || 0) + 1, lastPlayedAt: now };
    setItems((prev) =>
      prev.map((x) =>
        x.id === item.id ? { ...x, playCount: (x.playCount || 0) + 1, lastPlayedAt: now } : x
      )
    );
    if (item.isOnlinePreview && !item.thumbnail) {
      setLastPreviewRetry(() => () => playMedia(item, list));
      setPlaybackError('Preview source unavailable. Tap Retry or download it.');
      setActiveTab('player');
      return;
    }
    setCurrentItem(updatedItem);
    setQueue(list && list.length > 0 ? list : [updatedItem]);
    setProgressSec(0);
    setIsPlaying(true);
    setIsPip(false);
    setActiveTab('player');
  };

  const enqueuePreviewDownload = () => {
    if (!previewTarget) return;
    const fmt = formatOptions.find((f) => f.id === selectedFormatId) || formatOptions[0];
    const entries = previewTarget.playlistEntries?.filter((e) => selectedEntryIds.includes(e.id));
    const isCollection = Boolean(entries && entries.length > 0);
    const sanitizedAlbum = sanitizeFolderName(previewTarget.title);

    let effectiveFolderId = previewFolderId;
    if (isCollection) {
      const existing = folders.find(
        (f) => f.parentId === previewFolderId && f.name.toLowerCase() === sanitizedAlbum.toLowerCase()
      );
      if (existing) {
        effectiveFolderId = existing.id;
      } else {
        const createdId = `fld_${Date.now()}`;
        setFolders((prev) => [
          ...prev,
          { id: createdId, name: sanitizedAlbum, parentId: previewFolderId, sortMode: 'MANUAL', manualOrder: [] },
        ]);
        effectiveFolderId = createdId;
      }
    }

    const splitThresholdBytes = 1_900 * 1024 * 1024;
    const newJobs: DownloadJob[] =
      entries && entries.length > 0
        ? entries.map((e, i) => {
            const pad = entries.length >= 100 ? 3 : 2;
            const numberedTitle = `${String(i + 1).padStart(pad, '0')} - ${e.title}`;
            const partSize = Math.round(fmt.approxBytes / entries.length);
            const parts = autoSplitEnabled && partSize > splitThresholdBytes
              ? Math.ceil(partSize / splitThresholdBytes)
              : undefined;
            return {
              id: `yt_${Date.now()}_${i}`,
              source: 'YOUTUBE_LINK',
              title: numberedTitle,
              isVideo: fmt.isVideo,
              extension: fmt.extension,
              sizeBytes: partSize,
              bytesDownloaded: 0,
              bytesPerSec: 0,
              etaSeconds: 4,
              progress: 0,
              status: 'RUNNING',
              statusLine: sponsorBlockEnabled ? 'Connecting (SponsorBlock)…' : 'Connecting…',
              thumbnail: previewTarget.thumbnail,
              targetFolderId: effectiveFolderId,
              targetPlaylistId: previewPlaylistId,
              subfolderName: sanitizedAlbum,
              albumName: previewTarget.title.trim(),
              sponsorBlockEnabled,
              embedLyricsEnabled,
              isEncrypted: encryptCloudDefault,
              splitPartCount: parts,
              splitPartIndex: parts ? 1 : undefined,
            };
          })
        : [
            {
              id: `yt_${Date.now()}`,
              source: 'YOUTUBE_LINK',
              title: previewTarget.title.replace(/\s*\(.+\)$/, ''),
              isVideo: fmt.isVideo,
              extension: fmt.extension,
              sizeBytes: fmt.approxBytes,
              bytesDownloaded: 0,
              bytesPerSec: 0,
              etaSeconds: 5,
              progress: 0,
              status: 'RUNNING',
              statusLine: sponsorBlockEnabled ? 'Connecting (SponsorBlock)…' : 'Connecting…',
              thumbnail: previewTarget.thumbnail,
              targetFolderId: previewFolderId,
              targetPlaylistId: previewPlaylistId,
              sponsorBlockEnabled,
              embedLyricsEnabled,
              isEncrypted: encryptCloudDefault,
              splitPartCount:
                autoSplitEnabled && fmt.approxBytes > splitThresholdBytes
                  ? Math.ceil(fmt.approxBytes / splitThresholdBytes)
                  : undefined,
              splitPartIndex: autoSplitEnabled && fmt.approxBytes > splitThresholdBytes ? 1 : undefined,
            },
          ];

    setJobs((prev) => [...newJobs, ...prev]);
    setPreviewTarget(null);
    setActiveTab('search');
    setSearchSegment('downloads');
    showToast(
      isCollection
        ? `Queued ${newJobs.length} tracks → folder "${sanitizedAlbum}"`
        : 'Added to Downloads'
    );
  };

  const confirmRenameItem = () => {
    if (!renameDialogItem) return;
    const cleaned = renameText.replace(/[\\/:*?"<>|]/g, '').trim();
    if (!cleaned) return;
    const newName = `${cleaned}.${renameDialogItem.extension}`;
    const oldName = renameDialogItem.name;
    const newDisplayPath = renameDialogItem.displayPath
      ? renameDialogItem.displayPath.replace(/[^/]+$/, newName)
      : `Downloads/TeleTube/${newName}`;
    setItems((prev) =>
      prev.map((x) => (x.id === renameDialogItem.id ? { ...x, name: newName, displayPath: newDisplayPath } : x))
    );
    setJobs((prev) =>
      prev.map((j) =>
        j.linkedItemId === renameDialogItem.id || `${j.title}.${j.extension}` === oldName
          ? { ...j, title: cleaned, displayPath: newDisplayPath }
          : j
      )
    );
    setCurrentItem((cur) =>
      cur && cur.id === renameDialogItem.id ? { ...cur, name: newName, displayPath: newDisplayPath } : cur
    );
    setQueue((prev) =>
      prev.map((q) => (q.id === renameDialogItem.id ? { ...q, name: newName, displayPath: newDisplayPath } : q))
    );
    showToast(`Renamed to ${newName}`);
    setRenameDialogItem(null);
  };

  const confirmDeleteWithScope = (scope: DeleteScope) => {
    if (!deleteDialogTarget) return;
    const { item, jobId } = deleteDialogTarget;
    if (scope === 'LOCAL') {
      if (item.inSavedMessages) {
        setItems((prev) =>
          prev.map((x) =>
            x.id === item.id ? { ...x, isCloudOnly: true, displayPath: 'TeleTube Cloud' } : x
          )
        );
      } else {
        setItems((prev) => prev.filter((x) => x.id !== item.id));
        if (currentItem?.id === item.id) setCurrentItem(null);
      }
      showToast(`Deleted local copy of ${item.name}`);
    } else if (scope === 'CLOUD') {
      if (item.isCloudOnly) {
        setItems((prev) => prev.filter((x) => x.id !== item.id));
        if (currentItem?.id === item.id) setCurrentItem(null);
      } else {
        setItems((prev) =>
          prev.map((x) =>
            x.id === item.id
              ? { ...x, inSavedMessages: false, cloudChannelTitle: undefined, telegramPostUrl: undefined }
              : x
          )
        );
      }
      showToast(`Deleted ${item.name} from Telegram Cloud`);
    } else {
      setItems((prev) => prev.filter((x) => x.id !== item.id));
      if (currentItem?.id === item.id) setCurrentItem(null);
      showToast(`Deleted ${item.name} locally & from Cloud`);
    }
    if (jobId && (scope === 'BOTH' || (scope === 'LOCAL' && !item.inSavedMessages) || (scope === 'CLOUD' && item.isCloudOnly))) {
      setJobs((prev) => prev.filter((j) => j.id !== jobId));
    }
    setDeleteDialogTarget(null);
  };

  const openArtistDiscography = (artist: CatalogArtist, expandRelease?: CatalogRelease) => {
    setSelectedArtist(artist);
    setSelectedCatalogTrackIds([]);
    if (expandRelease) {
      setDiscographyType(expandRelease.type);
      setExpandedReleaseId(expandRelease.id);
    } else {
      const releases = SAMPLE_CATALOG_RELEASES.filter((r) => r.artistId === artist.id);
      const firstType = releases[0]?.type || 'ALBUM';
      setDiscographyType(firstType);
      setExpandedReleaseId(releases.find((r) => r.type === firstType)?.id || null);
    }
  };

  const ensureNestedArtistAlbumFolder = (artistName: string, albumTitle: string): string => {
    const safeArtist = sanitizeFolderName(artistName);
    const safeAlbum = sanitizeFolderName(albumTitle);
    const existingArtist = folders.find((f) => f.parentId === null && f.name.toLowerCase() === safeArtist.toLowerCase());
    const artistId = existingArtist?.id || `fld_art_${Date.now()}_${Math.floor(Math.random() * 1000)}`;
    const existingAlbum = existingArtist
      ? folders.find((f) => f.parentId === existingArtist.id && f.name.toLowerCase() === safeAlbum.toLowerCase())
      : undefined;
    const albumId = existingAlbum?.id || `fld_alb_${Date.now()}_${Math.floor(Math.random() * 1000)}`;
    if (!existingArtist || !existingAlbum) {
      setFolders((prev) => {
        const next = [...prev];
        if (!next.some((f) => f.id === artistId)) {
          next.push({ id: artistId, name: safeArtist, parentId: null, sortMode: 'MANUAL', manualOrder: [] });
        }
        if (!next.some((f) => f.id === albumId)) {
          next.push({ id: albumId, name: safeAlbum, parentId: artistId, sortMode: 'MANUAL', manualOrder: [] });
        }
        return next;
      });
    }
    return albumId;
  };

  const enqueueDiscographyTracks = (
    artistName: string,
    albumTitle: string,
    releaseYear: string | undefined,
    tracks: CatalogTrack[],
    fmt: 'mp3_320' | 'm4a' | 'mp3_192' = discographyFormat
  ) => {
    if (tracks.length === 0) return;
    const safeArtist = sanitizeFolderName(artistName);
    const safeAlbum = sanitizeFolderName(albumTitle);
    const relSubpath = `${safeArtist}/${safeAlbum}`;
    const ext = fmt === 'm4a' ? 'm4a' : 'mp3';
    const albumFolderId = ensureNestedArtistAlbumFolder(artistName, albumTitle);
    const pad = tracks.length >= 100 ? 3 : 2;
    const newJobs: DownloadJob[] = tracks.map((t, idx) => {
      const num = String(t.trackNumber > 0 ? t.trackNumber : idx + 1).padStart(pad, '0');
      const approxBytes = Math.max(4_200_000, Math.round((t.durationSeconds || 210) * (ext === 'm4a' ? 24_000 : 40_000)));
      return {
        id: `cat_${Date.now()}_${idx}_${Math.floor(Math.random() * 1000)}`,
        source: 'YOUTUBE_LINK',
        title: `${num} - ${t.title}`,
        isVideo: false,
        extension: ext,
        sizeBytes: approxBytes,
        bytesDownloaded: 0,
        bytesPerSec: 0,
        etaSeconds: 3,
        progress: 0,
        status: 'QUEUED',
        phase: 'QUEUED',
        statusLine: `Queued → ${relSubpath}`,
        thumbnail: t.artworkUrl,
        targetFolderId: albumFolderId,
        targetPlaylistId: null,
        subfolderName: relSubpath,
        albumName: albumTitle,
        artistName,
        releaseYear,
      };
    });
    setJobs((prev) => [...newJobs, ...prev]);
    setSelectedArtist(null);
    setSelectedCatalogTrackIds([]);
    setActiveTab('search');
    setSearchSegment('downloads');
    showToast(`Queued ${tracks.length} track${tracks.length === 1 ? '' : 's'} → ${relSubpath}`);
  };

  const retryAllFailedJobs = () => {
    setJobs((prev) =>
      prev.map((j) =>
        j.status === 'FAILED'
          ? { ...j, status: 'QUEUED', phase: 'QUEUED', progress: 0, bytesDownloaded: 0, bytesPerSec: 0, statusLine: 'Queued for retry' }
          : j
      )
    );
    showToast('Retrying failed transfers');
  };

  const downloadTelegramBatch = (list: TelegramSearchItem[]) => {
    const newJobs: DownloadJob[] = list.map((t, i) => ({
      id: `tg_${Date.now()}_${i}`,
      source: 'TELEGRAM_MEDIA',
      title: t.title,
      isVideo: t.isVideo,
      extension: t.extension === 'flac' ? 'mp3' : t.extension === 'mkv' ? 'mp4' : t.extension,
      sizeBytes: t.sizeBytes,
      bytesDownloaded: 0,
      bytesPerSec: 0,
      etaSeconds: 4,
      progress: 4,
      status: 'QUEUED',
      phase: 'QUEUED',
      statusLine: 'Queued from Telegram',
      thumbnail: t.thumbnail,
      targetFolderId: currentFolderId,
      targetPlaylistId: null,
    }));
    setJobs((prev) => [...newJobs, ...prev]);
    setSelectedTgIds([]);
    setActiveTab('search');
    setSearchSegment('downloads');
    showToast(list.length === 1 ? 'Downloading from Telegram' : `Queued ${list.length} Telegram files`);
  };

  const quickDownloadYoutubeOneTap = (res: SearchResultItem) => {
    const preset = OUTPUT_PRESETS.find((p) => p.id === defaultPresetId) || OUTPUT_PRESETS[2];
    const isVideo = preset.category === 'VIDEO';
    const d = Math.max(30, res.durationSeconds || 210);
    const approxBytes =
      d * (isVideo ? 210_000 : preset.extension === 'flac' ? 115_000 : preset.extension === 'opus' ? 20_000 : 40_000);
    const newJob: DownloadJob = {
      id: `ytq_${Date.now()}`,
      source: 'YOUTUBE_LINK',
      title: res.title.replace(/\s*\(.+\)$/, ''),
      isVideo,
      extension: preset.extension,
      sizeBytes: approxBytes,
      bytesDownloaded: 0,
      bytesPerSec: 0,
      etaSeconds: 4,
      progress: 4,
      status: 'RUNNING',
      statusLine: sponsorBlockEnabled ? `One-tap ${preset.label} · SponsorBlock` : `One-tap ${preset.label}`,
      thumbnail: res.thumbnail,
      targetFolderId: currentFolderId,
      targetPlaylistId: null,
      sponsorBlockEnabled,
      embedLyricsEnabled,
      isEncrypted: encryptCloudDefault,
    };
    setJobs((prev) => [newJob, ...prev]);
    setActiveTab('search');
    setSearchSegment('downloads');
    showToast(`Downloading ${preset.label}`);
  };

  const downloadSearchCatalogBatch = () => {
    const visibleTracks = filteredRankedEntries
      .filter((e): e is Extract<typeof e, { kind: 'CATALOG_TRACK' }> => e.kind === 'CATALOG_TRACK')
      .map((e) => e.item);
    const chosen = visibleTracks.filter((t) => selectedSearchCatalogIds.includes(t.id));
    if (chosen.length === 0) return;
    const ext: DownloadJob['extension'] =
      batchYtFmt === 'flac'
        ? 'flac'
        : batchYtFmt === 'opus'
        ? 'opus'
        : batchYtFmt === 'm4a'
        ? 'm4a'
        : 'mp3';
    const bytesPerSecEstimate =
      ext === 'flac' ? 115_000 : ext === 'opus' ? 20_000 : ext === 'm4a' ? 24_000 : 40_000;
    const newJobs: DownloadJob[] = chosen.map((t, idx) => {
      const safeArtist = sanitizeFolderName(t.artist);
      const safeAlbum = t.albumTitle ? sanitizeFolderName(t.albumTitle) : '';
      const relSubpath = safeAlbum ? `${safeArtist}/${safeAlbum}` : safeArtist;
      const approxBytes = Math.max(
        4_200_000,
        Math.round((t.durationSeconds || 210) * bytesPerSecEstimate)
      );
      return {
        id: `cats_${Date.now()}_${idx}`,
        source: 'YOUTUBE_LINK',
        title: t.trackNumber > 0 ? `${String(t.trackNumber).padStart(2, '0')} - ${t.title}` : t.title,
        isVideo: false,
        extension: ext,
        sizeBytes: approxBytes,
        bytesDownloaded: 0,
        bytesPerSec: 0,
        etaSeconds: 3,
        progress: 4,
        status: 'QUEUED',
        phase: 'QUEUED',
        statusLine: `Queued → ${relSubpath}`,
        thumbnail: t.artworkUrl,
        targetFolderId: currentFolderId,
        targetPlaylistId: null,
        subfolderName: relSubpath,
        albumName: t.albumTitle,
        artistName: t.artist,
        releaseYear: t.releaseYear,
      };
    });
    setJobs((prev) => [...newJobs, ...prev]);
    setSelectedSearchCatalogIds([]);
    setActiveTab('search');
    setSearchSegment('downloads');
    showToast(`Queued ${chosen.length} track${chosen.length === 1 ? '' : 's'} (${ext.toUpperCase()})`);
  };

  const queueSearchItemToPlaylist = (
    target:
      | { kind: 'tg'; item: TelegramSearchItem }
      | { kind: 'yt'; item: SearchResultItem }
      | { kind: 'cat'; item: CatalogTrack },
    playlistId: string
  ) => {
    const plName = playlists.find((p) => p.id === playlistId)?.name || 'playlist';
    if (target.kind === 'tg') {
      const t = target.item;
      const newJob: DownloadJob = {
        id: `tgpl_${Date.now()}`,
        source: 'TELEGRAM_MEDIA',
        title: t.title,
        isVideo: t.isVideo,
        extension: t.extension === 'flac' ? 'mp3' : t.extension === 'mkv' ? 'mp4' : t.extension,
        sizeBytes: t.sizeBytes,
        bytesDownloaded: 0,
        bytesPerSec: 0,
        etaSeconds: 4,
        progress: 4,
        status: 'QUEUED',
        phase: 'QUEUED',
        statusLine: `Queued for ${plName}`,
        thumbnail: t.thumbnail,
        targetFolderId: currentFolderId,
        targetPlaylistId: playlistId,
      };
      setJobs((prev) => [newJob, ...prev]);
    } else if (target.kind === 'cat') {
      const t = target.item;
      const preset = OUTPUT_PRESETS.find((p) => p.id === defaultPresetId) || OUTPUT_PRESETS[2];
      const ext: DownloadJob['extension'] = preset.category === 'VIDEO' ? 'mp3' : preset.extension;
      const approxBytes = Math.max(4_200_000, Math.round((t.durationSeconds || 210) * 40_000));
      const newJob: DownloadJob = {
        id: `catpl_${Date.now()}`,
        source: 'YOUTUBE_LINK',
        title: t.title,
        isVideo: false,
        extension: ext,
        sizeBytes: approxBytes,
        bytesDownloaded: 0,
        bytesPerSec: 0,
        etaSeconds: 3,
        progress: 4,
        status: 'QUEUED',
        phase: 'QUEUED',
        statusLine: `Queued for ${plName}`,
        thumbnail: t.artworkUrl,
        targetFolderId: currentFolderId,
        targetPlaylistId: playlistId,
        artistName: t.artist,
        albumName: t.albumTitle,
        releaseYear: t.releaseYear,
      };
      setJobs((prev) => [newJob, ...prev]);
    } else {
      const res = target.item;
      const preset = OUTPUT_PRESETS.find((p) => p.id === defaultPresetId) || OUTPUT_PRESETS[2];
      const isVideo = preset.category === 'VIDEO';
      const d = Math.max(30, res.durationSeconds || 210);
      const approxBytes =
        d * (isVideo ? 210_000 : preset.extension === 'flac' ? 115_000 : preset.extension === 'opus' ? 20_000 : 40_000);
      const newJob: DownloadJob = {
        id: `ytpl_${Date.now()}`,
        source: 'YOUTUBE_LINK',
        title: res.title.replace(/\s*\(.+\)$/, ''),
        isVideo,
        extension: preset.extension,
        sizeBytes: approxBytes,
        bytesDownloaded: 0,
        bytesPerSec: 0,
        etaSeconds: 4,
        progress: 4,
        status: 'RUNNING',
        statusLine: `Queued for ${plName}`,
        thumbnail: res.thumbnail,
        targetFolderId: currentFolderId,
        targetPlaylistId: playlistId,
        sponsorBlockEnabled,
        embedLyricsEnabled,
        isEncrypted: encryptCloudDefault,
      };
      setJobs((prev) => [newJob, ...prev]);
    }
    setActiveTab('search');
    setSearchSegment('downloads');
    showToast(`Queued for ${plName}`);
  };

  const shareSearchLink = (title: string, url: string) => {
    if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
      navigator.clipboard.writeText(url).catch(() => {});
    }
    showToast(`Link copied · ${title.slice(0, 26)}`);
  };

  const reorderFolderList = (from: number, to: number) => {
    if (from === to || from < 0 || to < 0) return;
    const ids = currentFolderItems.map((i) => i.id);
    if (to >= ids.length) return;
    const [moved] = ids.splice(from, 1);
    ids.splice(to, 0, moved);
    if (currentFolderId === null) {
      setRootOrder(ids);
      setRootSortMode('MANUAL');
    } else {
      setFolders((prev) =>
        prev.map((f) =>
          f.id === currentFolderId ? { ...f, manualOrder: ids, sortMode: 'MANUAL' } : f
        )
      );
    }
  };

  const reorderPlaylistList = (playlistId: string, from: number, to: number) => {
    setPlaylists((prev) =>
      prev.map((pl) => {
        if (pl.id !== playlistId) return pl;
        const ids = [...pl.trackIds];
        if (from < 0 || to < 0 || from >= ids.length || to >= ids.length) return pl;
        const [moved] = ids.splice(from, 1);
        ids.splice(to, 0, moved);
        return { ...pl, trackIds: ids };
      })
    );
  };

  const reorderQueue = (from: number, to: number) => {
    setQueue((prev) => {
      if (from < 0 || to < 0 || from >= prev.length || to >= prev.length || from === to) return prev;
      const copy = [...prev];
      const [moved] = copy.splice(from, 1);
      copy.splice(to, 0, moved);
      return copy;
    });
  };

  const createFolderNow = (name: string): string | null => {
    const clean = name.trim();
    if (!clean) return null;
    const id = `fld_${Date.now()}`;
    setFolders((prev) => [
      ...prev,
      { id, name: clean, parentId: currentFolderId, sortMode: 'MANUAL', manualOrder: [] },
    ]);
    showToast(`Folder "${clean}" created`);
    return id;
  };

  const createPlaylistNow = (name: string): string | null => {
    const clean = name.trim();
    if (!clean) return null;
    const id = `pl_${Date.now()}`;
    setPlaylists((prev) => [{ id, name: clean, trackIds: [] }, ...prev]);
    showToast(`Playlist "${clean}" created`);
    return id;
  };

  const handleRetryTelegram = () => {
    setSimulateTgError(false);
    setTgSearchError(null);
    setIsSearching(true);
    window.setTimeout(() => {
      setIsSearching(false);
      setPublicChannelsScanned(11);
      showToast('Telegram search refreshed');
    }, 380);
  };

  const handleLoadMoreTelegram = () => {
    if (tgLoadingMore) return;
    setTgLoadingMore(true);
    window.setTimeout(() => {
      setTgVisibleCount((prev) => prev + 4);
      setPublicChannelsScanned(15);
      setTgLoadingMore(false);
      showToast('Loaded more Telegram matches');
    }, 480);
  };

  const handleUpdateEngineAndRetry = () => {
    if (engineUpdating) return;
    setEngineUpdating(true);
    window.setTimeout(() => {
      setEngineUpdating(false);
      setEngineOutdatedPrompt(null);
      setUpdateMsg('Extraction engine updated & retried.');
      showToast('Extraction engine updated');
    }, 700);
  };

  const copyText = (text: string) => {
    try {
      navigator.clipboard?.writeText(text);
    } catch {
      // ignore clipboard errors in sandbox
    }
    showToast(`Copied: ${text}`);
  };

  const bgMain = isDark ? 'bg-[#09090D] text-[#F5F5F8]' : 'bg-[#F7F7FA] text-[#09090D]';
  const surface = isDark ? 'bg-[#121218]' : 'bg-white';
  const surfaceSubtle = isDark ? 'bg-[#1A1A23]' : 'bg-[#ECECF2]';
  const borderCol = isDark ? 'border-[#242430]' : 'border-black/[0.08]';
  const dividerCol = isDark ? 'divide-white/[0.06]' : 'divide-black/[0.06]';
  const mutedText = isDark ? 'text-[#9898A6]' : 'text-[#63636E]';
  const primaryBtn = isDark
    ? 'bg-[#F5F5F8] text-[#09090D] hover:bg-white'
    : 'bg-[#09090D] text-white hover:bg-[#1A1A23]';
  const accentText = isDark ? 'text-[#1DB954]' : 'text-[#15803D]';
  const accentBg = isDark ? 'bg-[#1DB954]' : 'bg-[#15803D]';

  const currentAccent = currentItem ? accentColorForTitle(currentItem.name) : '#1E3A5F';

  return (
    <div className="flex flex-col items-center gap-4">
      <div className="relative mx-auto w-full max-w-[392px] h-[796px] rounded-[46px] p-[11px] bg-[#14141A] shadow-[0_32px_80px_-20px_rgba(0,0,0,0.65)] ring-1 ring-white/10">
        <div className="pointer-events-none absolute top-[18px] left-1/2 z-40 h-[24px] w-[108px] -translate-x-1/2 rounded-full bg-black" />

        <div className={`relative flex h-full w-full flex-col overflow-hidden rounded-[36px] ${bgMain}`}>
          {/* Status bar + active Back navigation button */}
          <div className={`flex h-10 shrink-0 items-center justify-between px-5 pt-2 text-[11px] font-semibold tabular-nums ${mutedText}`}>
            <div className="flex items-center gap-2">
              {authPhase === 'ready' && !isAddingAccount && canGoBack && (
                <button
                  type="button"
                  onClick={handlePreviewBack}
                  className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-semibold cursor-pointer ${
                    isDark ? 'bg-white/10 text-white hover:bg-white/15' : 'bg-black/[0.07] text-[#09090D] hover:bg-black/10'
                  }`}
                  aria-label="Navigate back"
                >
                  <ArrowLeft className="h-3 w-3" /> Back
                </button>
              )}
              <span>9:41</span>
            </div>
            <span>5G</span>
          </div>

          {/* Auth Gate (first run or adding a second Telegram account) */}
          {(authPhase !== 'ready' || isAddingAccount) ? (
            <div
              className="flex flex-1 flex-col items-center justify-center px-6"
              style={{
                background: isDark
                  ? 'linear-gradient(180deg, rgba(29,185,84,0.14) 0%, #09090D 48%)'
                  : 'linear-gradient(180deg, rgba(21,128,61,0.10) 0%, #F7F7FA 48%)',
              }}
            >
              <TeleTubeLogo size={72} className="shadow-2xl rounded-[18px]" />
              <h1 className="mt-3.5 font-display text-2xl font-bold tracking-[-0.03em]">
                {isAddingAccount ? 'Add Telegram Account' : 'TeleTube'}
              </h1>
              <p className={`mt-1 text-center text-xs ${mutedText}`}>
                {isAddingAccount
                  ? 'Connect another session with its own private library.'
                  : 'Your music, videos, and Telegram channel library.'}
              </p>

              <div className={`mt-7 w-full rounded-3xl border ${borderCol} ${surface} p-5 shadow-lg`}>
                {authPhase === 'phone' ? (
                  <div className="space-y-4">
                    <div>
                      <h2 className="text-sm font-semibold">Sign in with Telegram</h2>
                      <p className={`mt-0.5 text-[11px] ${mutedText}`}>
                        Receive a 5-digit verification code via Telegram.
                      </p>
                    </div>
                    <input
                      type="tel"
                      autoComplete="off"
                      value={phoneInput}
                      onChange={(e) => setPhoneInput(e.target.value)}
                      placeholder="Phone number with country code"
                      className={`w-full rounded-xl border ${borderCol} ${surfaceSubtle} px-3.5 py-2.5 text-sm outline-none focus:ring-2 focus:ring-[#1DB954]/50`}
                    />
                    {authError && <p className="text-[11px] text-rose-500">{authError}</p>}
                    <button
                      type="button"
                      disabled={authSubmitting}
                      onClick={submitPhone}
                      className={`flex w-full items-center justify-center gap-2 rounded-xl py-2.5 text-sm font-semibold transition-colors cursor-pointer disabled:opacity-70 ${primaryBtn}`}
                    >
                      {authSubmitting && <Loader2 className="h-4 w-4 animate-spin" />}
                      {authSubmitting ? 'Sending code…' : 'Continue'}
                    </button>
                  </div>
                ) : (
                  <div className="space-y-4">
                    <div>
                      <h2 className="text-sm font-semibold">Enter verification code</h2>
                      <p className={`mt-0.5 text-[11px] ${mutedText}`}>
                        Sent to {phoneInput} · demo code: <span className="font-mono font-semibold">12345</span>
                      </p>
                    </div>

                    {/* 5 segmented OTP digit boxes */}
                    <div className="flex items-center justify-center gap-2">
                      {otpDigits.map((digit, i) => (
                        <input
                          key={i}
                          ref={(el) => {
                            otpRefs.current[i] = el;
                          }}
                          type="text"
                          inputMode="numeric"
                          maxLength={1}
                          value={digit}
                          onChange={(e) => handleOtpChange(i, e.target.value)}
                          onKeyDown={(e) => {
                            if (e.key === 'Backspace' && !otpDigits[i] && i > 0) {
                              otpRefs.current[i - 1]?.focus();
                            }
                          }}
                          className={`h-12 w-11 rounded-xl border text-center font-mono text-lg font-bold outline-none transition-all ${borderCol} ${surfaceSubtle} focus:border-[#1DB954] focus:ring-2 focus:ring-[#1DB954]/40`}
                        />
                      ))}
                    </div>
                    {authError && <p className="text-center text-[11px] text-rose-500">{authError}</p>}
                    <button
                      type="button"
                      disabled={authSubmitting}
                      onClick={() => verifyOtpCode(otpDigits.join(''))}
                      className={`flex w-full items-center justify-center gap-2 rounded-xl py-2.5 text-sm font-semibold transition-colors cursor-pointer disabled:opacity-70 ${primaryBtn}`}
                    >
                      {authSubmitting && <Loader2 className="h-4 w-4 animate-spin" />}
                      {authSubmitting ? 'Verifying…' : 'Verify & Enter'}
                    </button>
                    <div className="flex items-center justify-between text-[11px]">
                      <button
                        type="button"
                        onClick={() => setAuthPhase('phone')}
                        className={`${mutedText} cursor-pointer`}
                      >
                        Change number
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setOtpDigits(['1', '2', '3', '4', '5']);
                          window.setTimeout(() => verifyOtpCode('12345'), 160);
                        }}
                        className={`font-semibold cursor-pointer ${accentText}`}
                      >
                        Fill demo code
                      </button>
                    </div>
                  </div>
                )}
              </div>

              {isAddingAccount && (
                <button
                  type="button"
                  onClick={() => {
                    setIsAddingAccount(false);
                    setAuthPhase('ready');
                  }}
                  className={`mt-3 text-xs font-medium cursor-pointer ${mutedText}`}
                >
                  Cancel &amp; Back to Account
                </button>
              )}
            </div>
          ) : (
            <>
              {/* Main Tab Viewport */}
              <div ref={mainViewportRef} className="studio-scroll relative flex-1 overflow-y-auto">
                {/* TAB 1: COMBINED SEARCH & DOWNLOADS HUB */}
                {activeTab === 'search' && searchSegment === 'discover' && (
                  <div className="px-4 pb-6 pt-2">
                    <div className="flex items-center justify-between">
                      <h1 className="font-display text-2xl font-bold tracking-[-0.03em]">Search</h1>
                      {activeCount > 0 && (
                        <button
                          type="button"
                          onClick={() => setSearchSegment('downloads')}
                          className={`text-[11px] font-semibold tabular-nums cursor-pointer ${accentText}`}
                        >
                          {transferTelemetry.downloadBytesPerSec > 0 || transferTelemetry.uploadBytesPerSec > 0
                            ? `${activeCount} active · ${[
                                transferTelemetry.downloadBytesPerSec > 0
                                  ? `↓ ${formatSpeed(transferTelemetry.downloadBytesPerSec)}`
                                  : '',
                                transferTelemetry.uploadBytesPerSec > 0
                                  ? `↑ ${formatSpeed(transferTelemetry.uploadBytesPerSec)}`
                                  : '',
                              ]
                                .filter(Boolean)
                                .join(' · ')}`
                            : `${activeCount} active · ${Math.round(
                                activeJobs.reduce((s, j) => s + j.progress, 0) / activeCount
                              )}%`}
                        </button>
                      )}
                    </div>

                    {/* Segmented Discover | Downloads Switch */}
                    <div className={`mt-2.5 grid grid-cols-2 gap-1 rounded-xl ${isDark ? 'bg-white/[0.06]' : 'bg-black/[0.05]'} p-1`}>
                      <button
                        type="button"
                        onClick={() => setSearchSegment('discover')}
                        className={`flex h-9 items-center justify-center rounded-lg text-[11.5px] font-semibold cursor-pointer ${
                          searchSegment === 'discover'
                            ? `${surface} shadow-sm`
                            : mutedText
                        }`}
                      >
                        Discover
                      </button>
                      <button
                        type="button"
                        onClick={() => setSearchSegment('downloads')}
                        className={`flex h-9 items-center justify-center gap-1.5 rounded-lg text-[11.5px] font-semibold cursor-pointer ${mutedText}`}
                      >
                        <span>Downloads</span>
                        {activeCount > 0 && (
                          <span className={`flex h-4 min-w-[16px] items-center justify-center rounded-full px-1 text-[9px] font-bold text-black tabular-nums ${accentBg}`}>
                            {activeCount}
                          </span>
                        )}
                      </button>
                    </div>

                    {activeCount > 0 && (
                      <div
                        onClick={() => setSearchSegment('downloads')}
                        className="mt-2 h-1 w-full overflow-hidden rounded-full bg-white/10 cursor-pointer"
                      >
                        <div
                          className={`h-full transition-all duration-150 ${accentBg}`}
                          style={{
                            width: `${Math.round(
                              activeJobs.reduce((s, j) => s + j.progress, 0) / activeCount
                            )}%`,
                          }}
                        />
                      </div>
                    )}

                    <input
                      ref={torrentFileInputRef}
                      type="file"
                      accept=".torrent,application/x-bittorrent"
                      className="hidden"
                      onChange={(e) => {
                        handleTorrentFilePicked(e.target.files?.[0]);
                        e.target.value = '';
                      }}
                    />
                    <form
                      autoComplete="off"
                      onSubmit={(e) => {
                        e.preventDefault();
                        submitOmnibox();
                      }}
                      className={`mt-3 flex items-center gap-1.5 rounded-2xl border ${borderCol} ${surface} px-3 py-2`}
                    >
                      <Search className={`h-4 w-4 shrink-0 ${mutedText}`} />
                      <input
                        ref={searchInputRef}
                        name="teletube_search_query"
                        autoComplete="off"
                        autoCorrect="off"
                        autoCapitalize="none"
                        spellCheck={false}
                        value={query}
                        onChange={(e) => setQuery(e.target.value)}
                        placeholder={
                          searchFilter === 'TORRENTS'
                            ? 'Search torrents or paste magnet:?'
                            : searchFilter === 'TELEGRAM'
                            ? 'Paste t.me/ link or search Telegram'
                            : searchFilter === 'ARTISTS'
                            ? 'Type an artist name'
                            : searchFilter === 'TRACKS'
                            ? 'Type a song or catalog query'
                            : searchFilter === 'YOUTUBE'
                            ? 'Paste a YouTube link or search'
                            : 'Song, artist, t.me, magnet:?, or link'
                        }
                        className="w-full bg-transparent text-xs outline-none placeholder:text-[#787886]"
                      />
                      {query ? (
                        <button
                          type="button"
                          onClick={() => setQuery('')}
                          className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-lg ${mutedText} cursor-pointer`}
                          aria-label="Clear search"
                        >
                          <X className="h-3.5 w-3.5" />
                        </button>
                      ) : (
                        <>
                          <button
                            type="button"
                            onClick={() => torrentFileInputRef.current?.click()}
                            title="Inspect .torrent file"
                            className={`flex h-7 shrink-0 items-center gap-1 rounded-lg px-2 text-[10px] font-semibold cursor-pointer ${surfaceSubtle} ${mutedText}`}
                          >
                            <Link2 className="h-3 w-3" /> .torrent
                          </button>
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                const clip = await navigator.clipboard?.readText();
                                if (clip?.trim()) {
                                  const trimmed = clip.trim();
                                  setQuery(trimmed);
                                  if (/^magnet:\?/i.test(trimmed)) inspectMagnetUri(trimmed);
                                  return;
                                }
                              } catch {
                                // clipboard unavailable in sandbox
                              }
                              showToast('Clipboard empty — paste magnet:? or URL manually');
                              searchInputRef.current?.focus();
                            }}
                            className={`shrink-0 rounded-lg px-2 py-1 text-[10.5px] font-semibold cursor-pointer ${accentText}`}
                          >
                            Paste
                          </button>
                        </>
                      )}
                    </form>

                    {engineOutdatedPrompt && (
                      <div className={`mt-2.5 flex items-center gap-2 rounded-xl border border-amber-500/35 bg-amber-500/12 px-3 py-2 text-[11px]`}>
                        <RefreshCw className={`h-3.5 w-3.5 shrink-0 ${engineUpdating ? 'animate-spin' : ''} text-amber-500`} />
                        <span className="flex-1 leading-snug">{engineOutdatedPrompt}</span>
                        <button
                          type="button"
                          disabled={engineUpdating}
                          onClick={handleUpdateEngineAndRetry}
                          className="shrink-0 font-bold text-amber-500 underline cursor-pointer disabled:opacity-60"
                        >
                          {engineUpdating ? 'Updating…' : 'Update Engine'}
                        </button>
                      </div>
                    )}

                    {/* Clean Zero-State Discovery Canvas: .torrent / Magnet quick inspect, Recent Searches, Recently Saved */}
                    {!query.trim() ? (
                      <div className="mt-4 space-y-4">
                        <div className={`flex items-center justify-between gap-2 rounded-2xl border ${borderCol} ${surface} px-3.5 py-2.5`}>
                          <button
                            type="button"
                            onClick={() => inspectTorrentResult(SAMPLE_TORRENT_RESULTS[0])}
                            className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                          >
                            <div className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl ${isDark ? 'bg-[#1DB954]/15 text-[#1DB954]' : 'bg-[#15803D]/15 text-[#15803D]'}`}>
                              <Link2 className="h-4 w-4" />
                            </div>
                            <div className="min-w-0 flex-1">
                              <p className="truncate text-[11.5px] font-semibold">Inspect Torrent or Magnet</p>
                              <p className={`truncate text-[10px] ${mutedText}`}>Pick individual audio/video files via aria2c</p>
                            </div>
                          </button>
                          <button
                            type="button"
                            onClick={() => torrentFileInputRef.current?.click()}
                            className={`shrink-0 rounded-lg border ${borderCol} px-2.5 py-1.5 text-[10px] font-semibold cursor-pointer`}
                          >
                            Open File
                          </button>
                        </div>

                        {recentSearches.length > 0 && (
                          <div className="space-y-1.5">
                            <div className="flex items-center justify-between">
                              <p className={`text-[11px] font-semibold ${mutedText}`}>Recent Searches</p>
                              <button
                                type="button"
                                onClick={() => setRecentSearches([])}
                                className={`text-[10px] font-medium cursor-pointer ${mutedText}`}
                              >
                                Clear
                              </button>
                            </div>
                            <div className={`divide-y ${dividerCol}`}>
                              {recentSearches.map((term) => (
                                <div key={term} className="flex items-center gap-2 py-1.5">
                                  <button
                                    type="button"
                                    onClick={() => setQuery(term)}
                                    className="flex min-w-0 flex-1 items-center gap-2 text-left text-[11.5px] cursor-pointer"
                                  >
                                    <History className={`h-3.5 w-3.5 shrink-0 ${mutedText}`} />
                                    <span className="truncate">{term}</span>
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => setRecentSearches((prev) => prev.filter((x) => x !== term))}
                                    className={`p-1 ${mutedText} cursor-pointer`}
                                    aria-label="Remove search"
                                  >
                                    <X className="h-3 w-3" />
                                  </button>
                                </div>
                              ))}
                            </div>
                          </div>
                        )}

                        <div>
                          <p className={`mb-2 text-[11px] font-semibold ${mutedText}`}>Recently Saved</p>
                          <div className="flex gap-2.5 overflow-x-auto pb-1">
                            {items.slice(0, 6).map((item) => (
                              <button
                                key={item.id}
                                type="button"
                                onClick={() => playMedia(item, items)}
                                className="flex w-[108px] shrink-0 flex-col text-left cursor-pointer"
                              >
                                <img
                                  src={item.thumbnail}
                                  alt=""
                                  className="h-[108px] w-[108px] rounded-xl object-cover"
                                />
                                <p className="mt-1.5 truncate text-[11px] font-semibold">
                                  {item.name.replace(/\.[^.]+$/, '')}
                                </p>
                                <p className={`truncate text-[10px] ${mutedText}`}>
                                  {item.extension.toUpperCase()} · {item.inSavedMessages ? 'Cloud' : 'Local'}
                                </p>
                              </button>
                            ))}
                          </div>
                        </div>
                      </div>
                    ) : (
                      <div className="mt-3 space-y-2.5">
                        {/* Source Filter Strip */}
                        <div className="flex gap-1.5 overflow-x-auto pb-0.5">
                          {UNIFIED_SEARCH_FILTERS.map((f) => {
                            const active = searchFilter === f.id;
                            return (
                              <button
                                key={f.id}
                                type="button"
                                onClick={() => setSearchFilter(f.id)}
                                className={`shrink-0 rounded-full border px-3 py-1 text-[10.5px] font-medium cursor-pointer transition-colors ${
                                  active
                                    ? `${accentBg} border-transparent text-black font-semibold`
                                    : `${borderCol} ${surface} ${mutedText}`
                                }`}
                              >
                                {f.label}
                              </button>
                            );
                          })}
                        </div>

                        {/* File Format Filter Strip */}
                        <div className="flex gap-1.5 overflow-x-auto pb-0.5">
                          {SEARCH_FORMAT_FILTERS.map((fmt) => {
                            const active = searchFormatFilter === fmt.id;
                            return (
                              <button
                                key={fmt.id}
                                type="button"
                                onClick={() => setSearchFormatFilter(fmt.id)}
                                className={`shrink-0 rounded-lg border px-2.5 py-1 text-[10px] font-semibold cursor-pointer transition-colors ${
                                  active
                                    ? isDark
                                      ? 'border-[#1DB954]/50 bg-[#1DB954]/18 text-[#1DB954]'
                                      : 'border-[#15803D]/50 bg-[#15803D]/15 text-[#15803D]'
                                    : `${borderCol} ${surfaceSubtle} ${mutedText}`
                                }`}
                              >
                                {fmt.label}
                              </button>
                            );
                          })}
                        </div>

                        {tgSearchError && (
                          <div className="flex items-center gap-2 rounded-xl bg-rose-500/12 px-3 py-2.5 text-[11px] text-rose-500">
                            <AlertCircle className="h-4 w-4 shrink-0" />
                            <span className="flex-1">{tgSearchError}</span>
                            <button
                              type="button"
                              onClick={handleRetryTelegram}
                              className="inline-flex items-center gap-1 font-semibold underline cursor-pointer"
                            >
                              <RefreshCw className="h-3 w-3" /> Retry
                            </button>
                          </div>
                        )}

                        {isSearching ? (
                          <div className="space-y-2 py-1">
                            {[0, 1, 2].map((s) => (
                              <div key={s} className="flex items-center gap-3 py-1.5">
                                <div className={`h-11 w-11 rounded-lg ${surfaceSubtle} animate-pulse`} />
                                <div className="flex-1 space-y-1.5">
                                  <div className={`h-3 w-3/4 rounded ${surfaceSubtle} animate-pulse`} />
                                  <div className={`h-2.5 w-1/2 rounded ${surfaceSubtle} animate-pulse`} />
                                </div>
                              </div>
                            ))}
                          </div>
                        ) : (
                          <>
                            <p className={`text-[10px] tabular-nums ${mutedText}`}>
                              {filteredRankedEntries.length} results · catalog + torrents + Telegram + YouTube
                              {searchFormatFilter !== 'ALL' ? ` · ${searchFormatFilter}` : ''}
                              {publicChannelsScanned > 0
                                ? ` · ${publicChannelsScanned} channels`
                                : ''}
                            </p>

                            {showCatalogCarousels && catalogMatches.artists.length > 0 && (
                              <div className="space-y-2 pt-1">
                                <div className="flex items-center justify-between">
                                  <span className={`text-[11px] font-semibold ${mutedText}`}>Top Artists</span>
                                  <button
                                    type="button"
                                    onClick={() => setSearchFilter('ARTISTS')}
                                    className={`text-[10px] font-semibold cursor-pointer ${accentText}`}
                                  >
                                    See all
                                  </button>
                                </div>
                                <div className="flex gap-3 overflow-x-auto pb-1">
                                  {catalogMatches.artists.map((artist) => (
                                    <button
                                      key={artist.id}
                                      type="button"
                                      onClick={() => openArtistDiscography(artist)}
                                      className="flex w-[76px] shrink-0 flex-col items-center text-center cursor-pointer"
                                    >
                                      <img
                                        src={artist.artworkUrl}
                                        alt=""
                                        className="h-14 w-14 rounded-full object-cover ring-1 ring-white/10"
                                      />
                                      <span className="mt-1.5 w-full truncate text-[10.5px] font-semibold">
                                        {artist.name}
                                      </span>
                                      <span className={`text-[9.5px] ${mutedText}`}>Discography</span>
                                    </button>
                                  ))}
                                </div>
                              </div>
                            )}

                            {showCatalogCarousels && catalogMatches.albums.length > 0 && (
                              <div className="space-y-2 pt-1">
                                <div className="flex items-center justify-between">
                                  <span className={`text-[11px] font-semibold ${mutedText}`}>Official Albums &amp; Singles</span>
                                  <button
                                    type="button"
                                    onClick={() => setSearchFilter('ALBUMS')}
                                    className={`text-[10px] font-semibold cursor-pointer ${accentText}`}
                                  >
                                    See all
                                  </button>
                                </div>
                                <div className="flex gap-2.5 overflow-x-auto pb-1">
                                  {catalogMatches.albums.map((rel) => {
                                    const artist = catalogMatches.artists.find((a) => a.id === rel.artistId) || {
                                      id: rel.artistId,
                                      name: rel.artistName,
                                      artworkUrl: rel.artworkUrl,
                                      albumCount: 1,
                                    };
                                    return (
                                      <button
                                        key={rel.id}
                                        type="button"
                                        onClick={() => openArtistDiscography(artist, rel)}
                                        className="flex w-[108px] shrink-0 flex-col text-left cursor-pointer"
                                      >
                                        <img
                                          src={rel.artworkUrl}
                                          alt=""
                                          className="h-[108px] w-[108px] rounded-xl object-cover"
                                        />
                                        <span className="mt-1.5 truncate text-[11px] font-semibold">
                                          {rel.title}
                                        </span>
                                        <span className={`truncate text-[9.5px] tabular-nums ${mutedText}`}>
                                          {rel.releaseYear} · {rel.type === 'SINGLE' ? 'Single' : rel.type === 'EP' ? 'EP' : `${rel.tracks.length} tracks`}
                                        </span>
                                      </button>
                                    );
                                  })}
                                </div>
                              </div>
                            )}

                            {(() => {
                              const visibleTgIds = filteredRankedEntries
                                .filter((e): e is Extract<typeof e, { kind: 'TELEGRAM' }> => e.kind === 'TELEGRAM')
                                .map((e) => e.item.id);
                              const visibleYtIds = filteredRankedEntries
                                .filter((e): e is Extract<typeof e, { kind: 'YOUTUBE' }> => e.kind === 'YOUTUBE')
                                .map((e) => e.item.id);
                              const visibleCatIds = filteredRankedEntries
                                .filter((e): e is Extract<typeof e, { kind: 'CATALOG_TRACK' }> => e.kind === 'CATALOG_TRACK')
                                .map((e) => e.item.id);
                              const totalSelectable =
                                visibleTgIds.length + visibleYtIds.length + visibleCatIds.length;
                              const selectedVisible =
                                visibleTgIds.filter((id) => selectedTgIds.includes(id)).length +
                                visibleYtIds.filter((id) => selectedYtIds.includes(id)).length +
                                visibleCatIds.filter((id) => selectedSearchCatalogIds.includes(id)).length;
                              const totalSelected =
                                selectedTgIds.length +
                                selectedYtIds.length +
                                selectedSearchCatalogIds.length;
                              const allVisibleSelected =
                                totalSelectable > 0 && selectedVisible === totalSelectable;
                              if (totalSelected === 0 || totalSelectable === 0) return null;
                              return (
                                <div className={`flex items-center justify-between border-b ${borderCol} py-1.5`}>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      if (allVisibleSelected) {
                                        setSelectedTgIds([]);
                                        setSelectedYtIds([]);
                                        setSelectedSearchCatalogIds([]);
                                      } else {
                                        setSelectedTgIds(visibleTgIds);
                                        setSelectedYtIds(visibleYtIds);
                                        setSelectedSearchCatalogIds(visibleCatIds);
                                      }
                                    }}
                                    className="flex min-h-[36px] items-center gap-2 text-[11.5px] font-semibold cursor-pointer"
                                  >
                                    {allVisibleSelected ? (
                                      <CheckSquare className={`h-4 w-4 ${accentText}`} />
                                    ) : (
                                      <Square className={`h-4 w-4 ${mutedText}`} />
                                    )}
                                    <span className="tabular-nums">
                                      {allVisibleSelected
                                        ? `All selected (${totalSelectable})`
                                        : `Select all (${selectedVisible} / ${totalSelectable})`}
                                    </span>
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setSelectedTgIds([]);
                                      setSelectedYtIds([]);
                                      setSelectedSearchCatalogIds([]);
                                    }}
                                    className={`px-2 py-1 text-[11px] font-medium ${mutedText} cursor-pointer`}
                                  >
                                    Clear
                                  </button>
                                </div>
                              );
                            })()}

                            <div className={`divide-y ${dividerCol}`}>
                              {filteredRankedEntries.map((entry, idx) => {
                                const isTop = idx === 0 && entry.score >= 35;
                                if (entry.kind === 'ARTIST') {
                                  const artist = entry.item;
                                  return (
                                    <button
                                      key={entry.key}
                                      type="button"
                                      onClick={() => openArtistDiscography(artist)}
                                      className="flex w-full items-center gap-3 py-2.5 text-left cursor-pointer"
                                    >
                                      <img
                                        src={artist.artworkUrl}
                                        alt=""
                                        className="h-11 w-11 shrink-0 rounded-full object-cover"
                                      />
                                      <div className="min-w-0 flex-1">
                                        <p className="truncate text-[12.5px] font-semibold">{artist.name}</p>
                                        <p className={`truncate text-[10.5px] ${isTop ? accentText : mutedText}`}>
                                          {isTop ? 'Top match · ' : ''}Artist · Browse discography
                                        </p>
                                      </div>
                                      <ChevronRight className={`h-4 w-4 shrink-0 ${mutedText}`} />
                                    </button>
                                  );
                                }
                                if (entry.kind === 'ALBUM') {
                                  const rel = entry.item;
                                  const artistObj = catalogMatches.artists.find((a) => a.id === rel.artistId) || {
                                    id: rel.artistId,
                                    name: rel.artistName,
                                    artworkUrl: rel.artworkUrl,
                                    albumCount: 1,
                                  };
                                  return (
                                    <button
                                      key={entry.key}
                                      type="button"
                                      onClick={() => openArtistDiscography(artistObj, rel)}
                                      className="flex w-full items-center gap-3 py-2.5 text-left cursor-pointer"
                                    >
                                      <img
                                        src={rel.artworkUrl}
                                        alt=""
                                        className="h-11 w-11 shrink-0 rounded-lg object-cover"
                                      />
                                      <div className="min-w-0 flex-1">
                                        <p className="truncate text-[12.5px] font-semibold">{rel.title}</p>
                                        <p className={`truncate text-[10.5px] tabular-nums ${isTop ? accentText : mutedText}`}>
                                          {isTop ? 'Top match · ' : ''}{rel.type} · {rel.artistName} · {rel.releaseYear} · {rel.tracks.length} tracks
                                        </p>
                                      </div>
                                      <ChevronRight className={`h-4 w-4 shrink-0 ${mutedText}`} />
                                    </button>
                                  );
                                }
                                if (entry.kind === 'CATALOG_TRACK') {
                                  const track = entry.item;
                                  const catChecked = selectedSearchCatalogIds.includes(track.id);
                                  const savedPreset =
                                    OUTPUT_PRESETS.find((p) => p.id === defaultPresetId) || OUTPUT_PRESETS[2];
                                  const effectiveCatPreset =
                                    savedPreset.category === 'VIDEO'
                                      ? OUTPUT_PRESETS.find((p) => p.id === 'audio_mp3_320') || OUTPUT_PRESETS[2]
                                      : savedPreset;
                                  const activePresetLabel = effectiveCatPreset.label;
                                  return (
                                    <div key={entry.key} className="relative flex items-center gap-1 py-2">
                                      <button
                                        type="button"
                                        onClick={() => {
                                          setOpenSearchMenuKey(null);
                                          setSelectedSearchCatalogIds((prev) =>
                                            prev.includes(track.id)
                                              ? prev.filter((id) => id !== track.id)
                                              : [...prev, track.id]
                                          );
                                        }}
                                        aria-label={catChecked ? 'Deselect track' : 'Select track'}
                                        className={`flex h-11 w-11 shrink-0 items-center justify-center cursor-pointer ${
                                          catChecked ? accentText : mutedText
                                        }`}
                                      >
                                        {catChecked ? (
                                          <CheckSquare className="h-4 w-4" />
                                        ) : (
                                          <Square className="h-4 w-4" />
                                        )}
                                      </button>
                                      <button
                                        type="button"
                                        onClick={() =>
                                          playMedia({
                                            id: `prev_${track.id}`,
                                            name: `${track.title}.mp3`,
                                            extension: 'mp3',
                                            sizeBytes: 0,
                                            durationSeconds: track.durationSeconds,
                                            thumbnail: track.artworkUrl,
                                            folderId: null,
                                            inSavedMessages: false,
                                            isCloudOnly: true,
                                            isOnlinePreview: true,
                                            albumName: track.albumTitle,
                                            sourceLabel: `${track.artist} · ${track.source || 'Catalog'}`,
                                          })
                                        }
                                        className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                                      >
                                        <img
                                          src={track.artworkUrl}
                                          alt=""
                                          className="h-11 w-11 shrink-0 rounded-lg object-cover"
                                        />
                                        <div className="min-w-0 flex-1">
                                          <p className="truncate text-[12.5px] font-medium">{track.title}</p>
                                          <p className={`truncate text-[10.5px] tabular-nums ${isTop ? accentText : mutedText}`}>
                                            {isTop ? 'Top match · ' : ''}{track.source || 'Catalog'} · {track.artist} · {formatDuration(track.durationSeconds)}
                                          </p>
                                        </div>
                                      </button>
                                      <div className="relative shrink-0">
                                        <button
                                          type="button"
                                          onClick={() =>
                                            setOpenSearchMenuKey((prev) => (prev === entry.key ? null : entry.key))
                                          }
                                          className={`flex h-11 w-11 items-center justify-center rounded-lg cursor-pointer ${mutedText}`}
                                          aria-label="More options"
                                        >
                                          <MoreVertical className="h-4 w-4" />
                                        </button>
                                        {openSearchMenuKey === entry.key && (
                                          <>
                                            <div
                                              className="fixed inset-0 z-30"
                                              onClick={() => setOpenSearchMenuKey(null)}
                                            />
                                            <div
                                              className={`absolute right-0 top-10 z-40 w-52 rounded-xl border ${borderCol} ${surface} py-1 shadow-xl`}
                                            >
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  playMedia({
                                                    id: `prev_${track.id}`,
                                                    name: `${track.title}.mp3`,
                                                    extension: 'mp3',
                                                    sizeBytes: 0,
                                                    durationSeconds: track.durationSeconds,
                                                    thumbnail: track.artworkUrl,
                                                    folderId: null,
                                                    inSavedMessages: false,
                                                    isCloudOnly: true,
                                                    isOnlinePreview: true,
                                                    albumName: track.albumTitle,
                                                    sourceLabel: `${track.artist} · ${track.source || 'Catalog'}`,
                                                  });
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <Play className="h-3.5 w-3.5 shrink-0" />
                                                Play / stream
                                              </button>
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  const safeArtist = sanitizeFolderName(track.artist);
                                                  const safeAlbum = track.albumTitle ? sanitizeFolderName(track.albumTitle) : '';
                                                  const relSubpath = safeAlbum ? `${safeArtist}/${safeAlbum}` : safeArtist;
                                                  const ext = effectiveCatPreset.extension;
                                                  const bytesPerSecEstimate =
                                                    ext === 'flac' ? 115_000 : ext === 'opus' ? 20_000 : ext === 'm4a' ? 24_000 : 40_000;
                                                  const newJob: DownloadJob = {
                                                    id: `cat1_${Date.now()}`,
                                                    source: 'YOUTUBE_LINK',
                                                    title: track.trackNumber > 0 ? `${String(track.trackNumber).padStart(2, '0')} - ${track.title}` : track.title,
                                                    isVideo: false,
                                                    extension: ext,
                                                    sizeBytes: Math.max(4_200_000, Math.round((track.durationSeconds || 210) * bytesPerSecEstimate)),
                                                    bytesDownloaded: 0,
                                                    bytesPerSec: 0,
                                                    etaSeconds: 3,
                                                    progress: 4,
                                                    status: 'QUEUED',
                                                    phase: 'QUEUED',
                                                    statusLine: `Queued → ${relSubpath}`,
                                                    thumbnail: track.artworkUrl,
                                                    targetFolderId: currentFolderId,
                                                    targetPlaylistId: null,
                                                    subfolderName: relSubpath,
                                                    albumName: track.albumTitle,
                                                    artistName: track.artist,
                                                    releaseYear: track.releaseYear,
                                                  };
                                                  setJobs((prev) => [newJob, ...prev]);
                                                  setActiveTab('search');
                                                  setSearchSegment('downloads');
                                                  showToast(`Queued ${activePresetLabel}`);
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <Download className="h-3.5 w-3.5 shrink-0" />
                                                Download ({activePresetLabel})
                                              </button>
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  setSearchNewPlaylistName('');
                                                  setPlaylistTargetSearch({ kind: 'cat', item: track });
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <ListMusic className="h-3.5 w-3.5 shrink-0" />
                                                Add to playlist…
                                              </button>
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  shareSearchLink(
                                                    track.title,
                                                    `https://www.deezer.com/search/${encodeURIComponent(`${track.artist} ${track.title}`)}`
                                                  );
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <Share2 className="h-3.5 w-3.5 shrink-0" />
                                                Share link
                                              </button>
                                            </div>
                                          </>
                                        )}
                                      </div>
                                    </div>
                                  );
                                }
                                if (entry.kind === 'TORRENT') {
                                  const tor = entry.item;
                                  return (
                                    <button
                                      key={entry.key}
                                      type="button"
                                      onClick={() => inspectTorrentResult(tor)}
                                      className="flex w-full items-center gap-3 py-2.5 text-left cursor-pointer"
                                    >
                                      <div className={`flex h-11 w-11 shrink-0 items-center justify-center rounded-lg ${isDark ? 'bg-[#1DB954]/15 text-[#1DB954]' : 'bg-[#15803D]/15 text-[#15803D]'}`}>
                                        <Link2 className="h-5 w-5" />
                                      </div>
                                      <div className="min-w-0 flex-1">
                                        <p className="truncate text-[12.5px] font-semibold">{tor.title}</p>
                                        <p className={`truncate text-[10.5px] tabular-nums ${isTop ? accentText : mutedText}`}>
                                          {isTop ? 'Top match · ' : ''}Torrent · {tor.files.length} files · {formatFileSize(tor.sizeBytes)} · {tor.seeders} seeds
                                        </p>
                                      </div>
                                      <span className={`shrink-0 rounded-md border ${borderCol} px-2 py-1 text-[10px] font-semibold ${accentText}`}>
                                        Files
                                      </span>
                                    </button>
                                  );
                                }
                                if (entry.kind === 'LIBRARY') {
                                  const item = entry.item;
                                  return (
                                    <button
                                      key={entry.key}
                                      type="button"
                                      onClick={() => playMedia(item, items)}
                                      className="flex w-full items-center gap-3 py-2.5 text-left cursor-pointer"
                                    >
                                      <img
                                        src={item.thumbnail}
                                        alt=""
                                        className="h-11 w-11 shrink-0 rounded-lg object-cover"
                                      />
                                      <div className="min-w-0 flex-1">
                                        <p className="truncate text-[12.5px] font-medium">
                                          {item.name.replace(/\.[^.]+$/, '')}
                                        </p>
                                        <p className={`truncate text-[10.5px] tabular-nums ${isTop ? accentText : mutedText}`}>
                                          {isTop ? 'Top match · ' : ''}Library · {item.extension.toUpperCase()}
                                          {item.albumName ? ` · ${item.albumName}` : ''}
                                        </p>
                                      </div>
                                      <Play className="h-3.5 w-3.5 shrink-0" />
                                    </button>
                                  );
                                }
                                if (entry.kind === 'TELEGRAM') {
                                  const tg = entry.item;
                                  const checked = selectedTgIds.includes(tg.id);
                                  const sourceLabel = tg.isSavedMessages
                                    ? 'Saved Messages'
                                    : tg.isPublicChannel
                                    ? `Public · ${tg.chatTitle}`
                                    : tg.chatTitle;
                                  return (
                                    <div key={entry.key} className="relative flex items-center gap-1 py-2">
                                      <button
                                        type="button"
                                        onClick={() => {
                                          setOpenSearchMenuKey(null);
                                          setSelectedTgIds((prev) =>
                                            prev.includes(tg.id)
                                              ? prev.filter((id) => id !== tg.id)
                                              : [...prev, tg.id]
                                          );
                                        }}
                                        aria-label={checked ? 'Deselect file' : 'Select file'}
                                        className={`flex h-11 w-11 shrink-0 items-center justify-center cursor-pointer ${
                                          checked ? accentText : mutedText
                                        }`}
                                      >
                                        {checked ? <CheckSquare className="h-4 w-4" /> : <Square className="h-4 w-4" />}
                                      </button>
                                      <button
                                        type="button"
                                        onClick={() =>
                                          playMedia({
                                            id: tg.id,
                                            name: `${tg.title}.${tg.extension}`,
                                            extension: tg.extension === 'flac' ? 'mp3' : tg.extension === 'mkv' ? 'mp4' : tg.extension,
                                            sizeBytes: tg.sizeBytes,
                                            durationSeconds: tg.durationSeconds,
                                            thumbnail: tg.thumbnail,
                                            folderId: null,
                                            inSavedMessages: tg.isSavedMessages,
                                            isCloudOnly: true,
                                            sourceLabel,
                                          })
                                        }
                                        className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                                      >
                                        <img
                                          src={tg.thumbnail}
                                          alt=""
                                          className="h-11 w-11 shrink-0 rounded-lg object-cover"
                                        />
                                        <div className="min-w-0 flex-1">
                                          <p className="truncate text-[12.5px] font-medium">{tg.title}</p>
                                          <p className={`truncate text-[10.5px] tabular-nums ${isTop ? accentText : mutedText}`}>
                                            {isTop ? 'Top match · ' : ''}{sourceLabel} · {formatDuration(tg.durationSeconds)} · {formatFileSize(tg.sizeBytes)}
                                          </p>
                                        </div>
                                      </button>
                                      <div className="relative shrink-0">
                                        <button
                                          type="button"
                                          onClick={() =>
                                            setOpenSearchMenuKey((prev) => (prev === entry.key ? null : entry.key))
                                          }
                                          className={`flex h-11 w-11 items-center justify-center rounded-lg cursor-pointer ${mutedText}`}
                                          aria-label="More options"
                                        >
                                          <MoreVertical className="h-4 w-4" />
                                        </button>
                                        {openSearchMenuKey === entry.key && (
                                          <>
                                            <div
                                              className="fixed inset-0 z-30"
                                              onClick={() => setOpenSearchMenuKey(null)}
                                            />
                                            <div
                                              className={`absolute right-0 top-10 z-40 w-48 rounded-xl border ${borderCol} ${surface} py-1 shadow-xl`}
                                            >
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  playMedia({
                                                    id: tg.id,
                                                    name: `${tg.title}.${tg.extension}`,
                                                    extension: tg.extension === 'flac' ? 'mp3' : tg.extension === 'mkv' ? 'mp4' : tg.extension,
                                                    sizeBytes: tg.sizeBytes,
                                                    durationSeconds: tg.durationSeconds,
                                                    thumbnail: tg.thumbnail,
                                                    folderId: null,
                                                    inSavedMessages: tg.isSavedMessages,
                                                    isCloudOnly: true,
                                                    sourceLabel,
                                                  });
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <Play className="h-3.5 w-3.5 shrink-0" />
                                                Play / stream
                                              </button>
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  downloadTelegramBatch([tg]);
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <Download className="h-3.5 w-3.5 shrink-0" />
                                                Download
                                              </button>
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  playMedia({
                                                    id: tg.id,
                                                    name: `${tg.title}.${tg.extension}`,
                                                    extension: tg.extension === 'flac' ? 'mp3' : tg.extension === 'mkv' ? 'mp4' : tg.extension,
                                                    sizeBytes: tg.sizeBytes,
                                                    durationSeconds: tg.durationSeconds,
                                                    thumbnail: tg.thumbnail,
                                                    folderId: null,
                                                    inSavedMessages: tg.isSavedMessages,
                                                    isCloudOnly: true,
                                                    sourceLabel,
                                                  });
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <ExternalLink className="h-3.5 w-3.5 shrink-0" />
                                                Preview &amp; details
                                              </button>
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  setSearchNewPlaylistName('');
                                                  setPlaylistTargetSearch({ kind: 'tg', item: tg });
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <ListMusic className="h-3.5 w-3.5 shrink-0" />
                                                Add to playlist…
                                              </button>
                                              <button
                                                type="button"
                                                onClick={() => {
                                                  setOpenSearchMenuKey(null);
                                                  shareSearchLink(tg.title, `https://t.me/s/${tg.chatTitle.replace(/\W+/g, '').toLowerCase() || 'teletube'}`);
                                                }}
                                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                              >
                                                <Share2 className="h-3.5 w-3.5 shrink-0" />
                                                Share link
                                              </button>
                                            </div>
                                          </>
                                        )}
                                      </div>
                                    </div>
                                  );
                                }
                                const res = entry.item;
                                const ytChecked = selectedYtIds.includes(res.id);
                                const activePresetLabel =
                                  (OUTPUT_PRESETS.find((p) => p.id === defaultPresetId) || OUTPUT_PRESETS[2]).label;
                                return (
                                  <div key={entry.key} className="relative flex items-center gap-1 py-2">
                                    <button
                                      type="button"
                                      onClick={() => {
                                        setOpenSearchMenuKey(null);
                                        setSelectedYtIds((prev) =>
                                          prev.includes(res.id)
                                            ? prev.filter((id) => id !== res.id)
                                            : [...prev, res.id]
                                        );
                                      }}
                                      className={`flex h-11 w-11 shrink-0 items-center justify-center cursor-pointer ${
                                        ytChecked ? accentText : mutedText
                                      }`}
                                      aria-label={ytChecked ? 'Deselect YouTube video' : 'Select YouTube video'}
                                    >
                                      {ytChecked ? <CheckSquare className="h-4 w-4" /> : <Square className="h-4 w-4" />}
                                    </button>
                                    <button
                                      type="button"
                                      onClick={() => handleQuickOrPopupDownload(res)}
                                      className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                                    >
                                      <img
                                        src={res.thumbnail}
                                        alt=""
                                        className="h-11 w-14 shrink-0 rounded-lg object-cover"
                                      />
                                      <div className="min-w-0 flex-1">
                                        <p className="truncate text-[12.5px] font-medium">{res.title}</p>
                                        <p className={`truncate text-[10.5px] tabular-nums ${isTop ? accentText : mutedText}`}>
                                          {isTop ? 'Top match · ' : ''}YouTube · {res.channel} · {formatDuration(res.durationSeconds)}
                                        </p>
                                      </div>
                                    </button>
                                    <div className="relative shrink-0">
                                      <button
                                        type="button"
                                        onClick={() =>
                                          setOpenSearchMenuKey((prev) => (prev === entry.key ? null : entry.key))
                                        }
                                        aria-label="More options"
                                        className={`flex h-11 w-11 items-center justify-center rounded-lg cursor-pointer ${mutedText}`}
                                      >
                                        <MoreVertical className="h-4 w-4" />
                                      </button>
                                      {openSearchMenuKey === entry.key && (
                                        <>
                                          <div
                                            className="fixed inset-0 z-30"
                                            onClick={() => setOpenSearchMenuKey(null)}
                                          />
                                          <div
                                            className={`absolute right-0 top-10 z-40 w-52 rounded-xl border ${borderCol} ${surface} py-1 shadow-xl`}
                                          >
                                            <button
                                              type="button"
                                              onClick={() => {
                                                setOpenSearchMenuKey(null);
                                                playMedia({
                                                  id: `ytprev_${res.id}`,
                                                  name: `${res.title}.mp3`,
                                                  extension: 'mp3',
                                                  sizeBytes: 0,
                                                  durationSeconds: res.durationSeconds,
                                                  thumbnail: res.thumbnail,
                                                  folderId: null,
                                                  inSavedMessages: false,
                                                  isCloudOnly: true,
                                                  isOnlinePreview: true,
                                                  sourceLabel: `YouTube · ${res.channel}`,
                                                });
                                              }}
                                              className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                            >
                                              <Play className="h-3.5 w-3.5 shrink-0" />
                                              Play / stream
                                            </button>
                                            <button
                                              type="button"
                                              onClick={() => {
                                                setOpenSearchMenuKey(null);
                                                quickDownloadYoutubeOneTap(res);
                                              }}
                                              className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                            >
                                              <Download className="h-3.5 w-3.5 shrink-0" />
                                              Download ({activePresetLabel})
                                            </button>
                                            <button
                                              type="button"
                                              onClick={() => {
                                                setOpenSearchMenuKey(null);
                                                openPreview(res);
                                              }}
                                              className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                            >
                                              <Sliders className="h-3.5 w-3.5 shrink-0" />
                                              Preview &amp; formats…
                                            </button>
                                            <button
                                              type="button"
                                              onClick={() => {
                                                setOpenSearchMenuKey(null);
                                                setSearchNewPlaylistName('');
                                                setPlaylistTargetSearch({ kind: 'yt', item: res });
                                              }}
                                              className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                            >
                                              <ListMusic className="h-3.5 w-3.5 shrink-0" />
                                              Add to playlist…
                                            </button>
                                            <button
                                              type="button"
                                              onClick={() => {
                                                setOpenSearchMenuKey(null);
                                                shareSearchLink(res.title, res.url);
                                              }}
                                              className="flex w-full items-center gap-2.5 px-3 py-2 text-left text-[11.5px] font-medium hover:bg-white/5 cursor-pointer"
                                            >
                                              <Share2 className="h-3.5 w-3.5 shrink-0" />
                                              Share link
                                            </button>
                                          </div>
                                        </>
                                      )}
                                    </div>
                                  </div>
                                );
                              })}
                            </div>

                            {filteredRankedEntries.length === 0 && (
                              <p className={`py-8 text-center text-xs ${mutedText}`}>
                                No {searchFilter.toLowerCase()} matches for &ldquo;{query.trim()}&rdquo;.
                              </p>
                            )}

                            {(tgHasMore || tgLoadingMore) && (searchFilter === 'ALL' || searchFilter === 'TELEGRAM') && (
                              <button
                                type="button"
                                disabled={tgLoadingMore}
                                onClick={handleLoadMoreTelegram}
                                className={`mt-2 flex w-full items-center justify-center gap-1.5 rounded-xl border ${borderCol} ${surface} py-2.5 text-[11px] font-semibold cursor-pointer disabled:opacity-60`}
                              >
                                <RefreshCw className={`h-3.5 w-3.5 ${tgLoadingMore ? 'animate-spin' : ''}`} />
                                {tgLoadingMore ? 'Scanning more channels…' : 'Load More Telegram Results'}
                              </button>
                            )}
                          </>
                        )}
                      </div>
                    )}
                  </div>
                )}

                {/* TAB 2: LIBRARY */}
                {activeTab === 'library' && (
                  <div className="px-4 pb-6 pt-2">
                    <input
                      ref={addFileInputRef}
                      type="file"
                      accept="audio/*,video/*"
                      className="hidden"
                      onChange={(e) => {
                        handleLocalFilePicked(e.target.files?.[0], false);
                        e.target.value = '';
                      }}
                    />
                    <input
                      ref={uploadCloudInputRef}
                      type="file"
                      accept="audio/*,video/*"
                      className="hidden"
                      onChange={(e) => {
                        handleLocalFilePicked(e.target.files?.[0], true);
                        e.target.value = '';
                      }}
                    />
                    <input
                      ref={addFolderInputRef}
                      type="file"
                      {...({ webkitdirectory: '', directory: '' } as React.InputHTMLAttributes<HTMLInputElement>)}
                      multiple
                      className="hidden"
                      onChange={(e) => {
                        handleLocalFolderPicked(e.target.files);
                        e.target.value = '';
                      }}
                    />
                    <div className="flex items-center justify-between">
                      <h1 className="font-display text-2xl font-bold tracking-[-0.03em]">Library</h1>
                      <div className="relative flex items-center gap-0.5">
                        {libraryMode === 'FOLDERS' && (
                          <button
                            type="button"
                            onClick={() => {
                              setSelectionMode((cur) => !cur);
                              setSelectedItemIds([]);
                            }}
                            className={`rounded-lg p-1.5 cursor-pointer ${selectionMode ? accentText : mutedText}`}
                            aria-label="Multi-select files"
                            title="Multi-select files"
                          >
                            <CheckSquare className="h-4 w-4" />
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => triggerCloudSync(false)}
                          disabled={isCloudSyncing}
                          className={`rounded-lg p-1.5 cursor-pointer ${isCloudSyncing ? accentText : mutedText}`}
                          aria-label="Refresh Device and Cloud"
                          title="Refresh Device & Telegram Cloud"
                        >
                          <RefreshCw className={`h-4 w-4 ${isCloudSyncing ? 'animate-spin' : ''}`} />
                        </button>
                        <button
                          type="button"
                          onClick={() => setShowLibraryAddMenu((cur) => !cur)}
                          className="rounded-lg p-1.5 cursor-pointer"
                          aria-label="Add to library"
                        >
                          <Plus className="h-5 w-5" />
                        </button>
                        {showLibraryAddMenu && (
                          <div
                            className={`absolute right-0 top-9 z-40 w-52 rounded-2xl border ${borderCol} ${surface} p-1.5 shadow-2xl text-xs`}
                          >
                            <button
                              type="button"
                              onClick={() => {
                                setShowLibraryAddMenu(false);
                                addFileInputRef.current?.click();
                              }}
                              className={`flex w-full items-center gap-2.5 rounded-xl px-2.5 py-2 text-left cursor-pointer ${
                                isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                              }`}
                            >
                              <FileAudio className="h-3.5 w-3.5" /> Add File
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setShowLibraryAddMenu(false);
                                addFolderInputRef.current?.click();
                              }}
                              className={`flex w-full items-center gap-2.5 rounded-xl px-2.5 py-2 text-left cursor-pointer ${
                                isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                              }`}
                            >
                              <FolderOpen className="h-3.5 w-3.5" /> Add Local Folder…
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setShowLibraryAddMenu(false);
                                setCreateName('');
                                setCreateDialog('folder');
                              }}
                              className={`flex w-full items-center gap-2.5 rounded-xl px-2.5 py-2 text-left cursor-pointer ${
                                isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                              }`}
                            >
                              <FolderPlus className="h-3.5 w-3.5" /> New Folder
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setShowLibraryAddMenu(false);
                                setCreateName('');
                                setCreateDialog('playlist');
                              }}
                              className={`flex w-full items-center gap-2.5 rounded-xl px-2.5 py-2 text-left cursor-pointer ${
                                isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                              }`}
                            >
                              <ListMusic className="h-3.5 w-3.5" /> New Playlist
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setShowLibraryAddMenu(false);
                                uploadCloudInputRef.current?.click();
                              }}
                              className={`flex w-full items-center gap-2.5 rounded-xl px-2.5 py-2 text-left cursor-pointer ${
                                isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                              }`}
                            >
                              <CloudUpload className="h-3.5 w-3.5 text-[#2AABEE]" /> Upload to Telegram Cloud
                            </button>
                          </div>
                        )}
                      </div>
                    </div>

                    <p className={`mt-0.5 text-[10.5px] tabular-nums ${mutedText}`}>
                      {isCloudSyncing
                        ? 'Syncing local files & Telegram Cloud…'
                        : `${items.filter((i) => !i.isCloudOnly && !i.inSavedMessages).length} device · ${
                            items.filter((i) => i.isCloudOnly && i.inSavedMessages).length
                          } cloud · ${items.filter((i) => !i.isCloudOnly && i.inSavedMessages).length} synced`}
                    </p>

                    <div className={`mt-2 flex items-center gap-2 rounded-xl border ${borderCol} ${surface} px-3 py-2`}>
                      <Search className={`h-3.5 w-3.5 shrink-0 ${mutedText}`} />
                      <input
                        name="teletube_library_filter"
                        autoComplete="off"
                        autoCorrect="off"
                        autoCapitalize="none"
                        spellCheck={false}
                        value={libraryFilter}
                        onChange={(e) => setLibraryFilter(e.target.value)}
                        placeholder="Filter folders, playlists, files"
                        className="w-full bg-transparent text-xs outline-none placeholder:text-[#787886]"
                      />
                      {libraryFilter && (
                        <button
                          type="button"
                          onClick={() => setLibraryFilter('')}
                          className={`${mutedText} cursor-pointer`}
                          aria-label="Clear filter"
                        >
                          <X className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>

                    {/* Quiet Dual-Sync status row (auto + manual refresh for local & Telegram Cloud) */}
                    <div className={`mt-2 flex items-center justify-between gap-2 rounded-xl border ${borderCol} ${surface} px-3 py-1.5`}>
                      <div className="flex min-w-0 items-center gap-2">
                        <Cloud className="h-3.5 w-3.5 shrink-0 text-[#2AABEE]" />
                        <p className={`truncate text-[10.5px] tabular-nums ${mutedText}`}>
                          Auto-synced · {Math.max(1, Math.round((Date.now() - cloudLastSyncAt) / 60000))}m ago
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => triggerCloudSync(false)}
                        disabled={isCloudSyncing}
                        className={`inline-flex shrink-0 items-center gap-1 whitespace-nowrap text-[10.5px] font-semibold cursor-pointer ${accentText} disabled:opacity-60`}
                      >
                        <RefreshCw className={`h-3 w-3 ${isCloudSyncing ? 'animate-spin' : ''}`} />
                        {isCloudSyncing ? 'Syncing' : 'Sync'}
                      </button>
                    </div>

                    {/* Typographic switch */}
                    <div className={`mt-3 flex gap-5 border-b ${borderCol} overflow-x-auto`}>
                      {(
                        [
                          { id: 'FOLDERS', label: 'Folders' },
                          { id: 'PLAYLISTS', label: 'Playlists' },
                          { id: 'SMART', label: 'Smart' },
                          { id: 'INSIGHTS', label: 'Insights' },
                        ] as const
                      ).map((tab) => {
                        const active = libraryMode === tab.id;
                        return (
                          <button
                            key={tab.id}
                            type="button"
                            onClick={() => setLibraryMode(tab.id)}
                            className={`relative shrink-0 whitespace-nowrap pb-2 text-xs font-semibold cursor-pointer ${
                              active ? '' : mutedText
                            }`}
                          >
                            {tab.label}
                            {active && (
                              <span className={`absolute inset-x-0 bottom-0 h-[2.5px] rounded-full ${accentBg}`} />
                            )}
                          </button>
                        );
                      })}
                    </div>

                    {libraryMode === 'FOLDERS' ? (
                      <div className="mt-2.5 pb-14 space-y-2">
                        {/* Library Media Filter Strip (All, Audio, Video, Cloud, Offline) */}
                        <div className="flex gap-1.5 overflow-x-auto pb-0.5">
                          {LIBRARY_MEDIA_FILTERS.map((mf) => {
                            const active = libraryMediaFilter === mf.id;
                            return (
                              <button
                                key={mf.id}
                                type="button"
                                onClick={() => setLibraryMediaFilter(mf.id)}
                                className={`shrink-0 rounded-lg border px-2.5 py-1 text-[10px] font-semibold cursor-pointer transition-colors ${
                                  active
                                    ? `${accentBg} border-transparent text-black`
                                    : `${borderCol} ${surface} ${mutedText}`
                                }`}
                              >
                                {mf.label}
                              </button>
                            );
                          })}
                        </div>

                        {/* Up Arrow + Scrollable Breadcrumbs + Open Folder + Select All + Sort selector (List-only, no Grid) */}
                        <div className="flex items-center justify-between gap-1.5">
                          {currentFolderId !== null && (
                            <button
                              type="button"
                              onClick={() => {
                                const cur = folders.find((f) => f.id === currentFolderId);
                                openFolderPreservingScroll(cur?.parentId ?? null);
                              }}
                              className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-lg border ${borderCol} ${surface} cursor-pointer`}
                              title="Parent folder"
                              aria-label="Up one folder"
                            >
                              <ArrowLeft className="h-3.5 w-3.5" />
                            </button>
                          )}
                          <div className="flex min-w-0 flex-1 items-center gap-1 overflow-x-auto whitespace-nowrap text-[11px]">
                            <button
                              type="button"
                              onClick={() => openFolderPreservingScroll(null)}
                              className={`shrink-0 cursor-pointer ${!currentFolderId ? 'font-semibold' : mutedText}`}
                            >
                              Root
                            </button>
                            {breadcrumbs.map((f) => (
                              <React.Fragment key={f.id}>
                                <span className={`shrink-0 ${mutedText}`}>/</span>
                                <button
                                  type="button"
                                  onClick={() => openFolderPreservingScroll(f.id)}
                                  className={`shrink-0 cursor-pointer ${
                                    f.id === currentFolderId ? 'font-semibold' : mutedText
                                  }`}
                                >
                                  {f.name}
                                </button>
                              </React.Fragment>
                            ))}
                          </div>
                          <button
                            type="button"
                            onClick={() => openLibraryFolderDialog(currentFolderId)}
                            className={`rounded-lg p-1 cursor-pointer ${mutedText}`}
                            title="Open Folder"
                            aria-label="Open Folder"
                          >
                            <FolderOpen className="h-3.5 w-3.5" />
                          </button>
                          {selectionMode && currentFolderItems.length > 0 && (
                            <button
                              type="button"
                              onClick={() => {
                                const visibleIds = currentFolderItems.map((i) => i.id);
                                const allSel = visibleIds.every((id) => selectedItemIds.includes(id));
                                setSelectedItemIds(allSel ? [] : visibleIds);
                              }}
                              className={`px-1.5 py-0.5 text-[10px] font-semibold cursor-pointer ${accentText}`}
                            >
                              {currentFolderItems.every((i) => selectedItemIds.includes(i.id)) ? 'Clear' : 'All'}
                            </button>
                          )}
                          <select
                            value={activeSortMode}
                            onChange={(e) => {
                              const m = e.target.value as FolderSortMode;
                              if (currentFolderId === null) setRootSortMode(m);
                              else {
                                setFolders((prev) =>
                                  prev.map((f) =>
                                    f.id === currentFolderId ? { ...f, sortMode: m } : f
                                  )
                                );
                              }
                            }}
                            className={`rounded-lg border ${borderCol} ${surface} px-2 py-1 text-[10px] outline-none cursor-pointer`}
                          >
                            <option value="MANUAL">Manual</option>
                            <option value="NEWEST">Newest</option>
                            <option value="NAME">Name</option>
                            <option value="SIZE">Size</option>
                            <option value="FORMAT">Format</option>
                          </select>
                        </div>

                        {childFolders.length === 0 && currentFolderItems.length === 0 && (
                          <div className={`rounded-2xl border ${borderCol} ${surface} p-4 text-center space-y-2`}>
                            <p className={`text-xs ${mutedText}`}>
                              {libraryFilter || libraryMediaFilter !== 'ALL'
                                ? 'No files match this filter.'
                                : 'This folder is empty.'}
                            </p>
                            {(libraryFilter || libraryMediaFilter !== 'ALL') && (
                              <button
                                type="button"
                                onClick={() => {
                                  setLibraryFilter('');
                                  setLibraryMediaFilter('ALL');
                                }}
                                className={`rounded-lg px-3 py-1 text-[11px] font-semibold cursor-pointer ${accentBg} text-black`}
                              >
                                Reset Filter
                              </button>
                            )}
                          </div>
                        )}

                        <div className={`divide-y ${dividerCol}`}>
                          {childFolders.map((folder) => {
                            const folderItems = items.filter((i) => i.folderId === folder.id);
                            const folderBytes = folderItems.reduce((acc, i) => acc + (i.sizeBytes || 0), 0);
                            return (
                              <div
                                key={folder.id}
                                className="relative flex items-center gap-3 py-2.5"
                              >
                                <button
                                  type="button"
                                  onClick={() => openFolderPreservingScroll(folder.id)}
                                  className="flex min-w-0 flex-1 items-center gap-3 text-left cursor-pointer"
                                >
                                  <div className={`flex h-10 w-10 items-center justify-center rounded-xl ${surfaceSubtle}`}>
                                    <Folder className="h-5 w-5" />
                                  </div>
                                  <div className="min-w-0 flex-1">
                                    <p className="truncate text-[13px] font-medium">{folder.name}</p>
                                    <p className={`text-[10px] tabular-nums ${mutedText}`}>
                                      {folderItems.length} item{folderItems.length === 1 ? '' : 's'}
                                      {folderBytes > 0 ? ` · ${formatFileSize(folderBytes)}` : ''}
                                    </p>
                                  </div>
                                </button>
                                <button
                                  type="button"
                                  onClick={() =>
                                    setFolderMenuId((cur) => (cur === folder.id ? null : folder.id))
                                  }
                                  className={`p-1.5 ${mutedText} cursor-pointer`}
                                  aria-label="Folder options"
                                >
                                  <MoreVertical className="h-4 w-4" />
                                </button>
                                {folderMenuId === folder.id && (
                                  <div
                                    className={`absolute right-0 top-11 z-30 w-44 rounded-2xl border ${borderCol} ${surface} p-1.5 shadow-2xl text-xs`}
                                  >
                                    <button
                                      type="button"
                                      onClick={() => {
                                        setFolderMenuId(null);
                                        openLibraryFolderDialog(folder.id);
                                      }}
                                      className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                        isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                      }`}
                                    >
                                      <FolderOpen className="h-3.5 w-3.5" /> Open Folder
                                    </button>
                                    <button
                                      type="button"
                                      onClick={() => {
                                        setFolderMenuId(null);
                                        setItems((prev) =>
                                          prev.map((x) =>
                                            x.folderId === folder.id
                                              ? {
                                                  ...x,
                                                  inSavedMessages: true,
                                                  cloudChannelTitle: 'TeleTube Cloud',
                                                }
                                              : x
                                          )
                                        );
                                        showToast(`Synced "${folder.name}" to TeleTube Cloud`);
                                      }}
                                      className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                        isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                      }`}
                                    >
                                      <CloudUpload className="h-3.5 w-3.5 text-[#2AABEE]" /> Sync Folder
                                    </button>
                                    <button
                                      type="button"
                                      onClick={() => {
                                        setFolderMenuId(null);
                                        setRenameFolderTarget(folder);
                                        setRenameFolderText(folder.name);
                                      }}
                                      className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                        isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                      }`}
                                    >
                                      <Pencil className="h-3.5 w-3.5" /> Rename Folder…
                                    </button>
                                    <button
                                      type="button"
                                      onClick={() => {
                                        setFolderMenuId(null);
                                        setFolders((prev) => prev.filter((f) => f.id !== folder.id));
                                        showToast(`Removed "${folder.name}"`);
                                      }}
                                      className="flex w-full items-center gap-2 rounded-lg px-2.5 py-2 text-rose-500 cursor-pointer hover:bg-rose-500/10"
                                    >
                                      <Trash2 className="h-3.5 w-3.5" /> Delete Folder
                                    </button>
                                  </div>
                                )}
                              </div>
                            );
                          })}

                          {currentFolderItems.map((item, idx) => {
                            const isSelected = selectedItemIds.includes(item.id);
                            return (
                            <div
                              key={item.id}
                              draggable={!selectionMode}
                              onDragStart={() => setDragIdx(idx)}
                              onDragOver={(e) => e.preventDefault()}
                              onDrop={() => {
                                if (dragIdx !== null) reorderFolderList(dragIdx, idx);
                                setDragIdx(null);
                              }}
                              className={`relative flex items-center gap-2 rounded-xl py-2.5 px-1 ${
                                isSelected
                                  ? isDark
                                    ? 'bg-[#2AABEE]/14'
                                    : 'bg-[#2AABEE]/10'
                                  : dragIdx === idx
                                  ? surfaceSubtle
                                  : ''
                              }`}
                            >
                              {selectionMode ? (
                                <button
                                  type="button"
                                  onClick={() => toggleSelectItem(item.id)}
                                  className={`p-0.5 cursor-pointer ${isSelected ? accentText : mutedText}`}
                                >
                                  {isSelected ? (
                                    <CheckSquare className="h-4 w-4" />
                                  ) : (
                                    <Square className="h-4 w-4" />
                                  )}
                                </button>
                              ) : (
                                <GripVertical className={`h-4 w-4 shrink-0 cursor-grab ${mutedText}`} />
                              )}
                              <button
                                type="button"
                                onClick={() =>
                                  selectionMode
                                    ? toggleSelectItem(item.id)
                                    : playMedia(item, currentFolderItems)
                                }
                                onContextMenu={(e) => {
                                  e.preventDefault();
                                  toggleSelectItem(item.id);
                                }}
                                className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                              >
                                <img
                                  src={item.thumbnail}
                                  alt=""
                                  className="h-10 w-10 shrink-0 rounded-lg object-cover"
                                />
                                <div className="min-w-0 flex-1">
                                  <p className="truncate text-[12px] font-medium">
                                    {item.name.replace(/\.[^.]+$/, '')}
                                  </p>
                                  <div className="mt-0.5 flex items-center gap-1.5 overflow-hidden">
                                    {renderSourceDotBadge(item)}
                                    <p className={`truncate text-[10px] tabular-nums ${mutedText}`}>
                                      {item.extension.toUpperCase()} · {formatFileSize(item.sizeBytes)}
                                      {item.albumName ? ` · ${item.albumName}` : ''}
                                      {item.isEncrypted ? ' · AES-256' : ''}
                                      {(item.splitPartCount || 0) > 1 ? ` · ${item.splitPartCount} parts` : ''}
                                    </p>
                                  </div>
                                </div>
                              </button>
                              <button
                                type="button"
                                onClick={() =>
                                  setMenuItemId((cur) => (cur === item.id ? null : item.id))
                                }
                                className={`p-1 ${mutedText} cursor-pointer`}
                              >
                                <MoreVertical className="h-4 w-4" />
                              </button>

                              {menuItemId === item.id && (
                                <div
                                  className={`absolute right-0 top-11 z-30 w-48 rounded-2xl border ${borderCol} ${surface} p-1.5 shadow-2xl text-xs`}
                                >
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setMenuItemId(null);
                                      if (item.isCloudOnly) {
                                        playMedia(item, currentFolderItems);
                                        showToast('Opening Cloud file in TeleTube Player…');
                                      } else {
                                        setOpenFileModal({
                                          id: item.id,
                                          source: item.inSavedMessages ? 'TELEGRAM_MEDIA' : 'YOUTUBE_LINK',
                                          title: item.name.replace(/\.[^.]+$/, ''),
                                          isVideo: item.extension === 'mp4',
                                          extension: item.extension,
                                          sizeBytes: item.sizeBytes,
                                          bytesDownloaded: item.sizeBytes,
                                          bytesPerSec: 0,
                                          etaSeconds: 0,
                                          progress: 100,
                                          status: 'COMPLETED',
                                          phase: 'DONE',
                                          statusLine: 'Ready in Downloads/TeleTube',
                                          displayPath: item.displayPath || `Downloads/TeleTube/${item.name}`,
                                          contentUri: `content://media/external/downloads/${item.id}`,
                                          targetFolderId: item.folderId,
                                          targetPlaylistId: null,
                                        });
                                      }
                                    }}
                                    className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                      isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                    }`}
                                  >
                                    <ExternalLink className="h-3.5 w-3.5" /> Open File
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setMenuItemId(null);
                                      openLibraryFolderDialog(item.folderId);
                                    }}
                                    className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                      isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                    }`}
                                  >
                                    <FolderOpen className="h-3.5 w-3.5" /> Open Containing Folder
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setMenuItemId(null);
                                      setFileDetailsItem(item);
                                    }}
                                    className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                      isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                    }`}
                                  >
                                    <Info className="h-3.5 w-3.5" /> File Info &amp; Details…
                                  </button>
                                  <div className={`my-1 border-t ${dividerCol}`} />
                                  {idx > 0 && (
                                    <button
                                      type="button"
                                      onClick={() => {
                                        reorderFolderList(idx, idx - 1);
                                        setMenuItemId(null);
                                      }}
                                      className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                        isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                      }`}
                                    >
                                      <ArrowUp className="h-3.5 w-3.5" /> Move Up
                                    </button>
                                  )}
                                  {idx < currentFolderItems.length - 1 && (
                                    <button
                                      type="button"
                                      onClick={() => {
                                        reorderFolderList(idx, idx + 1);
                                        setMenuItemId(null);
                                      }}
                                      className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                        isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                      }`}
                                    >
                                      <ArrowDown className="h-3.5 w-3.5" /> Move Down
                                    </button>
                                  )}
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setMoveSheetItem(item);
                                      setMenuItemId(null);
                                    }}
                                    className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                      isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                    }`}
                                  >
                                    <Folder className="h-3.5 w-3.5" /> Move to Folder…
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setRenameText(item.name.replace(/\.[^.]+$/, ''));
                                      setRenameDialogItem(item);
                                      setMenuItemId(null);
                                    }}
                                    className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                      isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                    }`}
                                  >
                                    <Pencil className="h-3.5 w-3.5" /> Rename File…
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setPlaylistSheetItem(item);
                                      setMenuItemId(null);
                                    }}
                                    className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                      isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                    }`}
                                  >
                                    <ListMusic className="h-3.5 w-3.5" /> Add to Playlist…
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      copyText(item.displayPath || `Downloads/TeleTube/${item.name}`);
                                      setMenuItemId(null);
                                    }}
                                    className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                      isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                    }`}
                                  >
                                    <Copy className="h-3.5 w-3.5" /> Copy Path
                                  </button>
                                  {item.inSavedMessages && (
                                    <button
                                      type="button"
                                      onClick={() => {
                                        showToast(
                                          `Opening ${item.telegramPostUrl || 'https://t.me/c/2194830192/41'}`
                                        );
                                        setMenuItemId(null);
                                      }}
                                      className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                        isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                      }`}
                                    >
                                      <Send className="h-3.5 w-3.5" /> Open in Telegram
                                    </button>
                                  )}
                                  <button
                                    type="button"
                                    onClick={() => {
                                      const postUrl =
                                        item.telegramPostUrl ||
                                        `https://t.me/c/2194830192/${60 + Math.floor(Math.random() * 90)}`;
                                      setItems((prev) =>
                                        prev.map((x) =>
                                          x.id === item.id
                                            ? {
                                                ...x,
                                                inSavedMessages: true,
                                                cloudChannelTitle: 'TeleTube Cloud',
                                                telegramPostUrl: postUrl,
                                              }
                                            : x
                                        )
                                      );
                                      showToast('Synced to TeleTube Cloud');
                                      setMenuItemId(null);
                                    }}
                                    className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-2 cursor-pointer ${
                                      isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                    }`}
                                  >
                                    <CloudUpload className="h-3.5 w-3.5" /> Sync to Cloud
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setDeleteDialogTarget({ item });
                                      setMenuItemId(null);
                                    }}
                                    className="flex w-full items-center gap-2 rounded-lg px-2.5 py-2 text-rose-500 cursor-pointer hover:bg-rose-500/10"
                                  >
                                    <Trash2 className="h-3.5 w-3.5" /> Delete…
                                  </button>
                                </div>
                              )}
                            </div>
                          );})}
                        </div>

                        {selectionMode && selectedItemIds.length > 0 && (
                          <div
                            className={`mt-3 rounded-2xl border ${borderCol} ${surface} p-2.5 shadow-xl space-y-1.5`}
                          >
                            <div className="flex items-center justify-between text-[10.5px]">
                              <span className="font-semibold tabular-nums">
                                {selectedItemIds.length} selected ·{' '}
                                {formatFileSize(
                                  items
                                    .filter((x) => selectedItemIds.includes(x.id))
                                    .reduce((s, x) => s + (x.sizeBytes || 0), 0)
                                )}
                              </span>
                              <button
                                type="button"
                                onClick={() => {
                                  setSelectionMode(false);
                                  setSelectedItemIds([]);
                                }}
                                className={`font-semibold cursor-pointer ${accentText}`}
                              >
                                Done
                              </button>
                            </div>
                            <div className="grid grid-cols-5 gap-1 pt-0.5 text-[10px]">
                              <button
                                type="button"
                                onClick={() => setBulkMoveIds(selectedItemIds)}
                                className={`flex flex-col items-center gap-1 rounded-xl py-1.5 cursor-pointer ${
                                  isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                }`}
                              >
                                <Folder className="h-3.5 w-3.5" />
                                <span>Move</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => setBulkPlaylistIds(selectedItemIds)}
                                className={`flex flex-col items-center gap-1 rounded-xl py-1.5 cursor-pointer ${
                                  isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                }`}
                              >
                                <ListMusic className="h-3.5 w-3.5" />
                                <span>Playlist</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  setItems((prev) =>
                                    prev.map((x) =>
                                      selectedItemIds.includes(x.id)
                                        ? {
                                            ...x,
                                            inSavedMessages: true,
                                            cloudChannelTitle: 'TeleTube Cloud',
                                          }
                                        : x
                                    )
                                  );
                                  showToast(`Queued ${selectedItemIds.length} files for TeleTube Cloud`);
                                  setSelectionMode(false);
                                  setSelectedItemIds([]);
                                }}
                                className={`flex flex-col items-center gap-1 rounded-xl py-1.5 text-[#2AABEE] cursor-pointer ${
                                  isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                }`}
                              >
                                <CloudUpload className="h-3.5 w-3.5" />
                                <span>Cloud</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  showToast(`Sharing ${selectedItemIds.length} selected files`);
                                }}
                                className={`flex flex-col items-center gap-1 rounded-xl py-1.5 cursor-pointer ${
                                  isDark ? 'hover:bg-white/5' : 'hover:bg-black/5'
                                }`}
                              >
                                <Share2 className="h-3.5 w-3.5" />
                                <span>Share</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => setBulkDeleteIds(selectedItemIds)}
                                className="flex flex-col items-center gap-1 rounded-xl py-1.5 text-rose-500 cursor-pointer hover:bg-rose-500/10"
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                                <span>Delete</span>
                              </button>
                            </div>
                          </div>
                        )}
                      </div>
                    ) : libraryMode === 'PLAYLISTS' ? (
                      <div className="mt-3">
                        {activePlaylistId ? (
                          (() => {
                            const pl = playlists.find((p) => p.id === activePlaylistId);
                            if (!pl) return null;
                            const tracks = pl.trackIds
                              .map((tid) => items.find((i) => i.id === tid))
                              .filter(Boolean) as LibraryFileItem[];
                            return (
                              <div>
                                <div className="mb-2 flex items-center justify-between">
                                  <button
                                    type="button"
                                    onClick={() => setActivePlaylistId(null)}
                                    className="text-sm font-semibold cursor-pointer"
                                  >
                                    ← {pl.name}
                                  </button>
                                  {tracks.length > 0 && (
                                    <button
                                      type="button"
                                      onClick={() => playMedia(tracks[0], tracks)}
                                      className={`inline-flex items-center gap-1 text-xs font-semibold cursor-pointer ${accentText}`}
                                    >
                                      <Play className="h-3.5 w-3.5" /> Play All
                                    </button>
                                  )}
                                </div>
                                <div className={`divide-y ${dividerCol}`}>
                                  {tracks.map((tr, idx) => (
                                    <div key={tr.id} className="flex items-center gap-2 py-2.5">
                                      <GripVertical className={`h-4 w-4 ${mutedText}`} />
                                      <button
                                        type="button"
                                        onClick={() => playMedia(tr, tracks)}
                                        className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                                      >
                                        <img
                                          src={tr.thumbnail}
                                          alt=""
                                          className="h-9 w-9 rounded-lg object-cover"
                                        />
                                        <div className="min-w-0 flex-1">
                                          <p className="truncate text-[12px] font-medium">
                                            {tr.name.replace(/\.[^.]+$/, '')}
                                          </p>
                                          {renderSourceDotBadge(tr)}
                                        </div>
                                      </button>
                                      {idx > 0 && (
                                        <button
                                          type="button"
                                          onClick={() => reorderPlaylistList(pl.id, idx, idx - 1)}
                                          className={`p-1 ${mutedText} cursor-pointer`}
                                        >
                                          <ArrowUp className="h-3.5 w-3.5" />
                                        </button>
                                      )}
                                      {idx < tracks.length - 1 && (
                                        <button
                                          type="button"
                                          onClick={() => reorderPlaylistList(pl.id, idx, idx + 1)}
                                          className={`p-1 ${mutedText} cursor-pointer`}
                                        >
                                          <ArrowDown className="h-3.5 w-3.5" />
                                        </button>
                                      )}
                                      <button
                                        type="button"
                                        onClick={() =>
                                          setPlaylists((prev) =>
                                            prev.map((p) =>
                                              p.id === pl.id
                                                ? { ...p, trackIds: p.trackIds.filter((id) => id !== tr.id) }
                                                : p
                                            )
                                          )
                                        }
                                        className={`p-1 ${mutedText} cursor-pointer`}
                                      >
                                        <Trash2 className="h-3.5 w-3.5" />
                                      </button>
                                    </div>
                                  ))}
                                </div>
                              </div>
                            );
                          })()
                        ) : (
                          <div className={`divide-y ${dividerCol}`}>
                            {playlists.map((pl) => (
                              <div key={pl.id} className="flex items-center gap-3 py-2.5">
                                <button
                                  type="button"
                                  onClick={() => setActivePlaylistId(pl.id)}
                                  className="flex min-w-0 flex-1 items-center gap-3 text-left cursor-pointer"
                                >
                                  <div className={`flex h-11 w-11 items-center justify-center rounded-xl ${surfaceSubtle}`}>
                                    <ListMusic className="h-5 w-5" />
                                  </div>
                                  <div>
                                    <p className="text-[13px] font-medium">{pl.name}</p>
                                    <p className={`text-[10px] ${mutedText}`}>
                                      {pl.trackIds.length} tracks
                                    </p>
                                  </div>
                                </button>
                                <button
                                  type="button"
                                  onClick={() =>
                                    setPlaylists((prev) => prev.filter((p) => p.id !== pl.id))
                                  }
                                  className={`p-1.5 ${mutedText} cursor-pointer`}
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                </button>
                              </div>
                            ))}
                          </div>
                        )}
                      </div>
                    ) : null}

                    {libraryMode === 'SMART' && (
                      <div className="mt-3 space-y-3">
                        <div className="flex gap-1.5 overflow-x-auto pb-1">
                          {SMART_PLAYLISTS.map((sp) => {
                            const active = selectedSmartPlaylist === sp.id;
                            return (
                              <button
                                key={sp.id}
                                type="button"
                                onClick={() => setSelectedSmartPlaylist(sp.id)}
                                className={`shrink-0 whitespace-nowrap rounded-lg border px-2.5 py-1.5 text-[10.5px] font-semibold cursor-pointer ${
                                  active
                                    ? `${accentBg} border-transparent text-black`
                                    : `${borderCol} ${surface} ${mutedText}`
                                }`}
                              >
                                {sp.title}
                              </button>
                            );
                          })}
                        </div>
                        <div className="flex items-center justify-between">
                          <div>
                            <p className="text-xs font-semibold">
                              {SMART_PLAYLISTS.find((s) => s.id === selectedSmartPlaylist)?.title}
                            </p>
                            <p className={`text-[10px] tabular-nums ${mutedText}`}>
                              {SMART_PLAYLISTS.find((s) => s.id === selectedSmartPlaylist)?.subtitle} ·{' '}
                              {smartPlaylistItems.length} tracks
                            </p>
                          </div>
                          {smartPlaylistItems.length > 0 && (
                            <button
                              type="button"
                              onClick={() => playMedia(smartPlaylistItems[0], smartPlaylistItems)}
                              className={`inline-flex items-center gap-1 whitespace-nowrap text-xs font-semibold cursor-pointer ${accentText}`}
                            >
                              <Play className="h-3.5 w-3.5" /> Play All
                            </button>
                          )}
                        </div>
                        <div className={`divide-y ${dividerCol}`}>
                          {smartPlaylistItems.length === 0 ? (
                            <p className={`py-8 text-center text-xs ${mutedText}`}>
                              No items match this smart playlist yet.
                            </p>
                          ) : (
                            smartPlaylistItems.map((item) => (
                              <button
                                key={item.id}
                                type="button"
                                onClick={() => playMedia(item, smartPlaylistItems)}
                                className="flex w-full items-center gap-2.5 py-2.5 text-left cursor-pointer"
                              >
                                <img
                                  src={item.thumbnail}
                                  alt=""
                                  className="h-10 w-10 shrink-0 rounded-lg object-cover"
                                />
                                <div className="min-w-0 flex-1">
                                  <p className="truncate text-[12px] font-medium">
                                    {item.name.replace(/\.[^.]+$/, '')}
                                  </p>
                                  <p className={`truncate text-[10px] tabular-nums ${mutedText}`}>
                                    {item.extension.toUpperCase()} · {formatFileSize(item.sizeBytes)}
                                    {item.playCount ? ` · ${item.playCount} plays` : ''}
                                    {item.isEncrypted ? ' · AES-256' : ''}
                                    {(item.splitPartCount || 0) > 1 ? ` · ${item.splitPartCount} parts` : ''}
                                  </p>
                                </div>
                                <Play className={`h-3.5 w-3.5 shrink-0 ${mutedText}`} />
                              </button>
                            ))
                          )}
                        </div>
                      </div>
                    )}

                    {libraryMode === 'INSIGHTS' && (
                      <div className="mt-3 space-y-3">
                        <div className="grid grid-cols-2 gap-2">
                          <div className={`rounded-2xl border ${borderCol} ${surface} p-3`}>
                            <p className={`text-[10px] font-medium ${mutedText}`}>Listening Time</p>
                            <p className="mt-0.5 font-display text-xl font-bold tabular-nums">
                              {Math.max(1, Math.round(storageAnalytics.totalListenSec / 60))}m
                            </p>
                            <p className={`text-[10px] tabular-nums ${mutedText}`}>
                              {storageAnalytics.totalPlays} total plays
                            </p>
                          </div>
                          <div className={`rounded-2xl border ${borderCol} ${surface} p-3`}>
                            <p className={`text-[10px] font-medium ${mutedText}`}>Cloud Vault</p>
                            <p className="mt-0.5 font-display text-xl font-bold tabular-nums">
                              {formatFileSize(storageAnalytics.cloudTotalBytes)}
                            </p>
                            <p className={`text-[10px] tabular-nums ${mutedText}`}>
                              {storageAnalytics.splitItemsCount} split ·{' '}
                              {formatFileSize(storageAnalytics.encryptedCloudBytes)} enc
                            </p>
                          </div>
                        </div>

                        <div className={`rounded-2xl border ${borderCol} ${surface} p-3`}>
                          <p className="mb-2 flex items-center gap-1.5 text-xs font-semibold">
                            <BarChart3 className={`h-3.5 w-3.5 ${accentText}`} /> Top Played
                          </p>
                          <div className={`divide-y ${dividerCol}`}>
                            {storageAnalytics.topTracks.map((tr, idx) => (
                              <button
                                key={tr.id}
                                type="button"
                                onClick={() => playMedia(tr, storageAnalytics.topTracks)}
                                className="flex w-full items-center gap-2.5 py-2 text-left cursor-pointer"
                              >
                                <span className={`w-4 text-[11px] font-bold tabular-nums ${mutedText}`}>
                                  {idx + 1}
                                </span>
                                <img
                                  src={tr.thumbnail}
                                  alt=""
                                  className="h-8 w-8 shrink-0 rounded-md object-cover"
                                />
                                <div className="min-w-0 flex-1">
                                  <p className="truncate text-[11.5px] font-medium">
                                    {tr.name.replace(/\.[^.]+$/, '')}
                                  </p>
                                  <p className={`text-[10px] tabular-nums ${mutedText}`}>
                                    {tr.extension.toUpperCase()} · {tr.playCount || 0} plays
                                  </p>
                                </div>
                              </button>
                            ))}
                          </div>
                        </div>
                      </div>
                    )}
                  </div>
                )}

                {/* TAB 1 (DOWNLOADS SEGMENT): GENUINE SYNCED DOWNLOADS */}
                {activeTab === 'search' && searchSegment === 'downloads' && (
                  <div className="px-4 pb-6 pt-2 space-y-3">
                    <div className="flex items-center justify-between">
                      <div>
                        <h1 className="font-display text-2xl font-bold tracking-[-0.03em]">Search</h1>
                        <p className={`text-[10px] ${mutedText}`}>Synced live with Library &amp; Telegram Cloud</p>
                      </div>
                      <div className="flex items-center gap-2.5">
                        {failedJobs.length > 0 && (
                          <button
                            type="button"
                            onClick={retryAllFailedJobs}
                            className="text-[11px] font-semibold text-rose-400 cursor-pointer"
                          >
                            Retry {failedJobs.length}
                          </button>
                        )}
                        {historyJobs.length > 0 && (
                          <button
                            type="button"
                            onClick={() =>
                              setJobs((prev) =>
                                prev.filter(
                                  (j) =>
                                    j.status === 'RUNNING' ||
                                    j.status === 'QUEUED' ||
                                    j.status === 'VERIFYING' ||
                                    j.status === 'PAUSED'
                                )
                              )
                            }
                            className={`text-[11px] font-medium cursor-pointer ${mutedText}`}
                          >
                            Clear done
                          </button>
                        )}
                      </div>
                    </div>

                    {/* Segmented Discover | Downloads Switch */}
                    <div className={`grid grid-cols-2 gap-1 rounded-xl ${isDark ? 'bg-white/[0.06]' : 'bg-black/[0.05]'} p-1`}>
                      <button
                        type="button"
                        onClick={() => setSearchSegment('discover')}
                        className={`flex h-9 items-center justify-center rounded-lg text-[11.5px] font-semibold cursor-pointer ${mutedText}`}
                      >
                        Discover
                      </button>
                      <button
                        type="button"
                        onClick={() => setSearchSegment('downloads')}
                        className={`flex h-9 items-center justify-center gap-1.5 rounded-lg text-[11.5px] font-semibold cursor-pointer ${surface} shadow-sm`}
                      >
                        <span>Downloads</span>
                        {activeCount > 0 && (
                          <span className={`flex h-4 min-w-[16px] items-center justify-center rounded-full px-1 text-[9px] font-bold text-black tabular-nums ${accentBg}`}>
                            {activeCount}
                          </span>
                        )}
                      </button>
                    </div>

                    {/* Live Dual-Lane Telemetry Strip */}
                    {activeCount > 0 && (
                      <div className={`flex items-center justify-between rounded-2xl border ${borderCol} ${surface} px-3.5 py-2.5`}>
                        <div className="flex items-center gap-3 text-[11px] font-semibold tabular-nums">
                          <span className={`inline-flex items-center gap-1 ${accentText}`}>
                            <ArrowDown className="h-3.5 w-3.5" />
                            {transferTelemetry.downloadBytesPerSec > 0
                              ? formatSpeed(transferTelemetry.downloadBytesPerSec)
                              : '0 KB/s'}
                          </span>
                          <span className="inline-flex items-center gap-1 text-sky-400">
                            <ArrowUp className="h-3.5 w-3.5" />
                            {transferTelemetry.uploadBytesPerSec > 0
                              ? formatSpeed(transferTelemetry.uploadBytesPerSec)
                              : '0 KB/s'}
                          </span>
                        </div>
                        {transferTelemetry.autoBoostActive && (
                          <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/15 px-2 py-0.5 text-[9.5px] font-bold text-amber-400">
                            <Zap className="h-3 w-3" /> Auto-Boost
                          </span>
                        )}
                      </div>
                    )}

                    <button
                      type="button"
                      onClick={() => showToast('Opening system Files → Downloads/TeleTube')}
                      className={`flex w-full items-center justify-center gap-2 rounded-xl border ${borderCol} ${surface} py-2.5 text-xs font-medium cursor-pointer`}
                    >
                      <FolderOpen className="h-4 w-4" /> Open Downloads Folder
                    </button>

                    {(activeJobs.length > 0 || pausedJobs.length > 0) && (
                      <div className="space-y-2.5">
                        <p className={`text-[11px] font-semibold ${mutedText}`}>
                          Active ({activeJobs.length + pausedJobs.length})
                        </p>
                        {[...activeJobs, ...pausedJobs].map((job) => {
                          const isUpload = job.source === 'TELEGRAM_UPLOAD';
                          const isTorrent = job.source === 'TORRENT_MAGNET';
                          const badgeLabel =
                            job.status === 'PAUSED'
                              ? 'PAUSED'
                              : job.status === 'QUEUED'
                              ? isUpload
                                ? 'UPLOAD QUEUED'
                                : 'QUEUED'
                              : job.phase === 'MATCHING'
                              ? 'MATCHING'
                              : job.phase === 'COPYING'
                              ? 'SAVING'
                              : job.phase === 'VERIFYING'
                              ? 'VERIFYING'
                              : isUpload
                              ? 'UPLOADING'
                              : isTorrent
                              ? 'TORRENT'
                              : 'DOWNLOADING';
                          const badgeCls = isUpload
                            ? 'bg-sky-500/15 text-sky-400'
                            : job.status === 'PAUSED'
                            ? 'bg-zinc-500/20 text-zinc-400'
                            : job.phase === 'MATCHING'
                            ? 'bg-amber-500/15 text-amber-400'
                            : 'bg-emerald-500/15 text-emerald-400';
                          const barCls =
                            job.status === 'PAUSED'
                              ? 'bg-zinc-500'
                              : isUpload
                              ? 'bg-sky-400'
                              : accentBg;
                          return (
                            <div key={job.id} className={`rounded-2xl border ${borderCol} ${surface} p-3`}>
                              <div className="flex items-center gap-2.5">
                                <img
                                  src={job.thumbnail}
                                  alt=""
                                  className="h-10 w-10 shrink-0 rounded-lg object-cover"
                                />
                                <div className="min-w-0 flex-1">
                                  <div className="flex items-center gap-1.5">
                                    <span className={`shrink-0 rounded px-1.5 py-0.5 text-[8.5px] font-bold tracking-wide ${badgeCls}`}>
                                      {badgeLabel}
                                    </span>
                                    <p className="truncate text-xs font-semibold">{job.title}</p>
                                  </div>
                                  <p className={`mt-0.5 truncate text-[10px] ${mutedText}`}>
                                    {job.artistName && job.albumName
                                      ? `${job.artistName} / ${job.albumName}`
                                      : `${isTorrent ? 'Torrent' : job.source === 'TELEGRAM_MEDIA' ? 'Telegram' : isUpload ? 'TeleTube Cloud' : 'Web'} · ${job.statusLine}`}
                                  </p>
                                </div>
                                {job.status === 'PAUSED' ? (
                                  <button
                                    type="button"
                                    onClick={() =>
                                      setJobs((prev) =>
                                        prev.map((j) =>
                                          j.id === job.id ? { ...j, status: 'RUNNING', statusLine: 'Resuming…' } : j
                                        )
                                      )
                                    }
                                    className="p-1 cursor-pointer"
                                  >
                                    <Play className="h-4 w-4" />
                                  </button>
                                ) : (
                                  <button
                                    type="button"
                                    onClick={() =>
                                      setJobs((prev) =>
                                        prev.map((j) =>
                                          j.id === job.id
                                            ? { ...j, status: 'PAUSED', bytesPerSec: 0, statusLine: 'Paused' }
                                            : j
                                        )
                                      )
                                    }
                                    className="p-1 cursor-pointer"
                                  >
                                    <Pause className="h-4 w-4" />
                                  </button>
                                )}
                                <button
                                  type="button"
                                  onClick={() =>
                                    setJobs((prev) =>
                                      prev.map((j) =>
                                        j.id === job.id
                                          ? { ...j, status: 'CANCELLED', bytesPerSec: 0, statusLine: 'Cancelled' }
                                          : j
                                      )
                                    )
                                  }
                                  className={`p-1 ${mutedText} cursor-pointer`}
                                >
                                  <X className="h-4 w-4" />
                                </button>
                              </div>
                              <div className={`mt-2.5 h-1.5 w-full overflow-hidden rounded-full ${surfaceSubtle}`}>
                                {job.status === 'RUNNING' && job.progress <= 2 ? (
                                  <div className={`h-full w-1/3 rounded-full ${barCls} animate-pulse`} />
                                ) : (
                                  <div
                                    className={`h-full transition-all duration-150 ${barCls}`}
                                    style={{ width: `${Math.round(job.progress)}%` }}
                                  />
                                )}
                              </div>
                              <div className={`mt-1.5 flex items-center justify-between text-[10px] tabular-nums ${mutedText}`}>
                                <span>
                                  {job.status === 'QUEUED'
                                    ? 'Waiting for slot…'
                                    : job.phase === 'MATCHING'
                                    ? 'Finding best official audio…'
                                    : `${formatFileSize(job.bytesDownloaded || 0)} / ${formatFileSize(job.sizeBytes)}`}
                                  {job.bytesPerSec ? ` · ${formatSpeed(job.bytesPerSec)}` : ''}
                                  {job.status === 'RUNNING' && job.etaSeconds ? ` · ${formatEta(job.etaSeconds)}` : ''}
                                </span>
                                <span className="font-semibold">
                                  {job.status === 'QUEUED' ? '—' : `${Math.round(job.progress)}%`}
                                </span>
                              </div>
                            </div>
                          );
                        })}
                      </div>
                    )}

                    {historyJobs.length > 0 ? (
                      <div className="space-y-2.5">
                        <p className={`text-[11px] font-semibold ${mutedText}`}>
                          History ({historyJobs.length})
                        </p>
                        {historyJobs.map((job) => {
                          const isDone = job.status === 'COMPLETED';
                          return (
                            <div key={job.id} className={`rounded-2xl border ${borderCol} ${surface} p-3`}>
                              <div className="flex items-center gap-2.5">
                                <img
                                  src={job.thumbnail}
                                  alt=""
                                  className="h-10 w-10 shrink-0 rounded-lg object-cover"
                                />
                                <div className="min-w-0 flex-1">
                                  <p className="truncate text-xs font-semibold">{job.title}</p>
                                  <p
                                    className={`truncate text-[10px] ${
                                      isDone ? accentText : job.status === 'FAILED' ? 'text-rose-500' : mutedText
                                    }`}
                                  >
                                    {job.status === 'COMPLETED' ? (job.statusLine || 'Completed') : job.status} ·{' '}
                                    {formatFileSize(job.sizeBytes)} ·{' '}
                                    {job.source === 'TORRENT_MAGNET'
                                      ? 'Torrent'
                                      : job.source === 'TELEGRAM_MEDIA'
                                      ? 'Telegram'
                                      : 'Web'}
                                  </p>
                                </div>
                                {job.status !== 'COMPLETED' && (
                                  <button
                                    type="button"
                                    onClick={() =>
                                      setJobs((prev) =>
                                        prev.map((j) =>
                                          j.id === job.id
                                            ? { ...j, status: 'RUNNING', progress: 5, statusLine: 'Retrying…' }
                                            : j
                                        )
                                      )
                                    }
                                    className="p-1 cursor-pointer"
                                  >
                                    <RefreshCw className="h-3.5 w-3.5" />
                                  </button>
                                )}
                                <button
                                  type="button"
                                  onClick={() => {
                                    const matching =
                                      job.status === 'COMPLETED'
                                        ? items.find(
                                            (i) =>
                                              i.id === job.linkedItemId ||
                                              i.name === `${job.title}.${job.extension}`
                                          )
                                        : undefined;
                                    if (matching) {
                                      setDeleteDialogTarget({ item: matching, jobId: job.id });
                                    } else {
                                      setJobs((prev) => prev.filter((j) => j.id !== job.id));
                                    }
                                  }}
                                  className={`p-1 ${mutedText} cursor-pointer`}
                                >
                                  <Trash2 className="h-3.5 w-3.5" />
                                </button>
                              </div>

                              {isDone && (
                                <>
                                  {job.telegramPostUrl && (
                                    <p className={`mt-1.5 flex items-center gap-1 text-[10px] font-medium ${accentText}`}>
                                      <Cloud className="h-3 w-3 shrink-0" />
                                      <span className="truncate">
                                        Saved in {job.cloudChannelTitle || 'TeleTube Cloud'}
                                      </span>
                                    </p>
                                  )}
                                  <p className={`mt-1 truncate font-mono text-[10px] ${mutedText}`}>
                                    {job.displayPath || `Downloads/TeleTube/${job.title}.${job.extension}`}
                                  </p>
                                  <div className={`relative mt-2 flex items-center justify-between border-t ${borderCol} pt-2 text-[11px]`}>
                                    <button
                                      type="button"
                                      onClick={() => {
                                        const found = items.find((i) => i.id === job.linkedItemId) || {
                                          id: job.id,
                                          name: `${job.title}.${job.extension}`,
                                          extension: job.extension,
                                          sizeBytes: job.sizeBytes,
                                          durationSeconds: 210,
                                          thumbnail: job.thumbnail,
                                          folderId: job.targetFolderId,
                                          inSavedMessages: Boolean(job.telegramPostUrl),
                                          cloudChannelTitle: job.cloudChannelTitle,
                                          telegramPostUrl: job.telegramPostUrl,
                                          displayPath: job.displayPath,
                                        };
                                        playMedia(found, items);
                                      }}
                                      className="inline-flex items-center gap-1.5 font-semibold cursor-pointer"
                                    >
                                      <Play className="h-3.5 w-3.5" /> Play
                                    </button>
                                    <div className="relative">
                                      <button
                                        type="button"
                                        onClick={() =>
                                          setHistoryMenuJobId((cur) => (cur === job.id ? null : job.id))
                                        }
                                        className={`rounded-lg p-1 ${mutedText} cursor-pointer`}
                                        aria-label="More actions"
                                      >
                                        <MoreVertical className="h-4 w-4" />
                                      </button>
                                      {historyMenuJobId === job.id && (
                                        <div
                                          className={`absolute right-0 bottom-full z-30 mb-1 w-44 rounded-xl border ${borderCol} ${surfaceSubtle} p-1 shadow-xl`}
                                        >
                                          <button
                                            type="button"
                                            onClick={() => {
                                              setHistoryMenuJobId(null);
                                              setOpenFileModal(job);
                                            }}
                                            className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-[11px] hover:bg-white/5 cursor-pointer"
                                          >
                                            <ExternalLink className="h-3.5 w-3.5" /> Open File
                                          </button>
                                          <button
                                            type="button"
                                            onClick={() => {
                                              setHistoryMenuJobId(null);
                                              copyText(
                                                job.displayPath || `Downloads/TeleTube/${job.title}.${job.extension}`
                                              );
                                            }}
                                            className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-[11px] hover:bg-white/5 cursor-pointer"
                                          >
                                            <Copy className="h-3.5 w-3.5" /> Copy Path
                                          </button>
                                          <button
                                            type="button"
                                            onClick={() => {
                                              setHistoryMenuJobId(null);
                                              showToast(`Shared ${job.title}.${job.extension}`);
                                            }}
                                            className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-[11px] hover:bg-white/5 cursor-pointer"
                                          >
                                            <Share2 className="h-3.5 w-3.5" /> Share
                                          </button>
                                          {job.telegramPostUrl && (
                                            <button
                                              type="button"
                                              onClick={() => {
                                                setHistoryMenuJobId(null);
                                                showToast(`Opening Telegram post: ${job.telegramPostUrl}`);
                                              }}
                                              className={`flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-[11px] font-semibold hover:bg-white/5 cursor-pointer ${accentText}`}
                                            >
                                              <Send className="h-3.5 w-3.5" /> Open in Telegram
                                            </button>
                                          )}
                                        </div>
                                      )}
                                    </div>
                                  </div>
                                </>
                              )}
                            </div>
                          );
                        })}
                      </div>
                    ) : (
                      activeJobs.length === 0 && (
                        <div className={`py-14 text-center text-xs ${mutedText}`}>
                          No downloads yet. Search a song or video to start.
                        </div>
                      )
                    )}
                  </div>
                )}

                {/* TAB 4: SPOTIFY-STYLE ARTWORK GRADIENT PLAYER */}
                {activeTab === 'player' && (
                  <div
                    className="min-h-full px-4 pb-8 pt-2"
                    style={{
                      background: `linear-gradient(180deg, ${currentAccent}${
                        isDark ? '99' : '40'
                      } 0%, ${isDark ? '#09090D' : '#F7F7FA'} 52%)`,
                    }}
                  >
                    <div className="flex items-center justify-between">
                      <div>
                        <h1 className="font-display text-xl font-bold tracking-[-0.03em]">Now Playing</h1>
                        {currentItem && (
                          <p className={`text-[10px] ${mutedText}`}>
                            {currentItem.isCloudOnly
                              ? `Streaming · ${currentItem.sourceLabel || 'Telegram'}`
                              : `Offline · ${currentItem.displayPath || 'Downloads/TeleTube'}`}
                          </p>
                        )}
                      </div>
                      {currentItem?.extension === 'mp4' && (
                        <div className="flex items-center gap-1">
                          <button
                            type="button"
                            onClick={() => setIsPip(true)}
                            className="rounded-lg p-1.5 cursor-pointer"
                            aria-label="Picture in Picture"
                          >
                            <PictureInPicture2 className="h-4 w-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => setIsFullscreen(true)}
                            className="rounded-lg p-1.5 cursor-pointer"
                            aria-label="Fullscreen"
                          >
                            <Maximize2 className="h-4 w-4" />
                          </button>
                        </div>
                      )}
                    </div>

                    {playbackError && (
                      <div className="mt-3 flex items-center justify-between gap-2 rounded-xl border border-[#FF3B5C]/30 bg-[#FF3B5C]/12 px-3 py-2 text-[11px]">
                        <span className="min-w-0 flex-1 text-[#FFD1DA]">{playbackError}</span>
                        <div className="flex shrink-0 items-center gap-1.5">
                          <button
                            type="button"
                            onClick={() => {
                              setPlaybackError(null);
                              if (lastPreviewRetry) {
                                lastPreviewRetry();
                              } else if (currentItem) {
                                playMedia(currentItem, queue);
                              }
                            }}
                            className="rounded-lg bg-[#E1062C] px-2.5 py-1 text-[10px] font-semibold text-white cursor-pointer"
                          >
                            Retry
                          </button>
                          <button
                            type="button"
                            onClick={() => setPlaybackError(null)}
                            className="p-0.5 text-[#FFD1DA] cursor-pointer"
                            aria-label="Dismiss error"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                    )}

                    {currentItem ? (
                      <>
                        {/* Artwork / Lyrics / EQ or Gesture Video Viewport */}
                        {currentItem.extension === 'mp4' && !audioOnlyMode ? (
                          <div className="mt-4 space-y-2">
                            <div
                              className="relative aspect-video w-full overflow-hidden rounded-2xl bg-black shadow-2xl"
                              onDoubleClick={(e) => {
                                if (videoTouchLocked) return;
                                const rect = e.currentTarget.getBoundingClientRect();
                                const fwd = e.clientX - rect.left > rect.width / 2;
                                setProgressSec((p) =>
                                  Math.max(0, Math.min(currentItem.durationSeconds || 210, p + (fwd ? 10 : -10)))
                                );
                                setVideoHud({ label: fwd ? '+10s' : '−10s', pct: fwd ? 100 : 0 });
                                window.setTimeout(() => setVideoHud(null), 650);
                              }}
                            >
                              <img
                                src={currentItem.thumbnail}
                                alt=""
                                className={`h-full w-full transition-all ${
                                  videoAspectMode === 'Fit'
                                    ? 'object-contain'
                                    : videoAspectMode === 'Fill'
                                    ? 'object-fill'
                                    : 'object-cover scale-110'
                                }`}
                                style={{ opacity: Math.max(0.25, videoBrightness / 100) }}
                              />
                              {videoHud && !videoTouchLocked && (
                                <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                                  <div className="flex items-center gap-2 rounded-xl bg-black/75 px-3.5 py-2 text-xs font-semibold text-white tabular-nums">
                                    {videoHud.label === 'Brightness' && <Sun className="h-3.5 w-3.5" />}
                                    {videoHud.label === 'Volume' && <Volume2 className="h-3.5 w-3.5" />}
                                    <span>{videoHud.label}</span>
                                    {(videoHud.label === 'Brightness' || videoHud.label === 'Volume') && (
                                      <span>{videoHud.pct}%</span>
                                    )}
                                  </div>
                                </div>
                              )}
                              {videoTouchLocked ? (
                                <div className="absolute inset-0 flex items-center justify-center bg-black/25">
                                  <button
                                    type="button"
                                    onClick={() => setVideoTouchLocked(false)}
                                    className="inline-flex items-center gap-1.5 rounded-full bg-black/75 px-4 py-2 text-[11px] font-semibold text-white cursor-pointer"
                                  >
                                    <LockOpen className="h-3.5 w-3.5" /> Unlock
                                  </button>
                                </div>
                              ) : (
                                <div className="absolute bottom-2 right-2 flex items-center gap-0.5 rounded-lg bg-black/65 px-1.5 py-1 text-white">
                                  <button
                                    type="button"
                                    onClick={() =>
                                      setVideoAspectMode((m) => (m === 'Fit' ? 'Fill' : m === 'Fill' ? 'Zoom' : 'Fit'))
                                    }
                                    className="px-1.5 text-[10px] font-semibold cursor-pointer"
                                    aria-label="Cycle aspect ratio"
                                  >
                                    {videoAspectMode}
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => setVideoTouchLocked(true)}
                                    className="p-1 cursor-pointer"
                                    aria-label="Lock video controls"
                                  >
                                    <Lock className="h-3.5 w-3.5" />
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => setAudioOnlyMode(true)}
                                    className="p-1 cursor-pointer"
                                    aria-label="Audio only mode"
                                  >
                                    <Headphones className="h-3.5 w-3.5" />
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => setIsPip(true)}
                                    className="p-1 cursor-pointer"
                                    aria-label="Picture in Picture"
                                  >
                                    <PictureInPicture2 className="h-3.5 w-3.5" />
                                  </button>
                                  <button
                                    type="button"
                                    onClick={() => setIsFullscreen(true)}
                                    className="p-1 cursor-pointer"
                                    aria-label="Fullscreen"
                                  >
                                    <Maximize2 className="h-3.5 w-3.5" />
                                  </button>
                                </div>
                              )}
                            </div>
                            <div className={`grid grid-cols-2 gap-2 rounded-xl ${isDark ? 'bg-white/[0.06]' : 'bg-black/[0.05]'} px-2.5 py-1.5 text-[10px] ${mutedText}`}>
                              <label className="flex items-center gap-1.5 tabular-nums">
                                <Sun className="h-3 w-3 shrink-0" />
                                <input
                                  type="range"
                                  min={20}
                                  max={100}
                                  value={videoBrightness}
                                  onChange={(e) => {
                                    const v = Number(e.target.value);
                                    setVideoBrightness(v);
                                    setVideoHud({ label: 'Brightness', pct: v });
                                  }}
                                  onMouseUp={() => window.setTimeout(() => setVideoHud(null), 500)}
                                  className="w-full accent-[#1DB954]"
                                />
                              </label>
                              <label className="flex items-center gap-1.5 tabular-nums">
                                <Volume2 className="h-3 w-3 shrink-0" />
                                <input
                                  type="range"
                                  min={0}
                                  max={100}
                                  value={videoVolume}
                                  onChange={(e) => {
                                    const v = Number(e.target.value);
                                    setVideoVolume(v);
                                    setVideoHud({ label: 'Volume', pct: v });
                                  }}
                                  onMouseUp={() => window.setTimeout(() => setVideoHud(null), 500)}
                                  className="w-full accent-[#1DB954]"
                                />
                              </label>
                            </div>
                          </div>
                        ) : (
                          <div className="mt-4 space-y-3">
                            <div className={`mx-auto grid w-[88%] grid-cols-4 gap-1 rounded-xl ${isDark ? 'bg-white/[0.07]' : 'bg-black/[0.06]'} p-1 text-[10.5px]`}>
                              {([
                                { id: 'art', label: 'Art', Icon: Play },
                                { id: 'lyrics', label: 'Lyrics', Icon: Music2 },
                                { id: 'queue', label: 'Queue', Icon: ListMusic },
                                { id: 'eq', label: 'EQ', Icon: Sliders },
                              ] as const).map(({ id, label, Icon }) => {
                                const active = audioStageTab === id;
                                return (
                                  <button
                                    key={id}
                                    type="button"
                                    onClick={() => setAudioStageTab(id)}
                                    className={`flex items-center justify-center gap-1 rounded-lg py-1.5 font-semibold transition-colors cursor-pointer ${
                                      active
                                        ? isDark
                                          ? 'bg-[#1DB954]/25 text-white'
                                          : 'bg-[#15803D]/20 text-[#0B0B0F]'
                                        : mutedText
                                    }`}
                                  >
                                    <Icon className="h-3 w-3" />
                                    {label}
                                  </button>
                                );
                              })}
                            </div>

                            {audioStageTab === 'art' && (
                              <div className="space-y-2">
                                {currentItem.extension === 'mp4' && audioOnlyMode && (
                                  <button
                                    type="button"
                                    onClick={() => setAudioOnlyMode(false)}
                                    className={`mx-auto flex items-center justify-center gap-1.5 rounded-xl px-3 py-1.5 text-[10.5px] font-semibold cursor-pointer ${isDark ? 'bg-[#1DB954]/15 text-[#1DB954]' : 'bg-[#15803D]/15 text-[#15803D]'}`}
                                  >
                                    <PlayCircle className="h-3.5 w-3.5" /> Audio-only active · Restore video
                                  </button>
                                )}
                                <div
                                  className={`mx-auto aspect-square w-[84%] overflow-hidden rounded-3xl shadow-[0_24px_50px_-14px_rgba(0,0,0,0.65)] select-none transition-transform duration-300 ${
                                    isPlaying ? 'scale-100' : 'scale-[0.94]'
                                  }`}
                                  onTouchStart={(e) => {
                                    artSwipeStartX.current = e.touches[0]?.clientX ?? null;
                                  }}
                                  onTouchEnd={(e) => {
                                    const start = artSwipeStartX.current;
                                    const end = e.changedTouches[0]?.clientX ?? null;
                                    if (start !== null && end !== null && queue.length > 0) {
                                      const dx = end - start;
                                      if (dx < -45 || dx > 45) {
                                        const idx = queue.findIndex((i) => i.id === currentItem.id);
                                        const targetIdx =
                                          dx < -45
                                            ? (idx + 1) % queue.length
                                            : idx <= 0
                                            ? queue.length - 1
                                            : idx - 1;
                                        setCurrentItem(queue[targetIdx]);
                                        setProgressSec(0);
                                      }
                                    }
                                    artSwipeStartX.current = null;
                                  }}
                                >
                                  <img
                                    src={currentItem.thumbnail}
                                    alt=""
                                    className="h-full w-full object-cover"
                                  />
                                </div>
                              </div>
                            )}

                            {audioStageTab === 'queue' && (
                              <div className={`mx-auto flex aspect-square w-[88%] flex-col overflow-hidden rounded-3xl border ${borderCol} ${isDark ? 'bg-[#15151B]/92' : 'bg-white/95'} p-3.5 shadow-xl`}>
                                <div className="mb-2 flex items-center justify-between">
                                  <span className="text-xs font-bold tabular-nums">Up Next ({queue.length})</span>
                                  <button
                                    type="button"
                                    onClick={() => setAutoRadio((r) => !r)}
                                    className={`inline-flex items-center gap-1 text-[10px] font-semibold cursor-pointer ${autoRadio ? accentText : mutedText}`}
                                  >
                                    <Radio className="h-3 w-3" /> {autoRadio ? 'Auto Radio' : 'Radio Off'}
                                  </button>
                                </div>
                                <div className={`studio-scroll flex-1 divide-y ${dividerCol} overflow-y-auto pr-1`}>
                                  {queue.map((qItem, idx) => {
                                    const isCur = qItem.id === currentItem.id;
                                    return (
                                      <div key={`${qItem.id}_${idx}`} className="flex items-center gap-2 py-1.5">
                                        <button
                                          type="button"
                                          onClick={() => playMedia(qItem, queue)}
                                          className="flex min-w-0 flex-1 items-center gap-2 text-left cursor-pointer"
                                        >
                                          <img src={qItem.thumbnail} alt="" className="h-8 w-8 shrink-0 rounded-md object-cover" />
                                          <div className="min-w-0 flex-1">
                                            <p className={`truncate text-[11px] ${isCur ? `font-bold ${accentText}` : 'font-medium'}`}>
                                              {qItem.name.replace(/\.[^.]+$/, '')}
                                            </p>
                                            <p className={`truncate text-[9.5px] ${mutedText}`}>
                                              {qItem.extension.toUpperCase()} · {qItem.isCloudOnly ? 'Cloud' : 'Offline'}
                                            </p>
                                          </div>
                                        </button>
                                        {!isCur && (
                                          <button
                                            type="button"
                                            onClick={() => setQueue((prev) => prev.filter((_, i) => i !== idx))}
                                            className={`p-1 ${mutedText} cursor-pointer`}
                                            aria-label="Remove from queue"
                                          >
                                            <X className="h-3 w-3" />
                                          </button>
                                        )}
                                      </div>
                                    );
                                  })}
                                </div>
                              </div>
                            )}

                            {audioStageTab === 'lyrics' && (
                              <div className={`mx-auto flex aspect-square w-[84%] flex-col overflow-hidden rounded-3xl border ${borderCol} ${isDark ? 'bg-[#15151B]/90' : 'bg-white/90'} p-4 shadow-xl`}>
                                <div className="mb-2 flex items-center justify-between text-[10px]">
                                  <span className={`font-semibold ${mutedText}`}>LRCLIB · Synced</span>
                                  <span className={accentText}>Tap line to seek</span>
                                </div>
                                <div className="studio-scroll flex-1 space-y-2.5 overflow-y-auto pr-1">
                                  {SAMPLE_SYNCED_LYRICS.map((line, i) => {
                                    const nextT = SAMPLE_SYNCED_LYRICS[i + 1]?.t ?? 9999;
                                    const isActive = progressSec >= line.t && progressSec < nextT;
                                    return (
                                      <button
                                        key={line.t}
                                        type="button"
                                        onClick={() => setProgressSec(line.t)}
                                        className={`block w-full text-left leading-snug transition-colors cursor-pointer ${
                                          isActive
                                            ? 'text-[15px] font-bold'
                                            : progressSec > line.t
                                            ? `text-[12px] ${mutedText} opacity-60`
                                            : 'text-[12px] opacity-80'
                                        }`}
                                      >
                                        {line.text}
                                      </button>
                                    );
                                  })}
                                </div>
                              </div>
                            )}

                            {audioStageTab === 'eq' && (
                              <div className={`mx-auto flex aspect-square w-[84%] flex-col justify-between rounded-3xl border ${borderCol} ${isDark ? 'bg-[#15151B]/92' : 'bg-white/95'} p-3.5 shadow-xl`}>
                                <div className="flex items-center justify-between">
                                  <div>
                                    <p className="text-xs font-bold">Equalizer &amp; Bass</p>
                                    <p className={`text-[10px] ${mutedText}`}>
                                      {eqEnabled ? `Active · ${EQ_PRESETS[eqPresetKey]?.label ?? 'Custom'}` : 'Bypassed'}
                                    </p>
                                  </div>
                                  <input
                                    type="checkbox"
                                    checked={eqEnabled}
                                    onChange={(e) => setEqEnabled(e.target.checked)}
                                    className="h-4 w-4 accent-[#1DB954] cursor-pointer"
                                  />
                                </div>
                                <div className="flex gap-1 overflow-x-auto pb-0.5">
                                  {Object.entries(EQ_PRESETS).map(([key, preset]) => (
                                    <button
                                      key={key}
                                      type="button"
                                      onClick={() => {
                                        setEqPresetKey(key);
                                        setEqBands([...preset.bands]);
                                        setBassBoost(preset.bass);
                                        if (key !== 'FLAT') setEqEnabled(true);
                                      }}
                                      className={`shrink-0 rounded-lg px-2 py-1 text-[10px] font-semibold cursor-pointer ${
                                        eqPresetKey === key
                                          ? isDark
                                            ? 'bg-[#1DB954]/25 text-[#1DB954]'
                                            : 'bg-[#15803D]/20 text-[#15803D]'
                                          : `${surfaceSubtle} ${mutedText}`
                                      }`}
                                    >
                                      {preset.label}
                                    </button>
                                  ))}
                                </div>
                                <div className="space-y-1">
                                  {EQ_LABELS.map((lbl, idx) => {
                                    const val = eqBands[idx] ?? 0;
                                    const db = Math.round(val * 12);
                                    return (
                                      <label key={lbl} className="flex items-center gap-1.5 text-[10px] tabular-nums">
                                        <span className={`w-9 ${mutedText}`}>{lbl}</span>
                                        <input
                                          type="range"
                                          min={-1}
                                          max={1}
                                          step={0.05}
                                          value={val}
                                          onChange={(e) => {
                                            const next = [...eqBands];
                                            next[idx] = Number(e.target.value);
                                            setEqBands(next);
                                            setEqPresetKey('CUSTOM');
                                            setEqEnabled(true);
                                          }}
                                          className="flex-1 accent-[#1DB954]"
                                        />
                                        <span className="w-8 text-right">{db > 0 ? `+${db}` : db}dB</span>
                                      </label>
                                    );
                                  })}
                                </div>
                                <label className={`flex items-center gap-1.5 text-[10px] tabular-nums ${accentText}`}>
                                  <span className="w-9 font-semibold">Bass</span>
                                  <input
                                    type="range"
                                    min={0}
                                    max={1}
                                    step={0.05}
                                    value={bassBoost}
                                    onChange={(e) => {
                                      setBassBoost(Number(e.target.value));
                                      setEqEnabled(true);
                                    }}
                                    className="flex-1 accent-[#1DB954]"
                                  />
                                  <span className="w-8 text-right">{Math.round(bassBoost * 100)}%</span>
                                </label>
                                <div className={`mt-1.5 space-y-1.5 border-t ${borderCol} pt-1.5`}>
                                  <label className="flex items-center gap-1.5 text-[10px] tabular-nums">
                                    <span className={`w-12 ${mutedText}`}>Fade</span>
                                    <input
                                      type="range"
                                      min={0}
                                      max={12}
                                      step={1}
                                      value={crossfadeSec}
                                      onChange={(e) => {
                                        const v = Number(e.target.value);
                                        setCrossfadeSec(v);
                                        showToast(v === 0 ? 'Crossfade off' : `Crossfade set to ${v}s`);
                                      }}
                                      className="flex-1 accent-[#1DB954]"
                                    />
                                    <span className="w-7 text-right font-semibold">
                                      {crossfadeSec === 0 ? 'Off' : `${crossfadeSec}s`}
                                    </span>
                                  </label>
                                  <div className="grid grid-cols-3 gap-1">
                                    {(
                                      [
                                        {
                                          label: 'Gapless',
                                          active: gaplessEnabled,
                                          toggle: () => setGaplessEnabled((v) => !v),
                                        },
                                        {
                                          label: 'Skip Sil.',
                                          active: skipSilenceEnabled,
                                          toggle: () => setSkipSilenceEnabled((v) => !v),
                                        },
                                        {
                                          label: 'Normalize',
                                          active: normalizeLoudnessEnabled,
                                          toggle: () => setNormalizeLoudnessEnabled((v) => !v),
                                        },
                                      ] as const
                                    ).map((opt) => (
                                      <button
                                        key={opt.label}
                                        type="button"
                                        onClick={() => {
                                          opt.toggle();
                                          showToast(`${opt.label} ${opt.active ? 'off' : 'enabled'}`);
                                        }}
                                        className={`rounded-md py-1 text-[9.5px] font-semibold cursor-pointer ${
                                          opt.active
                                            ? `${accentBg} text-black`
                                            : `${surfaceSubtle} ${mutedText}`
                                        }`}
                                      >
                                        {opt.label}
                                      </button>
                                    ))}
                                  </div>
                                </div>
                              </div>
                            )}
                          </div>
                        )}

                        <div className="mt-5">
                          <h2 className="truncate font-display text-lg font-bold">
                            {currentItem.name.replace(/\.[^.]+$/, '')}
                          </h2>
                          <p className={`text-xs ${mutedText}`}>
                            {currentItem.albumName ? `${currentItem.albumName} · ` : ''}
                            {currentItem.extension.toUpperCase()} · {formatFileSize(currentItem.sizeBytes)}
                          </p>
                        </div>

                        <div className="relative mt-3">
                          <div className={`pointer-events-none absolute top-[10px] left-0 right-0 h-[3px] rounded-full ${isDark ? 'bg-white/15' : 'bg-black/15'}`}>
                            <div
                              className={`h-full rounded-full ${isDark ? 'bg-white/30' : 'bg-black/25'}`}
                              style={{
                                width: `${Math.min(
                                  100,
                                  ((progressSec + (currentItem.durationSeconds || 210) * 0.22) /
                                    Math.max(1, currentItem.durationSeconds || 210)) *
                                    100
                                )}%`,
                              }}
                            />
                          </div>
                          <input
                            type="range"
                            min={0}
                            max={currentItem.durationSeconds || 210}
                            value={progressSec}
                            onChange={(e) => setProgressSec(Number(e.target.value))}
                            className="relative z-10 w-full accent-[#1DB954] cursor-pointer"
                          />
                          <div className={`flex justify-between text-[10px] tabular-nums ${mutedText}`}>
                            <span>{formatDuration(progressSec)}</span>
                            <span>{formatDuration(currentItem.durationSeconds || 210)}</span>
                          </div>
                        </div>

                        {/* Bold Transport Row with -10s / +10s */}
                        <div className="mt-3 flex items-center justify-between">
                          <button
                            type="button"
                            onClick={() => setShuffle((s) => !s)}
                            className={`p-1.5 cursor-pointer ${shuffle ? accentText : mutedText}`}
                          >
                            <Shuffle className="h-4 w-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => setProgressSec((p) => Math.max(0, p - 10))}
                            className="p-1.5 cursor-pointer"
                          >
                            <RotateCcw className="h-4.5 w-4.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              const idx = queue.findIndex((i) => i.id === currentItem.id);
                              const prevIdx = idx <= 0 ? queue.length - 1 : idx - 1;
                              setCurrentItem(queue[prevIdx]);
                              setProgressSec(0);
                            }}
                            className="p-1.5 cursor-pointer"
                          >
                            <SkipBack className="h-5 w-5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => setIsPlaying((p) => !p)}
                            className={`flex h-14 w-14 items-center justify-center rounded-full shadow-lg transition-transform active:scale-90 cursor-pointer ${primaryBtn}`}
                          >
                            {isPlaying ? (
                              <Pause className="h-6 w-6" />
                            ) : (
                              <Play className="h-6 w-6 translate-x-[1px]" />
                            )}
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              const idx = queue.findIndex((i) => i.id === currentItem.id);
                              const nextIdx = (idx + 1) % queue.length;
                              setCurrentItem(queue[nextIdx]);
                              setProgressSec(0);
                            }}
                            className="p-1.5 cursor-pointer"
                          >
                            <SkipForward className="h-5 w-5" />
                          </button>
                          <button
                            type="button"
                            onClick={() =>
                              setProgressSec((p) =>
                                Math.min(currentItem.durationSeconds || 210, p + 10)
                              )
                            }
                            className="p-1.5 cursor-pointer"
                          >
                            <RotateCw className="h-4.5 w-4.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() =>
                              setRepeatMode((m) =>
                                m === 'off' ? 'all' : m === 'all' ? 'one' : 'off'
                              )
                            }
                            className={`p-1.5 cursor-pointer ${repeatMode !== 'off' ? accentText : mutedText}`}
                          >
                            {repeatMode === 'one' ? (
                              <Repeat1 className="h-4 w-4" />
                            ) : (
                              <Repeat className="h-4 w-4" />
                            )}
                          </button>
                        </div>

                        {/* Unified bottom utility bar: Speed, Timer, Playlist, More */}
                        <div className={`mt-3 grid grid-cols-4 gap-1 rounded-2xl border ${borderCol} ${isDark ? 'bg-[#121218]/90' : 'bg-black/[0.05]'} p-1.5`}>
                          <div className="relative">
                            <button
                              type="button"
                              onClick={() => {
                                setPlayerSpeedMenuOpen((v) => !v);
                                setPlayerSleepMenuOpen(false);
                                setPlayerMoreMenuOpen(false);
                              }}
                              className="flex w-full flex-col items-center gap-0.5 rounded-xl py-2 text-[10px] font-medium cursor-pointer"
                            >
                              <span className={`text-[11px] font-bold tabular-nums ${speed !== 1 ? accentText : ''}`}>
                                {speed}x
                              </span>
                              <span className={mutedText}>Speed</span>
                            </button>
                            {playerSpeedMenuOpen && (
                              <div className={`absolute bottom-full left-0 z-30 mb-1.5 w-24 rounded-xl border ${borderCol} ${surfaceSubtle} p-1 shadow-xl`}>
                                {[0.75, 1, 1.25, 1.5, 2].map((sp) => (
                                  <button
                                    key={sp}
                                    type="button"
                                    onClick={() => {
                                      setSpeed(sp);
                                      setPlayerSpeedMenuOpen(false);
                                    }}
                                    className={`block w-full rounded-lg px-2.5 py-1.5 text-left text-[11px] tabular-nums hover:bg-white/5 cursor-pointer ${
                                      speed === sp ? `font-bold ${accentText}` : ''
                                    }`}
                                  >
                                    {sp}x
                                  </button>
                                ))}
                              </div>
                            )}
                          </div>

                          <div className="relative">
                            <button
                              type="button"
                              onClick={() => {
                                setPlayerSleepMenuOpen((v) => !v);
                                setPlayerSpeedMenuOpen(false);
                                setPlayerMoreMenuOpen(false);
                              }}
                              className="flex w-full flex-col items-center gap-0.5 rounded-xl py-2 text-[10px] font-medium cursor-pointer"
                            >
                              <Timer className={`h-4 w-4 ${sleepTimerMin ? accentText : ''}`} />
                              <span className={sleepTimerMin ? accentText : mutedText}>
                                {sleepTimerMin ? `${sleepTimerMin}m` : 'Timer'}
                              </span>
                            </button>
                            {playerSleepMenuOpen && (
                              <div className={`absolute bottom-full left-0 z-30 mb-1.5 w-28 rounded-xl border ${borderCol} ${surfaceSubtle} p-1 shadow-xl`}>
                                {[null, 15, 30, 45, 60].map((mins) => (
                                  <button
                                    key={mins ?? 'off'}
                                    type="button"
                                    onClick={() => {
                                      setSleepTimerMin(mins);
                                      setPlayerSleepMenuOpen(false);
                                      showToast(mins ? `Sleep timer set for ${mins} min` : 'Sleep timer off');
                                    }}
                                    className={`block w-full rounded-lg px-2.5 py-1.5 text-left text-[11px] hover:bg-white/5 cursor-pointer ${
                                      sleepTimerMin === mins ? `font-bold ${accentText}` : ''
                                    }`}
                                  >
                                    {mins ? `${mins} min` : 'Timer off'}
                                  </button>
                                ))}
                              </div>
                            )}
                          </div>

                          <button
                            type="button"
                            disabled={Boolean(currentItem.isOnlinePreview)}
                            onClick={() => setPlaylistSheetItem(currentItem)}
                            className="flex flex-col items-center gap-0.5 rounded-xl py-2 text-[10px] font-medium cursor-pointer disabled:opacity-40"
                          >
                            <ListMusic className="h-4 w-4" />
                            <span className={mutedText}>Playlist</span>
                          </button>

                          <div className="relative">
                            <button
                              type="button"
                              disabled={Boolean(currentItem.isOnlinePreview)}
                              onClick={() => {
                                setPlayerMoreMenuOpen((v) => !v);
                                setPlayerSpeedMenuOpen(false);
                                setPlayerSleepMenuOpen(false);
                              }}
                              className="flex w-full flex-col items-center gap-0.5 rounded-xl py-2 text-[10px] font-medium cursor-pointer disabled:opacity-40"
                            >
                              <MoreVertical className="h-4 w-4" />
                              <span className={mutedText}>More</span>
                            </button>
                            {playerMoreMenuOpen && (
                              <div className={`absolute right-0 bottom-full z-30 mb-1.5 w-36 rounded-xl border ${borderCol} ${surfaceSubtle} p-1 shadow-xl`}>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setPlayerMoreMenuOpen(false);
                                    setRenameText(currentItem.name.replace(/\.[^.]+$/, ''));
                                    setRenameDialogItem(currentItem);
                                  }}
                                  className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-[11px] hover:bg-white/5 cursor-pointer"
                                >
                                  <Pencil className="h-3.5 w-3.5" /> Rename
                                </button>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setPlayerMoreMenuOpen(false);
                                    showToast(`Shared ${currentItem.name}`);
                                  }}
                                  className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-[11px] hover:bg-white/5 cursor-pointer"
                                >
                                  <Share2 className="h-3.5 w-3.5" /> Share
                                </button>
                                <button
                                  type="button"
                                  onClick={() => {
                                    setPlayerMoreMenuOpen(false);
                                    setDeleteDialogTarget({ item: currentItem });
                                  }}
                                  className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-left text-[11px] text-rose-500 hover:bg-white/5 cursor-pointer"
                                >
                                  <Trash2 className="h-3.5 w-3.5" /> Delete
                                </button>
                              </div>
                            )}
                          </div>
                        </div>

                        {/* Drag-and-drop Up Next Queue */}
                        <div className="mt-5">
                          <div className="mb-2 flex items-center justify-between">
                            <p className="text-xs font-semibold">Up Next ({queue.length})</p>
                            <button
                              type="button"
                              onClick={() => {
                                setAutoRadio((r) => !r);
                                showToast(!autoRadio ? 'Auto Radio enabled' : 'Auto Radio off');
                              }}
                              className={`inline-flex items-center gap-1 text-[10px] font-semibold cursor-pointer ${
                                autoRadio ? accentText : mutedText
                              }`}
                            >
                              <Radio className="h-3 w-3" />
                              {autoRadio ? 'Auto Radio On' : 'Auto Radio'}
                            </button>
                          </div>
                          <div className="space-y-1">
                            {queue.map((q, idx) => {
                              const isCur = q.id === currentItem.id;
                              return (
                                <div
                                  key={`${q.id}_${idx}`}
                                  draggable
                                  onDragStart={() => setQueueDragIdx(idx)}
                                  onDragOver={(e) => e.preventDefault()}
                                  onDrop={() => {
                                    if (queueDragIdx !== null) reorderQueue(queueDragIdx, idx);
                                    setQueueDragIdx(null);
                                  }}
                                  onPointerDown={(e) => {
                                    queueSwipeStartX.current[`${q.id}_${idx}`] = e.clientX;
                                  }}
                                  onPointerUp={(e) => {
                                    const startX = queueSwipeStartX.current[`${q.id}_${idx}`];
                                    delete queueSwipeStartX.current[`${q.id}_${idx}`];
                                    if (!isCur && startX !== undefined && startX - e.clientX > 56) {
                                      setQueue((prev) => prev.filter((_, i) => i !== idx));
                                      showToast('Removed from queue');
                                    }
                                  }}
                                  className={`flex items-center gap-2 rounded-xl px-2 py-1.5 ${
                                    isCur ? (isDark ? 'bg-white/[0.08]' : 'bg-black/[0.06]') : ''
                                  }`}
                                >
                                  <GripVertical className={`h-3.5 w-3.5 cursor-grab ${mutedText}`} />
                                  <button
                                    type="button"
                                    onClick={() => playMedia(q, queue)}
                                    className="flex min-w-0 flex-1 items-center gap-2 text-left cursor-pointer"
                                  >
                                    <img
                                      src={q.thumbnail}
                                      alt=""
                                      className="h-8 w-8 rounded-md object-cover"
                                    />
                                    <span
                                      className={`truncate text-[11px] ${
                                        isCur ? `font-bold ${accentText}` : ''
                                      }`}
                                    >
                                      {q.name.replace(/\.[^.]+$/, '')}
                                    </span>
                                  </button>
                                  {!isCur && idx !== queue.findIndex((i) => i.id === currentItem.id) + 1 && (
                                    <button
                                      type="button"
                                      title="Play next"
                                      onClick={() => {
                                        setQueue((prev) => {
                                          const copy = [...prev];
                                          const curIdx = copy.findIndex((x) => x.id === currentItem.id);
                                          const [moved] = copy.splice(idx, 1);
                                          const insertAt = Math.min(copy.length, (idx < curIdx ? curIdx : curIdx + 1));
                                          copy.splice(insertAt, 0, moved);
                                          return copy;
                                        });
                                        showToast(`Playing "${q.name.replace(/\.[^.]+$/, '')}" next`);
                                      }}
                                      className={`p-0.5 ${accentText} cursor-pointer`}
                                    >
                                      <ListEnd className="h-3 w-3" />
                                    </button>
                                  )}
                                  {!isCur && (
                                    <button
                                      type="button"
                                      title="Remove from queue"
                                      onClick={() => {
                                        setQueue((prev) => prev.filter((_, i) => i !== idx));
                                        showToast('Removed from queue');
                                      }}
                                      className={`p-0.5 ${mutedText} cursor-pointer`}
                                    >
                                      <X className="h-3 w-3" />
                                    </button>
                                  )}
                                </div>
                              );
                            })}
                          </div>
                        </div>
                      </>
                    ) : (
                      <p className={`mt-8 text-xs ${mutedText}`}>Nothing playing yet.</p>
                    )}
                  </div>
                )}

                {/* TAB 5: SETTINGS (Multi-Account Switcher + Storage + Theme) */}
                {activeTab === 'settings' && (
                  <div className="space-y-5 px-4 pb-8 pt-2">
                    <h1 className="font-display text-2xl font-bold tracking-[-0.03em]">Settings</h1>

                    {/* Multi-Account Telegram Switcher */}
                    <div>
                      <div className="mb-2 flex items-center justify-between">
                        <p className={`text-[11px] font-semibold ${mutedText}`}>Telegram Accounts</p>
                        <button
                          type="button"
                          onClick={() => {
                            setIsAddingAccount(true);
                            setAuthPhase('phone');
                            setPhoneInput('');
                            setAuthError('');
                          }}
                          className={`inline-flex items-center gap-1 text-[11px] font-semibold cursor-pointer ${accentText}`}
                        >
                          <Plus className="h-3.5 w-3.5" /> Add Account
                        </button>
                      </div>
                      <div className={`divide-y ${dividerCol} overflow-hidden rounded-2xl border ${borderCol} ${surface}`}>
                        {accounts.map((acc) => {
                          const active = acc.id === activeAccountId;
                          return (
                            <div key={acc.id} className="flex items-center gap-3 px-3.5 py-3">
                              <button
                                type="button"
                                onClick={() => {
                                  setActiveAccountId(acc.id);
                                  showToast(`Switched to ${acc.displayName}`);
                                }}
                                className="flex min-w-0 flex-1 items-center gap-3 text-left cursor-pointer"
                              >
                                <div
                                  className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-xs font-bold ${
                                    active
                                      ? isDark
                                        ? 'bg-[#1DB954]/20 text-[#1DB954]'
                                        : 'bg-[#15803D]/15 text-[#15803D]'
                                      : surfaceSubtle
                                  }`}
                                >
                                  {acc.displayName.slice(0, 1)}
                                </div>
                                <div className="min-w-0 flex-1">
                                  <p className="flex items-center gap-1.5 truncate text-xs font-semibold">
                                    {acc.displayName}
                                    {active && <Check className={`h-3.5 w-3.5 ${accentText}`} />}
                                  </p>
                                  <p className={`truncate text-[10px] ${mutedText}`}>
                                    @{acc.username} · {acc.maskedPhone}
                                  </p>
                                </div>
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  const remaining = accounts.filter((a) => a.id !== acc.id);
                                  if (remaining.length === 0) {
                                    setAuthPhase('phone');
                                    setAccounts(INITIAL_ACCOUNTS);
                                  } else {
                                    setAccounts(remaining);
                                    if (active) setActiveAccountId(remaining[0].id);
                                    showToast(`Signed out ${acc.displayName}`);
                                  }
                                }}
                                className="text-[11px] font-medium text-rose-500 cursor-pointer"
                              >
                                Sign Out
                              </button>
                            </div>
                          );
                        })}
                      </div>
                    </div>

                    {/* TeleTube Cloud & Storage */}
                    <div className="space-y-2.5">
                      <p className={`text-[11px] font-semibold ${mutedText}`}>TeleTube Cloud &amp; Storage</p>
                      <div className={`rounded-2xl border ${borderCol} ${surface} p-3 space-y-2.5`}>
                        <div className="flex items-center gap-2.5">
                          <div
                            className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full ${
                              isDark ? 'bg-[#1DB954]/15 text-[#1DB954]' : 'bg-[#15803D]/15 text-[#15803D]'
                            }`}
                          >
                            <Cloud className="h-4.5 w-4.5" />
                          </div>
                          <div className="min-w-0 flex-1">
                            <p className="truncate text-xs font-semibold">TeleTube Cloud</p>
                            <p className={`text-[10px] ${mutedText}`}>
                              {cloudConnected
                                ? 'Private channel · auto-syncing YouTube, web & Telegram downloads'
                                : 'Reconnecting private channel…'}
                            </p>
                          </div>
                        </div>
                        <div className="flex gap-2">
                          <button
                            type="button"
                            onClick={() => showToast('Opening private channel in Telegram')}
                            className={`flex flex-1 items-center justify-center gap-1.5 rounded-xl border ${borderCol} py-1.5 text-[11px] font-semibold cursor-pointer`}
                          >
                            <ExternalLink className="h-3.5 w-3.5" /> Open Channel
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setCloudConnected(false);
                              window.setTimeout(() => {
                                setCloudConnected(true);
                                showToast('Connected to TeleTube Cloud');
                              }, 450);
                            }}
                            className={`flex items-center justify-center gap-1 rounded-xl border ${borderCol} px-3 py-1.5 text-[11px] font-medium cursor-pointer`}
                          >
                            <RefreshCw className="h-3 w-3" /> Reconnect
                          </button>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => showToast('Opening Downloads/TeleTube')}
                        className={`flex w-full items-center justify-center gap-2 rounded-xl border ${borderCol} ${surface} py-2 text-xs font-medium cursor-pointer`}
                      >
                        <FolderOpen className="h-3.5 w-3.5" /> Open Downloads/TeleTube
                      </button>
                      <label className="flex items-center justify-between gap-2 py-1 text-xs cursor-pointer">
                        <span>Auto-sync all downloads to TeleTube Cloud</span>
                        <input
                          type="checkbox"
                          checked={autoUpload}
                          onChange={(e) => setAutoUpload(e.target.checked)}
                          className="h-4 w-4 shrink-0 accent-[#1DB954]"
                        />
                      </label>
                      {(['KEEP_LOCAL', 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD'] as LocalRetentionPolicy[]).map(
                        (pol) => (
                          <label
                            key={pol}
                            className={`flex items-start gap-2.5 rounded-xl border ${borderCol} ${surface} p-2.5 text-[11px] cursor-pointer`}
                          >
                            <input
                              type="radio"
                              checked={retention === pol}
                              onChange={() => setRetention(pol)}
                              className="mt-0.5 accent-[#1DB954]"
                            />
                            <span>
                              <strong className="block">
                                {pol === 'KEEP_LOCAL'
                                  ? 'Keep local copy after upload'
                                  : 'Auto-delete local copy after verified upload'}
                              </strong>
                              <span className={mutedText}>
                                {pol === 'KEEP_LOCAL'
                                  ? 'Save in Downloads/TeleTube and Telegram.'
                                  : 'Removes the real Downloads/TeleTube copy after TDLib verifies size.'}
                              </span>
                            </span>
                          </label>
                        )
                      )}

                      {/* Storage Analytics & One-Tap Cleanup */}
                      <div className={`rounded-2xl border ${borderCol} ${surface} p-3 space-y-2.5`}>
                        <div className="flex items-center justify-between gap-2">
                          <div>
                            <p className="flex items-center gap-1.5 text-xs font-semibold">
                              <HardDrive className={`h-3.5 w-3.5 ${accentText}`} /> Storage Analytics
                            </p>
                            <p className={`text-[10px] tabular-nums ${mutedText}`}>
                              {storageAnalytics.totalCacheMb} MB cache /{' '}
                              {cacheLimitMb >= 1024 ? `${cacheLimitMb / 1024} GB` : `${cacheLimitMb} MB`} limit ·{' '}
                              {formatFileSize(storageAnalytics.cloudTotalBytes)} in Cloud
                            </p>
                          </div>
                          <button
                            type="button"
                            disabled={storageAnalytics.totalCacheMb === 0}
                            onClick={() => {
                              setCacheUsedMb(0);
                              setArtLyricsCacheMb(0);
                              setStagingTempMb(0);
                              showToast('Cleared all temporary caches');
                            }}
                            className={`whitespace-nowrap shrink-0 rounded-lg border ${borderCol} px-2.5 py-1 text-[10px] font-semibold cursor-pointer disabled:opacity-40`}
                          >
                            Clear All
                          </button>
                        </div>

                        <div className={`flex h-2 w-full overflow-hidden rounded-full ${surfaceSubtle}`}>
                          <div
                            className="h-full bg-[#1DB954] transition-all duration-300"
                            style={{ width: `${Math.min(100, Math.round((cacheUsedMb / cacheLimitMb) * 100))}%` }}
                          />
                          <div
                            className="h-full bg-sky-400 transition-all duration-300"
                            style={{ width: `${Math.min(100, Math.round((artLyricsCacheMb / cacheLimitMb) * 100))}%` }}
                          />
                          <div
                            className="h-full bg-amber-400 transition-all duration-300"
                            style={{ width: `${Math.min(100, Math.round((stagingTempMb / cacheLimitMb) * 100))}%` }}
                          />
                        </div>

                        <div className="grid grid-cols-3 gap-1.5 text-[9.5px] tabular-nums">
                          <button
                            type="button"
                            onClick={() => {
                              setCacheUsedMb(0);
                              showToast('Cleared stream cache');
                            }}
                            className={`rounded-lg border ${borderCol} px-2 py-1.5 text-left cursor-pointer`}
                          >
                            <span className="block font-semibold text-[#1DB954]">Streams</span>
                            <span className={mutedText}>{cacheUsedMb} MB</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setArtLyricsCacheMb(0);
                              showToast('Cleared artwork & lyrics cache');
                            }}
                            className={`rounded-lg border ${borderCol} px-2 py-1.5 text-left cursor-pointer`}
                          >
                            <span className="block font-semibold text-sky-400">Art/Lyrics</span>
                            <span className={mutedText}>{artLyricsCacheMb} MB</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setStagingTempMb(0);
                              showToast('Cleared split/encrypt temp');
                            }}
                            className={`rounded-lg border ${borderCol} px-2 py-1.5 text-left cursor-pointer`}
                          >
                            <span className="block font-semibold text-amber-400">Temp</span>
                            <span className={mutedText}>{stagingTempMb} MB</span>
                          </button>
                        </div>

                        <div className="flex items-center justify-between gap-1">
                          {CACHE_LIMIT_OPTIONS_MB.map((mb) => {
                            const active = cacheLimitMb === mb;
                            return (
                              <button
                                key={mb}
                                type="button"
                                onClick={() => {
                                  setCacheLimitMb(mb);
                                  setCacheUsedMb((u) => Math.min(u, mb));
                                  showToast(`Cache limit set to ${mb >= 1024 ? `${mb / 1024} GB` : `${mb} MB`}`);
                                }}
                                className={`rounded-lg px-2 py-1 text-[10px] font-semibold tabular-nums cursor-pointer ${
                                  active
                                    ? isDark
                                      ? 'bg-[#1DB954]/20 text-[#1DB954]'
                                      : 'bg-[#15803D]/15 text-[#15803D]'
                                    : `${surfaceSubtle} ${mutedText}`
                                }`}
                              >
                                {mb >= 1024 ? `${mb / 1024} GB` : `${mb} MB`}
                              </button>
                            );
                          })}
                        </div>
                      </div>

                      {/* Cloud Encryption & Auto-Split */}
                      <div className={`rounded-2xl border ${borderCol} ${surface} p-3 space-y-2.5`}>
                        <p className="flex items-center gap-1.5 text-xs font-semibold">
                          <Lock className={`h-3.5 w-3.5 ${accentText}`} /> Cloud Vault Protection
                        </p>
                        <label className="flex items-center justify-between gap-2 text-xs cursor-pointer">
                          <span>Auto-split files above 1.9 GiB</span>
                          <input
                            type="checkbox"
                            checked={autoSplitEnabled}
                            onChange={(e) => setAutoSplitEnabled(e.target.checked)}
                            className="h-4 w-4 accent-[#1DB954]"
                          />
                        </label>
                        <label className="flex items-center justify-between gap-2 text-xs cursor-pointer">
                          <span>Encrypt private uploads (AES-256)</span>
                          <input
                            type="checkbox"
                            checked={encryptCloudDefault}
                            onChange={(e) => setEncryptCloudDefault(e.target.checked)}
                            className="h-4 w-4 accent-[#1DB954]"
                          />
                        </label>
                        {encryptCloudDefault && (
                          <div className="space-y-1">
                            <input
                              type="password"
                              value={encryptPassphrase}
                              onChange={(e) => setEncryptPassphrase(e.target.value)}
                              placeholder="Local vault passphrase"
                              autoComplete="off"
                              className={`w-full rounded-lg border ${borderCol} ${surfaceSubtle} px-2.5 py-1.5 text-[11px] outline-none`}
                            />
                            <p className={`text-[9.5px] ${mutedText}`}>
                              Encrypted locally before Telegram upload (.ttenc). Cannot be recovered if forgotten.
                            </p>
                          </div>
                        )}
                      </div>
                    </div>

                    {/* Downloads */}
                    <div className="space-y-2">
                      <p className={`text-[11px] font-semibold ${mutedText}`}>Downloads</p>
                      <label className="flex items-center justify-between text-xs cursor-pointer">
                        <div>
                          <span>Ask before downloading</span>
                          <p className={`text-[9.5px] ${mutedText}`}>Off = instant one-tap using saved preset</p>
                        </div>
                        <input
                          type="checkbox"
                          checked={askBeforeDownload}
                          onChange={(e) => setAskBeforeDownload(e.target.checked)}
                          className="h-4 w-4 accent-[#1DB954]"
                        />
                      </label>
                      <label className="flex items-center justify-between text-xs cursor-pointer">
                        <span>SponsorBlock removal</span>
                        <input
                          type="checkbox"
                          checked={sponsorBlockEnabled}
                          onChange={(e) => setSponsorBlockEnabled(e.target.checked)}
                          className="h-4 w-4 accent-[#1DB954]"
                        />
                      </label>
                      <label className="flex items-center justify-between text-xs cursor-pointer">
                        <span>Embed ID3, cover art & lyrics</span>
                        <input
                          type="checkbox"
                          checked={embedLyricsEnabled}
                          onChange={(e) => setEmbedLyricsEnabled(e.target.checked)}
                          className="h-4 w-4 accent-[#1DB954]"
                        />
                      </label>
                      <label className="flex items-center justify-between text-xs cursor-pointer">
                        <span>Wi-Fi only</span>
                        <input
                          type="checkbox"
                          checked={wifiOnly}
                          onChange={(e) => setWifiOnly(e.target.checked)}
                          className="h-4 w-4 accent-[#1DB954]"
                        />
                      </label>
                      <div className="flex items-center justify-between text-xs">
                        <span>Concurrent jobs</span>
                        <div className="flex gap-2">
                          {[1, 2, 3].map((n) => (
                            <button
                              key={n}
                              type="button"
                              onClick={() => setMaxConcurrent(n)}
                              className={`px-2 py-0.5 text-xs font-semibold cursor-pointer ${
                                maxConcurrent === n ? accentText : mutedText
                              }`}
                            >
                              {n}
                            </button>
                          ))}
                        </div>
                      </div>
                      <p className={`pt-0.5 text-[10px] font-medium ${mutedText}`}>Default Quality</p>
                      <div className="flex flex-wrap gap-1.5">
                        {OUTPUT_PRESETS.slice(0, 6).map((p) => (
                          <button
                            key={p.id}
                            type="button"
                            onClick={() => {
                              setDefaultPresetId(p.id);
                              showToast(`Default quality: ${p.label}`);
                            }}
                            className={`whitespace-nowrap rounded-lg border px-2.5 py-1 text-[10px] font-semibold cursor-pointer ${
                              defaultPresetId === p.id
                                ? `${accentBg} text-black border-transparent`
                                : `${borderCol} ${mutedText}`
                            }`}
                          >
                            {p.label}
                          </button>
                        ))}
                      </div>
                    </div>

                    {/* Appearance & Updates */}
                    <div className="space-y-2">
                      <p className={`text-[11px] font-semibold ${mutedText}`}>Appearance</p>
                      <div className="flex gap-2">
                        {(['DARK', 'LIGHT', 'SYSTEM'] as ThemePreference[]).map((pref) => (
                          <button
                            key={pref}
                            type="button"
                            onClick={() => setThemePref(pref)}
                            className={`rounded-full border px-3 py-1 text-[11px] font-semibold cursor-pointer ${
                              themePref === pref
                                ? `${accentBg} text-black border-transparent`
                                : `${borderCol} ${mutedText}`
                            }`}
                          >
                            {pref[0] + pref.slice(1).toLowerCase()}
                          </button>
                        ))}
                      </div>
                      <div className={`rounded-xl border ${borderCol} ${isDark ? 'bg-[#1DB954]/10' : 'bg-[#15803D]/10'} px-3 py-2`}>
                        <p className="text-[11px] font-semibold">Update signing: Release-signed</p>
                        <p className={`text-[10px] ${mutedText}`}>
                          Ready for seamless over-the-top updates
                        </p>
                        <p className={`mt-1 text-[10px] tabular-nums ${mutedText}`}>
                          Installed: v3.0.0 (build 30)
                        </p>
                      </div>

                      {/* Smart Engines Auto-Update & Component Health */}
                      <div className={`rounded-2xl border ${borderCol} ${surface} p-3 space-y-2`}>
                        <div className="flex items-center justify-between">
                          <div>
                            <p className="text-[11px] font-semibold">Auto-update extraction engine</p>
                            <p className={`text-[9.5px] ${mutedText}`}>
                              Update on launch (any network) &amp; auto-fix errors
                            </p>
                          </div>
                          <input
                            type="checkbox"
                            checked={autoUpdateEnginesOnWifi}
                            onChange={(e) => setAutoUpdateEnginesOnWifi(e.target.checked)}
                            className="h-4 w-4 accent-[#1DB954]"
                          />
                        </div>
                        <div className={`divide-y ${dividerCol} border-t ${borderCol} pt-1`}>
                          {engineComponents.map((comp) => (
                            <div key={comp.id} className="flex items-center justify-between py-1.5 text-[10px]">
                              <div className="min-w-0 pr-2">
                                <p className="truncate font-semibold">{comp.name}</p>
                                <p className={`truncate text-[9.5px] tabular-nums ${mutedText}`}>
                                  {comp.version} · {comp.detail}
                                </p>
                              </div>
                              <span className={`shrink-0 font-semibold ${comp.status === 'Checking…' || comp.status === 'Updating…' ? 'text-amber-400' : accentText}`}>
                                {comp.status}
                              </span>
                            </div>
                          ))}
                        </div>
                      </div>

                      <div className="flex gap-2 pt-1">
                        <button
                          type="button"
                          disabled={engineUpdating}
                          onClick={handleSmartEngineRepair}
                          className={`flex-1 rounded-xl border ${borderCol} ${surface} py-2 text-[11px] font-semibold cursor-pointer disabled:opacity-60`}
                        >
                          {engineUpdating ? 'Updating…' : 'Update & Repair'}
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setUpdateErrorMsg(null);
                            setUpdatePhase('checking');
                            setUpdateProgress(0);
                            window.setTimeout(() => {
                              setUpdatePhase('available');
                              setShowUpdateNotification(true);
                              setShowMandatoryUpdateDialog(true);
                            }, 550);
                          }}
                          className={`flex-1 rounded-xl border ${borderCol} ${surface} py-2 text-[11px] font-semibold cursor-pointer`}
                        >
                          {updatePhase === 'checking' ? 'Checking…' : 'Check Update'}
                        </button>
                      </div>
                      {updateMsg && <p className={`text-[10px] ${mutedText}`}>{updateMsg}</p>}
                      {updatePhase === 'error' && updateErrorMsg && (
                        <div className="flex items-start gap-2 rounded-xl border border-rose-500/30 bg-rose-500/10 p-2.5 text-[10px] text-rose-500">
                          <AlertCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                          <span>{updateErrorMsg} Tap Check Update to retry.</span>
                        </div>
                      )}

                      {updatePhase !== 'idle' && updatePhase !== 'checking' && updatePhase !== 'error' && (
                        <div className={`rounded-2xl border ${borderCol} ${surface} p-3 space-y-2`}>
                          <div className="flex items-center gap-2">
                            {updatePhase === 'verifying' || updatePhase === 'installed' ? (
                              <ShieldCheck className={`h-4 w-4 shrink-0 ${accentText}`} />
                            ) : (
                              <DownloadCloud className={`h-4 w-4 shrink-0 ${accentText}`} />
                            )}
                            <div className="min-w-0 flex-1">
                              <p className="text-xs font-semibold">
                                {updatePhase === 'installed'
                                  ? `TeleTube v${SAMPLE_UPDATE_INFO.versionName} ready`
                                  : `TeleTube v${SAMPLE_UPDATE_INFO.versionName} available`}
                              </p>
                              <p className={`text-[10px] ${mutedText}`}>
                                {SAMPLE_UPDATE_INFO.abi} · {formatFileSize(SAMPLE_UPDATE_INFO.sizeBytes)}
                              </p>
                            </div>
                          </div>
                          <p className={`text-[10px] ${mutedText}`}>{SAMPLE_UPDATE_INFO.changelog}</p>

                          {updatePhase === 'available' && (
                            <button
                              type="button"
                              onClick={() => {
                                setUpdateProgress(8);
                                setUpdatePhase('downloading');
                              }}
                              className={`w-full rounded-xl py-2 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                            >
                              Download &amp; Install
                            </button>
                          )}

                          {updatePhase === 'downloading' && (
                            <div className="space-y-1">
                              <div className={`h-1.5 w-full overflow-hidden rounded-full ${surfaceSubtle}`}>
                                <div
                                  className={`h-full transition-all duration-200 ${accentBg}`}
                                  style={{ width: `${updateProgress}%` }}
                                />
                              </div>
                              <div className={`flex justify-between text-[10px] tabular-nums ${mutedText}`}>
                                <span>
                                  Downloading APK ·{' '}
                                  {formatFileSize((SAMPLE_UPDATE_INFO.sizeBytes * updateProgress) / 100)}
                                </span>
                                <span className="font-semibold">{updateProgress}%</span>
                              </div>
                            </div>
                          )}

                          {updatePhase === 'verifying' && (
                            <div className="space-y-1">
                              <div className={`h-1.5 w-full overflow-hidden rounded-full ${surfaceSubtle}`}>
                                <div className={`h-full w-full animate-pulse ${accentBg}`} />
                              </div>
                              <p className={`text-[10px] ${mutedText}`}>
                                Verifying SHA-256 ({SAMPLE_UPDATE_INFO.sha256Short})…
                              </p>
                            </div>
                          )}

                          {updatePhase === 'permission' && (
                            <div className="space-y-2">
                              <p className="text-[10px] text-rose-500">
                                Allow &ldquo;Install unknown apps&rdquo; for TeleTube to continue.
                              </p>
                              <button
                                type="button"
                                onClick={() => {
                                  setUpdatePhase('ready');
                                  showToast('Install permission granted');
                                }}
                                className={`w-full rounded-xl py-2 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                              >
                                Allow &amp; Install
                              </button>
                            </div>
                          )}

                          {updatePhase === 'ready' && (
                            <button
                              type="button"
                              onClick={() => {
                                setUpdatePhase('installed');
                                showToast(`Launching installer for v${SAMPLE_UPDATE_INFO.versionName}`);
                              }}
                              className={`w-full rounded-xl py-2 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                            >
                              Install Update
                            </button>
                          )}

                          {updatePhase === 'installed' && (
                            <p className={`text-[10px] font-medium ${accentText}`}>
                              Verified Release APK opened in Android installer.
                            </p>
                          )}
                        </div>
                      )}
                    </div>
                  </div>
                )}
              </div>

              {/* Floating PiP Video Window Mock */}
              {isPip && currentItem && (
                <div className="absolute bottom-[122px] right-3 z-40 w-[142px] overflow-hidden rounded-xl border border-white/20 bg-black shadow-2xl">
                  <img
                    src={currentItem.thumbnail}
                    alt=""
                    className="aspect-video w-full object-cover"
                  />
                  <div className="flex items-center justify-between bg-black/80 px-2 py-1 text-white">
                    <button
                      type="button"
                      onClick={() => setIsPlaying((p) => !p)}
                      className="cursor-pointer"
                    >
                      {isPlaying ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setIsPip(false);
                        setActiveTab('player');
                      }}
                      className="cursor-pointer"
                    >
                      <Maximize2 className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setIsPip(false)}
                      className="cursor-pointer"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              )}

              {/* Docked Search Batch Selection Action Bar */}
              {activeTab === 'search' &&
                (selectedTgIds.length > 0 ||
                  selectedYtIds.length > 0 ||
                  selectedSearchCatalogIds.length > 0) && (
                <div className="px-2 pb-1.5">
                  <div className={`rounded-2xl border border-[#1DB954]/35 ${surface} p-2.5 shadow-xl space-y-2`}>
                    {(selectedYtIds.length > 0 || selectedSearchCatalogIds.length > 0) && (
                      <div className="flex gap-1 overflow-x-auto">
                        {(selectedYtIds.length > 0
                          ? ([
                              { id: 'flac', label: 'FLAC' },
                              { id: 'opus', label: 'Opus' },
                              { id: 'mp3_320', label: 'MP3 320' },
                              { id: 'm4a', label: 'M4A' },
                              { id: 'mp4_720', label: '720p' },
                              { id: 'mp4_1080', label: '1080p' },
                            ] as const)
                          : ([
                              { id: 'flac', label: 'FLAC' },
                              { id: 'opus', label: 'Opus' },
                              { id: 'mp3_320', label: 'MP3 320' },
                              { id: 'm4a', label: 'M4A' },
                            ] as const)
                        ).map((p) => {
                          const isActive =
                            selectedYtIds.length === 0 && (batchYtFmt === 'mp4_720' || batchYtFmt === 'mp4_1080')
                              ? p.id === 'mp3_320'
                              : batchYtFmt === p.id;
                          return (
                            <button
                              key={p.id}
                              type="button"
                              onClick={() => setBatchYtFmt(p.id)}
                              className={`shrink-0 whitespace-nowrap rounded-lg px-2.5 py-1 text-[10px] font-semibold cursor-pointer ${
                                isActive
                                  ? `${accentBg} text-black`
                                  : `${surfaceSubtle} ${mutedText}`
                              }`}
                            >
                              {p.label}
                            </button>
                          );
                        })}
                      </div>
                    )}
                    <div className="flex items-center gap-2">
                      <span className="shrink-0 pl-1 text-[11px] font-semibold tabular-nums">
                        {selectedTgIds.length + selectedYtIds.length + selectedSearchCatalogIds.length} selected
                      </span>
                      <div className="flex flex-1 items-center justify-end gap-1.5">
                        <button
                          type="button"
                          onClick={() => {
                            setSelectedTgIds([]);
                            setSelectedYtIds([]);
                            setSelectedSearchCatalogIds([]);
                          }}
                          className={`rounded-xl px-2.5 py-2 text-[11px] font-medium ${mutedText} cursor-pointer whitespace-nowrap`}
                        >
                          Clear
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            if (selectedTgIds.length > 0) {
                              downloadTelegramBatch(
                                tgMatches.filter((t) => selectedTgIds.includes(t.id))
                              );
                            }
                            if (selectedYtIds.length > 0) {
                              downloadYoutubeBatch();
                            }
                            if (selectedSearchCatalogIds.length > 0) {
                              downloadSearchCatalogBatch();
                            }
                          }}
                          className={`flex items-center justify-center gap-1.5 rounded-xl px-3.5 py-2 text-[11px] font-bold text-black cursor-pointer whitespace-nowrap ${accentBg}`}
                        >
                          <Download className="h-3.5 w-3.5" />
                          Download
                        </button>
                      </div>
                    </div>
                  </div>
                </div>
              )}

              {/* Mini-Player Bar */}
              {activeTab !== 'player' && currentItem && (
                <div className="px-2 pb-1">
                  <div
                    onPointerDown={(e) => {
                      miniSwipeStartX.current = e.clientX;
                    }}
                    onPointerUp={(e) => {
                      const start = miniSwipeStartX.current;
                      miniSwipeStartX.current = null;
                      if (start !== null && Math.abs(e.clientX - start) > 48 && queue.length > 1) {
                        const idx = queue.findIndex((i) => i.id === currentItem.id);
                        const delta = e.clientX - start < 0 ? 1 : -1;
                        const nextIdx = (idx + delta + queue.length) % queue.length;
                        playMedia(queue[nextIdx], queue);
                        showToast(delta > 0 ? 'Skipped to next' : 'Previous track');
                        return;
                      }
                    }}
                      onClick={() => navigateToTab('player')}
                      className={`overflow-hidden rounded-xl border ${borderCol} ${surface} cursor-pointer touch-pan-y`}
                      style={{
                        background: `linear-gradient(90deg, ${currentAccent}3D 0%, ${
                          isDark ? '#121218' : '#FFFFFF'
                        } 65%)`,
                      }}
                    >
                      <div className="flex items-center gap-2.5 px-2.5 py-2">
                        <img
                          src={currentItem.thumbnail}
                          alt=""
                          className="h-10 w-10 shrink-0 rounded-lg object-cover"
                        />
                        <div className="min-w-0 flex-1">
                          <p className="truncate text-[11.5px] font-semibold">
                            {currentItem.name.replace(/\.[^.]+$/, '')}
                          </p>
                          <p className={`truncate text-[10px] tabular-nums ${mutedText}`}>
                            {(currentItem.isCloudOnly ? 'Telegram stream' : isPlaying ? 'Playing offline' : 'Paused')} · {formatDuration(progressSec)} / {formatDuration(currentItem.durationSeconds || 210)}
                          </p>
                        </div>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setIsPlaying((p) => !p);
                          }}
                          className="flex h-10 w-10 items-center justify-center rounded-lg cursor-pointer"
                          aria-label={isPlaying ? 'Pause' : 'Play'}
                        >
                          {isPlaying ? <Pause className="h-4 w-4" /> : <Play className="h-4 w-4" />}
                        </button>
                      </div>
                      <div className="h-[2px] w-full bg-white/10">
                        <div
                          className={`h-full ${accentBg}`}
                          style={{
                            width: `${Math.min(
                              100,
                              (progressSec / (currentItem.durationSeconds || 210)) * 100
                            )}%`,
                          }}
                        />
                      </div>
                    </div>
                  </div>
                )}

              {/* Sleek 4-Tab Bottom Navigation Bar */}
              <nav
                className={`grid h-[60px] shrink-0 grid-cols-4 items-center border-t ${borderCol} ${surface} px-1 pb-1`}
              >
                {(
                  [
                    { id: 'search', label: 'Search', icon: Search },
                    { id: 'library', label: 'Library', icon: Library },
                    { id: 'player', label: 'Player', icon: PlayCircle },
                    { id: 'settings', label: 'Settings', icon: Settings },
                  ] as const
                ).map((tab) => {
                  const Icon = tab.icon;
                  const active = activeTab === tab.id;
                  return (
                    <button
                      key={tab.id}
                      type="button"
                      onClick={() => navigateToTab(tab.id)}
                      className={`relative flex h-full flex-col items-center justify-center gap-0.5 text-[9.5px] cursor-pointer ${
                        active ? 'font-semibold' : `font-medium ${mutedText}`
                      }`}
                    >
                      <span className="relative flex items-center justify-center">
                        <Icon className={`h-[18px] w-[18px] ${active ? accentText : ''}`} />
                        {tab.id === 'search' && activeCount > 0 && (
                          <span
                            className={`absolute -right-2 -top-1 flex h-3.5 min-w-[14px] items-center justify-center rounded-full px-1 text-[8px] font-bold text-black ${accentBg}`}
                          >
                            {activeCount}
                          </span>
                        )}
                      </span>
                      <span className="truncate whitespace-nowrap">{tab.label}</span>
                      <span
                        className={`mt-0.5 h-[2px] w-5 rounded-full transition-colors ${
                          active ? accentBg : 'bg-transparent'
                        }`}
                      />
                    </button>
                  );
                })}
              </nav>

              {/* Torrent & Magnet File-List Inspection Modal */}
              {torrentSheet && (() => {
                const selectedFiles = torrentSheet.result.files.filter((f) =>
                  torrentSheet.selectedIndices.includes(f.index)
                );
                const selectedBytes = selectedFiles.reduce((s, f) => s + f.sizeBytes, 0);
                return (
                  <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/65 backdrop-blur-[2px]">
                    <div className={`flex max-h-[88%] flex-col rounded-t-3xl border-t ${borderCol} ${surface}`}>
                      <div className="flex items-start gap-3 p-4 pb-2">
                        <div className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${isDark ? 'bg-[#1DB954]/15 text-[#1DB954]' : 'bg-[#15803D]/15 text-[#15803D]'}`}>
                          <Link2 className="h-5 w-5" />
                        </div>
                        <div className="min-w-0 flex-1">
                          <h2 className="line-clamp-2 text-sm font-bold leading-snug">{torrentSheet.result.title}</h2>
                          <p className={`mt-0.5 text-[10px] tabular-nums ${mutedText}`}>
                            {torrentSheet.result.seeders} seeds · {torrentSheet.result.files.length} files · {formatFileSize(torrentSheet.result.sizeBytes)}
                          </p>
                        </div>
                        <button
                          type="button"
                          onClick={() => setTorrentSheet(null)}
                          className="p-1.5 cursor-pointer"
                          aria-label="Close"
                        >
                          <X className="h-4 w-4" />
                        </button>
                      </div>

                      {torrentSheet.loading ? (
                        <div className="flex flex-col items-center gap-2 py-10">
                          <Loader2 className={`h-5 w-5 animate-spin ${accentText}`} />
                          <p className={`text-xs ${mutedText}`}>Inspecting torrent file list via aria2c…</p>
                        </div>
                      ) : (
                        <>
                          <div className={`flex items-center justify-between gap-2 border-y ${borderCol} px-4 py-2`}>
                            <div className="flex gap-1.5">
                              {(['ALL', 'AUDIO', 'VIDEO'] as const).map((kind) => (
                                <button
                                  key={kind}
                                  type="button"
                                  onClick={() => {
                                    const list = torrentSheet.result.files.filter((f) =>
                                      kind === 'AUDIO' ? f.isAudio : kind === 'VIDEO' ? f.isVideo : true
                                    );
                                    setTorrentSheet((cur) =>
                                      cur ? { ...cur, selectedIndices: list.map((f) => f.index) } : null
                                    );
                                  }}
                                  className={`rounded-lg border ${borderCol} ${surfaceSubtle} px-2.5 py-1 text-[10px] font-semibold cursor-pointer`}
                                >
                                  {kind === 'ALL' ? 'All' : kind === 'AUDIO' ? 'Audio only' : 'Video only'}
                                </button>
                              ))}
                            </div>
                            <span className={`text-[10px] font-semibold tabular-nums ${accentText}`}>
                              {selectedFiles.length} / {torrentSheet.result.files.length} · {formatFileSize(selectedBytes)}
                            </span>
                          </div>

                          <div className={`studio-scroll flex-1 divide-y ${dividerCol} overflow-y-auto px-4`}>
                            {torrentSheet.result.files.map((f) => {
                              const checked = torrentSheet.selectedIndices.includes(f.index);
                              return (
                                <button
                                  key={f.index}
                                  type="button"
                                  onClick={() =>
                                    setTorrentSheet((cur) =>
                                      cur
                                        ? {
                                            ...cur,
                                            selectedIndices: cur.selectedIndices.includes(f.index)
                                              ? cur.selectedIndices.filter((x) => x !== f.index)
                                              : [...cur.selectedIndices, f.index],
                                          }
                                        : null
                                    )
                                  }
                                  className="flex w-full items-center gap-2.5 py-2.5 text-left cursor-pointer"
                                >
                                  {checked ? (
                                    <CheckSquare className={`h-4 w-4 shrink-0 ${accentText}`} />
                                  ) : (
                                    <Square className={`h-4 w-4 shrink-0 ${mutedText}`} />
                                  )}
                                  <div className="min-w-0 flex-1">
                                    <p className="truncate text-[11.5px] font-medium">{f.path}</p>
                                    <p className={`text-[10px] tabular-nums ${mutedText}`}>
                                      {f.extension.toUpperCase()} · {f.isVideo ? 'Video' : 'Audio'} · {formatFileSize(f.sizeBytes)}
                                    </p>
                                  </div>
                                </button>
                              );
                            })}
                          </div>

                          <div className={`border-t ${borderCol} p-4 space-y-2.5`}>
                            <label className="flex items-center justify-between text-[11px] cursor-pointer">
                              <span className="font-medium">Upload selected media to TeleTube Cloud</span>
                              <input
                                type="checkbox"
                                checked={torrentSheet.uploadToCloud}
                                onChange={(e) =>
                                  setTorrentSheet((cur) =>
                                    cur ? { ...cur, uploadToCloud: e.target.checked } : null
                                  )
                                }
                                className="h-4 w-4 accent-[#1DB954] cursor-pointer"
                              />
                            </label>
                            <button
                              type="button"
                              disabled={selectedFiles.length === 0}
                              onClick={confirmTorrentSheetDownload}
                              className={`flex w-full items-center justify-center gap-2 rounded-xl py-2.5 text-xs font-bold text-black cursor-pointer disabled:opacity-50 ${accentBg}`}
                            >
                              <Download className="h-3.5 w-3.5" />
                              Download {selectedFiles.length} Selected ({formatFileSize(selectedBytes)})
                            </button>
                          </div>
                        </>
                      )}
                    </div>
                  </div>
                );
              })()}

              {/* Artist Discography Picker Sheet */}
              {selectedArtist && (() => {
                const artistReleases = SAMPLE_CATALOG_RELEASES.filter((r) => r.artistId === selectedArtist.id);
                const availableTypes: ReleaseType[] = (['ALBUM', 'EP', 'SINGLE'] as ReleaseType[]).filter((t) =>
                  artistReleases.some((r) => r.type === t)
                );
                const currentType: ReleaseType = availableTypes.includes(discographyType)
                  ? discographyType
                  : availableTypes[0] || 'ALBUM';
                const visibleReleases = artistReleases.filter((r) => r.type === currentType);
                const allTracksInArtist = artistReleases.flatMap((r) => r.tracks);
                const selectedTracks = allTracksInArtist.filter((t) => selectedCatalogTrackIds.includes(t.id));
                const extPreview = discographyFormat === 'm4a' ? 'm4a' : 'mp3';
                const sampleAlbum = visibleReleases[0]?.title || 'Album';
                return (
                  <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/65 backdrop-blur-[2px]">
                    <div className={`flex max-h-[86%] flex-col rounded-t-3xl border-t ${borderCol} ${surface}`}>
                      <div className="flex items-center gap-3 p-4 pb-2">
                        <img
                          src={selectedArtist.artworkUrl}
                          alt=""
                          className="h-14 w-14 shrink-0 rounded-full object-cover ring-1 ring-white/15"
                        />
                        <div className="min-w-0 flex-1">
                          <h2 className="truncate font-display text-lg font-bold">{selectedArtist.name}</h2>
                          <p className={`text-[10.5px] ${mutedText}`}>
                            {artistReleases.length} releases · Tap to expand &amp; select
                          </p>
                        </div>
                        <button
                          type="button"
                          onClick={() => setSelectedArtist(null)}
                          className="p-1.5 cursor-pointer"
                        >
                          <X className="h-4 w-4" />
                        </button>
                      </div>

                      <div className="px-4 pb-2">
                        <div className={`flex items-center gap-1.5 rounded-lg ${surfaceSubtle} px-2.5 py-1.5 text-[9.5px] font-mono ${mutedText}`}>
                          <Folder className={`h-3 w-3 shrink-0 ${accentText}`} />
                          <span className="truncate">
                            Downloads/TeleTube/{sanitizeFolderName(selectedArtist.name)}/{sanitizeFolderName(sampleAlbum)}/01 - Title.{extPreview}
                          </span>
                        </div>
                      </div>

                      <div className="flex items-center gap-1.5 px-4 pb-2">
                        {([
                          { id: 'mp3_320', label: 'MP3 320' },
                          { id: 'm4a', label: 'M4A' },
                          { id: 'mp3_192', label: 'MP3 192' },
                        ] as const).map((fmt) => (
                          <button
                            key={fmt.id}
                            type="button"
                            onClick={() => setDiscographyFormat(fmt.id)}
                            className={`rounded-full px-2.5 py-1 text-[10px] font-semibold cursor-pointer ${
                              discographyFormat === fmt.id
                                ? `${accentBg} text-black`
                                : `border ${borderCol} ${mutedText}`
                            }`}
                          >
                            {fmt.label}
                          </button>
                        ))}
                      </div>

                      <div className="flex gap-1.5 px-4 pb-2.5">
                        {availableTypes.map((type) => (
                          <button
                            key={type}
                            type="button"
                            onClick={() => setDiscographyType(type)}
                            className={`flex-1 rounded-xl py-1.5 text-[11px] font-semibold cursor-pointer ${
                              currentType === type
                                ? 'bg-white text-black'
                                : `border ${borderCol} ${mutedText}`
                            }`}
                          >
                            {type === 'ALBUM' ? 'Albums' : type === 'EP' ? 'EPs' : 'Singles'}
                          </button>
                        ))}
                      </div>

                      <div className="studio-scroll flex-1 overflow-y-auto px-4 pb-3 space-y-2">
                        {visibleReleases.map((rel) => {
                          const isExpanded = expandedReleaseId === rel.id;
                          const allChecked = rel.tracks.every((t) => selectedCatalogTrackIds.includes(t.id));
                          return (
                            <div key={rel.id} className={`rounded-2xl border ${borderCol} ${surfaceSubtle} overflow-hidden`}>
                              <div className="flex items-center gap-2.5 p-2.5">
                                <button
                                  type="button"
                                  onClick={() =>
                                    setExpandedReleaseId((cur) => (cur === rel.id ? null : rel.id))
                                  }
                                  className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                                >
                                  <img
                                    src={rel.artworkUrl}
                                    alt=""
                                    className="h-11 w-11 shrink-0 rounded-lg object-cover"
                                  />
                                  <div className="min-w-0 flex-1">
                                    <p className="truncate text-xs font-semibold">{rel.title}</p>
                                    <p className={`truncate text-[10px] tabular-nums ${mutedText}`}>
                                      {rel.releaseYear} · {rel.tracks.length} track{rel.tracks.length === 1 ? '' : 's'}
                                    </p>
                                  </div>
                                  {isExpanded ? (
                                    <ChevronDown className={`h-4 w-4 ${mutedText}`} />
                                  ) : (
                                    <ChevronRight className={`h-4 w-4 ${mutedText}`} />
                                  )}
                                </button>
                                <button
                                  type="button"
                                  onClick={() =>
                                    enqueueDiscographyTracks(selectedArtist.name, rel.title, rel.releaseYear, rel.tracks)
                                  }
                                  className={`rounded-lg p-1.5 cursor-pointer ${accentText}`}
                                  title="Download album"
                                >
                                  <Download className="h-4 w-4" />
                                </button>
                              </div>

                              {isExpanded && (
                                <div className={`border-t ${borderCol} px-2.5 py-2 space-y-1`}>
                                  <div className="flex items-center justify-between pb-1">
                                    <button
                                      type="button"
                                      onClick={() => {
                                        const ids = rel.tracks.map((t) => t.id);
                                        setSelectedCatalogTrackIds((prev) =>
                                          allChecked
                                            ? prev.filter((id) => !ids.includes(id))
                                            : Array.from(new Set([...prev, ...ids]))
                                        );
                                      }}
                                      className={`text-[10px] font-semibold cursor-pointer ${accentText}`}
                                    >
                                      {allChecked ? 'Unselect album' : 'Select all tracks'}
                                    </button>
                                    <button
                                      type="button"
                                      onClick={() =>
                                        enqueueDiscographyTracks(
                                          selectedArtist.name,
                                          rel.title,
                                          rel.releaseYear,
                                          rel.tracks
                                        )
                                      }
                                      className={`text-[10px] font-semibold cursor-pointer ${mutedText}`}
                                    >
                                      Download album
                                    </button>
                                  </div>
                                  {rel.tracks.map((track) => {
                                    const checked = selectedCatalogTrackIds.includes(track.id);
                                    return (
                                      <button
                                        key={track.id}
                                        type="button"
                                        onClick={() =>
                                          setSelectedCatalogTrackIds((prev) =>
                                            prev.includes(track.id)
                                              ? prev.filter((id) => id !== track.id)
                                              : [...prev, track.id]
                                          )
                                        }
                                        className="flex w-full items-center gap-2 rounded-lg px-1.5 py-1.5 text-left hover:bg-white/5 cursor-pointer"
                                      >
                                        {checked ? (
                                          <CheckSquare className={`h-3.5 w-3.5 shrink-0 ${accentText}`} />
                                        ) : (
                                          <Square className={`h-3.5 w-3.5 shrink-0 ${mutedText}`} />
                                        )}
                                        <span className={`w-5 text-[10px] tabular-nums ${mutedText}`}>
                                          {String(track.trackNumber).padStart(2, '0')}
                                        </span>
                                        <span className="flex-1 truncate text-[11.5px]">{track.title}</span>
                                        <span className={`text-[10px] tabular-nums ${mutedText}`}>
                                          {formatDuration(track.durationSeconds)}
                                        </span>
                                      </button>
                                    );
                                  })}
                                </div>
                              )}
                            </div>
                          );
                        })}
                      </div>

                      <div className={`border-t ${borderCol} p-3.5`}>
                        <button
                          type="button"
                          onClick={() => {
                            if (selectedTracks.length > 0) {
                              const targetReleases = artistReleases.filter((r) =>
                                r.tracks.some((t) => selectedCatalogTrackIds.includes(t.id))
                              );
                              targetReleases.forEach((rel) => {
                                const relTracks = rel.tracks.filter((t) =>
                                  selectedCatalogTrackIds.includes(t.id)
                                );
                                enqueueDiscographyTracks(
                                  selectedArtist.name,
                                  rel.title,
                                  rel.releaseYear,
                                  relTracks
                                );
                              });
                            } else if (visibleReleases[0]) {
                              const target =
                                visibleReleases.find((r) => r.id === expandedReleaseId) || visibleReleases[0];
                              enqueueDiscographyTracks(
                                selectedArtist.name,
                                target.title,
                                target.releaseYear,
                                target.tracks
                              );
                            }
                          }}
                          className={`flex w-full items-center justify-center gap-2 rounded-2xl py-3 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                        >
                          <Download className="h-4 w-4" />
                          {selectedTracks.length > 0
                            ? `Download ${selectedTracks.length} Selected`
                            : `Download ${
                                (visibleReleases.find((r) => r.id === expandedReleaseId) || visibleReleases[0])
                                  ?.title || 'Album'
                              }`}
                        </button>
                      </div>
                    </div>
                  </div>
                );
              })()}

              {/* Preview & File Selection Sheet (full scrollable playlists + all folders/playlists!) */}
              {previewTarget && (
                <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/60 backdrop-blur-[2px]">
                  <div className={`studio-scroll max-h-[82%] overflow-y-auto rounded-t-3xl border-t ${borderCol} ${surface} p-4 pb-6`}>
                    <div className="mb-3 flex items-center justify-between">
                      <span className={`text-[11px] font-semibold ${mutedText}`}>Preview &amp; Select</span>
                      <button
                        type="button"
                        onClick={() => setPreviewTarget(null)}
                        className="p-1 cursor-pointer"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>

                    <div
                      className="flex items-center gap-3 rounded-2xl p-2.5"
                      style={{
                        background: `linear-gradient(90deg, ${accentColorForTitle(
                          previewTarget.title
                        )}55 0%, transparent 100%)`,
                      }}
                    >
                      <img
                        src={previewTarget.thumbnail}
                        alt=""
                        className="h-14 w-14 shrink-0 rounded-xl object-cover"
                      />
                      <div className="min-w-0 flex-1">
                        <p className="line-clamp-2 text-sm font-bold">{previewTarget.title}</p>
                        <p className={`text-[10px] ${mutedText}`}>
                          {previewTarget.channel} · {formatDuration(previewTarget.durationSeconds)}
                        </p>
                      </div>
                    </div>

                    {previewLoading && (
                      <div className="mt-2.5 space-y-1">
                        <div className={`h-1 w-full overflow-hidden rounded-full ${surfaceSubtle}`}>
                          <div className={`h-full w-2/3 animate-pulse rounded-full ${accentBg}`} />
                        </div>
                        <p className={`text-[10px] ${accentText}`}>Loading exact stream sizes &amp; tracks…</p>
                      </div>
                    )}

                    <button
                      type="button"
                      onClick={() => {
                        const fmt = formatOptions.find((f) => f.id === selectedFormatId);
                        playMedia({
                          id: `prev_${previewTarget.id}`,
                          name: `${previewTarget.title}.${fmt?.extension || 'mp3'}`,
                          extension: fmt?.extension || 'mp3',
                          sizeBytes: 0,
                          durationSeconds: previewTarget.durationSeconds,
                          thumbnail: previewTarget.thumbnail,
                          folderId: null,
                          inSavedMessages: false,
                          isCloudOnly: true,
                          isOnlinePreview: true,
                          sourceLabel: 'Online preview',
                        });
                        setPreviewTarget(null);
                      }}
                      className={`mt-3 flex w-full items-center justify-center gap-1.5 rounded-xl border ${borderCol} py-2 text-xs font-semibold cursor-pointer`}
                    >
                      <Play className="h-3.5 w-3.5" /> Preview Online
                    </button>

                    {(previewTarget.isPlaylist || (previewTarget.playlistEntries && previewTarget.playlistEntries.length > 0)) && (
                      <div className="mt-2.5 flex items-center gap-2 rounded-xl bg-[#1DB954]/12 px-3 py-2 text-[10.5px]">
                        <Folder className={`h-3.5 w-3.5 shrink-0 ${accentText}`} />
                        <span>
                          Creates folder &ldquo;{sanitizeFolderName(previewTarget.title)}&rdquo; · Album = playlist name · 01 - Title
                        </span>
                      </div>
                    )}

                    <div className="mt-4">
                      <p className={`mb-1.5 text-[11px] font-semibold ${mutedText}`}>Format</p>
                      <div className="space-y-1">
                        {formatOptions.map((opt) => {
                          const active = selectedFormatId === opt.id;
                          return (
                            <button
                              key={opt.id}
                              type="button"
                              onClick={() => setSelectedFormatId(opt.id)}
                              className={`flex w-full items-center justify-between rounded-xl border px-3 py-2 text-xs cursor-pointer ${
                                active
                                  ? 'border-[#1DB954]/60 bg-[#1DB954]/12 font-semibold'
                                  : `border-transparent ${mutedText}`
                              }`}
                            >
                              <span>{opt.label}</span>
                              <span>~{formatFileSize(opt.approxBytes)}</span>
                            </button>
                          );
                        })}
                      </div>
                    </div>

                    {/* Full scrollable playlist tracks with Smart Filters */}
                    {previewTarget.playlistEntries && (() => {
                      const existingLower = new Set(
                        items.map((x) => x.name.replace(/\.[^.]+$/, '').toLowerCase())
                      );
                      const kw = batchFilterKeyword.trim().toLowerCase();
                      const filteredEntries = previewTarget.playlistEntries.filter((entry) => {
                        if (kw && !entry.title.toLowerCase().includes(kw)) return false;
                        if (batchMinDurSec > 0 && entry.durationSeconds < batchMinDurSec) return false;
                        if (batchHideDownloaded && existingLower.has(entry.title.toLowerCase())) return false;
                        return true;
                      });
                      return (
                        <div className="mt-4 space-y-2">
                          <div className="flex items-center justify-between">
                            <p className={`flex items-center gap-1 text-[11px] font-semibold ${mutedText}`}>
                              <Filter className="h-3 w-3" /> Smart Select ({selectedEntryIds.length}/{filteredEntries.length})
                            </p>
                            <button
                              type="button"
                              onClick={() =>
                                setSelectedEntryIds(
                                  selectedEntryIds.length < filteredEntries.length
                                    ? filteredEntries.map((e) => e.id)
                                    : []
                                )
                              }
                              className={`text-[11px] font-semibold cursor-pointer ${accentText}`}
                            >
                              {selectedEntryIds.length < filteredEntries.length ? 'Select All' : 'Clear'}
                            </button>
                          </div>
                          <div className="flex items-center gap-1.5">
                            <input
                              type="text"
                              value={batchFilterKeyword}
                              onChange={(e) => setBatchFilterKeyword(e.target.value)}
                              placeholder="Filter title…"
                              autoComplete="off"
                              className={`min-w-0 flex-1 rounded-lg border ${borderCol} ${surfaceSubtle} px-2 py-1 text-[10.5px] outline-none`}
                            />
                            <button
                              type="button"
                              onClick={() => setBatchMinDurSec((v) => (v === 0 ? 120 : v === 120 ? 240 : 0))}
                              className={`shrink-0 whitespace-nowrap rounded-lg border ${borderCol} px-2 py-1 text-[10px] font-semibold tabular-nums cursor-pointer ${
                                batchMinDurSec > 0 ? accentText : mutedText
                              }`}
                            >
                              {batchMinDurSec === 0 ? 'Any len' : `≥${batchMinDurSec / 60}m`}
                            </button>
                            <button
                              type="button"
                              onClick={() => setBatchHideDownloaded((v) => !v)}
                              className={`shrink-0 whitespace-nowrap rounded-lg border ${borderCol} px-2 py-1 text-[10px] font-semibold cursor-pointer ${
                                batchHideDownloaded ? accentText : mutedText
                              }`}
                            >
                              New only
                            </button>
                          </div>
                          <div className={`studio-scroll max-h-40 overflow-y-auto rounded-xl border ${borderCol} p-1.5`}>
                            {filteredEntries.map((entry) => {
                              const checked = selectedEntryIds.includes(entry.id);
                              return (
                                <button
                                  key={entry.id}
                                  type="button"
                                  onClick={() =>
                                    setSelectedEntryIds((prev) =>
                                      prev.includes(entry.id)
                                        ? prev.filter((id) => id !== entry.id)
                                        : [...prev, entry.id]
                                    )
                                  }
                                  className="flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left text-[11px] cursor-pointer"
                                >
                                  {checked ? (
                                    <CheckSquare className={`h-3.5 w-3.5 shrink-0 ${accentText}`} />
                                  ) : (
                                    <Square className={`h-3.5 w-3.5 shrink-0 ${mutedText}`} />
                                  )}
                                  <span className="min-w-0 flex-1 truncate">
                                    {entry.index}. {entry.title}
                                  </span>
                                  <span className={`shrink-0 text-[10px] tabular-nums ${mutedText}`}>
                                    {formatDuration(entry.durationSeconds)}
                                  </span>
                                </button>
                              );
                            })}
                          </div>
                        </div>
                      );
                    })()}

                    {/* Download Enhancements */}
                    <div className={`mt-3 grid grid-cols-3 gap-1.5`}>
                      {(
                        [
                          {
                            label: 'SponsorBlock',
                            active: sponsorBlockEnabled,
                            toggle: () => setSponsorBlockEnabled((v) => !v),
                          },
                          {
                            label: 'ID3 + Lyrics',
                            active: embedLyricsEnabled,
                            toggle: () => setEmbedLyricsEnabled((v) => !v),
                          },
                          {
                            label: 'AES-256',
                            active: encryptCloudDefault,
                            toggle: () => setEncryptCloudDefault((v) => !v),
                          },
                        ] as const
                      ).map((opt) => (
                        <button
                          key={opt.label}
                          type="button"
                          onClick={opt.toggle}
                          className={`whitespace-nowrap rounded-lg border px-2 py-1.5 text-[10px] font-semibold cursor-pointer ${
                            opt.active
                              ? 'border-[#1DB954]/60 bg-[#1DB954]/15 text-[#1DB954]'
                              : `${borderCol} ${mutedText}`
                          }`}
                        >
                          {opt.label}
                        </button>
                      ))}
                    </div>

                    {/* All Folders Picker */}
                    <div className="mt-4">
                      <p className={`mb-1.5 text-[11px] font-semibold ${mutedText}`}>Save to Folder</p>
                      <div className="flex gap-1.5 overflow-x-auto pb-1">
                        <button
                          type="button"
                          onClick={() => setPreviewFolderId(null)}
                          className={`shrink-0 rounded-full border px-2.5 py-1 text-[10px] font-semibold cursor-pointer ${
                            previewFolderId === null
                              ? `${accentBg} text-black border-transparent`
                              : `${borderCol} ${mutedText}`
                          }`}
                        >
                          Root
                        </button>
                        {folders.map((f) => (
                          <button
                            key={f.id}
                            type="button"
                            onClick={() => setPreviewFolderId(f.id)}
                            className={`shrink-0 rounded-full border px-2.5 py-1 text-[10px] font-semibold cursor-pointer ${
                              previewFolderId === f.id
                                ? `${accentBg} text-black border-transparent`
                                : `${borderCol} ${mutedText}`
                            }`}
                          >
                            {f.name}
                          </button>
                        ))}
                        <button
                          type="button"
                          onClick={() => setCreateDialog('folder')}
                          className={`shrink-0 inline-flex items-center gap-1 rounded-full border ${borderCol} px-2.5 py-1 text-[10px] cursor-pointer`}
                        >
                          <Plus className="h-3 w-3" /> New
                        </button>
                      </div>
                    </div>

                    {/* All Playlists Picker */}
                    <div className="mt-3">
                      <p className={`mb-1.5 text-[11px] font-semibold ${mutedText}`}>Add to Playlist</p>
                      <div className="flex gap-1.5 overflow-x-auto pb-1">
                        <button
                          type="button"
                          onClick={() => setPreviewPlaylistId(null)}
                          className={`shrink-0 rounded-full border px-2.5 py-1 text-[10px] font-semibold cursor-pointer ${
                            previewPlaylistId === null
                              ? `${accentBg} text-black border-transparent`
                              : `${borderCol} ${mutedText}`
                          }`}
                        >
                          None
                        </button>
                        {playlists.map((p) => (
                          <button
                            key={p.id}
                            type="button"
                            onClick={() => setPreviewPlaylistId(p.id)}
                            className={`shrink-0 rounded-full border px-2.5 py-1 text-[10px] font-semibold cursor-pointer ${
                              previewPlaylistId === p.id
                                ? `${accentBg} text-black border-transparent`
                                : `${borderCol} ${mutedText}`
                            }`}
                          >
                            {p.name}
                          </button>
                        ))}
                        <button
                          type="button"
                          onClick={() => setCreateDialog('playlist')}
                          className={`shrink-0 inline-flex items-center gap-1 rounded-full border ${borderCol} px-2.5 py-1 text-[10px] cursor-pointer`}
                        >
                          <Plus className="h-3 w-3" /> New
                        </button>
                      </div>
                    </div>

                    <button
                      type="button"
                      onClick={enqueuePreviewDownload}
                      className={`mt-4 w-full rounded-xl py-3 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                    >
                      {previewTarget.playlistEntries && selectedEntryIds.length > 1
                        ? `Download ${selectedEntryIds.length} Selected`
                        : 'Download Selected File'}
                    </button>
                  </div>
                </div>
              )}

              {/* Fullscreen Video Overlay */}
              {isFullscreen && currentItem && (
                <div className="absolute inset-0 z-50 flex flex-col justify-between bg-black p-4 text-white">
                  <div className="flex items-center justify-between pt-6">
                    <span className="truncate text-sm font-semibold">
                      {currentItem.name.replace(/\.[^.]+$/, '')}
                    </span>
                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => {
                          setIsFullscreen(false);
                          setIsPip(true);
                        }}
                        className="p-2 cursor-pointer"
                      >
                        <PictureInPicture2 className="h-4.5 w-4.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setIsFullscreen(false)}
                        className="p-2 cursor-pointer"
                      >
                        <Minimize2 className="h-4.5 w-4.5" />
                      </button>
                    </div>
                  </div>
                  <div className="relative aspect-video w-full overflow-hidden rounded-xl bg-zinc-900">
                    <img
                      src={currentItem.thumbnail}
                      alt=""
                      className="h-full w-full object-cover"
                    />
                    <div className="absolute inset-0 flex items-center justify-center gap-6 bg-black/35">
                      <button
                        type="button"
                        onClick={() => setProgressSec((p) => Math.max(0, p - 10))}
                        className="p-2 cursor-pointer"
                      >
                        <RotateCcw className="h-6 w-6" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setIsPlaying((p) => !p)}
                        className="flex h-14 w-14 items-center justify-center rounded-full bg-white text-black cursor-pointer"
                      >
                        {isPlaying ? <Pause className="h-6 w-6" /> : <Play className="h-6 w-6" />}
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          setProgressSec((p) => Math.min(currentItem.durationSeconds || 210, p + 10))
                        }
                        className="p-2 cursor-pointer"
                      >
                        <RotateCw className="h-6 w-6" />
                      </button>
                    </div>
                  </div>
                  <div className="pb-6">
                    <input
                      type="range"
                      min={0}
                      max={currentItem.durationSeconds || 210}
                      value={progressSec}
                      onChange={(e) => setProgressSec(Number(e.target.value))}
                      className="w-full accent-white cursor-pointer"
                    />
                    <div className="flex justify-between text-[11px] tabular-nums opacity-80">
                      <span>{formatDuration(progressSec)}</span>
                      <span>{formatDuration(currentItem.durationSeconds || 210)}</span>
                    </div>
                  </div>
                </div>
              )}

              {/* Open File Storage Preview Modal */}
              {openFileModal && (
                <div className="absolute inset-0 z-50 flex items-center justify-center bg-black/60 p-5">
                  <div className={`w-full rounded-2xl border ${borderCol} ${surface} p-4 shadow-2xl space-y-3`}>
                    <div className="flex items-center justify-between">
                      <span className="text-sm font-bold">Storage File Link</span>
                      <button
                        type="button"
                        onClick={() => setOpenFileModal(null)}
                        className="cursor-pointer"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <div className={`rounded-xl ${surfaceSubtle} p-3 text-[11px] space-y-1`}>
                      <p className="font-semibold">{openFileModal.title}.{openFileModal.extension}</p>
                      <p className={`font-mono break-all text-[10px] ${mutedText}`}>
                        {openFileModal.displayPath}
                      </p>
                      <p className={`font-mono break-all text-[10px] ${accentText}`}>
                        {openFileModal.contentUri || 'content://media/external/downloads/1042'}
                      </p>
                    </div>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        onClick={() => {
                          copyText(openFileModal.displayPath || '');
                          setOpenFileModal(null);
                        }}
                        className={`flex-1 rounded-xl border ${borderCol} py-2 text-xs font-semibold cursor-pointer`}
                      >
                        Copy Path
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setOpenFileModal(null);
                          showToast('Launched system media viewer');
                        }}
                        className={`flex-1 rounded-xl py-2 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Open
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* Open Folder Storage Modal */}
              {openFolderModal && (
                <div className="absolute inset-0 z-50 flex items-center justify-center bg-black/60 p-5">
                  <div className={`w-full rounded-2xl border ${borderCol} ${surface} p-4 shadow-2xl space-y-3`}>
                    <div className="flex items-center justify-between">
                      <span className="text-sm font-bold">Open Folder</span>
                      <button
                        type="button"
                        onClick={() => setOpenFolderModal(null)}
                        className="cursor-pointer"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <div className={`rounded-xl ${surfaceSubtle} p-3 text-[11px] space-y-1`}>
                      <p className="font-semibold">{openFolderModal.name}</p>
                      <p className={`font-mono break-all text-[10px] ${mutedText}`}>
                        {openFolderModal.path}
                      </p>
                      <p className={`text-[10px] tabular-nums ${accentText}`}>
                        {openFolderModal.itemCount} item{openFolderModal.itemCount === 1 ? '' : 's'}
                      </p>
                    </div>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        onClick={() => {
                          copyText(openFolderModal.path);
                          setOpenFolderModal(null);
                        }}
                        className={`flex-1 rounded-xl border ${borderCol} py-2 text-xs font-semibold cursor-pointer`}
                      >
                        Copy Path
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setOpenFolderModal(null);
                          showToast('Opened folder in system Files app');
                        }}
                        className={`flex-1 rounded-xl py-2 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Open Files
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* File Info & Details Modal */}
              {fileDetailsItem && (
                <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/55">
                  <div className={`rounded-t-3xl border-t ${borderCol} ${surface} p-4 pb-7 space-y-3`}>
                    <div className="flex items-center justify-between">
                      <span className="text-sm font-bold">File Info &amp; Storage</span>
                      <button
                        type="button"
                        onClick={() => setFileDetailsItem(null)}
                        className="cursor-pointer"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <p className="truncate text-xs font-semibold">{fileDetailsItem.name}</p>
                    <div className={`space-y-1.5 rounded-xl border ${borderCol} p-3 text-[11px]`}>
                      <div className="flex justify-between">
                        <span className={mutedText}>Source</span>
                        <span className="font-medium">
                          {!fileDetailsItem.isCloudOnly && fileDetailsItem.inSavedMessages
                            ? 'Synced (Device + Cloud)'
                            : fileDetailsItem.isCloudOnly
                            ? 'Telegram Cloud Only'
                            : 'Device Storage Only'}
                        </span>
                      </div>
                      <div className="flex justify-between">
                        <span className={mutedText}>Format</span>
                        <span className="font-medium">{fileDetailsItem.extension.toUpperCase()}</span>
                      </div>
                      <div className="flex justify-between">
                        <span className={mutedText}>Size</span>
                        <span className="font-medium tabular-nums">
                          {formatFileSize(fileDetailsItem.sizeBytes)}
                        </span>
                      </div>
                      <div className="flex justify-between">
                        <span className={mutedText}>Folder</span>
                        <span className="font-medium">
                          {folders.find((f) => f.id === fileDetailsItem.folderId)?.name || 'Downloads Root'}
                        </span>
                      </div>
                      <div className="pt-1 border-t border-white/10">
                        <p className={`text-[10px] ${mutedText}`}>Path</p>
                        <p className="truncate font-mono text-[10px]">
                          {fileDetailsItem.displayPath || `Downloads/TeleTube/${fileDetailsItem.name}`}
                        </p>
                      </div>
                    </div>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        onClick={() => {
                          const target = fileDetailsItem;
                          setFileDetailsItem(null);
                          playMedia(target, items);
                        }}
                        className={`flex-1 rounded-xl py-2 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Open File
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          const fId = fileDetailsItem.folderId;
                          setFileDetailsItem(null);
                          openLibraryFolderDialog(fId);
                        }}
                        className={`flex-1 rounded-xl border ${borderCol} py-2 text-xs font-semibold cursor-pointer`}
                      >
                        Open Folder
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* Rename Folder Modal */}
              {renameFolderTarget && (
                <div className="absolute inset-0 z-50 flex items-center justify-center bg-black/60 p-5">
                  <div className={`w-full rounded-2xl border ${borderCol} ${surface} p-4 shadow-2xl space-y-3`}>
                    <h3 className="text-sm font-bold">Rename Folder</h3>
                    <input
                      value={renameFolderText}
                      onChange={(e) => setRenameFolderText(e.target.value)}
                      className={`w-full rounded-xl border ${borderCol} ${surfaceSubtle} px-3 py-2 text-xs outline-none`}
                      placeholder="Folder name"
                    />
                    <div className="flex gap-2">
                      <button
                        type="button"
                        onClick={() => setRenameFolderTarget(null)}
                        className={`flex-1 rounded-xl border ${borderCol} py-2 text-xs cursor-pointer`}
                      >
                        Cancel
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          const clean = renameFolderText.trim();
                          if (clean) {
                            setFolders((prev) =>
                              prev.map((f) =>
                                f.id === renameFolderTarget.id ? { ...f, name: clean } : f
                              )
                            );
                            showToast(`Folder renamed to "${clean}"`);
                          }
                          setRenameFolderTarget(null);
                        }}
                        className={`flex-1 rounded-xl py-2 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Rename
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* Bulk Move to Folder Sheet */}
              {bulkMoveIds && (
                <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/55">
                  <div className={`rounded-t-3xl border-t ${borderCol} ${surface} p-4 pb-7`}>
                    <div className="mb-2 flex items-center justify-between">
                      <span className="text-sm font-bold">Move {bulkMoveIds.length} Files</span>
                      <button type="button" onClick={() => setBulkMoveIds(null)} className="cursor-pointer">
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <div className="max-h-56 space-y-1 overflow-y-auto">
                      <button
                        type="button"
                        onClick={() => {
                          setItems((prev) =>
                            prev.map((x) => (bulkMoveIds.includes(x.id) ? { ...x, folderId: null } : x))
                          );
                          showToast(`Moved ${bulkMoveIds.length} files to Root`);
                          setBulkMoveIds(null);
                          setSelectionMode(false);
                          setSelectedItemIds([]);
                        }}
                        className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-xs cursor-pointer"
                      >
                        <span>Downloads Root</span>
                      </button>
                      {folders.map((f) => (
                        <button
                          key={f.id}
                          type="button"
                          onClick={() => {
                            setItems((prev) =>
                              prev.map((x) =>
                                bulkMoveIds.includes(x.id) ? { ...x, folderId: f.id } : x
                              )
                            );
                            showToast(`Moved ${bulkMoveIds.length} files to ${f.name}`);
                            setBulkMoveIds(null);
                            setSelectionMode(false);
                            setSelectedItemIds([]);
                          }}
                          className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-xs cursor-pointer"
                        >
                          <span>{f.name}</span>
                        </button>
                      ))}
                    </div>
                  </div>
                </div>
              )}

              {/* Bulk Add to Playlist Sheet */}
              {bulkPlaylistIds && (
                <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/55">
                  <div className={`rounded-t-3xl border-t ${borderCol} ${surface} p-4 pb-7`}>
                    <div className="mb-2 flex items-center justify-between">
                      <span className="text-sm font-bold">Add {bulkPlaylistIds.length} Files to Playlist</span>
                      <button type="button" onClick={() => setBulkPlaylistIds(null)} className="cursor-pointer">
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <div className="max-h-56 space-y-1 overflow-y-auto">
                      {playlists.map((pl) => (
                        <button
                          key={pl.id}
                          type="button"
                          onClick={() => {
                            setPlaylists((prev) =>
                              prev.map((p) =>
                                p.id === pl.id
                                  ? {
                                      ...p,
                                      trackIds: [
                                        ...p.trackIds,
                                        ...bulkPlaylistIds.filter((id) => !p.trackIds.includes(id)),
                                      ],
                                    }
                                  : p
                              )
                            );
                            showToast(`Added ${bulkPlaylistIds.length} tracks to ${pl.name}`);
                            setBulkPlaylistIds(null);
                            setSelectionMode(false);
                            setSelectedItemIds([]);
                          }}
                          className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-xs cursor-pointer"
                        >
                          <span>
                            {pl.name} ({pl.trackIds.length})
                          </span>
                        </button>
                      ))}
                    </div>
                  </div>
                </div>
              )}

              {/* Bulk Delete Confirmation Dialog */}
              {bulkDeleteIds && (
                <div className="absolute inset-0 z-50 flex items-center justify-center bg-black/65 p-5">
                  <div className={`w-full rounded-2xl border ${borderCol} ${surface} p-4 shadow-2xl space-y-3`}>
                    <h3 className="text-sm font-bold">Delete {bulkDeleteIds.length} Selected Files?</h3>
                    <p className={`text-[11px] ${mutedText}`}>
                      Removes selected items from your Library view cleanly.
                    </p>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        onClick={() => setBulkDeleteIds(null)}
                        className={`flex-1 rounded-xl border ${borderCol} py-2 text-xs cursor-pointer`}
                      >
                        Cancel
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          const removedSet = new Set(bulkDeleteIds);
                          setItems((prev) => prev.filter((x) => !removedSet.has(x.id)));
                          showToast(`Deleted ${bulkDeleteIds.length} files`);
                          setBulkDeleteIds(null);
                          setSelectionMode(false);
                          setSelectedItemIds([]);
                        }}
                        className="flex-1 rounded-xl bg-rose-600 py-2 text-xs font-semibold text-white cursor-pointer"
                      >
                        Delete All
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* Move to Folder Sheet */}
              {moveSheetItem && (
                <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/55">
                  <div className={`rounded-t-3xl border-t ${borderCol} ${surface} p-4 pb-7`}>
                    <div className="mb-2 flex items-center justify-between">
                      <span className="text-sm font-bold">Move to Folder</span>
                      <button
                        type="button"
                        onClick={() => setMoveSheetItem(null)}
                        className="cursor-pointer"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <div className="max-h-56 space-y-1 overflow-y-auto">
                      <button
                        type="button"
                        onClick={() => {
                          setItems((prev) =>
                            prev.map((x) =>
                              x.id === moveSheetItem.id ? { ...x, folderId: null } : x
                            )
                          );
                          setMoveSheetItem(null);
                          showToast('Moved to Root');
                        }}
                        className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-xs cursor-pointer"
                      >
                        <span>Downloads Root</span>
                        {moveSheetItem.folderId === null && <Check className={`h-4 w-4 ${accentText}`} />}
                      </button>
                      {folders.map((f) => (
                        <button
                          key={f.id}
                          type="button"
                          onClick={() => {
                            setItems((prev) =>
                              prev.map((x) =>
                                x.id === moveSheetItem.id ? { ...x, folderId: f.id } : x
                              )
                            );
                            setMoveSheetItem(null);
                            showToast(`Moved to ${f.name}`);
                          }}
                          className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-xs cursor-pointer"
                        >
                          <span>{f.name}</span>
                          {moveSheetItem.folderId === f.id && <Check className={`h-4 w-4 ${accentText}`} />}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>
              )}

              {/* Add to Playlist Sheet */}
              {playlistSheetItem && (
                <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/55">
                  <div className={`rounded-t-3xl border-t ${borderCol} ${surface} p-4 pb-7`}>
                    <div className="mb-2 flex items-center justify-between">
                      <span className="text-sm font-bold">Add to Playlist</span>
                      <button
                        type="button"
                        onClick={() => setPlaylistSheetItem(null)}
                        className="cursor-pointer"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <div className="max-h-56 space-y-1 overflow-y-auto">
                      {playlists.map((pl) => {
                        const has = pl.trackIds.includes(playlistSheetItem.id);
                        return (
                          <button
                            key={pl.id}
                            type="button"
                            onClick={() => {
                              if (!has) {
                                setPlaylists((prev) =>
                                  prev.map((p) =>
                                    p.id === pl.id
                                      ? { ...p, trackIds: [...p.trackIds, playlistSheetItem.id] }
                                      : p
                                  )
                                );
                              }
                              setPlaylistSheetItem(null);
                              showToast(`Added to ${pl.name}`);
                            }}
                            className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-xs cursor-pointer"
                          >
                            <span>
                              {pl.name} ({pl.trackIds.length})
                            </span>
                            {has && <Check className={`h-4 w-4 ${accentText}`} />}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                </div>
              )}

              {/* Add Search Result to Playlist Sheet */}
              {playlistTargetSearch && (
                <div className="absolute inset-0 z-50 flex flex-col justify-end bg-black/55">
                  <div className={`rounded-t-3xl border-t ${borderCol} ${surface} p-4 pb-7 space-y-3`}>
                    <div className="flex items-center justify-between">
                      <div className="min-w-0 pr-2">
                        <p className="text-sm font-bold">Add to Playlist</p>
                        <p className={`truncate text-[10.5px] ${mutedText}`}>
                          {playlistTargetSearch.item.title}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => setPlaylistTargetSearch(null)}
                        className="flex h-9 w-9 shrink-0 items-center justify-center cursor-pointer"
                        aria-label="Close"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <div className="max-h-48 space-y-1 overflow-y-auto">
                      {playlists.map((pl) => (
                        <button
                          key={pl.id}
                          type="button"
                          onClick={() => {
                            const target = playlistTargetSearch;
                            setPlaylistTargetSearch(null);
                            queueSearchItemToPlaylist(target, pl.id);
                          }}
                          className={`flex w-full items-center justify-between rounded-xl px-3 py-2.5 text-xs hover:bg-white/5 cursor-pointer`}
                        >
                          <span className="truncate font-medium">{pl.name}</span>
                          <span className={`shrink-0 text-[10.5px] tabular-nums ${mutedText}`}>
                            {pl.trackIds.length} tracks
                          </span>
                        </button>
                      ))}
                    </div>
                    <div className={`flex items-center gap-2 border-t ${borderCol} pt-3`}>
                      <input
                        value={searchNewPlaylistName}
                        onChange={(e) => setSearchNewPlaylistName(e.target.value)}
                        placeholder="New playlist name"
                        className={`min-w-0 flex-1 rounded-xl border ${borderCol} ${surfaceSubtle} px-3 py-2 text-xs outline-none`}
                      />
                      <button
                        type="button"
                        disabled={!searchNewPlaylistName.trim()}
                        onClick={() => {
                          const target = playlistTargetSearch;
                          const createdId = createPlaylistNow(searchNewPlaylistName);
                          if (createdId) {
                            setSearchNewPlaylistName('');
                            setPlaylistTargetSearch(null);
                            queueSearchItemToPlaylist(target, createdId);
                          }
                        }}
                        className={`shrink-0 rounded-xl px-3.5 py-2 text-xs font-semibold cursor-pointer disabled:opacity-45 whitespace-nowrap ${primaryBtn}`}
                      >
                        Create &amp; Add
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* Quick Create Folder / Playlist Dialog */}
              {createDialog && (
                <div className="absolute inset-0 z-[60] flex items-center justify-center bg-black/60 p-5">
                  <div className={`w-full rounded-2xl border ${borderCol} ${surface} p-4 shadow-2xl space-y-3`}>
                    <h3 className="text-sm font-bold">
                      {createDialog === 'folder' ? 'New Folder' : 'New Playlist'}
                    </h3>
                    <input
                      autoFocus
                      value={createName}
                      onChange={(e) => setCreateName(e.target.value)}
                      placeholder={createDialog === 'folder' ? 'Folder name' : 'Playlist name'}
                      className={`w-full rounded-xl border ${borderCol} ${surfaceSubtle} px-3 py-2 text-xs outline-none`}
                    />
                    <div className="flex justify-end gap-2">
                      <button
                        type="button"
                        onClick={() => {
                          setCreateDialog(null);
                          setCreateName('');
                        }}
                        className={`px-3 py-1.5 text-xs ${mutedText} cursor-pointer`}
                      >
                        Cancel
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          if (createDialog === 'folder') {
                            const id = createFolderNow(createName);
                            if (id && previewTarget) setPreviewFolderId(id);
                          } else {
                            const id = createPlaylistNow(createName);
                            if (id && previewTarget) setPreviewPlaylistId(id);
                          }
                          setCreateDialog(null);
                          setCreateName('');
                        }}
                        className={`rounded-lg px-3.5 py-1.5 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Create
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* Rename File Dialog */}
              {renameDialogItem && (
                <div className="absolute inset-0 z-[65] flex items-center justify-center bg-black/60 p-5">
                  <div className={`w-full rounded-2xl border ${borderCol} ${surface} p-4 shadow-2xl space-y-3`}>
                    <h3 className="text-sm font-bold">Rename File</h3>
                    <div>
                      <input
                        autoFocus
                        value={renameText}
                        onChange={(e) => setRenameText(e.target.value)}
                        placeholder="New file name"
                        className={`w-full rounded-xl border ${borderCol} ${surfaceSubtle} px-3 py-2 text-xs outline-none`}
                      />
                      <p className={`mt-1 text-[10px] ${mutedText}`}>
                        Extension .{renameDialogItem.extension} is preserved
                      </p>
                    </div>
                    <div className="flex justify-end gap-2">
                      <button
                        type="button"
                        onClick={() => setRenameDialogItem(null)}
                        className={`px-3 py-1.5 text-xs ${mutedText} cursor-pointer`}
                      >
                        Cancel
                      </button>
                      <button
                        type="button"
                        disabled={!renameText.trim()}
                        onClick={confirmRenameItem}
                        className={`rounded-lg px-3.5 py-1.5 text-xs font-semibold cursor-pointer disabled:opacity-50 ${primaryBtn}`}
                      >
                        Rename
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* Always-Ask Delete Dialog (Local / Telegram Cloud / Both) */}
              {deleteDialogTarget && (() => {
                const target = deleteDialogTarget.item;
                const hasLocal = !target.isCloudOnly;
                const hasCloud = Boolean(target.inSavedMessages);
                return (
                  <div className="absolute inset-0 z-[65] flex items-center justify-center bg-black/60 p-5">
                    <div className={`w-full rounded-2xl border ${borderCol} ${surface} p-4 shadow-2xl space-y-2.5`}>
                      <h3 className="text-sm font-bold">Delete File</h3>
                      <p className="truncate text-xs font-semibold">
                        {target.name.replace(/\.[^.]+$/, '')}
                      </p>
                      <p className={`text-[11px] ${mutedText}`}>Choose where to delete this file:</p>
                      <button
                        type="button"
                        disabled={!hasLocal}
                        onClick={() => confirmDeleteWithScope('LOCAL')}
                        className={`flex w-full items-center gap-3 rounded-xl border ${borderCol} ${surfaceSubtle} px-3 py-2.5 text-left cursor-pointer disabled:opacity-40`}
                      >
                        <Smartphone className="h-4 w-4 shrink-0" />
                        <div className="min-w-0">
                          <p className="text-xs font-semibold">Delete local copy</p>
                          <p className={`text-[10px] ${mutedText}`}>
                            {hasLocal ? 'Removes file from this phone only' : 'Not saved locally on this phone'}
                          </p>
                        </div>
                      </button>
                      <button
                        type="button"
                        disabled={!hasCloud}
                        onClick={() => confirmDeleteWithScope('CLOUD')}
                        className={`flex w-full items-center gap-3 rounded-xl border ${borderCol} ${surfaceSubtle} px-3 py-2.5 text-left cursor-pointer disabled:opacity-40`}
                      >
                        <Cloud className="h-4 w-4 shrink-0" />
                        <div className="min-w-0">
                          <p className="text-xs font-semibold">Delete from Telegram Cloud</p>
                          <p className={`text-[10px] ${mutedText}`}>
                            {hasCloud ? 'Deletes the synced message in TeleTube Cloud' : 'Not synced to Telegram Cloud yet'}
                          </p>
                        </div>
                      </button>
                      <button
                        type="button"
                        onClick={() => confirmDeleteWithScope('BOTH')}
                        className="flex w-full items-center gap-3 rounded-xl border border-rose-500/35 bg-rose-500/10 px-3 py-2.5 text-left text-rose-500 cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4 shrink-0" />
                        <div className="min-w-0">
                          <p className="text-xs font-semibold">Delete both</p>
                          <p className="text-[10px] opacity-85">
                            {hasLocal && hasCloud ? 'Removes from phone and Telegram Cloud' : 'Removes available copy everywhere'}
                          </p>
                        </div>
                      </button>
                      <div className="flex justify-end pt-1">
                        <button
                          type="button"
                          onClick={() => setDeleteDialogTarget(null)}
                          className={`px-3 py-1 text-xs ${mutedText} cursor-pointer`}
                        >
                          Cancel
                        </button>
                      </div>
                    </div>
                  </div>
                );
              })()}
            </>
          )}

          {/* Simulated Android System Notification Banner (App Updates channel) */}
          {showUpdateNotification && (
            <button
              type="button"
              onClick={() => setShowMandatoryUpdateDialog(true)}
              className={`absolute inset-x-3 top-[46px] z-[75] flex items-start gap-2.5 rounded-2xl border p-2.5 text-left shadow-2xl backdrop-blur-md cursor-pointer ${
                isDark
                  ? 'border-white/15 bg-[#1B1B22]/95 text-white'
                  : 'border-black/10 bg-white/95 text-[#111113]'
              }`}
            >
              <div
                className={`mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full ${
                  isDark ? 'bg-[#1DB954]/20 text-[#1DB954]' : 'bg-[#15803D]/15 text-[#15803D]'
                }`}
              >
                <Bell className="h-3.5 w-3.5" />
              </div>
              <div className="min-w-0 flex-1">
                <div className="flex items-center justify-between gap-2">
                  <span className="truncate text-[10px] font-semibold">App Updates · now</span>
                  <span className={`text-[9px] font-medium ${accentText}`}>TeleTube</span>
                </div>
                <p className="truncate text-[11px] font-semibold">
                  TeleTube v{SAMPLE_UPDATE_INFO.versionName} is available
                </p>
                <p className={`truncate text-[10px] ${mutedText}`}>
                  {SAMPLE_UPDATE_INFO.changelog}
                </p>
              </div>
            </button>
          )}

          {/* Mandatory Non-Dismissible Update Dialog */}
          {showMandatoryUpdateDialog && (
            <div className="absolute inset-0 z-[80] flex items-center justify-center bg-black/75 p-4 backdrop-blur-[2px]">
              <div
                role="alertdialog"
                aria-modal="true"
                aria-labelledby="mandatory-update-title"
                className={`w-full rounded-3xl border p-4 shadow-2xl ${
                  isDark
                    ? 'border-white/12 bg-[#16161C] text-white'
                    : 'border-black/10 bg-white text-[#111113]'
                }`}
              >
                <div className="flex items-center gap-3">
                  <div
                    className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-full ${
                      updatePhase === 'download_error'
                        ? 'bg-rose-500/15 text-rose-500'
                        : isDark
                          ? 'bg-[#1DB954]/18 text-[#1DB954]'
                          : 'bg-[#15803D]/15 text-[#15803D]'
                    }`}
                  >
                    {updatePhase === 'download_error' ? (
                      <AlertCircle className="h-5 w-5" />
                    ) : updatePhase === 'verifying' ? (
                      <Shield className="h-5 w-5" />
                    ) : (
                      <DownloadCloud className="h-5 w-5" />
                    )}
                  </div>
                  <div className="min-w-0 flex-1">
                    <h3 id="mandatory-update-title" className="text-sm font-bold">
                      Update Required
                    </h3>
                    <p className={`text-[11px] font-semibold ${accentText}`}>
                      TeleTube v{SAMPLE_UPDATE_INFO.versionName} · build {SAMPLE_UPDATE_INFO.versionCode}
                    </p>
                  </div>
                </div>

                <div
                  className={`mt-3 space-y-1 rounded-xl px-3 py-2 text-[10px] tabular-nums ${
                    isDark ? 'bg-white/[0.04]' : 'bg-black/[0.04]'
                  }`}
                >
                  <div className="flex justify-between">
                    <span className={mutedText}>Installed</span>
                    <span className="font-medium">v3.0.0 (build 30)</span>
                  </div>
                  <div className="flex justify-between">
                    <span className={mutedText}>Package</span>
                    <span className="font-medium">
                      {SAMPLE_UPDATE_INFO.abi} · {formatFileSize(SAMPLE_UPDATE_INFO.sizeBytes)}
                    </span>
                  </div>
                </div>

                <div className="mt-3">
                  <p className="text-[10px] font-semibold">What&apos;s new</p>
                  <p className={`mt-0.5 text-[10px] leading-relaxed ${mutedText}`}>
                    {SAMPLE_UPDATE_INFO.changelog}
                  </p>
                </div>

                <div className="mt-4">
                  {(updatePhase === 'available' || updatePhase === 'idle') && (
                    <button
                      type="button"
                      onClick={() => {
                        setUpdateErrorMsg(null);
                        setUpdateProgress(10);
                        setUpdatePhase('downloading');
                      }}
                      className={`w-full rounded-xl py-2.5 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                    >
                      Update Now
                    </button>
                  )}

                  {updatePhase === 'downloading' && (
                    <div className="space-y-1.5">
                      <div className={`h-1.5 w-full overflow-hidden rounded-full ${surfaceSubtle}`}>
                        <div
                          className={`h-full transition-all duration-200 ${accentBg}`}
                          style={{ width: `${updateProgress}%` }}
                        />
                      </div>
                      <div className={`flex justify-between text-[10px] tabular-nums ${mutedText}`}>
                        <span>
                          Downloading APK ·{' '}
                          {formatFileSize((SAMPLE_UPDATE_INFO.sizeBytes * updateProgress) / 100)}
                        </span>
                        <span className="font-semibold">{updateProgress}%</span>
                      </div>
                    </div>
                  )}

                  {updatePhase === 'verifying' && (
                    <div className="space-y-1.5">
                      <div className={`h-1.5 w-full overflow-hidden rounded-full ${surfaceSubtle}`}>
                        <div className={`h-full w-full animate-pulse ${accentBg}`} />
                      </div>
                      <p className={`text-[10px] ${mutedText}`}>
                        Verifying SHA-256 ({SAMPLE_UPDATE_INFO.sha256Short})…
                      </p>
                    </div>
                  )}

                  {updatePhase === 'permission' && (
                    <div className="space-y-2">
                      <p className="text-[10px] text-rose-500">
                        Enable &ldquo;Install unknown apps&rdquo; for TeleTube, then tap below to finish updating.
                      </p>
                      <button
                        type="button"
                        onClick={() => {
                          setUpdatePhase('ready');
                          showToast('Install permission granted');
                        }}
                        className={`w-full rounded-xl py-2.5 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Allow Unknown Apps &amp; Install
                      </button>
                    </div>
                  )}

                  {updatePhase === 'ready' && (
                    <div className="space-y-2">
                      <button
                        type="button"
                        onClick={() => {
                          setUpdatePhase('installed');
                          setShowUpdateNotification(false);
                          showToast(`Opening installer for v${SAMPLE_UPDATE_INFO.versionName}`);
                        }}
                        className={`w-full rounded-xl py-2.5 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Install Update
                      </button>
                      <p className={`text-[9px] leading-snug ${mutedText}`}>
                        If Android warns about a conflicting signature, uninstall the old debug build once before installing.
                      </p>
                    </div>
                  )}

                  {updatePhase === 'download_error' && (
                    <div className="space-y-2">
                      <p className="text-[10px] text-rose-500">
                        {updateErrorMsg || 'APK download interrupted. Check your connection.'}
                      </p>
                      <button
                        type="button"
                        onClick={() => {
                          setUpdateErrorMsg(null);
                          setUpdateProgress(12);
                          setUpdatePhase('downloading');
                        }}
                        className={`w-full rounded-xl py-2.5 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Retry Update
                      </button>
                    </div>
                  )}

                  {updatePhase === 'installed' && (
                    <div className="space-y-2">
                      <div className={`flex items-center gap-1.5 text-[11px] font-semibold ${accentText}`}>
                        <ShieldCheck className="h-4 w-4 shrink-0" />
                        <span>Verified APK opened in Android installer.</span>
                      </div>
                      <button
                        type="button"
                        onClick={() => setShowMandatoryUpdateDialog(false)}
                        className={`w-full rounded-xl border ${borderCol} py-2 text-[11px] font-semibold cursor-pointer`}
                      >
                        Return to Preview
                      </button>
                    </div>
                  )}
                </div>

                <div className={`mt-3 flex items-center justify-center gap-1 text-[9px] ${mutedText}`}>
                  <Shield className="h-3 w-3 shrink-0" />
                  <span>SHA-256 verified release update required to continue</span>
                </div>
              </div>
            </div>
          )}

          {/* Toast */}
          {toast && (
            <div className="pointer-events-none absolute inset-x-4 bottom-[74px] z-[70] flex justify-center">
              <div className="rounded-full bg-[#1C1C24] px-3.5 py-1.5 text-[11px] font-medium text-white shadow-xl ring-1 ring-white/10">
                {toast}
              </div>
            </div>
          )}

          {/* Home indicator */}
          <div className="pointer-events-none absolute bottom-1.5 left-1/2 h-[4px] w-[112px] -translate-x-1/2 rounded-full bg-current opacity-25" />
        </div>
      </div>

      {/* Concise caption below phone */}
      <p className="text-center text-xs text-[#63636A] dark:text-[#8E8E93]">
        Interactive TeleTube v3.0.0 preview · Demo OTP: <span className="font-mono font-semibold">12345</span> · Active account: <span className="font-medium">{activeAccount?.displayName}</span>
      </p>
    </div>
  );
}
