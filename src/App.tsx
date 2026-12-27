import React, { useEffect, useState } from 'react';
import { Download, Moon, Sun } from 'lucide-react';
import { DevicePreview } from './components/DevicePreview';
import { CodeExplorer } from './components/CodeExplorer';
import { ArchitectureView } from './components/ArchitectureView';
import { TeleTubeLogo } from './components/TeleTubeLogo';
import { downloadAndroidProjectZip } from './data/androidProject';

type WorkspaceView = 'preview' | 'architecture' | 'files';

export default function App() {
  const [view, setView] = useState<WorkspaceView>('preview');
  const [studioDark, setStudioDark] = useState(true);
  const [downloadingZip, setDownloadingZip] = useState(false);

  useEffect(() => {
    document.documentElement.classList.toggle('dark', studioDark);
  }, [studioDark]);

  const handleDownloadZip = async () => {
    setDownloadingZip(true);
    try {
      await downloadAndroidProjectZip();
    } finally {
      setDownloadingZip(false);
    }
  };

  const navLinks: { id: WorkspaceView; label: string }[] = [
    { id: 'preview', label: 'App' },
    { id: 'architecture', label: 'Setup & APK' },
    { id: 'files', label: 'Files' },
  ];

  return (
    <div className="min-h-screen bg-[#FAFAFB] text-[#09090B] dark:bg-[#09090B] dark:text-[#F5F5F7] transition-colors">
      {/* Clean 3-zone Top Bar */}
      <header className="sticky top-0 z-40 border-b border-black/[0.06] dark:border-white/[0.06] bg-[#FAFAFB]/90 dark:bg-[#09090B]/90 backdrop-blur-xl">
        <div className="mx-auto flex max-w-[1160px] items-center justify-between gap-8 px-4 sm:px-6 h-14">
          <button
            type="button"
            onClick={() => setView('preview')}
            className="inline-flex items-center gap-2.5 font-display text-base font-bold tracking-[-0.025em] text-[#09090B] dark:text-[#F5F5F7] whitespace-nowrap shrink-0 cursor-pointer"
          >
            <TeleTubeLogo size={26} variant="obsidian" />
            TeleTube
          </button>

          <nav className="flex items-center gap-7 text-xs sm:text-[13px] font-medium">
            {navLinks.map((link) => (
              <button
                key={link.id}
                type="button"
                onClick={() => setView(link.id)}
                className={`relative whitespace-nowrap shrink-0 py-1 transition-colors cursor-pointer ${
                  view === link.id
                    ? 'text-[#09090B] dark:text-[#F5F5F7]'
                    : 'text-[#63636A] hover:text-[#09090B] dark:text-[#8E8E93] dark:hover:text-[#F5F5F7]'
                }`}
              >
                {link.label}
                {view === link.id && (
                  <span className="absolute inset-x-0 -bottom-[14px] h-[1.5px] bg-[#09090B] dark:bg-[#F5F5F7]" />
                )}
              </button>
            ))}
          </nav>

          <button
            type="button"
            onClick={handleDownloadZip}
            disabled={downloadingZip}
            className="inline-flex items-center gap-1.5 rounded-full bg-[#09090B] text-[#FAFAFB] hover:bg-[#1C1C21] dark:bg-[#F5F5F7] dark:text-[#09090B] dark:hover:bg-white px-4 py-1.5 sm:py-2 text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer disabled:opacity-60"
          >
            <Download className="h-3.5 w-3.5" />
            <span className="hidden sm:inline">{downloadingZip ? 'Saving…' : 'Export ZIP'}</span>
            <span className="sm:hidden">{downloadingZip ? '…' : 'ZIP'}</span>
          </button>
        </div>
      </header>

      <main className="mx-auto max-w-[1160px] px-4 sm:px-6 py-8 sm:py-10">
        {view === 'preview' && (
          <div className="space-y-4">
            <div className="flex justify-end">
              <button
                type="button"
                onClick={() => setStudioDark((v) => !v)}
                aria-label="Switch theme"
                className="inline-flex items-center gap-1.5 rounded-full border border-black/[0.08] dark:border-white/[0.08] bg-white dark:bg-[#121215] px-3 py-1.5 text-xs font-medium text-[#09090B] dark:text-[#F5F5F7] hover:border-black/20 dark:hover:border-white/20 transition-colors cursor-pointer"
              >
                {studioDark ? <Sun className="h-3.5 w-3.5" /> : <Moon className="h-3.5 w-3.5" />}
                {studioDark ? 'Light canvas' : 'Dark canvas'}
              </button>
            </div>
            <DevicePreview />
          </div>
        )}

        {view === 'architecture' && (
          <div className="space-y-6">
            <div className="space-y-1">
              <h1 className="font-display text-2xl font-bold tracking-[-0.025em]">Setup &amp; Get Your APK</h1>
              <p className="text-sm text-[#63636A] dark:text-[#8E8E93]">
                Configure one-time Telegram developer credentials, build TeleTube in GitHub Actions, and unlock with OTP.
              </p>
            </div>
            <ArchitectureView />
          </div>
        )}

        {view === 'files' && (
          <div className="space-y-6">
            <div className="space-y-1">
              <h1 className="font-display text-2xl font-bold tracking-[-0.025em]">App Source Files</h1>
              <p className="text-sm text-[#63636A] dark:text-[#8E8E93]">
                Complete native Android Kotlin, Jetpack Compose, Media3 &amp; TDLib source (<span className="font-mono">com.teletube.app</span>).
              </p>
            </div>
            <CodeExplorer />
          </div>
        )}
      </main>
    </div>
  );
}
