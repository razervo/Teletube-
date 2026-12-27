# TeleTube (Android · Kotlin + Jetpack Compose)

TeleTube (`com.teletube.app`) is a clean, obsidian-dark Android media converter, searcher, cloud drive, and player.

## Key Capabilities

- **Unified Search (`Search` tab)**: Switch cleanly between **YouTube & Links** (video, playlist, and music link search) and **Telegram** (MP3/audio and video search across Saved Messages, personal chats/channels, and global Telegram).
- **Direct Online Preview & File Selection**: Stream any YouTube or Telegram result online before downloading. Pick exact file formats (`MP3 320`, `M4A`, `1080p / 720p / 480p MP4` with approximate sizes) or multi-select playlist/search items for batch download.
- **Background Downloads for Both Sources**: Both YouTube conversions (`yt-dlp` / `ffmpeg` / `aria2c`) and Telegram downloads/uploads (`TDLib`) run inside `DownloadForegroundService` with Pause, Resume, Cancel, Retry, Wi-Fi-only mode, and concurrency limits (`1–3` jobs).
- **Telegram Phone + OTP Login (Zero Bot API)**: End users only enter their phone number, OTP code, and optional 2FA password. Powered by prebuilt multi-ABI TDLib AARs (`io.github.tdlib-android:core` & `ktx`) with up to **2 GB** per file in private **Saved Messages**.
- **Dedicated `Player` Tab & Organizer (`Library` tab)**: Full Media3 ExoPlayer stage with slim mini-player bar, `TdLibStreamDataSource` partial-byte streaming, nested folders with breadcrumbs, custom playlists, and reordering.
- **Safe Retention Toggle**: In Settings, choose **Keep local copy after Telegram upload** or **Auto-delete local file after Telegram upload** (deletes only after TDLib verifies the uploaded message and size).

## One-Time Developer Setup (for APK Builders)

End users **never** enter API keys, Bot Tokens, or Chat IDs. To enable Telegram OTP sign-in in compiled APKs, the app builder adds one app ID/hash pair from [my.telegram.org](https://my.telegram.org):

1. In GitHub → **Settings → Secrets and variables → Actions**, add:
   - `TELEGRAM_API_ID`
   - `TELEGRAM_API_HASH`
2. Or pass them locally when building:
   ```bash
   ./gradlew assembleRelease -PTELEGRAM_API_ID=123456 -PTELEGRAM_API_HASH=your_hash
   ```
3. Run the **Build & Release TeleTube APKs** GitHub Actions workflow.
