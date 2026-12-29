# AGENTS.md

Instructions for AI coding agents and LLMs working on **Folio**.

## Release & Versioning Rules (REQUIRED)

Before finishing **any** code or feature change to this repository, you **MUST**:

1. **Bump `VERSION.txt`**:
   - `VERSION.txt` contains a single Semantic Versioning string (`MAJOR.MINOR.PATCH`, e.g., `1.0.0`).
   - Bump `PATCH` for bug fixes/small tweaks, `MINOR` for new features, and `MAJOR` for breaking changes.
   - `build.gradle.kts` reads `VERSION.txt` automatically to populate Android `versionName` and `versionCode`.
2. **Update `CHANGELOG.md`**:
   - Add a new `## [X.Y.Z] - YYYY-MM-DD` section at the top of `CHANGELOG.md` matching the exact version in `VERSION.txt`.
   - Summarize changes under `Added`, `Changed`, `Fixed`, or `Removed`.
3. **Automated GitHub Release**:
   - Pushing to `main` triggers `.github/workflows/build.yml`.
   - The workflow builds the APK (`gradle assembleDebug`) and checks whether tag `v<VERSION>` exists.
   - If `v<VERSION>` does not exist yet, GitHub Actions automatically creates tag `v<VERSION>` and publishes a GitHub Release with the release notes from `CHANGELOG.md` and the built APK (`folio-v<VERSION>-debug.apk`) attached.

## Signing and In-App Updates (REQUIRED)

- Every release must be signed with the same key, stored in the `FOLIO_KEYSTORE_BASE64` and `FOLIO_KEYSTORE_PASSWORD` repository secrets (PKCS12, alias `folio`). Changing it breaks updates for installed apps.
- `Updater.kt` forces an update when the latest GitHub Release is newer than the installed version. It relies on the `vX.Y.Z` tag and the `folio-vX.Y.Z-debug.apk` asset name.

## Git Commit Rules (REQUIRED)

- Always make **per-file commits** (one file per commit; never squash multiple files into a single commit).
- Do not include comments, extra commentary, or any AI/session metadata (such as session IDs, tool attributions, or `Co-Authored-By` trailers) in commit messages.

## Project Overview

- **Package / Application ID**: `com.folio`
- **Tech Stack**: Kotlin 2.0, Jetpack Compose (Material 3), Android Gradle Plugin 8.7.3, minSdk 30, targetSdk 35, JDK 17.
- **Key Source Files** (`src/main/java/com/folio/`):
  - `MainActivity.kt` — Navigation shell, delete/share/edit flows and the Map, Create Collage/Movie and Sync Settings screens.
  - `GalleryUi.kt`, `PhotosUi.kt`, `AlbumsUi.kt`, `DiscoverUi.kt`, `LibraryUi.kt` — Shared components and the Photos, Albums, Discover, Hidden items, Recently deleted, Settings and About screens.
  - `ViewerUi.kt`, `SelectionUi.kt`, `ShareUi.kt`, `EditorUi.kt` — Photo viewer and slideshow, selection bar and bottom sheets, share sheet, and photo editor.
  - `Places.kt` — Cached reverse geocoding of photo locations.
  - `Media.kt` — `MediaStore` loader for photos, videos, albums, trash, and EXIF GPS metadata.
  - `Sync.kt` — Synology Drive File Station API client, `EncryptedSharedPreferences` config, and `WorkManager` background sync worker.
  - `Editor.kt` — External editor launcher (`com.huawei.photos` / `com.android.gallery3d`, system `ACTION_EDIT` fallback) and the in-app photo editor's rendering and export.
  - `PhotoPro.kt`, `PhotoProUi.kt`, `Looks.kt` — Curves, HSL, grain, auto enhance, layers and the shared filter colour matrices.
  - `VideoModel.kt` — Video project model, timeline maths, undo history, beats, captions and draft serialisation (pure Kotlin).
  - `VideoGl.kt` — GLSL compositor shared by preview and export.
  - `VideoPreview.kt`, `VideoExport.kt` — Live preview (ExoPlayer + GLSurfaceView) and Media3 Transformer export.
  - `VideoRender.kt`, `VideoTools.kt`, `SoundFx.kt`, `GifEncoder.kt` — Overlays, frame decoding, reverse/freeze/voice/speech tools, sound effects and GIF output.
  - `VideoEditorUi.kt`, `VideoTimelineUi.kt`, `VideoPanelsUi.kt`, `VideoAddPanelsUi.kt` — Video editor screen, timeline and tool panels.
  - `AiFeatures.kt` — On-device ML Kit Image Labeling (AI Search index) and ML Kit Face Detection + clustering (Face Grouping / People).
  - `CreativeTools.kt` — Collage Maker (multi-layout `Bitmap` export) and Movie Maker (H.264 `.mp4` encoder via `MediaCodec` + `MediaMuxer`).
  - `HiddenVault.kt` — Encrypted hidden albums/items store with BiometricPrompt + PIN authentication.

## Build & Verification

```bash
gradle assembleDebug
```

Keep dependencies lightweight and self-contained (no paid API keys required to build or run).