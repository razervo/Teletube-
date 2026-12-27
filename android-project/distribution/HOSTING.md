# Free Non-GitHub Distribution & Release Signing Guide

## 1. Generate Your Permanent Release Keystore (One Time)
Run this locally on your computer and store a secure backup (never commit `.jks` files to git):

```bash
keytool -genkeypair -v \
  -keystore teletube-release.jks \
  -alias teletube \
  -keyalg RSA -keysize 4096 -validity 10000
```

Encode the keystore to Base64 for GitHub Secrets:
- macOS: `base64 -i teletube-release.jks | pbcopy`
- Linux: `base64 -w 0 teletube-release.jks`
- Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("teletube-release.jks"))`

## 2. Configure GitHub Repository Secrets & Variables
**Secrets** (Settings → Secrets and variables → Actions → Secrets):
- `RELEASE_KEYSTORE_BASE64` — Base64 output from step 1
- `RELEASE_STORE_PASSWORD` — Keystore password
- `RELEASE_KEY_ALIAS` — `teletube` (or your alias)
- `RELEASE_KEY_PASSWORD` — Key password

**Optional Variables** (Settings → Secrets and variables → Actions → Variables):
- `APP_ID` — Defaults to `com.teletube.app`
- `DISTRIBUTION_BASE_URL` — e.g. `https://teletube.pages.dev`
- `UPDATE_MANIFEST_URL` — e.g. `https://teletube.pages.dev/update.json`

## 3. Publish a Signed Release Bundle
Push a tag (`git tag v1.0.0 && git push origin v1.0.0`) or run the workflow manually in GitHub Actions. Download the `TeleTube-v1.0.0-release-portal` artifact containing:
- `index.html` (dark charcoal, red & sky-blue download portal)
- `update.json` (version metadata, ABI URLs, byte sizes, SHA-256 checksums)
- `SHA256SUMS.txt`
- `apks/TeleTube-v1.0.0-*.apk` (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`, `universal`)

## 4. Telegram Phone + OTP Login Setup (One-Time Builder Config)
End users **never** enter API keys, Bot Tokens, or Chat IDs — they simply enter their phone number, OTP code, and optional 2FA password. To enable Telegram login in your APK builds, add these two secrets once from [my.telegram.org](https://my.telegram.org):
- `TELEGRAM_API_ID` — Numeric app ID from `my.telegram.org`
- `TELEGRAM_API_HASH` — App hash string from `my.telegram.org`

Because TeleTube uses TDLib (MTProto) directly, users can search MP3/video across Saved Messages, chats, and global Telegram and upload/stream files up to **2 GB** per file.

## 5. Host Freely Without Google Play or GitHub
Upload the contents of the `release-portal` folder to any free static HTTPS host (Cloudflare Pages, Netlify Drop, or your own HTTPS server). Users check for future signed updates in **TeleTube → Settings → Check for Updates**.
