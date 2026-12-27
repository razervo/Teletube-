import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  Check,
  ChevronRight,
  Cloud,
  CloudUpload,
  Disc3,
  Download,
  Folder,
  FolderInput,
  FolderPlus,
  GripVertical,
  Home,
  ListMusic,
  LogOut,
  MoreHorizontal,
  Music2,
  Pause,
  Play,
  Plus,
  Repeat,
  Search,
  Shuffle,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Trash2,
  Video,
  X,
} from 'lucide-react';
import {
  buildFormatOptions,
  buildYoutubeSearchResults,
  CustomPlaylist,
  DownloadJob,
  formatDuration,
  formatFileSize,
  FormatOption,
  HYBRID_ICON_PREVIEW,
  INITIAL_FOLDERS,
  INITIAL_ITEMS,
  INITIAL_PLAYLISTS,
  LibraryFileItem,
  LibraryViewMode,
  LocalRetentionPolicy,
  MediaFolder,
  OUTPUT_PRESETS,
  SAMPLE_TELEGRAM_RESULTS,
  SearchResultItem,
  STUDIO_THUMB,
  TelegramSearchItem,
  URBAN_THUMB,
} from '../data/sampleMedia';
import { TeleTubeLogo } from './TeleTubeLogo';

type DeviceTab = 'search' | 'library' | 'player' | 'settings';
type AuthStep = 'phone' | 'otp' | 'password';

const URL_REGEX = /(https?:\/\/[^\s]+|(?:www\.)?(?:youtube\.com|youtu\.be|music\.youtube\.com|open\.spotify\.com)\/[^\s]+)/i;
const PLAYBACK_SPEEDS = [0.75, 1, 1.25, 1.5, 2];

