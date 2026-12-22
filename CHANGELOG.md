# Changelog

All notable changes to **Folio** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
