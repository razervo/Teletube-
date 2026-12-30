import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowDown,
  ArrowUp,
  Bell,
  Check,
  CheckSquare,
  Cloud,
  CloudUpload,
  Copy,
  Download,
  DownloadCloud,
  ExternalLink,
  Folder,
  FolderOpen,
  FolderPlus,
  GripVertical,
  Library,
  ListMusic,
  Loader2,
  Maximize2,
  Minimize2,
  MoreHorizontal,
  MoreVertical,
  Pause,
  Pencil,
  PictureInPicture2,
  Play,
  PlayCircle,
  Plus,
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
  Smartphone,
  Square,
  Timer,
  Trash2,
  X,
} from 'lucide-react';
import {
  accentColorForTitle,
  buildFormatOptions,
  buildYoutubeSearchResults,
  CustomPlaylist,
  DeleteScope,
  DownloadJob,
  FolderSortMode,
  formatDuration,
  formatEta,
  formatFileSize,
  formatSpeed,
  FormatOption,
  HYBRID_ICON_PREVIEW,
  INITIAL_ACCOUNTS,
  INITIAL_DOWNLOAD_JOBS,
  INITIAL_FOLDERS,
  INITIAL_ITEMS,
  INITIAL_PLAYLISTS,
  LibraryFileItem,
  LibraryViewMode,
  LocalRetentionPolicy,
  MediaFolder,
  OUTPUT_PRESETS,
  SAMPLE_TELEGRAM_RESULTS,
  SAMPLE_UPDATE_INFO,
  sanitizeFolderName,
  SearchResultItem,
  TelegramAccountItem,
  TelegramSearchItem,
  ThemePreference,
  UNIFIED_SEARCH_FILTERS,
  UnifiedSearchFilter,
} from '../data/sampleMedia';

type BottomTab = 'search' | 'library' | 'downloads' | 'player' | 'settings';
type AuthPhase = 'phone' | 'otp' | 'ready';

const HISTORY_STORAGE_KEY = 'teletube_preview_downloads_v2';