function MinimalToggle({
  checked,
  onChange,
  dark,
  label,
}: {
  checked: boolean;
  onChange: (next: boolean) => void;
  dark: boolean;
  label: string;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-[26px] w-[46px] shrink-0 items-center rounded-full transition-colors cursor-pointer ${
        checked
          ? dark
            ? 'bg-[#F5F5F7]'
            : 'bg-[#09090B]'
          : dark
            ? 'bg-white/[0.12]'
            : 'bg-black/[0.12]'
      }`}
    >
      <span
        className={`inline-block h-5 w-5 rounded-full transition-transform ${
          checked
            ? dark
              ? 'translate-x-[23px] bg-[#09090B]'
              : 'translate-x-[23px] bg-[#FAFAFB]'
            : dark
              ? 'translate-x-[3px] bg-[#F5F5F7]/90'
              : 'translate-x-[3px] bg-white'
        }`}
      />
    </button>
  );
}

function MinimalRadioDot({
  checked,
  dark,
}: {
  checked: boolean;
  dark: boolean;
}) {
  return (
    <span
      className={`inline-flex h-5 w-5 shrink-0 items-center justify-center rounded-full border transition-colors ${
        checked
          ? dark
            ? 'border-[#F5F5F7] bg-[#F5F5F7] text-[#09090B]'
            : 'border-[#09090B] bg-[#09090B] text-[#FAFAFB]'
          : dark
            ? 'border-white/25 bg-transparent'
            : 'border-black/20 bg-transparent'
      }`}
    >
      {checked && <Check className="h-3 w-3 stroke-[3]" />}
    </span>
  );
}

export function DevicePreview() {
  // Appearance inside simulated phone
  const [phoneDark, setPhoneDark] = useState(true);

  // Compulsory Telegram Auth Gate (starts locked)
  const [authenticated, setAuthenticated] = useState(false);
  const [authStep, setAuthStep] = useState<AuthStep>('phone');
  const [phoneInput, setPhoneInput] = useState('+1 555 019 4820');
  const [otpDigits, setOtpDigits] = useState<string[]>(['', '', '', '', '']);
  const [twoFaPassword, setTwoFaPassword] = useState('');
  const [authError, setAuthError] = useState<string | null>(null);
  const [authBusy, setAuthBusy] = useState(false);
  const otpRefs = useRef<(HTMLInputElement | null)[]>([]);

  // Navigation & sheets
  const [tab, setTab] = useState<DeviceTab>('search');
  const [showQueueSheet, setShowQueueSheet] = useState(false);

  // Unified omnibox search
  const [omniboxQuery, setOmniboxQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [selectedTelegramIds, setSelectedTelegramIds] = useState<Set<string>>(new Set());

  // Preview & File Selection sheet
  const [previewTarget, setPreviewTarget] = useState<SearchResultItem | null>(null);
  const [selectedFormatId, setSelectedFormatId] = useState<string>('fmt_mp3_320');
  const [selectedPlaylistEntryIds, setSelectedPlaylistEntryIds] = useState<Set<string>>(new Set());
  const [targetFolderId, setTargetFolderId] = useState<string | null>(null);
  const [targetPlaylistId, setTargetPlaylistId] = useState<string | null>(null);
  const [showFolderPicker, setShowFolderPicker] = useState(false);
  const [showPlaylistPicker, setShowPlaylistPicker] = useState(false);

  // Library state
  const [libraryMode, setLibraryMode] = useState<LibraryViewMode>('FOLDERS');
  const [folders, setFolders] = useState<MediaFolder[]>(INITIAL_FOLDERS);
  const [playlists, setPlaylists] = useState<CustomPlaylist[]>(INITIAL_PLAYLISTS);
  const [items, setItems] = useState<LibraryFileItem[]>(INITIAL_ITEMS);
  const [activeFolderId, setActiveFolderId] = useState<string | null>(null);
  const [activePlaylistId, setActivePlaylistId] = useState<string | null>(null);
  const [rootOrder, setRootOrder] = useState<string[]>(['file_warm']);
  const [organizeItemId, setOrganizeItemId] = useState<string | null>(null);
  const [createModal, setCreateModal] = useState<'folder' | 'playlist' | null>(null);
  const [createName, setCreateName] = useState('');
  const [draggedId, setDraggedId] = useState<string | null>(null);

  // Player state
  const [playQueue, setPlayQueue] = useState<LibraryFileItem[]>(INITIAL_ITEMS);
  const [currentTrack, setCurrentTrack] = useState<LibraryFileItem | null>(INITIAL_ITEMS[0]);
  const [isPlaying, setIsPlaying] = useState(false);
  const [positionSec, setPositionSec] = useState(54);
  const [shuffleOn, setShuffleOn] = useState(false);
  const [repeatMode, setRepeatMode] = useState<'OFF' | 'ALL' | 'ONE'>('OFF');
  const [playbackSpeed, setPlaybackSpeed] = useState<number>(1);
  const [draggedQueueId, setDraggedQueueId] = useState<string | null>(null);

  // Background queue & settings
  const [jobs, setJobs] = useState<DownloadJob[]>([]);
  const [autoUpload, setAutoUpload] = useState(true);
  const [retentionPolicy, setRetentionPolicy] = useState<LocalRetentionPolicy>('KEEP_LOCAL');
  const [wifiOnly, setWifiOnly] = useState(false);
  const [maxConcurrency, setMaxConcurrency] = useState<number>(2);
  const [defaultPresetId, setDefaultPresetId] = useState<string>('audio_mp3_320');
  const [showPresetPicker, setShowPresetPicker] = useState(false);
  const [updateNote, setUpdateNote] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);

  const showToast = (msg: string) => {
    setToast(msg);
  };

  useEffect(() => {
    if (!toast) return;
    const t = window.setTimeout(() => setToast(null), 2400);
    return () => window.clearTimeout(t);
  }, [toast]);

  // Debounce omnibox query
  useEffect(() => {
    const t = window.setTimeout(() => setDebouncedQuery(omniboxQuery.trim()), 200);
    return () => window.clearTimeout(t);
  }, [omniboxQuery]);

  // Live playback progress ticker
  useEffect(() => {
    if (!authenticated || !isPlaying || !currentTrack) return;
    const t = window.setInterval(() => {
      setPositionSec((prev) => {
        const next = prev + playbackSpeed;
        if (next >= currentTrack.durationSeconds) {
          if (repeatMode === 'ONE') return 0;
          const idx = playQueue.findIndex((q) => q.id === currentTrack.id);
          if (idx >= 0 && playQueue.length > 0) {
            if (shuffleOn && playQueue.length > 1) {
              const other = playQueue.filter((q) => q.id !== currentTrack.id);
              const pick = other[Math.floor(Math.random() * other.length)];
              setCurrentTrack(pick);
              return 0;
            }
            const nextIdx = (idx + 1) % playQueue.length;
            if (nextIdx === 0 && repeatMode === 'OFF') {
              setIsPlaying(false);
              return currentTrack.durationSeconds;
            }
            setCurrentTrack(playQueue[nextIdx]);
            return 0;
          }
          setIsPlaying(false);
          return 0;
        }
        return next;
      });
    }, 1000);
    return () => window.clearInterval(t);
  }, [authenticated, isPlaying, currentTrack, playbackSpeed, repeatMode, shuffleOn, playQueue]);

  // Live background download/upload queue ticker
  useEffect(() => {
    if (!authenticated) return;
    const hasActive = jobs.some((j) => j.status === 'QUEUED' || j.status === 'RUNNING' || j.status === 'VERIFYING');
    if (!hasActive) return;

    const timer = window.setInterval(() => {
      setJobs((prev) => {
        let runningCount = prev.filter((j) => j.status === 'RUNNING' || j.status === 'VERIFYING').length;
        const newlyFinished: DownloadJob[] = [];

        const updated = prev.map((job) => {
          if (job.status === 'QUEUED' && runningCount < maxConcurrency) {
            runningCount += 1;
            return {
              ...job,
              status: 'RUNNING' as const,
              progress: Math.max(job.progress, 8),
              statusLine:
                job.source === 'TELEGRAM_UPLOAD'
                  ? 'Uploading to Saved Messages…'
                  : job.source === 'TELEGRAM_MEDIA'
                    ? 'Downloading from Telegram…'
                    : 'Fetching media stream…',
            };
          }

          if (job.status === 'RUNNING') {
            const step = job.source === 'TELEGRAM_UPLOAD' ? 24 : 20;
            const nextProgress = Math.min(100, job.progress + step);
            if (nextProgress >= 100) {
              if (job.source === 'TELEGRAM_UPLOAD') {
                return {
                  ...job,
                  progress: 100,
                  status: 'VERIFYING' as const,
                  statusLine: 'Verifying remote file ID…',
                };
              }
              newlyFinished.push(job);
              return {
                ...job,
                progress: 100,
                status: 'COMPLETED' as const,
                statusLine: job.source === 'TELEGRAM_MEDIA' ? 'Saved to Library' : 'Downloaded to TeleTube',
              };
            }
            return {
              ...job,
              progress: nextProgress,
              statusLine:
                job.source === 'TELEGRAM_UPLOAD'
                  ? `Uploading · ${nextProgress}%`
                  : nextProgress > 70 && job.source === 'YOUTUBE_LINK'
                    ? `Remuxing ${job.extension.toUpperCase()} · ${nextProgress}%`
                    : `${nextProgress}%`,
            };
          }

          if (job.status === 'VERIFYING') {
            newlyFinished.push(job);
            return {
              ...job,
              status: 'COMPLETED' as const,
              statusLine:
                retentionPolicy === 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD'
                  ? 'Verified · Local copy removed'
                  : 'Verified in Saved Messages',
            };
          }

          return job;
        });

        if (newlyFinished.length > 0) {
          queueMicrotask(() => {
            newlyFinished.forEach((done) => {
              if (done.source === 'TELEGRAM_UPLOAD' && done.linkedItemId) {
                setItems((cur) =>
                  cur.map((it) =>
                    it.id === done.linkedItemId
                      ? {
                          ...it,
                          inSavedMessages: true,
                          isCloudOnly: retentionPolicy === 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD' ? true : it.isCloudOnly,
                        }
                      : it
                  )
                );
                return;
              }

              const newId = `dl_${done.id}`;
              const cleanName = done.title.replace(/\.(mp3|m4a|mp4)$/i, '');
              const newItem: LibraryFileItem = {
                id: newId,
                name: `${cleanName}.${done.extension}`,
                extension: done.extension,
                sizeBytes: done.sizeBytes,
                durationSeconds: done.isVideo ? 236 : 214,
                thumbnail: done.isVideo ? URBAN_THUMB : STUDIO_THUMB,
                folderId: done.targetFolderId,
                inSavedMessages: done.source === 'TELEGRAM_MEDIA',
                isCloudOnly: false,
              };
              setItems((cur) => (cur.some((i) => i.id === newId) ? cur : [newItem, ...cur]));
              if (done.targetFolderId) {
                setFolders((cur) =>
                  cur.map((f) =>
                    f.id === done.targetFolderId && !f.manualOrder.includes(newId)
                      ? { ...f, manualOrder: [newId, ...f.manualOrder] }
                      : f
                  )
                );
              } else {
                setRootOrder((cur) => (cur.includes(newId) ? cur : [newId, ...cur]));
              }
              if (done.targetPlaylistId) {
                setPlaylists((cur) =>
                  cur.map((p) =>
                    p.id === done.targetPlaylistId && !p.trackIds.includes(newId)
                      ? { ...p, trackIds: [...p.trackIds, newId] }
                      : p
                  )
                );
              }

              if (autoUpload && done.source === 'YOUTUBE_LINK') {
                setJobs((cur) => [
                  {
                    id: `up_${newId}`,
                    source: 'TELEGRAM_UPLOAD',
                    title: newItem.name,
                    isVideo: done.isVideo,
                    extension: done.extension,
                    sizeBytes: done.sizeBytes,
                    progress: 12,
                    status: 'QUEUED',
                    statusLine: 'Queued for Saved Messages…',
                    targetFolderId: done.targetFolderId,
                    targetPlaylistId: done.targetPlaylistId,
                    linkedItemId: newId,
                  },
                  ...cur,
                ]);
              }
            });
          });
        }

        return updated;
      });
    }, 550);

    return () => window.clearInterval(timer);
  }, [authenticated, jobs, maxConcurrency, autoUpload, retentionPolicy]);

  // Unified search grouping: Saved, Telegram, Web
  const isQueryUrl = URL_REGEX.test(debouncedQuery);

  const groupedResults = useMemo(() => {
    const q = debouncedQuery.toLowerCase();
    if (!q || isQueryUrl) {
      return {
        saved: items.slice(0, 2),
        telegram: SAMPLE_TELEGRAM_RESULTS,
        web: buildYoutubeSearchResults('Late Night Analog'),
      };
    }
    const saved = items.filter(
      (i) =>
        i.name.toLowerCase().includes(q) ||
        i.extension.toLowerCase().includes(q)
    );
    const telegram = SAMPLE_TELEGRAM_RESULTS.filter(
      (t) =>
        t.title.toLowerCase().includes(q) ||
        t.chatTitle.toLowerCase().includes(q) ||
        t.extension.toLowerCase().includes(q)
    );
    const web = buildYoutubeSearchResults(debouncedQuery);
    return {
      saved,
      telegram: telegram.length > 0 ? telegram : SAMPLE_TELEGRAM_RESULTS.slice(0, 2),
      web,
    };
  }, [debouncedQuery, isQueryUrl, items]);

  const activeJobsCount = useMemo(
    () => jobs.filter((j) => j.status === 'QUEUED' || j.status === 'RUNNING' || j.status === 'VERIFYING').length,
    [jobs]
  );

  // Format options for active preview sheet
  const previewFormats = useMemo<FormatOption[]>(
    () => (previewTarget ? buildFormatOptions(previewTarget.durationSeconds) : []),
    [previewTarget]
  );

  const openPreviewSheet = (item: SearchResultItem) => {
    setPreviewTarget(item);
    const preferred = buildFormatOptions(item.durationSeconds).find((f) => f.presetId === defaultPresetId);
    setSelectedFormatId(preferred ? preferred.id : 'fmt_mp3_320');
    setSelectedPlaylistEntryIds(new Set(item.playlistEntries?.map((e) => e.id) || []));
    setTargetFolderId(null);
    setTargetPlaylistId(null);
    setShowFolderPicker(false);
    setShowPlaylistPicker(false);
  };

  const handleOmniboxSubmit = (raw?: string) => {
    const val = (raw ?? omniboxQuery).trim();
    if (!val) return;
    if (URL_REGEX.test(val)) {
      const detected = buildYoutubeSearchResults(val)[0];
      openPreviewSheet(detected);
    } else {
      setDebouncedQuery(val);
    }
  };

  const playOnlinePreview = (meta: {
    id: string;
    title: string;
    extension: 'mp3' | 'm4a' | 'mp4';
    durationSeconds: number;
    thumbnail?: string;
    sourceLabel: string;
  }) => {
    const streamItem: LibraryFileItem = {
      id: `stream_${meta.id}`,
      name: `${meta.title}.${meta.extension}`,
      extension: meta.extension,
      sizeBytes: 0,
      durationSeconds: meta.durationSeconds,
      thumbnail: meta.thumbnail || STUDIO_THUMB,
      folderId: null,
      inSavedMessages: meta.sourceLabel === 'Telegram',
      isOnlinePreview: true,
      sourceLabel: meta.sourceLabel,
    };
    setCurrentTrack(streamItem);
    setPositionSec(0);
    setIsPlaying(true);
    setPreviewTarget(null);
    setTab('player');
    showToast(`Streaming preview · ${meta.sourceLabel}`);
  };

  const playLibraryItem = (item: LibraryFileItem, queueContext?: LibraryFileItem[]) => {
    if (queueContext && queueContext.length > 0) {
      setPlayQueue(queueContext);
    }
    setCurrentTrack(item);
    setPositionSec(0);
    setIsPlaying(true);
    setTab('player');
  };

  const enqueueFromPreview = () => {
    if (!previewTarget) return;
    const fmt = previewFormats.find((f) => f.id === selectedFormatId) || previewFormats[0];
    if (!fmt) return;

    const entries =
      previewTarget.isPlaylist && previewTarget.playlistEntries
        ? previewTarget.playlistEntries.filter((e) => selectedPlaylistEntryIds.has(e.id))
        : [{ id: previewTarget.id, index: 1, title: previewTarget.title, durationSeconds: previewTarget.durationSeconds }];

    if (entries.length === 0) return;

    const newJobs: DownloadJob[] = entries.map((e, idx) => ({
      id: `job_${Date.now()}_${idx}`,
      source: 'YOUTUBE_LINK',
      title: e.title,
      isVideo: fmt.isVideo,
      extension: fmt.extension,
      sizeBytes: fmt.approxBytes,
      progress: 0,
      status: 'QUEUED',
      statusLine: 'Queued…',
      targetFolderId,
      targetPlaylistId,
    }));

    setJobs((cur) => [...newJobs, ...cur]);
    setPreviewTarget(null);
    setShowQueueSheet(true);
    showToast(`Queued ${newJobs.length} download${newJobs.length > 1 ? 's' : ''}`);
  };

  const enqueueTelegramItems = (list: TelegramSearchItem[]) => {
    if (list.length === 0) return;
    const newJobs: DownloadJob[] = list.map((t, idx) => ({
      id: `tgjob_${Date.now()}_${idx}`,
      source: 'TELEGRAM_MEDIA',
      title: t.title,
      isVideo: t.isVideo,
      extension: t.extension,
      sizeBytes: t.sizeBytes,
      progress: 0,
      status: 'QUEUED',
      statusLine: 'Queued from Telegram…',
      targetFolderId: null,
      targetPlaylistId: null,
    }));
    setJobs((cur) => [...newJobs, ...cur]);
    setSelectedTelegramIds(new Set());
    setShowQueueSheet(true);
    showToast(`Queued ${newJobs.length} Telegram item${newJobs.length > 1 ? 's' : ''}`);
  };

  const triggerManualUpload = (item: LibraryFileItem) => {
    setJobs((cur) => [
      {
        id: `up_${Date.now()}`,
        source: 'TELEGRAM_UPLOAD',
        title: item.name,
        isVideo: item.extension === 'mp4',
        extension: item.extension,
        sizeBytes: item.sizeBytes,
        progress: 0,
        status: 'QUEUED',
        statusLine: 'Queued for Saved Messages…',
        targetFolderId: item.folderId,
        targetPlaylistId: null,
        linkedItemId: item.id,
      },
      ...cur,
    ]);
    setOrganizeItemId(null);
    setShowQueueSheet(true);
  };

  // Auth Gate Actions
  const handleSendOtp = (e?: React.FormEvent) => {
    e?.preventDefault();
    const cleaned = phoneInput.trim();
    if (cleaned.length < 7) {
      setAuthError('Enter a valid phone number with country code.');
      return;
    }
    setAuthError(null);
    setAuthBusy(true);
    window.setTimeout(() => {
      setAuthBusy(false);
      setAuthStep('otp');
      window.setTimeout(() => otpRefs.current[0]?.focus(), 80);
    }, 320);
  };

  const handleOtpInput = (index: number, value: string) => {
    const digit = value.replace(/\D/g, '').slice(-1);
    setOtpDigits((prev) => {
      const next = [...prev];
      next[index] = digit;
      return next;
    });
    setAuthError(null);
    if (digit && index < 4) {
      otpRefs.current[index + 1]?.focus();
    }
  };

  const handleOtpKeyDown = (index: number, e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Backspace' && !otpDigits[index] && index > 0) {
      otpRefs.current[index - 1]?.focus();
    }
  };

  const handleVerifyOtp = (overrideCode?: string) => {
    const code = overrideCode ?? otpDigits.join('');
    if (code.length < 5) {
      setAuthError('Enter the 5-digit verification code.');
      return;
    }
    setAuthError(null);
    setAuthBusy(true);
    window.setTimeout(() => {
      setAuthBusy(false);
      if (code === '99999') {
        setAuthStep('password');
      } else {
        setAuthenticated(true);
        setTab('search');
      }
    }, 340);
  };

  const handleDemoHelper = () => {
    if (authStep === 'phone') {
      const demo = phoneInput.trim() || '+1 555 019 4820';
      setPhoneInput(demo);
      setAuthError(null);
      setAuthStep('otp');
      setOtpDigits(['1', '2', '3', '4', '5']);
    } else if (authStep === 'otp') {
      setOtpDigits(['1', '2', '3', '4', '5']);
      setAuthError(null);
      handleVerifyOtp('12345');
    } else {
      setTwoFaPassword('••••••••');
      setAuthenticated(true);
      setTab('search');
    }
  };

  const handleSignOut = () => {
    setAuthenticated(false);
    setAuthStep('phone');
    setOtpDigits(['', '', '', '', '']);
    setTwoFaPassword('');
    setAuthError(null);
    setIsPlaying(false);
    setShowQueueSheet(false);
    setPreviewTarget(null);
  };

  // Library helpers: breadcrumbs, ordered items, drag & drop
  const folderBreadcrumbs = useMemo(() => {
    const trail: MediaFolder[] = [];
    let cur = folders.find((f) => f.id === activeFolderId);
    while (cur) {
      trail.unshift(cur);
      cur = folders.find((f) => f.id === cur?.parentId);
    }
    return trail;
  }, [folders, activeFolderId]);

  const childFolders = useMemo(
    () => folders.filter((f) => f.parentId === activeFolderId),
    [folders, activeFolderId]
  );

  const visibleFolderItems = useMemo(() => {
    const inScope = items.filter((i) => i.folderId === activeFolderId);
    const order = activeFolderId
      ? folders.find((f) => f.id === activeFolderId)?.manualOrder || []
      : rootOrder;
    return [...inScope].sort((a, b) => {
      const ai = order.indexOf(a.id);
      const bi = order.indexOf(b.id);
      if (ai === -1 && bi === -1) return 0;
      if (ai === -1) return 1;
      if (bi === -1) return -1;
      return ai - bi;
    });
  }, [items, activeFolderId, folders, rootOrder]);

  const activePlaylist = useMemo(
    () => playlists.find((p) => p.id === activePlaylistId) || null,
    [playlists, activePlaylistId]
  );

  const visiblePlaylistItems = useMemo(() => {
    if (!activePlaylist) return [];
    return activePlaylist.trackIds
      .map((id) => items.find((i) => i.id === id))
      .filter(Boolean) as LibraryFileItem[];
  }, [activePlaylist, items]);

  const reorderIds = (ids: string[], fromId: string, toId: string) => {
    const arr = [...ids];
    const fromIdx = arr.indexOf(fromId);
    const toIdx = arr.indexOf(toId);
    if (fromIdx === -1 || toIdx === -1 || fromIdx === toIdx) return arr;
    const [moved] = arr.splice(fromIdx, 1);
    arr.splice(toIdx, 0, moved);
    return arr;
  };

  const handleLibraryReorder = (fromId: string, toId: string) => {
    if (libraryMode === 'FOLDERS') {
      const currentOrder = visibleFolderItems.map((i) => i.id);
      const next = reorderIds(currentOrder, fromId, toId);
      if (activeFolderId) {
        setFolders((cur) => cur.map((f) => (f.id === activeFolderId ? { ...f, manualOrder: next } : f)));
      } else {
        setRootOrder(next);
      }
    } else if (activePlaylistId) {
      setPlaylists((cur) =>
        cur.map((p) => (p.id === activePlaylistId ? { ...p, trackIds: reorderIds(p.trackIds, fromId, toId) } : p))
      );
    }
  };

  const moveLibraryItemStep = (itemId: string, delta: -1 | 1) => {
    const list = libraryMode === 'FOLDERS' ? visibleFolderItems : visiblePlaylistItems;
    const idx = list.findIndex((i) => i.id === itemId);
    const targetIdx = idx + delta;
    if (idx < 0 || targetIdx < 0 || targetIdx >= list.length) return;
    handleLibraryReorder(itemId, list[targetIdx].id);
  };

  const moveItemToFolder = (itemId: string, folderId: string | null) => {
    setItems((cur) => cur.map((it) => (it.id === itemId ? { ...it, folderId } : it)));
    if (folderId) {
      setFolders((cur) =>
        cur.map((f) =>
          f.id === folderId && !f.manualOrder.includes(itemId)
            ? { ...f, manualOrder: [itemId, ...f.manualOrder] }
            : f
        )
      );
    } else {
      setRootOrder((cur) => (cur.includes(itemId) ? cur : [itemId, ...cur]));
    }
    setOrganizeItemId(null);
    showToast('Moved item');
  };

  const toggleItemInPlaylist = (itemId: string, playlistId: string) => {
    setPlaylists((cur) =>
      cur.map((p) => {
        if (p.id !== playlistId) return p;
        const exists = p.trackIds.includes(itemId);
        return {
          ...p,
          trackIds: exists ? p.trackIds.filter((id) => id !== itemId) : [...p.trackIds, itemId],
        };
      })
    );
  };

  const deleteLibraryItem = (itemId: string) => {
    setItems((cur) => cur.filter((i) => i.id !== itemId));
    setPlaylists((cur) => cur.map((p) => ({ ...p, trackIds: p.trackIds.filter((id) => id !== itemId) })));
    if (currentTrack?.id === itemId) {
      setCurrentTrack(null);
      setIsPlaying(false);
    }
    setOrganizeItemId(null);
    showToast('Removed from Library');
  };

  const handleCreateSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = createName.trim();
    if (!trimmed) return;
    if (createModal === 'folder') {
      const id = `fld_${Date.now()}`;
      setFolders((cur) => [...cur, { id, name: trimmed, parentId: activeFolderId, manualOrder: [] }]);
      showToast(`Created folder “${trimmed}”`);
    } else if (createModal === 'playlist') {
      const id = `pl_${Date.now()}`;
      setPlaylists((cur) => [...cur, { id, name: trimmed, trackIds: [] }]);
      showToast(`Created playlist “${trimmed}”`);
    }
    setCreateName('');
    setCreateModal(null);
  };

  const organizedItem = useMemo(
    () => items.find((i) => i.id === organizeItemId) || null,
    [items, organizeItemId]
  );

  // Palette helpers (luxury monochrome obsidian)
  const bg = phoneDark ? 'bg-[#09090B]' : 'bg-[#FAFAFB]';
  const surface = phoneDark ? 'bg-[#121215]' : 'bg-white';
  const elevated = phoneDark ? 'bg-[#18181C]' : 'bg-[#F2F2F5]';
  const hairline = phoneDark ? 'border-white/[0.06]' : 'border-black/[0.06]';
  const ink = phoneDark ? 'text-[#F5F5F7]' : 'text-[#09090B]';
  const inkMuted = phoneDark ? 'text-[#8E8E93]' : 'text-[#63636A]';
  const inkSubtle = phoneDark ? 'text-[#58585E]' : 'text-[#9898A0]';
  const primaryBtn = phoneDark
    ? 'bg-[#F5F5F7] text-[#09090B] hover:bg-white'
    : 'bg-[#09090B] text-[#FAFAFB] hover:bg-[#1E1E24]';

  const currentFolderName = targetFolderId
    ? folders.find((f) => f.id === targetFolderId)?.name || 'Root'
    : 'Downloads/TeleTube';
  const currentPlaylistName = targetPlaylistId
    ? playlists.find((p) => p.id === targetPlaylistId)?.name || 'None'
    : 'None';
  const currentPresetLabel =
    OUTPUT_PRESETS.find((p) => p.id === defaultPresetId)?.label || 'MP3 320';

  return (
    <div className="flex flex-col items-center gap-5">
      {/* Subtle controls strip outside device */}
      <div className="flex items-center gap-4 text-xs">
        <button
          type="button"
          onClick={() => setPhoneDark((d) => !d)}
          className="text-[#8E8E93] hover:text-[#09090B] dark:hover:text-[#F5F5F7] transition-colors cursor-pointer"
        >
          {phoneDark ? 'Obsidian dark' : 'Alabaster light'}
        </button>
        <span className="h-3 w-px bg-black/15 dark:bg-white/15" />
        <button
          type="button"
          onClick={handleSignOut}
          className="text-[#8E8E93] hover:text-[#09090B] dark:hover:text-[#F5F5F7] transition-colors cursor-pointer"
        >
          {authenticated ? 'Lock to OTP gate' : 'OTP gate active'}
        </button>
      </div>

      {/* Sleek Machined Phone Frame */}
      <div
        className={`relative w-[364px] max-w-full h-[760px] rounded-[46px] p-[10px] transition-colors ${
          phoneDark
            ? 'bg-[#141417] shadow-[0_32px_80px_-20px_rgba(0,0,0,0.85),0_0_0_1px_rgba(255,255,255,0.09)]'
            : 'bg-[#E9E9ED] shadow-[0_32px_70px_-20px_rgba(0,0,0,0.22),0_0_0_1px_rgba(0,0,0,0.08)]'
        }`}
      >
        <div
          className={`relative flex h-full w-full flex-col overflow-hidden rounded-[37px] ${bg} ${ink} select-none`}
        >
          {/* Minimal Status Bar */}
          <div className="relative z-20 flex h-9 shrink-0 items-center justify-between px-6 pt-1 text-[11px] font-semibold tracking-tight tabular-nums">
            <span>9:41</span>
            <div className={`h-[18px] w-[72px] rounded-full ${phoneDark ? 'bg-black' : 'bg-[#09090B]'}`} />
            <span className="flex items-center gap-1.5 text-[10px]">
              <span>5G</span>
              <span className={`inline-block h-2.5 w-4 rounded-[3px] border ${phoneDark ? 'border-white/50' : 'border-black/40'} p-[1.5px]`}>
                <span className={`block h-full w-3/4 rounded-[1px] ${phoneDark ? 'bg-[#F5F5F7]' : 'bg-[#09090B]'}`} />
              </span>
            </span>
          </div>

          {/* ─────────────────────────────────────────────────────────────────
              COMPULSORY FROSTED TELEGRAM OTP LOGIN GATE
          ───────────────────────────────────────────────────────────────── */}
          {!authenticated ? (
            <div className="relative flex flex-1 flex-col items-center justify-center px-6 pb-8">
              {/* Atmospheric ambient radial light */}
              <div
                aria-hidden="true"
                className="pointer-events-none absolute inset-0"
                style={{
                  background: phoneDark
                    ? 'radial-gradient(circle at 50% 22%, rgba(255,255,255,0.085) 0%, rgba(125,211,252,0.04) 32%, transparent 64%)'
                    : 'radial-gradient(circle at 50% 22%, rgba(9,9,11,0.06) 0%, transparent 60%)',
                }}
              />

              <div className="relative z-10 flex w-full flex-col items-center">
                <div className="mb-4 h-[76px] w-[76px] overflow-hidden rounded-[21px] border border-white/[0.12] bg-[#09090B] shadow-[0_20px_44px_-12px_rgba(0,0,0,0.75)]">
                  <img
                    src={HYBRID_ICON_PREVIEW}
                    alt="TeleTube hybrid play and paper-plane logo"
                    referrerPolicy="no-referrer"
                    className="h-full w-full scale-[1.52] object-cover"
                  />
                </div>
                <h1 className="font-display text-[26px] font-bold tracking-[-0.03em]">
                  TeleTube
                </h1>
                <p className={`mt-1 text-[13px] ${inkMuted}`}>
                  Private media studio &amp; Telegram cloud
                </p>

                {/* Frosted glass OTP card */}
                <div
                  className={`mt-8 w-full rounded-[26px] border p-5 backdrop-blur-2xl ${
                    phoneDark
                      ? 'border-white/[0.08] bg-white/[0.045]'
                      : 'border-black/[0.07] bg-white/80 shadow-[0_16px_40px_-18px_rgba(0,0,0,0.12)]'
                  }`}
                >
                  {authStep === 'phone' && (
                    <form onSubmit={handleSendOtp} className="space-y-4">
                      <div>
                        <h2 className="font-display text-[15px] font-semibold">Sign in with Telegram</h2>
                        <p className={`mt-1 text-[12px] leading-relaxed ${inkMuted}`}>
                          Verify your account with a one-time code to unlock search and Saved Messages.
                        </p>
                      </div>

                      <div className="space-y-1.5">
                        <label className={`text-[11px] font-medium ${inkMuted}`}>Phone number</label>
                        <input
                          type="tel"
                          value={phoneInput}
                          onChange={(e) => {
                            setPhoneInput(e.target.value);
                            setAuthError(null);
                          }}
                          placeholder="+1 555 019 4820"
                          className={`w-full rounded-[14px] border px-3.5 py-3 text-[14px] font-medium tabular-nums outline-none transition-colors ${hairline} ${
                            phoneDark
                              ? 'bg-black/35 text-[#F5F5F7] placeholder:text-white/25 focus:border-white/30'
                              : 'bg-[#FAFAFB] text-[#09090B] placeholder:text-black/30 focus:border-black/30'
                          }`}
                        />
                      </div>

                      {authError && <p className="text-[11px] text-[#E11D48]">{authError}</p>}

                      <button
                        type="submit"
                        disabled={authBusy}
                        className={`w-full rounded-[14px] py-3 text-[13px] font-semibold transition-all cursor-pointer disabled:opacity-60 ${primaryBtn}`}
                      >
                        {authBusy ? 'Sending code…' : 'Continue'}
                      </button>
                    </form>
                  )}

                  {authStep === 'otp' && (
                    <div className="space-y-4">
                      <button
                        type="button"
                        onClick={() => {
                          setAuthStep('phone');
                          setAuthError(null);
                        }}
                        className={`inline-flex items-center gap-1 text-[12px] cursor-pointer transition-colors ${
                          phoneDark ? 'text-[#8E8E93] hover:text-[#F5F5F7]' : 'text-[#63636A] hover:text-[#09090B]'
                        }`}
                      >
                        <ArrowLeft className="h-3.5 w-3.5" />
                        Change number
                      </button>

                      <div>
                        <h2 className="font-display text-[15px] font-semibold">Enter verification code</h2>
                        <p className={`mt-1 text-[12px] tabular-nums ${inkMuted}`}>
                          Sent to {phoneInput}
                        </p>
                      </div>

                      <div className="grid grid-cols-5 gap-2">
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
                            onChange={(e) => handleOtpInput(i, e.target.value)}
                            onKeyDown={(e) => handleOtpKeyDown(i, e)}
                            className={`h-12 w-full rounded-[13px] border text-center text-[18px] font-semibold tabular-nums outline-none transition-colors ${hairline} ${
                              phoneDark
                                ? 'bg-black/40 text-[#F5F5F7] focus:border-white/45'
                                : 'bg-[#FAFAFB] text-[#09090B] focus:border-black/40'
                            }`}
                          />
                        ))}
                      </div>

                      {authError && <p className="text-[11px] text-[#E11D48]">{authError}</p>}

                      <button
                        type="button"
                        onClick={() => handleVerifyOtp()}
                        disabled={authBusy}
                        className={`w-full rounded-[14px] py-3 text-[13px] font-semibold transition-all cursor-pointer disabled:opacity-60 ${primaryBtn}`}
                      >
                        {authBusy ? 'Verifying…' : 'Verify & Unlock'}
                      </button>
                    </div>
                  )}

                  {authStep === 'password' && (
                    <form
                      onSubmit={(e) => {
                        e.preventDefault();
                        setAuthenticated(true);
                        setTab('search');
                      }}
                      className="space-y-4"
                    >
                      <div>
                        <h2 className="font-display text-[15px] font-semibold">Two-step password</h2>
                        <p className={`mt-1 text-[12px] ${inkMuted}`}>
                          Your Telegram account uses a cloud password.
                        </p>
                      </div>
                      <input
                        type="password"
                        value={twoFaPassword}
                        onChange={(e) => setTwoFaPassword(e.target.value)}
                        placeholder="Cloud password"
                        className={`w-full rounded-[14px] border px-3.5 py-3 text-[14px] outline-none ${hairline} ${
                          phoneDark ? 'bg-black/40 text-[#F5F5F7]' : 'bg-[#FAFAFB] text-[#09090B]'
                        }`}
                      />
                      <button
                        type="submit"
                        className={`w-full rounded-[14px] py-3 text-[13px] font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Unlock TeleTube
                      </button>
                    </form>
                  )}
                </div>

                {/* Discreet preview sign-in helper */}
                <button
                  type="button"
                  onClick={handleDemoHelper}
                  className={`mt-5 text-[11.5px] underline underline-offset-4 decoration-current/30 transition-colors cursor-pointer ${
                    phoneDark ? 'text-[#58585E] hover:text-[#8E8E93]' : 'text-[#9898A0] hover:text-[#63636A]'
                  }`}
                >
                  {authStep === 'phone'
                    ? 'Preview mode: continue with demo code 12345'
                    : authStep === 'otp'
                      ? 'Preview mode: tap to fill code 12345'
                      : 'Preview mode: skip password'}
                </button>
              </div>
            </div>
          ) : (
            /* ─────────────────────────────────────────────────────────────────
                GATED 4-TAB APP EXPERIENCE
            ───────────────────────────────────────────────────────────────── */
            <>
              {/* Slim Top Header */}
              <div className="flex h-12 shrink-0 items-center justify-between px-5">
                <span className="inline-flex items-center gap-2 font-display text-[17px] font-bold tracking-[-0.025em]">
                  {tab === 'search' && <TeleTubeLogo size={22} variant="obsidian" />}
                  {tab === 'search'
                    ? 'TeleTube'
                    : tab === 'library'
                      ? 'Library'
                      : tab === 'player'
                        ? 'Now Playing'
                        : 'Settings'}
                </span>

                <button
                  type="button"
                  onClick={() => setShowQueueSheet(true)}
                  aria-label="Open downloads queue"
                  className={`relative inline-flex h-8 items-center gap-1.5 rounded-full border px-2.5 text-[11px] font-medium tabular-nums transition-colors cursor-pointer ${hairline} ${surface} ${
                    phoneDark ? 'text-[#8E8E93] hover:text-[#F5F5F7]' : 'text-[#63636A] hover:text-[#09090B]'
                  }`}
                >
                  <Download className="h-3.5 w-3.5" />
                  {activeJobsCount > 0 ? (
                    <span className={ink}>{activeJobsCount}</span>
                  ) : jobs.length > 0 ? (
                    <span>{jobs.length}</span>
                  ) : null}
                </button>
              </div>

              {/* Active Tab Content */}
              <div className="studio-scroll flex-1 overflow-y-auto px-5 pb-28">
                {/* ─── SEARCH TAB (UNIFIED OMNIBOX, ZERO TABS) ─── */}
                {tab === 'search' && (
                  <div className="space-y-6 pt-1">
                    {/* Single sleek auto-detect omnibox */}
                    <div className="space-y-2.5">
                      <form
                        onSubmit={(e) => {
                          e.preventDefault();
                          handleOmniboxSubmit();
                        }}
                        className={`flex items-center gap-2.5 rounded-[18px] border px-3.5 py-2.5 transition-colors ${hairline} ${surface} ${
                          phoneDark ? 'focus-within:border-white/25' : 'focus-within:border-black/25'
                        }`}
                      >
                        <Search className={`h-4 w-4 shrink-0 ${inkMuted}`} />
                        <input
                          type="text"
                          value={omniboxQuery}
                          onChange={(e) => setOmniboxQuery(e.target.value)}
                          placeholder="Search a song, video, or paste a link"
                          className={`min-w-0 flex-1 bg-transparent text-[13.5px] outline-none ${
                            phoneDark ? 'placeholder:text-[#58585E]' : 'placeholder:text-[#9898A0]'
                          }`}
                        />
                        {omniboxQuery ? (
                          <button
                            type="button"
                            onClick={() => {
                              setOmniboxQuery('');
                              setDebouncedQuery('');
                            }}
                            aria-label="Clear search"
                            className={`p-0.5 ${inkMuted} cursor-pointer`}
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        ) : null}
                      </form>

                      {/* Quiet text sample hints */}
                      {!omniboxQuery && (
                        <div className={`flex items-center gap-3 px-1 text-[11px] ${inkSubtle}`}>
                          <span>Try:</span>
                          <button
                            type="button"
                            onClick={() => setOmniboxQuery('Analog drift')}
                            className="underline underline-offset-4 decoration-current/25 hover:opacity-80 cursor-pointer"
                          >
                            Analog drift
                          </button>
                          <button
                            type="button"
                            onClick={() => handleOmniboxSubmit('https://youtube.com/playlist?list=tokyo_dusk')}
                            className="underline underline-offset-4 decoration-current/25 hover:opacity-80 cursor-pointer"
                          >
                            Sample playlist
                          </button>
                        </div>
                      )}

                      {/* Direct URL auto-detect prompt */}
                      {isQueryUrl && (
                        <button
                          type="button"
                          onClick={() => handleOmniboxSubmit()}
                          className={`flex w-full items-center justify-between rounded-[16px] px-4 py-3 text-[13px] font-semibold cursor-pointer ${primaryBtn}`}
                        >
                          <span>Preview &amp; choose format</span>
                          <ChevronRight className="h-4 w-4" />
                        </button>
                      )}
                    </div>

                    {/* GROUP 1: SAVED */}
                    {groupedResults.saved.length > 0 && (
                      <section className="space-y-2">
                        <div className="flex items-baseline justify-between px-0.5">
                          <h3 className={`text-[11px] font-semibold uppercase tracking-[0.08em] ${inkSubtle}`}>
                            Saved
                          </h3>
                          <span className={`text-[11px] tabular-nums ${inkSubtle}`}>
                            {groupedResults.saved.length}
                          </span>
                        </div>
                        <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                          {groupedResults.saved.map((item) => (
                            <button
                              key={item.id}
                              type="button"
                              onClick={() => playLibraryItem(item, items)}
                              className="flex w-full items-center gap-3 px-3 py-2.5 text-left transition-colors hover:bg-white/[0.03] cursor-pointer"
                            >
                              <img
                                src={item.thumbnail || STUDIO_THUMB}
                                alt=""
                                className="h-10 w-10 shrink-0 rounded-[10px] object-cover"
                              />
                              <div className="min-w-0 flex-1">
                                <p className="truncate text-[13px] font-medium">
                                  {item.name.replace(/\.(mp3|m4a|mp4)$/i, '')}
                                </p>
                                <p className={`text-[11px] tabular-nums ${inkMuted}`}>
                                  {item.extension.toUpperCase()} · {formatDuration(item.durationSeconds)}
                                  {item.inSavedMessages ? ' · Cloud' : ''}
                                </p>
                              </div>
                              <Play className={`h-3.5 w-3.5 shrink-0 ${inkMuted}`} />
                            </button>
                          ))}
                        </div>
                      </section>
                    )}

                    {/* GROUP 2: TELEGRAM */}
                    {groupedResults.telegram.length > 0 && (
                      <section className="space-y-2">
                        <div className="flex items-baseline justify-between px-0.5">
                          <h3 className={`text-[11px] font-semibold uppercase tracking-[0.08em] ${inkSubtle}`}>
                            Telegram
                          </h3>
                          <span className={`text-[11px] tabular-nums ${inkSubtle}`}>
                            {groupedResults.telegram.length}
                          </span>
                        </div>
                        <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                          {groupedResults.telegram.map((tg) => {
                            const checked = selectedTelegramIds.has(tg.id);
                            return (
                              <div key={tg.id} className="flex items-center gap-2.5 px-3 py-2.5">
                                <button
                                  type="button"
                                  aria-label={`Select ${tg.title}`}
                                  onClick={() =>
                                    setSelectedTelegramIds((prev) => {
                                      const next = new Set(prev);
                                      if (next.has(tg.id)) next.delete(tg.id);
                                      else next.add(tg.id);
                                      return next;
                                    })
                                  }
                                  className="cursor-pointer"
                                >
                                  <MinimalRadioDot checked={checked} dark={phoneDark} />
                                </button>
                                <button
                                  type="button"
                                  onClick={() =>
                                    playOnlinePreview({
                                      id: tg.id,
                                      title: tg.title,
                                      extension: tg.extension,
                                      durationSeconds: tg.durationSeconds,
                                      thumbnail: tg.thumbnail,
                                      sourceLabel: 'Telegram',
                                    })
                                  }
                                  className="min-w-0 flex-1 text-left cursor-pointer"
                                >
                                  <p className="truncate text-[13px] font-medium">{tg.title}</p>
                                  <p className={`flex items-center gap-1.5 text-[11px] tabular-nums ${inkMuted}`}>
                                    {tg.isSavedMessages && <Cloud className="h-3 w-3 text-[#7DD3FC]" />}
                                    <span className="truncate">{tg.chatTitle}</span>
                                    <span>·</span>
                                    <span>{tg.extension.toUpperCase()}</span>
                                    <span>·</span>
                                    <span>{formatFileSize(tg.sizeBytes)}</span>
                                  </p>
                                </button>
                                <button
                                  type="button"
                                  aria-label={`Download ${tg.title}`}
                                  onClick={() => enqueueTelegramItems([tg])}
                                  className={`inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full transition-colors ${elevated} ${
                                    phoneDark ? 'text-[#8E8E93] hover:text-[#F5F5F7]' : 'text-[#63636A] hover:text-[#09090B]'
                                  } cursor-pointer`}
                                >
                                  <Download className="h-3.5 w-3.5" />
                                </button>
                              </div>
                            );
                          })}
                        </div>

                        {selectedTelegramIds.size > 0 && (
                          <button
                            type="button"
                            onClick={() =>
                              enqueueTelegramItems(
                                groupedResults.telegram.filter((t) => selectedTelegramIds.has(t.id))
                              )
                            }
                            className={`w-full rounded-[14px] py-2.5 text-[12.5px] font-semibold cursor-pointer ${primaryBtn}`}
                          >
                            Download {selectedTelegramIds.size} selected
                          </button>
                        )}
                      </section>
                    )}

                    {/* GROUP 3: WEB (YOUTUBE) */}
                    <section className="space-y-2">
                      <div className="flex items-baseline justify-between px-0.5">
                        <h3 className={`text-[11px] font-semibold uppercase tracking-[0.08em] ${inkSubtle}`}>
                          Web
                        </h3>
                        <span className={`text-[11px] tabular-nums ${inkSubtle}`}>
                          {groupedResults.web.length}
                        </span>
                      </div>
                      <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                        {groupedResults.web.map((res) => (
                          <button
                            key={res.id}
                            type="button"
                            onClick={() => openPreviewSheet(res)}
                            className="flex w-full items-center gap-3 px-3 py-2.5 text-left transition-colors hover:bg-white/[0.03] cursor-pointer"
                          >
                            <img
                              src={res.thumbnail}
                              alt=""
                              className="h-11 w-[62px] shrink-0 rounded-[9px] object-cover"
                            />
                            <div className="min-w-0 flex-1">
                              <p className="truncate text-[13px] font-medium">{res.title}</p>
                              <p className={`text-[11px] tabular-nums ${inkMuted}`}>
                                {res.channel} · {formatDuration(res.durationSeconds)}
                              </p>
                            </div>
                            <ChevronRight className={`h-4 w-4 shrink-0 ${inkSubtle}`} />
                          </button>
                        ))}
                      </div>
                    </section>
                  </div>
                )}

                {/* ─── LIBRARY TAB ─── */}
                {tab === 'library' && (
                  <div className="space-y-4 pt-1">
                    {/* Quiet underline switch + Create button */}
                    <div className={`flex items-center justify-between border-b ${hairline} pb-2`}>
                      <div className="flex items-center gap-5">
                        {(['FOLDERS', 'PLAYLISTS'] as LibraryViewMode[]).map((m) => (
                          <button
                            key={m}
                            type="button"
                            onClick={() => {
                              setLibraryMode(m);
                              setActivePlaylistId(null);
                            }}
                            className={`relative pb-2 -mb-[9px] text-[13px] font-semibold transition-colors cursor-pointer ${
                              libraryMode === m ? ink : inkMuted
                            }`}
                          >
                            {m === 'FOLDERS' ? 'Folders' : 'Playlists'}
                            {libraryMode === m && (
                              <span
                                className={`absolute inset-x-0 bottom-0 h-[1.5px] ${
                                  phoneDark ? 'bg-[#F5F5F7]' : 'bg-[#09090B]'
                                }`}
                              />
                            )}
                          </button>
                        ))}
                      </div>
                      <button
                        type="button"
                        onClick={() => {
                          setCreateName('');
                          setCreateModal(libraryMode === 'FOLDERS' ? 'folder' : 'playlist');
                        }}
                        aria-label={libraryMode === 'FOLDERS' ? 'New folder' : 'New playlist'}
                        className={`inline-flex h-8 w-8 items-center justify-center rounded-full ${elevated} ${ink} cursor-pointer`}
                      >
                        <Plus className="h-4 w-4" />
                      </button>
                    </div>

                    {libraryMode === 'FOLDERS' && (
                      <div className="space-y-3">
                        {/* Breadcrumbs */}
                        <div className={`flex flex-wrap items-center gap-1 text-[11.5px] ${inkMuted}`}>
                          <button
                            type="button"
                            onClick={() => setActiveFolderId(null)}
                            className={`cursor-pointer ${!activeFolderId ? `${ink} font-semibold` : ''}`}
                          >
                            TeleTube
                          </button>
                          {folderBreadcrumbs.map((b) => (
                            <React.Fragment key={b.id}>
                              <ChevronRight className="h-3 w-3 opacity-50" />
                              <button
                                type="button"
                                onClick={() => setActiveFolderId(b.id)}
                                className={`cursor-pointer ${
                                  activeFolderId === b.id ? `${ink} font-semibold` : ''
                                }`}
                              >
                                {b.name}
                              </button>
                            </React.Fragment>
                          ))}
                        </div>

                        {/* Nested subfolders */}
                        {childFolders.length > 0 && (
                          <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                            {childFolders.map((folder) => {
                              const count = items.filter((i) => i.folderId === folder.id).length;
                              return (
                                <button
                                  key={folder.id}
                                  type="button"
                                  onClick={() => setActiveFolderId(folder.id)}
                                  className="flex w-full items-center gap-3 px-3.5 py-3 text-left hover:bg-white/[0.03] cursor-pointer"
                                >
                                  <Folder className={`h-4 w-4 shrink-0 ${inkMuted}`} />
                                  <span className="min-w-0 flex-1 truncate text-[13.5px] font-medium">
                                    {folder.name}
                                  </span>
                                  <span className={`text-[11px] tabular-nums ${inkSubtle}`}>{count}</span>
                                  <ChevronRight className={`h-3.5 w-3.5 ${inkSubtle}`} />
                                </button>
                              );
                            })}
                          </div>
                        )}

                        {/* Draggable file rows */}
                        <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                          {visibleFolderItems.length === 0 ? (
                            <p className={`px-4 py-6 text-center text-[12px] ${inkMuted}`}>
                              Empty folder
                            </p>
                          ) : (
                            visibleFolderItems.map((item) => (
                              <div
                                key={item.id}
                                draggable
                                onDragStart={() => setDraggedId(item.id)}
                                onDragOver={(e) => e.preventDefault()}
                                onDrop={() => {
                                  if (draggedId) handleLibraryReorder(draggedId, item.id);
                                  setDraggedId(null);
                                }}
                                className="flex items-center gap-2.5 px-2.5 py-2.5"
                              >
                                <GripVertical className={`h-3.5 w-3.5 shrink-0 cursor-grab ${inkSubtle}`} />
                                <button
                                  type="button"
                                  onClick={() => playLibraryItem(item, visibleFolderItems)}
                                  className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                                >
                                  <img
                                    src={item.thumbnail || STUDIO_THUMB}
                                    alt=""
                                    className="h-10 w-10 shrink-0 rounded-[9px] object-cover"
                                  />
                                  <div className="min-w-0 flex-1">
                                    <p className="truncate text-[13px] font-medium">
                                      {item.name.replace(/\.(mp3|m4a|mp4)$/i, '')}
                                    </p>
                                    <p className={`flex items-center gap-1.5 text-[11px] tabular-nums ${inkMuted}`}>
                                      {item.inSavedMessages && <Cloud className="h-3 w-3 text-[#7DD3FC]" />}
                                      <span>{item.extension.toUpperCase()}</span>
                                      <span>·</span>
                                      <span>
                                        {item.isCloudOnly ? 'Cloud only' : formatFileSize(item.sizeBytes)}
                                      </span>
                                    </p>
                                  </div>
                                </button>
                                <button
                                  type="button"
                                  aria-label="Organize file"
                                  onClick={() => setOrganizeItemId(item.id)}
                                  className={`p-1.5 transition-colors cursor-pointer ${
                                    phoneDark ? 'text-[#8E8E93] hover:text-[#F5F5F7]' : 'text-[#63636A] hover:text-[#09090B]'
                                  }`}
                                >
                                  <MoreHorizontal className="h-4 w-4" />
                                </button>
                              </div>
                            ))
                          )}
                        </div>
                      </div>
                    )}

                    {libraryMode === 'PLAYLISTS' && !activePlaylist && (
                      <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                        {playlists.map((pl) => (
                          <button
                            key={pl.id}
                            type="button"
                            onClick={() => setActivePlaylistId(pl.id)}
                            className="flex w-full items-center gap-3 px-3.5 py-3.5 text-left hover:bg-white/[0.03] cursor-pointer"
                          >
                            <ListMusic className={`h-4 w-4 shrink-0 ${inkMuted}`} />
                            <span className="min-w-0 flex-1 truncate text-[13.5px] font-medium">
                              {pl.name}
                            </span>
                            <span className={`text-[11px] tabular-nums ${inkSubtle}`}>
                              {pl.trackIds.length} tracks
                            </span>
                            <ChevronRight className={`h-3.5 w-3.5 ${inkSubtle}`} />
                          </button>
                        ))}
                      </div>
                    )}

                    {libraryMode === 'PLAYLISTS' && activePlaylist && (
                      <div className="space-y-3">
                        <div className="flex items-center justify-between">
                          <button
                            type="button"
                            onClick={() => setActivePlaylistId(null)}
                            className={`inline-flex items-center gap-1 text-[12px] ${inkMuted} cursor-pointer`}
                          >
                            <ArrowLeft className="h-3.5 w-3.5" />
                            All playlists
                          </button>
                          {visiblePlaylistItems.length > 0 && (
                            <button
                              type="button"
                              onClick={() => playLibraryItem(visiblePlaylistItems[0], visiblePlaylistItems)}
                              className={`rounded-full px-3 py-1 text-[11px] font-semibold cursor-pointer ${primaryBtn}`}
                            >
                              Play all
                            </button>
                          )}
                        </div>
                        <h3 className="font-display text-[17px] font-bold">{activePlaylist.name}</h3>

                        <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                          {visiblePlaylistItems.length === 0 ? (
                            <p className={`px-4 py-6 text-center text-[12px] ${inkMuted}`}>
                              No tracks yet — add from Folders or Search.
                            </p>
                          ) : (
                            visiblePlaylistItems.map((item) => (
                              <div
                                key={item.id}
                                draggable
                                onDragStart={() => setDraggedId(item.id)}
                                onDragOver={(e) => e.preventDefault()}
                                onDrop={() => {
                                  if (draggedId) handleLibraryReorder(draggedId, item.id);
                                  setDraggedId(null);
                                }}
                                className="flex items-center gap-2.5 px-2.5 py-2.5"
                              >
                                <GripVertical className={`h-3.5 w-3.5 shrink-0 cursor-grab ${inkSubtle}`} />
                                <button
                                  type="button"
                                  onClick={() => playLibraryItem(item, visiblePlaylistItems)}
                                  className="min-w-0 flex-1 text-left cursor-pointer"
                                >
                                  <p className="truncate text-[13px] font-medium">
                                    {item.name.replace(/\.(mp3|m4a|mp4)$/i, '')}
                                  </p>
                                  <p className={`text-[11px] tabular-nums ${inkMuted}`}>
                                    {formatDuration(item.durationSeconds)} · {item.extension.toUpperCase()}
                                  </p>
                                </button>
                                <button
                                  type="button"
                                  onClick={() => setOrganizeItemId(item.id)}
                                  className={`p-1.5 ${inkMuted} cursor-pointer`}
                                >
                                  <MoreHorizontal className="h-4 w-4" />
                                </button>
                              </div>
                            ))
                          )}
                        </div>
                      </div>
                    )}
                  </div>
                )}

                {/* ─── PLAYER TAB (ATMOSPHERIC STAGE) ─── */}
                {tab === 'player' && (
                  <div className="relative space-y-6 pt-2">
                    {currentTrack ? (
                      <>
                        {/* Blurred artwork ambient backdrop */}
                        <div className="relative overflow-hidden rounded-[26px] pt-6 pb-5 px-4 flex flex-col items-center">
                          <img
                            src={currentTrack.thumbnail || STUDIO_THUMB}
                            alt=""
                            aria-hidden="true"
                            className="pointer-events-none absolute inset-0 h-full w-full scale-125 object-cover blur-3xl opacity-35"
                          />
                          <div className="relative z-10 w-[196px] h-[196px] overflow-hidden rounded-[22px] shadow-[0_24px_50px_-14px_rgba(0,0,0,0.65)]">
                            <img
                              src={currentTrack.thumbnail || STUDIO_THUMB}
                              alt={currentTrack.name}
                              className="h-full w-full object-cover"
                            />
                          </div>

                          <div className="relative z-10 mt-5 text-center w-full">
                            <h2 className="truncate font-display text-[17px] font-bold tracking-[-0.02em]">
                              {currentTrack.name.replace(/\.(mp3|m4a|mp4)$/i, '')}
                            </h2>
                            <p className={`mt-1 text-[11.5px] ${inkMuted}`}>
                              {currentTrack.isOnlinePreview
                                ? `Online preview · ${currentTrack.sourceLabel || 'Stream'}`
                                : currentTrack.isCloudOnly
                                  ? 'Streaming from Telegram'
                                  : currentTrack.inSavedMessages
                                    ? 'Local · Synced to Telegram'
                                    : `${currentTrack.extension.toUpperCase()} · TeleTube`}
                            </p>
                          </div>
                        </div>

                        {/* Scrubber */}
                        <div className="space-y-1.5 px-1">
                          <div
                            onClick={(e) => {
                              const rect = e.currentTarget.getBoundingClientRect();
                              const ratio = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
                              setPositionSec(Math.round(ratio * currentTrack.durationSeconds));
                            }}
                            className={`relative h-[3px] w-full rounded-full cursor-pointer ${
                              phoneDark ? 'bg-white/15' : 'bg-black/12'
                            }`}
                          >
                            <div
                              className={`absolute inset-y-0 left-0 rounded-full ${
                                phoneDark ? 'bg-[#F5F5F7]' : 'bg-[#09090B]'
                              }`}
                              style={{
                                width: `${Math.min(
                                  100,
                                  (positionSec / Math.max(1, currentTrack.durationSeconds)) * 100
                                )}%`,
                              }}
                            />
                          </div>
                          <div className={`flex justify-between text-[10.5px] tabular-nums ${inkMuted}`}>
                            <span>{formatDuration(positionSec)}</span>
                            <span>{formatDuration(currentTrack.durationSeconds)}</span>
                          </div>
                        </div>

                        {/* Transport */}
                        <div className="flex items-center justify-between px-3">
                          <button
                            type="button"
                            onClick={() => setShuffleOn((v) => !v)}
                            aria-label="Shuffle"
                            className={`p-2 cursor-pointer ${shuffleOn ? ink : inkSubtle}`}
                          >
                            <Shuffle className="h-4 w-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              if (positionSec > 4) {
                                setPositionSec(0);
                                return;
                              }
                              const idx = playQueue.findIndex((q) => q.id === currentTrack.id);
                              if (playQueue.length > 0) {
                                setCurrentTrack(playQueue[(idx - 1 + playQueue.length) % playQueue.length]);
                                setPositionSec(0);
                              }
                            }}
                            aria-label="Previous"
                            className={`p-2 ${ink} cursor-pointer`}
                          >
                            <SkipBack className="h-5 w-5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => setIsPlaying((p) => !p)}
                            aria-label={isPlaying ? 'Pause' : 'Play'}
                            className={`flex h-14 w-14 items-center justify-center rounded-full shadow-lg cursor-pointer ${primaryBtn}`}
                          >
                            {isPlaying ? (
                              <Pause className="h-6 w-6 fill-current" />
                            ) : (
                              <Play className="h-6 w-6 fill-current ml-0.5" />
                            )}
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              const idx = playQueue.findIndex((q) => q.id === currentTrack.id);
                              if (playQueue.length > 0) {
                                setCurrentTrack(playQueue[(idx + 1) % playQueue.length]);
                                setPositionSec(0);
                              }
                            }}
                            aria-label="Next"
                            className={`p-2 ${ink} cursor-pointer`}
                          >
                            <SkipForward className="h-5 w-5" />
                          </button>
                          <button
                            type="button"
                            onClick={() =>
                              setRepeatMode((m) => (m === 'OFF' ? 'ALL' : m === 'ALL' ? 'ONE' : 'OFF'))
                            }
                            aria-label="Repeat"
                            className={`relative p-2 cursor-pointer ${repeatMode !== 'OFF' ? ink : inkSubtle}`}
                          >
                            <Repeat className="h-4 w-4" />
                            {repeatMode === 'ONE' && (
                              <span className="absolute right-0.5 top-0.5 text-[8px] font-bold">1</span>
                            )}
                          </button>
                        </div>

                        {/* Speed selector */}
                        <div className="flex items-center justify-center gap-4 text-[11.5px] tabular-nums">
                          {PLAYBACK_SPEEDS.map((spd) => (
                            <button
                              key={spd}
                              type="button"
                              onClick={() => setPlaybackSpeed(spd)}
                              className={`cursor-pointer transition-colors ${
                                playbackSpeed === spd ? `${ink} font-semibold` : inkSubtle
                              }`}
                            >
                              {spd}×
                            </button>
                          ))}
                        </div>

                        {/* Up Next Queue */}
                        <section className="space-y-2 pt-1">
                          <h3 className={`text-[11px] font-semibold uppercase tracking-[0.08em] ${inkSubtle}`}>
                            Up Next
                          </h3>
                          <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                            {playQueue.map((q) => {
                              const active = q.id === currentTrack.id;
                              return (
                                <div
                                  key={q.id}
                                  draggable
                                  onDragStart={() => setDraggedQueueId(q.id)}
                                  onDragOver={(e) => e.preventDefault()}
                                  onDrop={() => {
                                    if (draggedQueueId) {
                                      setPlayQueue((cur) => {
                                        const ids = reorderIds(cur.map((x) => x.id), draggedQueueId, q.id);
                                        return ids
                                          .map((id) => cur.find((x) => x.id === id))
                                          .filter(Boolean) as LibraryFileItem[];
                                      });
                                    }
                                    setDraggedQueueId(null);
                                  }}
                                  className="flex items-center gap-2.5 px-3 py-2"
                                >
                                  <GripVertical className={`h-3.5 w-3.5 shrink-0 cursor-grab ${inkSubtle}`} />
                                  <button
                                    type="button"
                                    onClick={() => {
                                      setCurrentTrack(q);
                                      setPositionSec(0);
                                      setIsPlaying(true);
                                    }}
                                    className="min-w-0 flex-1 text-left cursor-pointer"
                                  >
                                    <p className={`truncate text-[12.5px] ${active ? 'font-semibold' : 'font-normal'}`}>
                                      {q.name.replace(/\.(mp3|m4a|mp4)$/i, '')}
                                    </p>
                                  </button>
                                  <span className={`text-[11px] tabular-nums ${inkSubtle}`}>
                                    {formatDuration(q.durationSeconds)}
                                  </span>
                                </div>
                              );
                            })}
                          </div>
                        </section>
                      </>
                    ) : (
                      <div className="py-24 text-center space-y-2">
                        <Disc3 className={`mx-auto h-10 w-10 ${inkSubtle}`} />
                        <p className={`text-[13px] ${inkMuted}`}>Select a track to start listening</p>
                      </div>
                    )}
                  </div>
                )}

                {/* ─── SETTINGS TAB ─── */}
                {tab === 'settings' && (
                  <div className="space-y-6 pt-1 text-[13px]">
                    {/* Account */}
                    <section className="space-y-2">
                      <h3 className={`px-1 text-[11px] font-semibold uppercase tracking-[0.08em] ${inkSubtle}`}>
                        Account
                      </h3>
                      <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                        <div className="flex items-center justify-between px-4 py-3">
                          <div>
                            <p className="font-medium">@alex_media</p>
                            <p className={`text-[11px] tabular-nums ${inkMuted}`}>
                              {phoneInput} · Saved Messages (2 GB)
                            </p>
                          </div>
                          <Cloud className="h-4 w-4 text-[#7DD3FC]" />
                        </div>
                        <button
                          type="button"
                          onClick={handleSignOut}
                          className="flex w-full items-center justify-between px-4 py-3 text-[#E11D48] hover:bg-white/[0.03] cursor-pointer"
                        >
                          <span className="font-medium">Sign out</span>
                          <LogOut className="h-4 w-4" />
                        </button>
                      </div>
                    </section>

                    {/* Storage */}
                    <section className="space-y-2">
                      <h3 className={`px-1 text-[11px] font-semibold uppercase tracking-[0.08em] ${inkSubtle}`}>
                        Storage
                      </h3>
                      <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                        <div className="flex items-center justify-between gap-3 px-4 py-3">
                          <div>
                            <p className="font-medium">Auto-upload to Telegram</p>
                            <p className={`text-[11px] ${inkMuted}`}>Back up downloads to Saved Messages</p>
                          </div>
                          <MinimalToggle
                            checked={autoUpload}
                            onChange={setAutoUpload}
                            dark={phoneDark}
                            label="Auto-upload to Telegram"
                          />
                        </div>

                        <div className="px-4 py-3 space-y-2.5">
                          <div>
                            <p className="font-medium">After verified upload</p>
                            <p className={`text-[11px] ${inkMuted}`}>
                              Only deletes local copy after remote verification succeeds
                            </p>
                          </div>
                          <div className={`grid grid-cols-2 gap-1 rounded-[12px] p-1 ${elevated}`}>
                            {(
                              [
                                { id: 'KEEP_LOCAL', label: 'Keep local' },
                                { id: 'AUTO_DELETE_AFTER_VERIFIED_UPLOAD', label: 'Auto-delete' },
                              ] as { id: LocalRetentionPolicy; label: string }[]
                            ).map((opt) => (
                              <button
                                key={opt.id}
                                type="button"
                                onClick={() => setRetentionPolicy(opt.id)}
                                className={`rounded-[9px] py-1.5 text-[11.5px] font-semibold transition-colors cursor-pointer ${
                                  retentionPolicy === opt.id
                                    ? phoneDark
                                      ? 'bg-[#F5F5F7] text-[#09090B]'
                                      : 'bg-[#09090B] text-[#FAFAFB]'
                                    : inkMuted
                                }`}
                              >
                                {opt.label}
                              </button>
                            ))}
                          </div>
                        </div>
                      </div>
                    </section>

                    {/* Downloads */}
                    <section className="space-y-2">
                      <h3 className={`px-1 text-[11px] font-semibold uppercase tracking-[0.08em] ${inkSubtle}`}>
                        Downloads
                      </h3>
                      <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                        <div className="flex items-center justify-between px-4 py-3">
                          <span className="font-medium">Wi-Fi only</span>
                          <MinimalToggle
                            checked={wifiOnly}
                            onChange={setWifiOnly}
                            dark={phoneDark}
                            label="Wi-Fi only"
                          />
                        </div>

                        <div className="flex items-center justify-between px-4 py-3">
                          <span className="font-medium">Simultaneous tasks</span>
                          <div className={`flex items-center gap-1 rounded-[10px] p-0.5 ${elevated}`}>
                            {[1, 2, 3].map((n) => (
                              <button
                                key={n}
                                type="button"
                                onClick={() => setMaxConcurrency(n)}
                                className={`h-7 w-7 rounded-[8px] text-[12px] font-semibold tabular-nums cursor-pointer ${
                                  maxConcurrency === n
                                    ? phoneDark
                                      ? 'bg-[#F5F5F7] text-[#09090B]'
                                      : 'bg-[#09090B] text-[#FAFAFB]'
                                    : inkMuted
                                }`}
                              >
                                {n}
                              </button>
                            ))}
                          </div>
                        </div>

                        <button
                          type="button"
                          onClick={() => setShowPresetPicker(true)}
                          className="flex w-full items-center justify-between px-4 py-3 cursor-pointer"
                        >
                          <span className="font-medium">Default format</span>
                          <span className={`inline-flex items-center gap-1 text-[12px] ${inkMuted}`}>
                            {currentPresetLabel}
                            <ChevronRight className="h-3.5 w-3.5" />
                          </span>
                        </button>
                      </div>
                    </section>

                    {/* Appearance & App */}
                    <section className="space-y-2">
                      <h3 className={`px-1 text-[11px] font-semibold uppercase tracking-[0.08em] ${inkSubtle}`}>
                        Appearance &amp; App
                      </h3>
                      <div className={`divide-y ${hairline} rounded-[18px] border ${hairline} ${surface}`}>
                        <div className="flex items-center justify-between px-4 py-3">
                          <span className="font-medium">Obsidian dark theme</span>
                          <MinimalToggle
                            checked={phoneDark}
                            onChange={setPhoneDark}
                            dark={phoneDark}
                            label="Obsidian dark theme"
                          />
                        </div>
                        <button
                          type="button"
                          onClick={() => setUpdateNote('TeleTube 1.0.0 is up to date')}
                          className="flex w-full items-center justify-between px-4 py-3 cursor-pointer"
                        >
                          <span className="font-medium">Version 1.0.0</span>
                          <span className={`text-[11.5px] ${inkMuted}`}>
                            {updateNote || 'Check updates'}
                          </span>
                        </button>
                      </div>
                    </section>
                  </div>
                )}
              </div>

              {/* Floating Frosted Mini-Player */}
              {currentTrack && tab !== 'player' && (
                <div className="absolute inset-x-3 bottom-[68px] z-20">
                  <div
                    className={`flex items-center gap-2.5 rounded-[16px] border px-2.5 py-2 backdrop-blur-2xl ${hairline} ${
                      phoneDark ? 'bg-[#18181C]/90' : 'bg-white/90 shadow-lg'
                    }`}
                  >
                    <button
                      type="button"
                      onClick={() => setTab('player')}
                      className="flex min-w-0 flex-1 items-center gap-2.5 text-left cursor-pointer"
                    >
                      <img
                        src={currentTrack.thumbnail || STUDIO_THUMB}
                        alt=""
                        className="h-9 w-9 shrink-0 rounded-[8px] object-cover"
                      />
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-[12px] font-semibold">
                          {currentTrack.name.replace(/\.(mp3|m4a|mp4)$/i, '')}
                        </p>
                        <p className={`text-[10px] tabular-nums ${inkMuted}`}>
                          {currentTrack.isOnlinePreview ? 'Online preview' : formatDuration(positionSec)}
                        </p>
                      </div>
                    </button>
                    <button
                      type="button"
                      onClick={() => setIsPlaying((p) => !p)}
                      aria-label={isPlaying ? 'Pause' : 'Play'}
                      className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full cursor-pointer ${primaryBtn}`}
                    >
                      {isPlaying ? (
                        <Pause className="h-3.5 w-3.5 fill-current" />
                      ) : (
                        <Play className="h-3.5 w-3.5 fill-current ml-0.5" />
                      )}
                    </button>
                  </div>
                </div>
              )}

              {/* Bottom 4-Tab Navigation Bar */}
              <nav
                className={`relative z-30 grid h-[60px] shrink-0 grid-cols-4 border-t backdrop-blur-xl ${hairline} ${
                  phoneDark ? 'bg-[#09090B]/92' : 'bg-[#FAFAFB]/92'
                }`}
              >
                {(
                  [
                    { id: 'search', label: 'Search', icon: Home },
                    { id: 'library', label: 'Library', icon: ListMusic },
                    { id: 'player', label: 'Player', icon: Disc3 },
                    { id: 'settings', label: 'Settings', icon: SlidersHorizontal },
                  ] as { id: DeviceTab; label: string; icon: React.FC<{ className?: string }> }[]
                ).map((t) => {
                  const Icon = t.icon;
                  const active = tab === t.id;
                  return (
                    <button
                      key={t.id}
                      type="button"
                      onClick={() => setTab(t.id)}
                      className={`flex flex-col items-center justify-center gap-1 transition-colors cursor-pointer ${
                        active ? ink : inkSubtle
                      }`}
                    >
                      <Icon className="h-[18px] w-[18px]" />
                      <span className="text-[10px] font-medium whitespace-nowrap">{t.label}</span>
                    </button>
                  );
                })}
              </nav>

              {/* ─── PREVIEW & FILE SELECTION FROSTED SHEET ─── */}
              {previewTarget && (
                <div className="absolute inset-0 z-40 flex flex-col justify-end bg-black/55 backdrop-blur-sm">
                  <div
                    className={`studio-scroll max-h-[86%] overflow-y-auto rounded-t-[28px] border-t p-5 space-y-4 ${hairline} ${
                      phoneDark ? 'bg-[#121215]' : 'bg-white'
                    }`}
                  >
                    <div className="flex items-start gap-3">
                      <img
                        src={previewTarget.thumbnail}
                        alt=""
                        className="h-14 w-20 shrink-0 rounded-[12px] object-cover"
                      />
                      <div className="min-w-0 flex-1">
                        <h3 className="font-display text-[14.5px] font-semibold leading-snug line-clamp-2">
                          {previewTarget.title}
                        </h3>
                        <p className={`mt-0.5 text-[11px] tabular-nums ${inkMuted}`}>
                          {previewTarget.channel} · {formatDuration(previewTarget.durationSeconds)}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => setPreviewTarget(null)}
                        className={`p-1 ${inkMuted} cursor-pointer`}
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>

                    {/* Direct online preview */}
                    <button
                      type="button"
                      onClick={() =>
                        playOnlinePreview({
                          id: previewTarget.id,
                          title: previewTarget.title,
                          extension: 'mp3',
                          durationSeconds: previewTarget.durationSeconds,
                          thumbnail: previewTarget.thumbnail,
                          sourceLabel: 'Web',
                        })
                      }
                      className={`flex w-full items-center justify-center gap-2 rounded-[14px] border py-2.5 text-[12.5px] font-medium cursor-pointer ${hairline} ${elevated}`}
                    >
                      <Play className="h-3.5 w-3.5 fill-current" />
                      Preview online before downloading
                    </button>

                    {/* Playlist entry selection */}
                    {previewTarget.isPlaylist && previewTarget.playlistEntries && (
                      <div className="space-y-2">
                        <div className="flex items-center justify-between text-[11px]">
                          <span className={`font-semibold uppercase tracking-[0.06em] ${inkSubtle}`}>
                            Playlist tracks ({selectedPlaylistEntryIds.size}/{previewTarget.playlistEntries.length})
                          </span>
                          <button
                            type="button"
                            onClick={() => {
                              const all = previewTarget.playlistEntries!.map((e) => e.id);
                              setSelectedPlaylistEntryIds(
                                selectedPlaylistEntryIds.size === all.length ? new Set() : new Set(all)
                              );
                            }}
                            className={`underline cursor-pointer ${inkMuted}`}
                          >
                            {selectedPlaylistEntryIds.size === previewTarget.playlistEntries.length
                              ? 'Clear'
                              : 'Select all'}
                          </button>
                        </div>
                        <div className={`divide-y ${hairline} rounded-[16px] border ${hairline} ${elevated}`}>
                          {previewTarget.playlistEntries.map((entry) => {
                            const checked = selectedPlaylistEntryIds.has(entry.id);
                            return (
                              <button
                                key={entry.id}
                                type="button"
                                onClick={() =>
                                  setSelectedPlaylistEntryIds((prev) => {
                                    const next = new Set(prev);
                                    if (next.has(entry.id)) next.delete(entry.id);
                                    else next.add(entry.id);
                                    return next;
                                  })
                                }
                                className="flex w-full items-center gap-2.5 px-3 py-2 text-left cursor-pointer"
                              >
                                <MinimalRadioDot checked={checked} dark={phoneDark} />
                                <span className="min-w-0 flex-1 truncate text-[12.5px]">{entry.title}</span>
                                <span className={`text-[11px] tabular-nums ${inkSubtle}`}>
                                  {formatDuration(entry.durationSeconds)}
                                </span>
                              </button>
                            );
                          })}
                        </div>
                      </div>
                    )}

                    {/* Format selection */}
                    <div className="space-y-1.5">
                      <p className={`text-[11px] font-semibold uppercase tracking-[0.06em] ${inkSubtle}`}>
                        Select format
                      </p>
                      <div className={`divide-y ${hairline} rounded-[16px] border ${hairline} ${elevated}`}>
                        {previewFormats.map((fmt) => {
                          const active = fmt.id === selectedFormatId;
                          return (
                            <button
                              key={fmt.id}
                              type="button"
                              onClick={() => setSelectedFormatId(fmt.id)}
                              className="flex w-full items-center gap-2.5 px-3 py-2.5 text-left cursor-pointer"
                            >
                              <MinimalRadioDot checked={active} dark={phoneDark} />
                              {fmt.isVideo ? (
                                <Video className={`h-3.5 w-3.5 shrink-0 ${inkMuted}`} />
                              ) : (
                                <Music2 className={`h-3.5 w-3.5 shrink-0 ${inkMuted}`} />
                              )}
                              <span className="min-w-0 flex-1 text-[12.5px] font-medium">{fmt.label}</span>
                              <span className={`text-[11px] tabular-nums ${inkMuted}`}>
                                ~{formatFileSize(fmt.approxBytes)}
                              </span>
                            </button>
                          );
                        })}
                      </div>
                    </div>

                    {/* Custom Destination Pickers (NO native <select>) */}
                    <div className="grid grid-cols-2 gap-2">
                      <button
                        type="button"
                        onClick={() => {
                          setShowFolderPicker((v) => !v);
                          setShowPlaylistPicker(false);
                        }}
                        className={`flex items-center justify-between rounded-[13px] border px-3 py-2 text-left text-[11.5px] cursor-pointer ${hairline} ${elevated}`}
                      >
                        <div className="min-w-0">
                          <p className={`text-[10px] ${inkSubtle}`}>Folder</p>
                          <p className="truncate font-medium">{currentFolderName}</p>
                        </div>
                        <ChevronRight className={`h-3.5 w-3.5 shrink-0 ${inkSubtle}`} />
                      </button>

                      <button
                        type="button"
                        onClick={() => {
                          setShowPlaylistPicker((v) => !v);
                          setShowFolderPicker(false);
                        }}
                        className={`flex items-center justify-between rounded-[13px] border px-3 py-2 text-left text-[11.5px] cursor-pointer ${hairline} ${elevated}`}
                      >
                        <div className="min-w-0">
                          <p className={`text-[10px] ${inkSubtle}`}>Playlist</p>
                          <p className="truncate font-medium">{currentPlaylistName}</p>
                        </div>
                        <ChevronRight className={`h-3.5 w-3.5 shrink-0 ${inkSubtle}`} />
                      </button>
                    </div>

                    {showFolderPicker && (
                      <div className={`divide-y ${hairline} rounded-[14px] border ${hairline} ${surface}`}>
                        <button
                          type="button"
                          onClick={() => {
                            setTargetFolderId(null);
                            setShowFolderPicker(false);
                          }}
                          className="flex w-full items-center justify-between px-3 py-2 text-[12px] cursor-pointer"
                        >
                          <span>Downloads/TeleTube (Root)</span>
                          {targetFolderId === null && <Check className="h-3.5 w-3.5" />}
                        </button>
                        {folders.map((f) => (
                          <button
                            key={f.id}
                            type="button"
                            onClick={() => {
                              setTargetFolderId(f.id);
                              setShowFolderPicker(false);
                            }}
                            className="flex w-full items-center justify-between px-3 py-2 text-[12px] cursor-pointer"
                          >
                            <span>{f.name}</span>
                            {targetFolderId === f.id && <Check className="h-3.5 w-3.5" />}
                          </button>
                        ))}
                      </div>
                    )}

                    {showPlaylistPicker && (
                      <div className={`divide-y ${hairline} rounded-[14px] border ${hairline} ${surface}`}>
                        <button
                          type="button"
                          onClick={() => {
                            setTargetPlaylistId(null);
                            setShowPlaylistPicker(false);
                          }}
                          className="flex w-full items-center justify-between px-3 py-2 text-[12px] cursor-pointer"
                        >
                          <span>None</span>
                          {targetPlaylistId === null && <Check className="h-3.5 w-3.5" />}
                        </button>
                        {playlists.map((p) => (
                          <button
                            key={p.id}
                            type="button"
                            onClick={() => {
                              setTargetPlaylistId(p.id);
                              setShowPlaylistPicker(false);
                            }}
                            className="flex w-full items-center justify-between px-3 py-2 text-[12px] cursor-pointer"
                          >
                            <span>{p.name}</span>
                            {targetPlaylistId === p.id && <Check className="h-3.5 w-3.5" />}
                          </button>
                        ))}
                      </div>
                    )}

                    <button
                      type="button"
                      onClick={enqueueFromPreview}
                      disabled={previewTarget.isPlaylist && selectedPlaylistEntryIds.size === 0}
                      className={`w-full rounded-[14px] py-3 text-[13px] font-semibold cursor-pointer disabled:opacity-40 ${primaryBtn}`}
                    >
                      {previewTarget.isPlaylist
                        ? `Download ${selectedPlaylistEntryIds.size} selected`
                        : 'Download in background'}
                    </button>
                  </div>
                </div>
              )}

              {/* ─── DOWNLOADS QUEUE FROSTED SHEET ─── */}
              {showQueueSheet && (
                <div className="absolute inset-0 z-40 flex flex-col justify-end bg-black/55 backdrop-blur-sm">
                  <div
                    className={`studio-scroll max-h-[75%] overflow-y-auto rounded-t-[28px] border-t p-5 space-y-4 ${hairline} ${
                      phoneDark ? 'bg-[#121215]' : 'bg-white'
                    }`}
                  >
                    <div className="flex items-center justify-between">
                      <h3 className="font-display text-[15px] font-semibold">Downloads</h3>
                      <div className="flex items-center gap-3">
                        {jobs.some((j) => j.status === 'COMPLETED' || j.status === 'CANCELLED') && (
                          <button
                            type="button"
                            onClick={() =>
                              setJobs((cur) => cur.filter((j) => j.status !== 'COMPLETED' && j.status !== 'CANCELLED'))
                            }
                            className={`text-[11.5px] ${inkMuted} cursor-pointer`}
                          >
                            Clear done
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => setShowQueueSheet(false)}
                          className={`p-1 ${inkMuted} cursor-pointer`}
                        >
                          <X className="h-4 w-4" />
                        </button>
                      </div>
                    </div>

                    {jobs.length === 0 ? (
                      <p className={`py-10 text-center text-[12.5px] ${inkMuted}`}>
                        Active YouTube and Telegram transfers appear here.
                      </p>
                    ) : (
                      <div className={`divide-y ${hairline} rounded-[16px] border ${hairline} ${elevated}`}>
                        {jobs.map((job) => (
                          <div key={job.id} className="space-y-2 p-3">
                            <div className="flex items-center justify-between gap-2">
                              <div className="min-w-0 flex-1">
                                <p className="truncate text-[12.5px] font-medium">{job.title}</p>
                                <p className={`text-[10.5px] tabular-nums ${inkMuted}`}>{job.statusLine}</p>
                              </div>
                              <div className="flex items-center gap-1 shrink-0">
                                {job.status === 'RUNNING' && (
                                  <button
                                    type="button"
                                    onClick={() =>
                                      setJobs((cur) =>
                                        cur.map((j) =>
                                          j.id === job.id ? { ...j, status: 'PAUSED', statusLine: 'Paused' } : j
                                        )
                                      )
                                    }
                                    className={`p-1 ${inkMuted} cursor-pointer`}
                                  >
                                    <Pause className="h-3.5 w-3.5" />
                                  </button>
                                )}
                                {job.status === 'PAUSED' && (
                                  <button
                                    type="button"
                                    onClick={() =>
                                      setJobs((cur) =>
                                        cur.map((j) =>
                                          j.id === job.id ? { ...j, status: 'QUEUED', statusLine: 'Resuming…' } : j
                                        )
                                      )
                                    }
                                    className={`p-1 ${inkMuted} cursor-pointer`}
                                  >
                                    <Play className="h-3.5 w-3.5" />
                                  </button>
                                )}
                                {(job.status === 'QUEUED' || job.status === 'RUNNING' || job.status === 'PAUSED') && (
                                  <button
                                    type="button"
                                    onClick={() =>
                                      setJobs((cur) =>
                                        cur.map((j) =>
                                          j.id === job.id ? { ...j, status: 'CANCELLED', statusLine: 'Cancelled' } : j
                                        )
                                      )
                                    }
                                    className={`p-1 ${inkSubtle} cursor-pointer`}
                                  >
                                    <X className="h-3.5 w-3.5" />
                                  </button>
                                )}
                              </div>
                            </div>
                            <div className={`h-[2px] w-full rounded-full ${phoneDark ? 'bg-white/10' : 'bg-black/10'}`}>
                              <div
                                className={`h-full rounded-full transition-all duration-300 ${
                                  job.status === 'COMPLETED'
                                    ? 'bg-[#7DD3FC]'
                                    : phoneDark
                                      ? 'bg-[#F5F5F7]'
                                      : 'bg-[#09090B]'
                                }`}
                                style={{ width: `${job.progress}%` }}
                              />
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                </div>
              )}

              {/* ─── ORGANIZE ITEM SHEET ─── */}
              {organizedItem && (
                <div className="absolute inset-0 z-40 flex flex-col justify-end bg-black/55 backdrop-blur-sm">
                  <div
                    className={`studio-scroll max-h-[82%] overflow-y-auto rounded-t-[28px] border-t p-5 space-y-4 ${hairline} ${
                      phoneDark ? 'bg-[#121215]' : 'bg-white'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="truncate font-display text-[14.5px] font-semibold">
                          {organizedItem.name.replace(/\.(mp3|m4a|mp4)$/i, '')}
                        </p>
                        <p className={`text-[11px] tabular-nums ${inkMuted}`}>
                          {organizedItem.extension.toUpperCase()} · {formatFileSize(organizedItem.sizeBytes)}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => setOrganizeItemId(null)}
                        className={`p-1 ${inkMuted} cursor-pointer`}
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>

                    <div className="grid grid-cols-2 gap-2 text-[12px]">
                      <button
                        type="button"
                        onClick={() => {
                          moveLibraryItemStep(organizedItem.id, -1);
                          setOrganizeItemId(null);
                        }}
                        className={`inline-flex items-center justify-center gap-1.5 rounded-[12px] py-2 ${elevated} cursor-pointer`}
                      >
                        <ArrowUp className="h-3.5 w-3.5" /> Move up
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          moveLibraryItemStep(organizedItem.id, 1);
                          setOrganizeItemId(null);
                        }}
                        className={`inline-flex items-center justify-center gap-1.5 rounded-[12px] py-2 ${elevated} cursor-pointer`}
                      >
                        <ArrowDown className="h-3.5 w-3.5" /> Move down
                      </button>
                    </div>

                    {/* Move to Folder */}
                    <div className="space-y-1.5">
                      <p className={`flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-[0.06em] ${inkSubtle}`}>
                        <FolderInput className="h-3.5 w-3.5" /> Move to folder
                      </p>
                      <div className={`divide-y ${hairline} rounded-[14px] border ${hairline} ${elevated}`}>
                        <button
                          type="button"
                          onClick={() => moveItemToFolder(organizedItem.id, null)}
                          className="flex w-full items-center justify-between px-3 py-2 text-[12px] cursor-pointer"
                        >
                          <span>TeleTube (Root)</span>
                          {organizedItem.folderId === null && <Check className="h-3.5 w-3.5" />}
                        </button>
                        {folders.map((f) => (
                          <button
                            key={f.id}
                            type="button"
                            onClick={() => moveItemToFolder(organizedItem.id, f.id)}
                            className="flex w-full items-center justify-between px-3 py-2 text-[12px] cursor-pointer"
                          >
                            <span>{f.name}</span>
                            {organizedItem.folderId === f.id && <Check className="h-3.5 w-3.5" />}
                          </button>
                        ))}
                      </div>
                    </div>

                    {/* Playlists */}
                    <div className="space-y-1.5">
                      <p className={`text-[11px] font-semibold uppercase tracking-[0.06em] ${inkSubtle}`}>
                        Playlists
                      </p>
                      <div className={`divide-y ${hairline} rounded-[14px] border ${hairline} ${elevated}`}>
                        {playlists.map((p) => {
                          const included = p.trackIds.includes(organizedItem.id);
                          return (
                            <button
                              key={p.id}
                              type="button"
                              onClick={() => toggleItemInPlaylist(organizedItem.id, p.id)}
                              className="flex w-full items-center gap-2.5 px-3 py-2 text-[12px] cursor-pointer"
                            >
                              <MinimalRadioDot checked={included} dark={phoneDark} />
                              <span>{p.name}</span>
                            </button>
                          );
                        })}
                      </div>
                    </div>

                    <div className="flex flex-col gap-2">
                      {!organizedItem.inSavedMessages && (
                        <button
                          type="button"
                          onClick={() => triggerManualUpload(organizedItem)}
                          className={`flex w-full items-center justify-center gap-2 rounded-[13px] py-2.5 text-[12.5px] font-semibold cursor-pointer ${primaryBtn}`}
                        >
                          <CloudUpload className="h-4 w-4" />
                          Upload to Saved Messages
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => deleteLibraryItem(organizedItem.id)}
                        className="flex w-full items-center justify-center gap-2 rounded-[13px] py-2.5 text-[12.5px] font-medium text-[#E11D48] cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                        Delete
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* ─── CREATE FOLDER / PLAYLIST MODAL ─── */}
              {createModal && (
                <div className="absolute inset-0 z-40 flex items-center justify-center bg-black/55 backdrop-blur-sm px-6">
                  <form
                    onSubmit={handleCreateSubmit}
                    className={`w-full rounded-[24px] border p-5 space-y-4 ${hairline} ${
                      phoneDark ? 'bg-[#121215]' : 'bg-white'
                    }`}
                  >
                    <div className="flex items-center gap-2">
                      {createModal === 'folder' ? (
                        <FolderPlus className="h-4 w-4" />
                      ) : (
                        <ListMusic className="h-4 w-4" />
                      )}
                      <h3 className="font-display text-[15px] font-semibold">
                        {createModal === 'folder' ? 'New folder' : 'New playlist'}
                      </h3>
                    </div>
                    <input
                      type="text"
                      autoFocus
                      value={createName}
                      onChange={(e) => setCreateName(e.target.value)}
                      placeholder={createModal === 'folder' ? 'Ambient Sessions' : 'Late Drive'}
                      className={`w-full rounded-[12px] border px-3.5 py-2.5 text-[13.5px] outline-none ${hairline} ${elevated}`}
                    />
                    <div className="flex justify-end gap-2">
                      <button
                        type="button"
                        onClick={() => setCreateModal(null)}
                        className={`rounded-[11px] px-3.5 py-2 text-[12px] ${inkMuted} cursor-pointer`}
                      >
                        Cancel
                      </button>
                      <button
                        type="submit"
                        className={`rounded-[11px] px-4 py-2 text-[12px] font-semibold cursor-pointer ${primaryBtn}`}
                      >
                        Create
                      </button>
                    </div>
                  </form>
                </div>
              )}

              {/* ─── DEFAULT FORMAT PICKER SHEET ─── */}
              {showPresetPicker && (
                <div className="absolute inset-0 z-40 flex flex-col justify-end bg-black/55 backdrop-blur-sm">
                  <div
                    className={`rounded-t-[26px] border-t p-5 space-y-3 ${hairline} ${
                      phoneDark ? 'bg-[#121215]' : 'bg-white'
                    }`}
                  >
                    <div className="flex items-center justify-between">
                      <h3 className="font-display text-[15px] font-semibold">Default format</h3>
                      <button
                        type="button"
                        onClick={() => setShowPresetPicker(false)}
                        className={`p-1 ${inkMuted} cursor-pointer`}
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                    <div className={`divide-y ${hairline} rounded-[16px] border ${hairline} ${elevated}`}>
                      {OUTPUT_PRESETS.map((preset) => (
                        <button
                          key={preset.id}
                          type="button"
                          onClick={() => {
                            setDefaultPresetId(preset.id);
                            setShowPresetPicker(false);
                          }}
                          className="flex w-full items-center justify-between px-4 py-3 text-[13px] cursor-pointer"
                        >
                          <span>{preset.label}</span>
                          {defaultPresetId === preset.id && <Check className="h-4 w-4" />}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>
              )}

              {/* Subtle toast feedback */}
              {toast && (
                <div
                  className={`pointer-events-none absolute top-12 left-1/2 z-50 -translate-x-1/2 rounded-full border px-3.5 py-1.5 text-[11px] font-medium whitespace-nowrap backdrop-blur-xl ${hairline} ${
                    phoneDark ? 'bg-[#18181C]/95 text-[#F5F5F7]' : 'bg-white/95 text-[#09090B] shadow-md'
                  }`}
                >
                  {toast}
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </div>
  );
}
