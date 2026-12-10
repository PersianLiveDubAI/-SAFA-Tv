# SAFA TV 1.4.0 — Crystal Turquoise

Android IPTV player built with Kotlin, Jetpack Compose and AndroidX Media3.

## Playlist input

- M3U/M3U8 URL
- M3U/M3U8 file selected with Android Storage Access Framework
- Folder containing M3U/M3U8/TXT playlist files

No channel catalogue or country playlist is loaded automatically. The Cloudflare Worker has no `/channels` route.

## Gemini backend

All app-side Gemini requests use the configured Cloudflare Worker. The Android app does not store or send a Gemini API key.

Required Worker secret:

```bash
npx wrangler secret put GEMINI_API_KEY
npx wrangler deploy
```

Check `WORKER_URL` in `src/main/java/com/safatv/app/MainActivity.kt` and update it if the deployment URL differs.

Endpoints used by the app:

- `POST /health` — performs a real text-generation test against Gemini
- `POST /generate` — text response
- `POST /translate` — Persian translation
- `POST /speech` — text-to-speech
- `POST /dub` — audio transcription/translation plus synthesized speech

`GET /health` only reports Worker availability; the app uses `POST /health` for the actual Gemini connection indicator.

## Build

Open the project in Android Studio or run:

```bash
gradle test assembleDebug
```

The GitHub Actions workflow also checks Worker JavaScript syntax and builds the debug APK.