export function DevicePreview() {
  // Multi-account Telegram OTP state
  const [accounts, setAccounts] = useState<TelegramAccountItem[]>(INITIAL_ACCOUNTS);
  const [activeAccountId, setActiveAccountId] = useState<string>(INITIAL_ACCOUNTS[0].id);
  const [authPhase, setAuthPhase] = useState<AuthPhase>('phone');
  const [isAddingAccount, setIsAddingAccount] = useState(false);
  const [phoneInput, setPhoneInput] = useState('+1 555 010 9988');
  const [otpDigits, setOtpDigits] = useState<string[]>(['', '', '', '', '']);
  const [authError, setAuthError] = useState('');
  const [authSubmitting, setAuthSubmitting] = useState(false);
  const otpRefs = useRef<(HTMLInputElement | null)[]>([]);

  // 5-tab navigation
  const [activeTab, setActiveTab] = useState<BottomTab>('search');
  const [themePref, setThemePref] = useState<ThemePreference>('DARK');

  // Unified Search state (Saved + Telegram joined/public channels + Web)
  const [query, setQuery] = useState('');
  const [searchFilter, setSearchFilter] = useState<UnifiedSearchFilter>('ALL');
  const [isSearching, setIsSearching] = useState(false);
  const [simulateTgError, setSimulateTgError] = useState(false);
  const [tgSearchError, setTgSearchError] = useState<string | null>(null);
  const [publicChannelsScanned, setPublicChannelsScanned] = useState(0);
  const [tgVisibleCount, setTgVisibleCount] = useState(4);
  const [tgLoadingMore, setTgLoadingMore] = useState(false);
  const [engineOutdatedPrompt, setEngineOutdatedPrompt] = useState<string | null>(null);
  const [engineUpdating, setEngineUpdating] = useState(false);
  const [selectedTgIds, setSelectedTgIds] = useState<string[]>([]);

  // Preview & File Selection sheet
  const [previewTarget, setPreviewTarget] = useState<SearchResultItem | null>(null);
  const [selectedFormatId, setSelectedFormatId] = useState('fmt_mp3_320');
  const [selectedEntryIds, setSelectedEntryIds] = useState<string[]>([]);
  const [previewFolderId, setPreviewFolderId] = useState<string | null>(null);
  const [previewPlaylistId, setPreviewPlaylistId] = useState<string | null>(null);

  // Library state
  const [libraryMode, setLibraryMode] = useState<LibraryViewMode>('FOLDERS');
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

  // Player state
  const [currentItem, setCurrentItem] = useState<LibraryFileItem | null>(INITIAL_ITEMS[0]);
  const [queue, setQueue] = useState<LibraryFileItem[]>(INITIAL_ITEMS);
  const [isPlaying, setIsPlaying] = useState(false);
  const [progressSec, setProgressSec] = useState(42);
  const [speed, setSpeed] = useState(1);
  const [sleepTimerMin, setSleepTimerMin] = useState<number | null>(null);
  const [shuffle, setShuffle] = useState(false);
  const [repeatMode, setRepeatMode] = useState<'off' | 'all' | 'one'>('off');
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [isPip, setIsPip] = useState(false);
  const [queueDragIdx, setQueueDragIdx] = useState<number | null>(null);

  // Settings
  const [autoUpload, setAutoUpload] = useState(true);
  const [cloudConnected, setCloudConnected] = useState(true);
  const [retention, setRetention] = useState<LocalRetentionPolicy>('KEEP_LOCAL');
  const [wifiOnly, setWifiOnly] = useState(false);
  const [maxConcurrent, setMaxConcurrent] = useState(3);
  const [defaultPresetId, setDefaultPresetId] = useState('audio_mp3_320');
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

  // Simulated real-time Telegram channel search status
  useEffect(() => {
    const trimmed = query.trim();
    if (!trimmed || /^https?:\/\//i.test(trimmed)) {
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
        setPublicChannelsScanned(trimmed.length >= 2 ? 11 : 0);
      }
    }, 360);
    return () => window.clearTimeout(timer);
  }, [query, simulateTgError]);

  // Simulate background download progress with real bytes, speed & ETA
  useEffect(() => {
    const active = jobs.some((j) => j.status === 'RUNNING' || j.status === 'VERIFYING');
    if (!active) return;
    const timer = window.setInterval(() => {
      setJobs((prev) =>
        prev.map((job) => {
          if (job.status === 'RUNNING') {
            const step = 12 + Math.random() * 11;
            const next = Math.min(100, job.progress + step);
            const downloaded = Math.round((job.sizeBytes * next) / 100);
            const speedBps = Math.round(2_400_000 + Math.random() * 3_100_000);
            const remaining = Math.max(0, job.sizeBytes - downloaded);
            const eta = speedBps > 0 ? Math.ceil(remaining / speedBps) : 0;
            if (next >= 100) {
              return {
                ...job,
                progress: 100,
                bytesDownloaded: job.sizeBytes,
                bytesPerSec: 0,
                etaSeconds: 0,
                status: 'VERIFYING',
                statusLine: 'Saving to Downloads/TeleTube…',
              };
            }
            return {
              ...job,
              progress: next,
              bytesDownloaded: downloaded,
              bytesPerSec: speedBps,
              etaSeconds: eta,
              statusLine: `Downloading · ${Math.round(next)}%`,
            };
          }
          if (job.status === 'VERIFYING') {
            const fileName = `${job.title}.${job.extension}`;
            const displayPath = job.subfolderName
              ? `Downloads/TeleTube/${job.subfolderName}/${fileName}`
              : `Downloads/TeleTube/${fileName}`;
            const contentUri = `content://media/external/downloads/${1050 + Math.floor(Math.random() * 800)}`;
            const shouldCloudSync = autoUpload;
            const postUrl = shouldCloudSync
              ? `https://t.me/c/2194830192/${50 + Math.floor(Math.random() * 200)}`
              : undefined;
            const newItem: LibraryFileItem = {
              id: job.linkedItemId || `file_${Date.now()}`,
              name: fileName,
              extension: job.extension,
              sizeBytes: job.sizeBytes,
              durationSeconds: 218,
              thumbnail: job.thumbnail,
              folderId: job.targetFolderId,
              inSavedMessages: shouldCloudSync,
              cloudChannelTitle: shouldCloudSync ? 'TeleTube Cloud' : undefined,
              telegramPostUrl: postUrl,
              albumName: job.albumName,
              displayPath,
              addedAt: Date.now(),
            };
            setItems((cur) => (cur.some((i) => i.name === fileName) ? cur : [newItem, ...cur]));
            if (job.targetPlaylistId) {
              setPlaylists((pls) =>
                pls.map((pl) =>
                  pl.id === job.targetPlaylistId && !pl.trackIds.includes(newItem.id)
                    ? { ...pl, trackIds: [...pl.trackIds, newItem.id] }
                    : pl
                )
              );
            }
            showToast(
              shouldCloudSync
                ? job.source === 'TELEGRAM_MEDIA'
                  ? `Saved & copied to TeleTube Cloud`
                  : `Saved & synced to TeleTube Cloud`
                : `Saved ${fileName}`
            );
            return {
              ...job,
              status: 'COMPLETED',
              progress: 100,
              bytesDownloaded: job.sizeBytes,
              bytesPerSec: 0,
              etaSeconds: 0,
              displayPath,
              contentUri,
              cloudChannelTitle: shouldCloudSync ? 'TeleTube Cloud' : undefined,
              telegramPostUrl: postUrl,
              completedAt: Date.now(),
              linkedItemId: newItem.id,
              statusLine:
                shouldCloudSync && retention === 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD'
                  ? 'Verified in TeleTube Cloud · local copy deleted'
                  : shouldCloudSync
                  ? 'Saved locally & synced to TeleTube Cloud'
                  : `Saved to ${displayPath}`,
            };
          }
          return job;
        })
      );
    }, 520);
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

  const savedMatches = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q || /^https?:\/\//i.test(q)) return [];
    return items.filter((i) => i.name.toLowerCase().includes(q));
  }, [items, query]);

  const tgAllMatches = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q || /^https?:\/\//i.test(q) || tgSearchError) return [];
    const filtered = SAMPLE_TELEGRAM_RESULTS.filter(
      (t) => t.title.toLowerCase().includes(q) || t.chatTitle.toLowerCase().includes(q)
    );
    return filtered.length > 0 ? filtered : SAMPLE_TELEGRAM_RESULTS;
  }, [query, tgSearchError]);

  const tgMatches = useMemo(
    () => tgAllMatches.slice(0, tgVisibleCount),
    [tgAllMatches, tgVisibleCount]
  );
  const tgHasMore = tgVisibleCount < tgAllMatches.length;

  const webMatches = useMemo(() => {
    const q = query.trim();
    if (!q || /^https?:\/\//i.test(q)) return [];
    return buildYoutubeSearchResults(q);
  }, [query]);

  type RankedEntry =
    | { kind: 'LIBRARY'; key: string; score: number; isVideo: boolean; isAudio: boolean; item: LibraryFileItem }
    | { kind: 'TELEGRAM'; key: string; score: number; isVideo: boolean; isAudio: boolean; item: TelegramSearchItem }
    | { kind: 'YOUTUBE'; key: string; score: number; isVideo: boolean; isAudio: boolean; item: SearchResultItem };

  const rankedEntries = useMemo<RankedEntry[]>(() => {
    const q = query.trim().toLowerCase();
    if (!q || /^https?:\/\//i.test(q)) return [];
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
      ...savedMatches.map((item) => ({
        kind: 'LIBRARY' as const,
        key: `lib_${item.id}`,
        score: scoreText(item.name.replace(/\.[^.]+$/, ''), item.albumName || item.sourceLabel || '', 18),
        isVideo: item.extension === 'mp4',
        isAudio: item.extension !== 'mp4',
        item,
      })),
      ...tgMatches.map((item) => ({
        kind: 'TELEGRAM' as const,
        key: `tg_${item.id}`,
        score: scoreText(item.title, item.chatTitle, item.isSavedMessages ? 12 : 4),
        isVideo: item.isVideo,
        isAudio: !item.isVideo,
        item,
      })),
      ...webMatches.map((item) => ({
        kind: 'YOUTUBE' as const,
        key: `yt_${item.id}`,
        score: scoreText(item.title, item.channel, 6),
        isVideo: true,
        isAudio: true,
        item,
      })),
    ];
    return list.sort((a, b) => b.score - a.score);
  }, [query, savedMatches, tgMatches, webMatches]);

  const filteredRankedEntries = useMemo(() => {
    switch (searchFilter) {
      case 'TOP_MATCH':
        return rankedEntries.slice(0, 5);
      case 'AUDIO':
        return rankedEntries.filter((e) => e.isAudio);
      case 'VIDEO':
        return rankedEntries.filter((e) => e.isVideo);
      case 'TELEGRAM':
        return rankedEntries.filter((e) => e.kind === 'TELEGRAM');
      case 'YOUTUBE':
        return rankedEntries.filter((e) => e.kind === 'YOUTUBE');
      case 'LIBRARY':
        return rankedEntries.filter((e) => e.kind === 'LIBRARY');
      default:
        return rankedEntries;
    }
  }, [rankedEntries, searchFilter]);

  const activeAccount = accounts.find((a) => a.id === activeAccountId) || accounts[0];
  const activeJobs = jobs.filter(
    (j) => j.status === 'RUNNING' || j.status === 'QUEUED' || j.status === 'VERIFYING'
  );
  const pausedJobs = jobs.filter((j) => j.status === 'PAUSED');
  const historyJobs = jobs.filter(
    (j) => j.status === 'COMPLETED' || j.status === 'FAILED' || j.status === 'CANCELLED'
  );
  const activeCount = activeJobs.length;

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
    const raw = items.filter(
      (i) => i.folderId === currentFolderId && (!q || i.name.toLowerCase().includes(q))
    );
    if (activeSortMode === 'NEWEST') return [...raw].sort((a, b) => (b.addedAt || 0) - (a.addedAt || 0));
    if (activeSortMode === 'NAME') return [...raw].sort((a, b) => a.name.localeCompare(b.name));
    if (activeSortMode === 'SIZE') return [...raw].sort((a, b) => b.sizeBytes - a.sizeBytes);
    return [...raw].sort((a, b) => {
      const ia = order.indexOf(a.id);
      const ib = order.indexOf(b.id);
      return (ia === -1 ? 999 : ia) - (ib === -1 ? 999 : ib);
    });
  }, [items, currentFolderId, libraryFilter, activeFolder, rootOrder, activeSortMode]);

  const childFolders = useMemo(() => {
    const q = libraryFilter.trim().toLowerCase();
    return folders.filter(
      (f) => f.parentId === currentFolderId && (!q || f.name.toLowerCase().includes(q))
    );
  }, [folders, currentFolderId, libraryFilter]);

  const formatOptions: FormatOption[] = previewTarget
    ? buildFormatOptions(previewTarget.durationSeconds)
    : [];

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
    setSelectedFormatId(defaultPresetId === 'video_1080p' ? 'fmt_mp4_1080' : 'fmt_mp3_320');
    setSelectedEntryIds(res.playlistEntries ? res.playlistEntries.map((e) => e.id) : []);
    setPreviewFolderId(currentFolderId);
    setPreviewPlaylistId(null);
  };

  const submitOmnibox = () => {
    const trimmed = query.trim();
    if (!trimmed) return;
    if (/^https?:\/\//i.test(trimmed)) {
      const list = buildYoutubeSearchResults(trimmed);
      openPreview({ ...list[0], url: trimmed });
    }
  };

  const playMedia = (item: LibraryFileItem, list?: LibraryFileItem[]) => {
    setCurrentItem(item);
    setQueue(list && list.length > 0 ? list : [item]);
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

    const newJobs: DownloadJob[] =
      entries && entries.length > 0
        ? entries.map((e, i) => {
            const pad = entries.length >= 100 ? 3 : 2;
            const numberedTitle = `${String(i + 1).padStart(pad, '0')} - ${e.title}`;
            return {
              id: `yt_${Date.now()}_${i}`,
              source: 'YOUTUBE_LINK',
              title: numberedTitle,
              isVideo: fmt.isVideo,
              extension: fmt.extension,
              sizeBytes: Math.round(fmt.approxBytes / entries.length),
              bytesDownloaded: 0,
              bytesPerSec: 0,
              etaSeconds: 4,
              progress: 0,
              status: 'RUNNING',
              statusLine: 'Connecting…',
              thumbnail: previewTarget.thumbnail,
              targetFolderId: effectiveFolderId,
              targetPlaylistId: previewPlaylistId,
              subfolderName: sanitizedAlbum,
              albumName: previewTarget.title.trim(),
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
              statusLine: 'Connecting…',
              thumbnail: previewTarget.thumbnail,
              targetFolderId: previewFolderId,
              targetPlaylistId: previewPlaylistId,
            },
          ];

    setJobs((prev) => [...newJobs, ...prev]);
    setPreviewTarget(null);
    setActiveTab('downloads');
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
      progress: 6,
      status: 'RUNNING',
      statusLine: 'Connecting to Telegram…',
      thumbnail: t.thumbnail,
      targetFolderId: currentFolderId,
      targetPlaylistId: null,
    }));
    setJobs((prev) => [...newJobs, ...prev]);
    setSelectedTgIds([]);
    setActiveTab('downloads');
    showToast(list.length === 1 ? 'Downloading from Telegram' : `Queued ${list.length} Telegram files`);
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

  const bgMain = isDark ? 'bg-[#0B0B0F] text-[#F5F5F7]' : 'bg-[#F7F7FA] text-[#0B0B0F]';
  const surface = isDark ? 'bg-[#15151B]' : 'bg-white';
  const surfaceSubtle = isDark ? 'bg-[#1E1E26]' : 'bg-[#ECECF2]';
  const borderCol = isDark ? 'border-white/[0.08]' : 'border-black/[0.08]';
  const dividerCol = isDark ? 'divide-white/[0.06]' : 'divide-black/[0.06]';
  const mutedText = isDark ? 'text-[#9898A6]' : 'text-[#63636E]';
  const primaryBtn = isDark
    ? 'bg-[#F5F5F7] text-[#0B0B0F] hover:bg-white'
    : 'bg-[#0B0B0F] text-white hover:bg-[#1E1E26]';
  const accentText = isDark ? 'text-[#1DB954]' : 'text-[#15803D]';
  const accentBg = isDark ? 'bg-[#1DB954]' : 'bg-[#15803D]';

  const currentAccent = currentItem ? accentColorForTitle(currentItem.name) : '#1E3A5F';

  return (
    <div className="flex flex-col items-center gap-4">
      <div className="relative mx-auto w-full max-w-[392px] h-[796px] rounded-[46px] p-[11px] bg-[#16161B] shadow-[0_32px_80px_-20px_rgba(0,0,0,0.65)] ring-1 ring-white/10">
        <div className="pointer-events-none absolute top-[18px] left-1/2 z-40 h-[24px] w-[108px] -translate-x-1/2 rounded-full bg-black" />

        <div className={`relative flex h-full w-full flex-col overflow-hidden rounded-[36px] ${bgMain}`}>
          {/* Status bar */}
          <div className={`flex h-10 shrink-0 items-center justify-between px-6 pt-2 text-[11px] font-semibold tabular-nums ${mutedText}`}>
            <span>9:41</span>
            <span>5G</span>
          </div>

          {/* Auth Gate (first run or adding a second Telegram account) */}
          {(authPhase !== 'ready' || isAddingAccount) ? (
            <div
              className="flex flex-1 flex-col items-center justify-center px-6"
              style={{
                background: isDark
                  ? 'linear-gradient(180deg, rgba(29,185,84,0.14) 0%, #0B0B0F 48%)'
                  : 'linear-gradient(180deg, rgba(21,128,61,0.10) 0%, #F7F7FA 48%)',
              }}
            >
              <img
                src={HYBRID_ICON_PREVIEW}
                alt="TeleTube"
                className="h-16 w-16 rounded-2xl object-cover ring-1 ring-white/15 shadow-xl"
              />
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
                      value={phoneInput}
                      onChange={(e) => setPhoneInput(e.target.value)}
                      placeholder="+1 555 010 9988"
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
              <div className="studio-scroll relative flex-1 overflow-y-auto">
                {/* TAB 1: UNIFIED SEARCH */}
                {activeTab === 'search' && (
                  <div className="px-4 pb-6 pt-2">
                    <div className="flex items-center justify-between">
                      <h1 className="font-display text-2xl font-bold tracking-[-0.03em]">Search</h1>
                      {activeCount > 0 && (
                        <button
                          type="button"
                          onClick={() => setActiveTab('downloads')}
                          className={`text-[11px] font-semibold tabular-nums cursor-pointer ${accentText}`}
                        >
                          {activeCount} active ·{' '}
                          {Math.round(
                            activeJobs.reduce((s, j) => s + j.progress, 0) / activeCount
                          )}
                          %
                        </button>
                      )}
                    </div>

                    {activeCount > 0 && (
                      <div
                        onClick={() => setActiveTab('downloads')}
                        className="mt-2 h-1 w-full overflow-hidden rounded-full bg-white/10 cursor-pointer"
                      >
                        <div
                          className={`h-full transition-all duration-300 ${accentBg}`}
                          style={{
                            width: `${Math.round(
                              activeJobs.reduce((s, j) => s + j.progress, 0) / activeCount
                            )}%`,
                          }}
                        />
                      </div>
                    )}

                    <form
                      onSubmit={(e) => {
                        e.preventDefault();
                        submitOmnibox();
                      }}
                      className={`mt-3 flex items-center gap-2 rounded-2xl border ${borderCol} ${surface} px-3.5 py-2.5`}
                    >
                      <Search className={`h-4 w-4 shrink-0 ${mutedText}`} />
                      <input
                        value={query}
                        onChange={(e) => setQuery(e.target.value)}
                        placeholder="Song, video, Telegram channel, or link"
                        className="w-full bg-transparent text-xs outline-none placeholder:text-[#787886]"
                      />
                      {query && (
                        <button
                          type="button"
                          onClick={() => setQuery('')}
                          className={`${mutedText} cursor-pointer`}
                        >
                          <X className="h-3.5 w-3.5" />
                        </button>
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

                    {/* Quick discovery prompts when idle */}
                    {!query.trim() ? (
                      <div className="mt-4 space-y-4">
                        <div className="flex flex-wrap gap-2">
                          {['Lo-Fi Rain', 'Synth Session', 'https://youtube.com/playlist?list=demo'].map(
                            (hint) => (
                              <button
                                key={hint}
                                type="button"
                                onClick={() => setQuery(hint)}
                                className={`rounded-full border ${borderCol} ${surface} px-3 py-1.5 text-[11px] font-medium cursor-pointer`}
                              >
                                {hint.startsWith('http') ? 'Sample Playlist Link' : hint}
                              </button>
                            )
                          )}
                        </div>

                        <div>
                          <p className={`mb-2 text-[11px] font-semibold ${mutedText}`}>Recently Saved</p>
                          <div className={`divide-y ${dividerCol}`}>
                            {items.slice(0, 6).map((item) => (
                              <button
                                key={item.id}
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
                                  <p className="truncate text-[13px] font-medium">
                                    {item.name.replace(/\.[^.]+$/, '')}
                                  </p>
                                  <p className={`truncate text-[11px] ${mutedText}`}>
                                    {item.extension.toUpperCase()} ·{' '}
                                    {item.inSavedMessages ? 'Saved Messages' : 'Downloads/TeleTube'}
                                  </p>
                                </div>
                                <MoreHorizontal className={`h-4 w-4 ${mutedText}`} />
                              </button>
                            ))}
                          </div>
                        </div>
                      </div>
                    ) : (
                      <div className="mt-3 space-y-3">
                        {/* Unified interactive filter chips */}
                        <div className="flex gap-1.5 overflow-x-auto pb-1">
                          {UNIFIED_SEARCH_FILTERS.map((f) => {
                            const active = searchFilter === f.id;
                            return (
                              <button
                                key={f.id}
                                type="button"
                                onClick={() => setSearchFilter(f.id)}
                                className={`shrink-0 rounded-full border px-3 py-1.5 text-[11px] font-medium cursor-pointer transition-colors ${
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

                        {selectedTgIds.length > 0 && (
                          <button
                            type="button"
                            onClick={() =>
                              downloadTelegramBatch(
                                tgMatches.filter((t) => selectedTgIds.includes(t.id))
                              )
                            }
                            className={`flex w-full items-center justify-center gap-2 rounded-xl py-2.5 text-xs font-semibold cursor-pointer ${primaryBtn}`}
                          >
                            <Download className="h-3.5 w-3.5" />
                            Download {selectedTgIds.length} Selected
                          </button>
                        )}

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
                              {filteredRankedEntries.length} ranked results
                              {publicChannelsScanned > 0
                                ? ` · ${publicChannelsScanned} Telegram channels scanned`
                                : ''}
                            </p>
                            <div className={`divide-y ${dividerCol}`}>
                              {filteredRankedEntries.map((entry, idx) => {
                                const isTop = idx === 0 && entry.score >= 35;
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
                                    <div key={entry.key} className="flex items-center gap-2 py-2.5">
                                      <button
                                        type="button"
                                        onClick={() =>
                                          setSelectedTgIds((prev) =>
                                            prev.includes(tg.id)
                                              ? prev.filter((id) => id !== tg.id)
                                              : [...prev, tg.id]
                                          )
                                        }
                                        className={`p-1 cursor-pointer ${checked ? accentText : mutedText}`}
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
                                      <button
                                        type="button"
                                        onClick={() => downloadTelegramBatch([tg])}
                                        className="p-2 cursor-pointer"
                                        aria-label="Download"
                                      >
                                        <Download className="h-4 w-4" />
                                      </button>
                                    </div>
                                  );
                                }
                                const res = entry.item;
                                return (
                                  <button
                                    key={entry.key}
                                    type="button"
                                    onClick={() => openPreview(res)}
                                    className="flex w-full items-center gap-3 py-2.5 text-left cursor-pointer"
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
                                    <MoreHorizontal className={`h-4 w-4 shrink-0 ${mutedText}`} />
                                  </button>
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

                            <div className="flex items-center justify-between pt-2 text-[10px]">
                              <button
                                type="button"
                                onClick={() => setSimulateTgError((v) => !v)}
                                className={`underline cursor-pointer ${mutedText}`}
                              >
                                {simulateTgError ? 'Clear Telegram error sim' : 'Test Telegram error'}
                              </button>
                              <button
                                type="button"
                                onClick={() =>
                                  setEngineOutdatedPrompt(
                                    'Extraction engine looks outdated — tap Update Engine to refresh and try again.'
                                  )
                                }
                                className={`underline cursor-pointer ${mutedText}`}
                              >
                                Test outdated prompt
                              </button>
                            </div>
                          </>
                        )}
                      </div>
                    )}
                  </div>
                )}

                {/* TAB 2: LIBRARY */}
                {activeTab === 'library' && (
                  <div className="px-4 pb-6 pt-2">
                    <div className="flex items-center justify-between">
                      <h1 className="font-display text-2xl font-bold tracking-[-0.03em]">Library</h1>
                      <div className="flex items-center gap-1">
                        <button
                          type="button"
                          onClick={() => setCreateDialog(libraryMode === 'FOLDERS' ? 'folder' : 'playlist')}
                          className="rounded-lg p-1.5 cursor-pointer"
                          aria-label="Create new"
                        >
                          {libraryMode === 'FOLDERS' ? (
                            <FolderPlus className="h-4.5 w-4.5" />
                          ) : (
                            <Plus className="h-5 w-5" />
                          )}
                        </button>
                      </div>
                    </div>

                    <input
                      value={libraryFilter}
                      onChange={(e) => setLibraryFilter(e.target.value)}
                      placeholder="Filter folders, playlists, files"
                      className={`mt-2 w-full rounded-xl border ${borderCol} ${surface} px-3 py-2 text-xs outline-none placeholder:text-[#787886]`}
                    />

                    {/* Typographic switch */}
                    <div className={`mt-3 flex gap-6 border-b ${borderCol}`}>
                      {(['FOLDERS', 'PLAYLISTS'] as LibraryViewMode[]).map((mode) => {
                        const active = libraryMode === mode;
                        return (
                          <button
                            key={mode}
                            type="button"
                            onClick={() => setLibraryMode(mode)}
                            className={`relative pb-2 text-xs font-semibold cursor-pointer ${
                              active ? '' : mutedText
                            }`}
                          >
                            {mode === 'FOLDERS' ? 'Folders' : 'Playlists'}
                            {active && (
                              <span className={`absolute inset-x-0 bottom-0 h-[2.5px] rounded-full ${accentBg}`} />
                            )}
                          </button>
                        );
                      })}
                    </div>

                    {libraryMode === 'FOLDERS' ? (
                      <div className="mt-2.5">
                        {/* Breadcrumbs + Sort selector */}
                        <div className="mb-2 flex items-center justify-between gap-2">
                          <div className="flex min-w-0 items-center gap-1 text-[11px] truncate">
                            <button
                              type="button"
                              onClick={() => setCurrentFolderId(null)}
                              className={`cursor-pointer ${!currentFolderId ? 'font-semibold' : mutedText}`}
                            >
                              Root
                            </button>
                            {breadcrumbs.map((f) => (
                              <React.Fragment key={f.id}>
                                <span className={mutedText}>/</span>
                                <button
                                  type="button"
                                  onClick={() => setCurrentFolderId(f.id)}
                                  className={`truncate cursor-pointer ${
                                    f.id === currentFolderId ? 'font-semibold' : mutedText
                                  }`}
                                >
                                  {f.name}
                                </button>
                              </React.Fragment>
                            ))}
                          </div>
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
                          </select>
                        </div>

                        <div className={`divide-y ${dividerCol}`}>
                          {childFolders.map((folder) => (
                            <div
                              key={folder.id}
                              className="flex items-center gap-3 py-2.5"
                            >
                              <button
                                type="button"
                                onClick={() => setCurrentFolderId(folder.id)}
                                className="flex min-w-0 flex-1 items-center gap-3 text-left cursor-pointer"
                              >
                                <div className={`flex h-10 w-10 items-center justify-center rounded-xl ${surfaceSubtle}`}>
                                  <Folder className="h-5 w-5" />
                                </div>
                                <div className="min-w-0 flex-1">
                                  <p className="truncate text-[13px] font-medium">{folder.name}</p>
                                  <p className={`text-[10px] ${mutedText}`}>
                                    {items.filter((i) => i.folderId === folder.id).length} items
                                  </p>
                                </div>
                              </button>
                              <button
                                type="button"
                                onClick={() =>
                                  setFolders((prev) => prev.filter((f) => f.id !== folder.id))
                                }
                                className={`p-1.5 ${mutedText} cursor-pointer`}
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                              </button>
                            </div>
                          ))}

                          {currentFolderItems.map((item, idx) => (
                            <div
                              key={item.id}
                              draggable
                              onDragStart={() => setDragIdx(idx)}
                              onDragOver={(e) => e.preventDefault()}
                              onDrop={() => {
                                if (dragIdx !== null) reorderFolderList(dragIdx, idx);
                                setDragIdx(null);
                              }}
                              className={`relative flex items-center gap-2 py-2.5 ${
                                dragIdx === idx ? surfaceSubtle : ''
                              }`}
                            >
                              <GripVertical className={`h-4 w-4 shrink-0 cursor-grab ${mutedText}`} />
                              <button
                                type="button"
                                onClick={() => playMedia(item, currentFolderItems)}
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
                                  <p className={`truncate text-[10px] ${mutedText}`}>
                                    {item.albumName ? `${item.albumName} · ` : ''}
                                    {item.extension.toUpperCase()} · {formatFileSize(item.sizeBytes)} ·{' '}
                                    {item.inSavedMessages
                                      ? item.cloudChannelTitle || 'TeleTube Cloud'
                                      : 'On Device'}
                                  </p>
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
                                  className={`absolute right-0 top-11 z-30 w-44 rounded-2xl border ${borderCol} ${surface} p-1.5 shadow-2xl text-xs`}
                                >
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
                          ))}
                        </div>
                      </div>
                    ) : (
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
                                        <span className="truncate text-[12px] font-medium">
                                          {tr.name.replace(/\.[^.]+$/, '')}
                                        </span>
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
                    )}
                  </div>
                )}

                {/* TAB 3: DEDICATED DOWNLOADS TAB */}
                {activeTab === 'downloads' && (
                  <div className="px-4 pb-6 pt-2 space-y-3">
                    <div className="flex items-center justify-between">
                      <div>
                        <h1 className="font-display text-2xl font-bold tracking-[-0.03em]">Downloads</h1>
                        <p className={`text-[10px] ${mutedText}`}>Saved to Downloads/TeleTube</p>
                      </div>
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
                        {[...activeJobs, ...pausedJobs].map((job) => (
                          <div key={job.id} className={`rounded-2xl border ${borderCol} ${surface} p-3`}>
                            <div className="flex items-center gap-2.5">
                              <img
                                src={job.thumbnail}
                                alt=""
                                className="h-10 w-10 shrink-0 rounded-lg object-cover"
                              />
                              <div className="min-w-0 flex-1">
                                <p className="truncate text-xs font-semibold">{job.title}</p>
                                <p className={`truncate text-[10px] ${mutedText}`}>
                                  {job.source === 'TELEGRAM_MEDIA' ? 'Telegram' : 'Web'} · {job.statusLine}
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
                              {job.status === 'RUNNING' && job.progress <= 0.5 ? (
                                <div className={`h-full w-1/3 rounded-full ${accentBg} animate-pulse`} />
                              ) : (
                                <div
                                  className={`h-full transition-all duration-300 ${
                                    job.status === 'PAUSED' ? 'bg-zinc-500' : accentBg
                                  }`}
                                  style={{ width: `${Math.round(job.progress)}%` }}
                                />
                              )}
                            </div>
                            <div className={`mt-1.5 flex items-center justify-between text-[10px] tabular-nums ${mutedText}`}>
                              <span>
                                {job.status === 'RUNNING' && job.progress <= 0.5
                                  ? 'Connecting…'
                                  : `${formatFileSize(job.bytesDownloaded || 0)} / ${formatFileSize(job.sizeBytes)}`}
                                {job.bytesPerSec ? ` · ${formatSpeed(job.bytesPerSec)}` : ''}
                                {job.status === 'RUNNING' && job.etaSeconds ? ` · ${formatEta(job.etaSeconds)}` : ''}
                              </span>
                              <span className="font-semibold">
                                {job.status === 'RUNNING' && job.progress <= 0.5 ? '—' : `${Math.round(job.progress)}%`}
                              </span>
                            </div>
                          </div>
                        ))}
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
                                    {job.status === 'COMPLETED' ? 'Completed' : job.status} ·{' '}
                                    {formatFileSize(job.sizeBytes)} ·{' '}
                                    {job.source === 'TELEGRAM_MEDIA' ? 'Telegram' : 'Web'}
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
                                  <div className={`mt-2 flex items-center justify-between border-t ${borderCol} pt-2 text-[10.5px]`}>
                                    <div className="flex items-center gap-2.5">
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
                                        className="inline-flex items-center gap-1 font-semibold cursor-pointer"
                                      >
                                        <Play className="h-3.5 w-3.5" /> Play
                                      </button>
                                      <button
                                        type="button"
                                        onClick={() => setOpenFileModal(job)}
                                        className="inline-flex items-center gap-1 font-medium cursor-pointer"
                                      >
                                        <ExternalLink className="h-3.5 w-3.5" /> File
                                      </button>
                                      {job.telegramPostUrl && (
                                        <button
                                          type="button"
                                          onClick={() =>
                                            showToast(`Opening Telegram post: ${job.telegramPostUrl}`)
                                          }
                                          className={`inline-flex items-center gap-1 font-semibold cursor-pointer ${accentText}`}
                                        >
                                          <Send className="h-3 w-3" /> Telegram
                                        </button>
                                      )}
                                    </div>
                                    <div className="flex items-center gap-1">
                                      <button
                                        type="button"
                                        onClick={() =>
                                          copyText(
                                            job.displayPath || `Downloads/TeleTube/${job.title}.${job.extension}`
                                          )
                                        }
                                        className={`p-1 ${mutedText} cursor-pointer`}
                                      >
                                        <Copy className="h-3.5 w-3.5" />
                                      </button>
                                      <button
                                        type="button"
                                        onClick={() => showToast(`Shared ${job.title}.${job.extension}`)}
                                        className={`p-1 ${mutedText} cursor-pointer`}
                                      >
                                        <Share2 className="h-3.5 w-3.5" />
                                      </button>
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
                      } 0%, ${isDark ? '#0B0B0F' : '#F7F7FA'} 52%)`,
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

                    {currentItem ? (
                      <>
                        {/* Artwork or Video Viewport */}
                        {currentItem.extension === 'mp4' ? (
                          <div className="relative mt-4 aspect-video w-full overflow-hidden rounded-2xl bg-black shadow-2xl">
                            <img
                              src={currentItem.thumbnail}
                              alt=""
                              className="h-full w-full object-cover opacity-90"
                            />
                            <div className="absolute bottom-2 right-2 flex items-center gap-1 rounded-lg bg-black/60 p-1 text-white">
                              <button
                                type="button"
                                onClick={() => setIsPip(true)}
                                className="p-1 cursor-pointer"
                              >
                                <PictureInPicture2 className="h-3.5 w-3.5" />
                              </button>
                              <button
                                type="button"
                                onClick={() => setIsFullscreen(true)}
                                className="p-1 cursor-pointer"
                              >
                                <Maximize2 className="h-3.5 w-3.5" />
                              </button>
                            </div>
                          </div>
                        ) : (
                          <div className="mx-auto mt-5 aspect-square w-[84%] overflow-hidden rounded-3xl shadow-[0_24px_50px_-14px_rgba(0,0,0,0.65)]">
                            <img
                              src={currentItem.thumbnail}
                              alt=""
                              className="h-full w-full object-cover"
                            />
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
                            className={`flex h-14 w-14 items-center justify-center rounded-full shadow-lg cursor-pointer ${primaryBtn}`}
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

                        <div className="mt-2 flex items-center justify-center gap-1.5">
                          {[0.75, 1, 1.25, 1.5, 2].map((sp) => (
                            <button
                              key={sp}
                              type="button"
                              onClick={() => setSpeed(sp)}
                              className={`rounded-full px-2 py-1 text-[11px] font-semibold tabular-nums cursor-pointer ${
                                speed === sp ? accentText : mutedText
                              }`}
                            >
                              {sp}x
                            </button>
                          ))}
                          <button
                            type="button"
                            onClick={() => {
                              const next = sleepTimerMin === null ? 15 : sleepTimerMin === 15 ? 30 : sleepTimerMin === 30 ? 60 : null;
                              setSleepTimerMin(next);
                              showToast(next ? `Sleep timer set for ${next} min` : 'Sleep timer off');
                            }}
                            className={`inline-flex items-center gap-1 rounded-full px-2 py-1 text-[11px] font-semibold tabular-nums cursor-pointer ${
                              sleepTimerMin ? accentText : mutedText
                            }`}
                          >
                            <Timer className="h-3.5 w-3.5" />
                            {sleepTimerMin ? `${sleepTimerMin}m` : ''}
                          </button>
                        </div>

                        {/* Quick player actions: + Playlist, Rename, Share, Delete */}
                        <div className={`mt-2.5 grid grid-cols-4 gap-1 rounded-2xl ${isDark ? 'bg-white/[0.06]' : 'bg-black/[0.05]'} p-1.5`}>
                          <button
                            type="button"
                            disabled={Boolean(currentItem.isOnlinePreview)}
                            onClick={() => setPlaylistSheetItem(currentItem)}
                            className="flex flex-col items-center gap-1 rounded-xl py-2 text-[10px] font-medium cursor-pointer disabled:opacity-40"
                          >
                            <ListMusic className="h-4 w-4" />
                            Playlist
                          </button>
                          <button
                            type="button"
                            disabled={Boolean(currentItem.isOnlinePreview)}
                            onClick={() => {
                              setRenameText(currentItem.name.replace(/\.[^.]+$/, ''));
                              setRenameDialogItem(currentItem);
                            }}
                            className="flex flex-col items-center gap-1 rounded-xl py-2 text-[10px] font-medium cursor-pointer disabled:opacity-40"
                          >
                            <Pencil className="h-4 w-4" />
                            Rename
                          </button>
                          <button
                            type="button"
                            disabled={Boolean(currentItem.isOnlinePreview)}
                            onClick={() => showToast(`Shared ${currentItem.name}`)}
                            className="flex flex-col items-center gap-1 rounded-xl py-2 text-[10px] font-medium cursor-pointer disabled:opacity-40"
                          >
                            <Share2 className="h-4 w-4" />
                            Share
                          </button>
                          <button
                            type="button"
                            disabled={Boolean(currentItem.isOnlinePreview)}
                            onClick={() => setDeleteDialogTarget({ item: currentItem })}
                            className="flex flex-col items-center gap-1 rounded-xl py-2 text-[10px] font-medium text-rose-500 cursor-pointer disabled:opacity-40"
                          >
                            <Trash2 className="h-4 w-4" />
                            Delete
                          </button>
                        </div>

                        {/* Drag-and-drop Up Next Queue */}
                        <div className="mt-5">
                          <div className="mb-2 flex items-center justify-between">
                            <p className="text-xs font-semibold">Up Next ({queue.length})</p>
                            <span className={`text-[10px] ${mutedText}`}>Drag to reorder</span>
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
                                  {idx > 0 && (
                                    <button
                                      type="button"
                                      onClick={() => reorderQueue(idx, idx - 1)}
                                      className={`p-0.5 ${mutedText} cursor-pointer`}
                                    >
                                      <ArrowUp className="h-3 w-3" />
                                    </button>
                                  )}
                                  {idx < queue.length - 1 && (
                                    <button
                                      type="button"
                                      onClick={() => reorderQueue(idx, idx + 1)}
                                      className={`p-0.5 ${mutedText} cursor-pointer`}
                                    >
                                      <ArrowDown className="h-3 w-3" />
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
                            setPhoneInput('+1 555 019 4401');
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
                                  : 'Remove local copy only after TDLib verifies size.'}
                              </span>
                            </span>
                          </label>
                        )
                      )}
                    </div>

                    {/* Downloads */}
                    <div className="space-y-2">
                      <p className={`text-[11px] font-semibold ${mutedText}`}>Downloads</p>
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
                      <div className="flex flex-wrap gap-1.5">
                        {OUTPUT_PRESETS.slice(0, 3).map((p) => (
                          <button
                            key={p.id}
                            type="button"
                            onClick={() => setDefaultPresetId(p.id)}
                            className={`rounded-full border px-2.5 py-1 text-[10px] font-semibold cursor-pointer ${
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
                          Installed: v2.1.0 (build 12)
                        </p>
                      </div>
                      <div className="flex gap-2 pt-1">
                        <button
                          type="button"
                          onClick={() => setUpdateMsg('yt-dlp engine is up to date.')}
                          className={`flex-1 rounded-xl border ${borderCol} ${surface} py-2 text-[11px] font-semibold cursor-pointer`}
                        >
                          Update Engine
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
                      <div className="flex gap-2">
                        <button
                          type="button"
                          onClick={() => {
                            setUpdateErrorMsg(null);
                            setUpdateProgress(0);
                            setUpdatePhase('available');
                            setShowUpdateNotification(true);
                            setShowMandatoryUpdateDialog(true);
                          }}
                          className={`flex-1 rounded-xl border ${borderCol} ${surfaceSubtle} py-1.5 text-[10px] font-semibold cursor-pointer`}
                        >
                          Simulate new release
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setShowUpdateNotification(false);
                            setShowMandatoryUpdateDialog(false);
                            setUpdateErrorMsg(
                              'Update feed not found (HTTP 404). If the repo is private, publish update.json & APKs to a public releases repo.'
                            );
                            setUpdatePhase('error');
                          }}
                          className={`flex-1 rounded-xl border border-rose-500/30 bg-rose-500/10 py-1.5 text-[10px] font-semibold text-rose-500 cursor-pointer`}
                        >
                          Simulate HTTP 404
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

              {/* Mini-Player Bar */}
              {activeTab !== 'player' && currentItem && (
                <div className="px-2 pb-1">
                  <div
                    onClick={() => setActiveTab('player')}
                    className={`overflow-hidden rounded-xl border ${borderCol} ${surface} cursor-pointer`}
                    style={{
                      background: `linear-gradient(90deg, ${currentAccent}44 0%, ${
                        isDark ? '#15151B' : '#FFFFFF'
                      } 65%)`,
                    }}
                  >
                    <div className="flex items-center gap-2.5 px-2.5 py-2">
                      <img
                        src={currentItem.thumbnail}
                        alt=""
                        className="h-9 w-9 shrink-0 rounded-lg object-cover"
                      />
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-[11px] font-semibold">
                          {currentItem.name.replace(/\.[^.]+$/, '')}
                        </p>
                        <p className={`truncate text-[10px] ${mutedText}`}>
                          {currentItem.isCloudOnly ? 'Telegram stream' : isPlaying ? 'Playing' : 'Paused'}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setIsPlaying((p) => !p);
                        }}
                        className="p-1.5 cursor-pointer"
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

              {/* 5-Tab Bottom Navigation Bar */}
              <nav
                className={`grid h-[64px] shrink-0 grid-cols-5 items-center border-t ${borderCol} ${surface} px-1 pb-2`}
              >
                {(
                  [
                    { id: 'search', label: 'Search', icon: Search },
                    { id: 'library', label: 'Library', icon: Library },
                    { id: 'downloads', label: 'Downloads', icon: Download },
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
                      onClick={() => setActiveTab(tab.id)}
                      className={`relative flex flex-col items-center justify-center gap-0.5 py-1 text-[9.5px] font-medium cursor-pointer ${
                        active ? '' : mutedText
                      }`}
                    >
                      <span
                        className={`relative flex h-6 w-10 items-center justify-center rounded-full ${
                          active ? (isDark ? 'bg-[#1DB954]/20' : 'bg-[#15803D]/15') : ''
                        }`}
                      >
                        <Icon className="h-4 w-4" />
                        {tab.id === 'downloads' && activeCount > 0 && (
                          <span
                            className={`absolute -right-0.5 -top-0.5 flex h-3.5 min-w-[14px] items-center justify-center rounded-full px-1 text-[8px] font-bold text-black ${accentBg}`}
                          >
                            {activeCount}
                          </span>
                        )}
                      </span>
                      <span className="truncate whitespace-nowrap">{tab.label}</span>
                    </button>
                  );
                })}
              </nav>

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

                    {/* Full scrollable playlist tracks (all 10 tracks!) */}
                    {previewTarget.playlistEntries && (
                      <div className="mt-4">
                        <div className="mb-1.5 flex items-center justify-between">
                          <p className={`text-[11px] font-semibold ${mutedText}`}>
                            Select Files ({selectedEntryIds.length}/
                            {previewTarget.playlistEntries.length})
                          </p>
                          <button
                            type="button"
                            onClick={() =>
                              setSelectedEntryIds(
                                selectedEntryIds.length < (previewTarget.playlistEntries?.length || 0)
                                  ? previewTarget.playlistEntries?.map((e) => e.id) || []
                                  : []
                              )
                            }
                            className={`text-[11px] font-semibold cursor-pointer ${accentText}`}
                          >
                            {selectedEntryIds.length < previewTarget.playlistEntries.length
                              ? 'Select All'
                              : 'Clear'}
                          </button>
                        </div>
                        <div className={`studio-scroll max-h-40 overflow-y-auto rounded-xl border ${borderCol} p-1.5`}>
                          {previewTarget.playlistEntries.map((entry) => {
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
                                <span className="truncate">
                                  {entry.index}. {entry.title}
                                </span>
                              </button>
                            );
                          })}
                        </div>
                      </div>
                    )}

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
                    <span className="font-medium">v2.1.0 (build 12)</span>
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
        Interactive TeleTube v2.1 preview · Demo OTP: <span className="font-mono font-semibold">12345</span> · Active account: <span className="font-medium">{activeAccount?.displayName}</span>
      </p>
    </div>
  );
}
