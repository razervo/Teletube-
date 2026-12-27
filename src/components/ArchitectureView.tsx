import React, { useState } from 'react';
import { ChevronDown, ChevronRight } from 'lucide-react';
import { HYBRID_ICON_PREVIEW } from '../data/sampleMedia';

const BUILD_STEPS = [
  {
    number: '01',
    title: 'Add your Telegram app credentials once (developer only)',
    detail: 'Visit my.telegram.org, create an app, and add TELEGRAM_API_ID and TELEGRAM_API_HASH as GitHub Actions secrets. End users never enter API keys or bot tokens — they only sign in with their phone number and OTP.',
  },
  {
    number: '02',
    title: 'Build TeleTube APKs in GitHub Actions',
    detail: 'Open GitHub Actions → Build & Release TeleTube APKs and click Run workflow. Gradle pulls prebuilt multi-ABI TDLib AARs (no NDK needed) and packages com.teletube.app release APKs.',
  },
  {
    number: '03',
    title: 'Unlock TeleTube with Phone + OTP',
    detail: 'Install TeleTube-v1.0.0-arm64-v8a.apk (or universal). The compulsory OTP login gate verifies your phone number (plus optional 2FA password) before unlocking unified search, streaming, and 2 GB Saved Messages sync.',
  },
];

const KEY_CAPABILITIES = [
  {
    title: 'Compulsory Frosted OTP Gate',
    detail: 'Full-screen ambient login card verifies Telegram via TDLib OTP before entering the app. Signing out in Settings locks cleanly back to the gate.',
  },
  {
    title: 'Unified Song, Video & Link Omnibox',
    detail: 'Type any song or video name to search Saved, Telegram, and Web simultaneously — or paste any link to auto-detect and open the preview & file selection sheet.',
  },
  {
    title: 'True Background Queue (Both Sources)',
    detail: 'YouTube conversions and Telegram downloads/uploads share one foreground service with pause, resume, retry, Wi-Fi-only mode, concurrency limits, and verified auto-delete.',
  },
  {
    title: 'Nested Folders, Playlists & Drag Reorder',
    detail: 'Organize local and Saved Messages items identically inside nested folders and custom playlists with drag-and-drop and atmospheric Media3 playback.',
  },
];

const SECRETS = [
  { name: 'TELEGRAM_API_ID', role: 'Required once for phone + OTP login (from my.telegram.org)' },
  { name: 'TELEGRAM_API_HASH', role: 'Required once alongside TELEGRAM_API_ID' },
  { name: 'RELEASE_KEYSTORE_BASE64', role: 'Optional permanent signing keystore' },
  { name: 'RELEASE_STORE_PASSWORD', role: 'Optional keystore password' },
];

