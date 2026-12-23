# Changelog

All notable changes to **Folio** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.2.0] - 2026-12-23

### Added
- Forced in-app updater that downloads and installs the latest GitHub Release.

### Changed
- Releases are signed with a fixed key from repository secrets. Versions 1.1.0 and older must be uninstalled once before installing this one.

## [1.1.0] - 2026-12-23

### Added
- Huawei Gallery style Albums screen with search bar, "All photos" hero card, "Videos" album and 2/3 column layout toggle.
- New album creation that moves selected photos and videos into `Pictures/<name>`.
- Fast scroller on photo grids and system back navigation.

### Changed
- Pure black theme with blue accent and four tabs: Photos, Albums, Highlights and Discover.
- Photo grids use four edge-to-edge columns.
- AI Search and Map moved into Discover; Collage and Movie Maker moved into Highlights.
- Hidden albums, trash and Synology sync moved into the overflow menu; long-press an album to hide it.

## [1.0.0] - 2026-12-22

### Added
- Complete Android gallery app built with Jetpack Compose and Material 3 (`com.folio`).
- `AndroidManifest.xml` with media, location, network, and biometric permissions plus `FileProvider` configuration.
- Media timeline, albums, full-screen viewer, slideshow, and trash management backed by `MediaStore`.
- Synology Drive background upload sync via the File Station API using `WorkManager` and `EncryptedSharedPreferences`.
- Huawei built-in photo/video editor integration (with system `ACTION_EDIT` and in-app adjustments fallback).
- On-device AI photo search (ML Kit Image Labeling) and face grouping / People albums (ML Kit Face Detection).
- Interactive Map View plotting geotagged photos using EXIF GPS metadata and OpenStreetMap (`osmdroid`).
- Collage Maker (multi-layout grid renderer saved to `Pictures/Folio/Collages`) and Movie Maker (H.264 `.mp4` slideshow encoder via `MediaCodec`/`MediaMuxer` saved to `Movies/Folio`).
- Hidden Albums vault protected by biometric/device credential lock or PIN.
- Automated versioned GitHub Releases (`vX.Y.Z`) with attached APK driven by `VERSION.txt` and `CHANGELOG.md`.