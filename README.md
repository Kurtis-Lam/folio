# Folio

A clean, modern Android photo and video gallery built with Jetpack Compose and Material 3, with private background sync to **Synology Drive**.

## Features

- **Timeline & Albums** — Browse photos and videos in a fast grid, view full-screen, play slideshows, and manage Trash via `MediaStore`.
- **Huawei Built-in Editor Integration** — Launches Huawei's native photo/video editor (`com.huawei.photos`, `com.android.gallery3d`, `com.huawei.videoeditor`) directly when installed, with system `ACTION_EDIT` and an in-app photo adjustment editor (rotate, brightness, contrast, saturation, filters) as fallbacks.
- **AI Search & Face Grouping** — 100% on-device photo labeling (ML Kit Image Labeling) and face clustering into named People groups (ML Kit Face Detection).
- **Map View** — Plots geotagged photos on an interactive OpenStreetMap (`osmdroid`) using EXIF GPS metadata.
- **Collage & Movie Maker** — Create multi-layout photo collages (`Pictures/Folio/Collages`) and export H.264 `.mp4` slideshow movies with Crossfade, Ken Burns, or Slide transitions (`Movies/Folio`).
- **Hidden Albums Vault** — Hide albums or individual items behind Biometric / device credential lock or PIN, stored with AndroidX `security-crypto`.
- **Synology Drive Sync** — Automatically back up media to your NAS in the background via the File Station API and `WorkManager`.
- **Adaptive & Themed Icon** — Includes Android 13+ monochrome launcher icon support.

## Tech Stack

- **Kotlin 2.0** & **Jetpack Compose** (Material 3)
- **Android Gradle Plugin 8.7.3** (`minSdk 30`, `targetSdk 35`, JDK 17)
- **ML Kit** (`image-labeling`, `face-detection`) — On-device AI search & face grouping
- **osmdroid** — Interactive OpenStreetMap view (no API key required)
- **MediaCodec & MediaMuxer** — Native H.264 `.mp4` movie rendering
- **WorkManager**, **OkHttp**, **Coil**, **Biometric**, **Security Crypto**, **ExifInterface**

## Building & Releases

```bash
gradle assembleDebug
```

App versioning is driven by [`VERSION.txt`](VERSION.txt) and [`CHANGELOG.md`](CHANGELOG.md) (see [`AGENTS.md`](AGENTS.md)). Pushing to `main` builds the debug APK and automatically publishes a `vX.Y.Z` GitHub Release with the APK attached whenever `VERSION.txt` is bumped.

## License

This project is licensed under the [MIT License](LICENSE).