export function ArchitectureView() {
  const [showAdvanced, setShowAdvanced] = useState(false);

  return (
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      <div className="lg:col-span-8 space-y-6">
        <div className="divide-y divide-black/[0.06] dark:divide-white/[0.06] rounded-2xl border border-black/[0.06] dark:border-white/[0.06] bg-white dark:bg-[#121215]">
          {BUILD_STEPS.map((step) => (
            <div key={step.number} className="flex gap-4 p-5">
              <span className="font-mono text-xs font-semibold text-[#63636A] dark:text-[#8E8E93] tabular-nums pt-0.5 shrink-0">
                {step.number}
              </span>
              <div className="space-y-1">
                <h2 className="font-display text-base font-semibold text-[#09090B] dark:text-[#F5F5F7]">
                  {step.title}
                </h2>
                <p className="text-sm leading-relaxed text-[#63636A] dark:text-[#8E8E93]">
                  {step.detail}
                </p>
              </div>
            </div>
          ))}
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          {KEY_CAPABILITIES.map((cap) => (
            <div
              key={cap.title}
              className="rounded-2xl border border-black/[0.06] dark:border-white/[0.06] bg-white dark:bg-[#121215] p-5 space-y-1.5"
            >
              <h3 className="font-display text-sm font-semibold text-[#09090B] dark:text-[#F5F5F7]">
                {cap.title}
              </h3>
              <p className="text-xs leading-relaxed text-[#63636A] dark:text-[#8E8E93]">
                {cap.detail}
              </p>
            </div>
          ))}
        </div>

        <div className="overflow-hidden rounded-2xl border border-black/[0.06] dark:border-white/[0.06] bg-white dark:bg-[#121215]">
          <button
            type="button"
            onClick={() => setShowAdvanced((v) => !v)}
            className="flex w-full items-center justify-between px-5 py-3.5 text-sm font-medium text-[#09090B] dark:text-[#F5F5F7] cursor-pointer"
          >
            <span>GitHub Actions Build Secrets</span>
            {showAdvanced ? (
              <ChevronDown className="h-4 w-4 text-[#63636A] dark:text-[#8E8E93]" />
            ) : (
              <ChevronRight className="h-4 w-4 text-[#63636A] dark:text-[#8E8E93]" />
            )}
          </button>

          {showAdvanced && (
            <div className="border-t border-black/[0.06] dark:border-white/[0.06] p-5 space-y-3 text-xs text-[#63636A] dark:text-[#8E8E93]">
              <p className="leading-relaxed">
                Add these under <strong className="text-[#09090B] dark:text-[#F5F5F7]">GitHub → Settings → Secrets and variables → Actions</strong>:
              </p>
              <div className="divide-y divide-black/[0.06] dark:divide-white/[0.06] rounded-xl border border-black/[0.06] dark:border-white/[0.06]">
                {SECRETS.map((s) => (
                  <div key={s.name} className="flex flex-col sm:flex-row sm:items-center justify-between gap-1 px-3.5 py-2.5">
                    <span className="font-mono text-[11px] text-[#09090B] dark:text-[#7DD3FC]">{s.name}</span>
                    <span>{s.role}</span>
                  </div>
                ))}
              </div>
              <p className="leading-relaxed">
                Because TDLib uses native MTProto instead of the Bot API, uploads and streams support up to <strong className="text-[#09090B] dark:text-[#F5F5F7]">2 GB per file</strong> directly inside the user&rsquo;s private Saved Messages.
              </p>
            </div>
          )}
        </div>
      </div>

      <aside className="lg:col-span-4 rounded-2xl border border-black/[0.06] dark:border-white/[0.06] bg-white dark:bg-[#121215] p-5 space-y-4">
        <div className="aspect-square w-full overflow-hidden rounded-2xl bg-[#09090B]">
          <img
            src={HYBRID_ICON_PREVIEW}
            alt="TeleTube hybrid YouTube and Telegram adaptive app icon"
            referrerPolicy="no-referrer"
            className="h-full w-full object-cover"
          />
        </div>
        <div className="space-y-1">
          <h3 className="font-display text-sm font-semibold text-[#09090B] dark:text-[#F5F5F7]">
            TeleTube for Android
          </h3>
          <p className="text-xs leading-relaxed text-[#63636A] dark:text-[#8E8E93]">
            Monochrome obsidian studio interface combining a play triangle and paper plane. Prebuilt TDLib AARs keep APK builds fast with 16 KB page alignment for Android 15.
          </p>
        </div>
        <div className="border-t border-black/[0.06] dark:border-white/[0.06] pt-3 space-y-1.5 text-xs text-[#63636A] dark:text-[#8E8E93]">
          <div className="flex justify-between">
            <span>Package ID</span>
            <span className="font-mono text-[#09090B] dark:text-[#F5F5F7]">com.teletube.app</span>
          </div>
          <div className="flex justify-between">
            <span>Telegram Protocol</span>
            <span className="font-mono text-[#09090B] dark:text-[#7DD3FC]">TDLib (OTP · 2 GB)</span>
          </div>
          <div className="flex justify-between">
            <span>Save Folder</span>
            <span className="font-mono text-[#09090B] dark:text-[#F5F5F7]">Downloads/TeleTube</span>
          </div>
          <div className="flex justify-between">
            <span>Player Engine</span>
            <span className="font-mono text-[#09090B] dark:text-[#F5F5F7]">Media3 ExoPlayer</span>
          </div>
        </div>
      </aside>
    </div>
  );
}
