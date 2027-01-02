# Changelog

All notable changes to **Folio** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.12.0] - 2027-01-02

### Changed
- **Mandatory NAS linking:** Folio now requires linking to a Synology NAS before entering the gallery. If not connected, a full-screen setup form lets you enter your NAS details, toggle **Upload on Wi-Fi only**, and immediately upload your photos on connect.
- **NAS tab shows settings:** The **NAS** bottom-bar tab now displays the Synology NAS settings screen directly (including **Disconnect NAS** to unlink or switch servers).
- **Albums tab shows NAS photos:** The **Albums** tab now displays your Synology NAS photos and subfolders using the existing Albums UI, with streaming photo/video playback and **Save to phone** in the viewer.
- Preserved your chosen **Upload on Wi-Fi only** toggle value on initial NAS connect instead of forcing it back on.

## [1.11.0] - 2027-01-02

### Changed
- Made **NAS** the default first tab in the bottom bar.
- Unconfigured **NAS** tab now shows a **Connect** button (and header action); when connected, it shows the DS file–style browser with a **Settings** icon and live sync status bar with a quick **Sync** action.
- Defaulted Synology sync to **Wi-Fi only**, **Auto-Sync enabled**, **Instant upload for new photos enabled**, and **initial full library upload** (`syncNewOnly = false`) on first connect.
- Updated `SyncScheduler.syncNow` to respect the **Upload on Wi-Fi only** rule so queued photos (including shots taken on mobile data) automatically sync as soon as Wi-Fi connects.
- Reloaded NAS configuration automatically after returning from settings.

### Added
- **Create Folder** recovery button when the NAS remote folder returns Synology error `408` (folder does not exist yet).
- Progress updates and automatic session re-login during large first-time uploads in `SynologySyncWorker`.

## [1.10.0] - 2027-01-01

### Added
- **DS file–style NAS Browser tab (`NAS`)** to browse Synology NAS folders, thumbnails, full-resolution photos, and streaming videos directly without downloading them to local storage.
- **Save to phone** action in the NAS viewer to explicitly download a single photo or video into `Pictures/Folio` or `Movies/Folio`.
- **In-app Camera button** in Photos and NAS that immediately saves a local copy and queues it for Synology NAS upload using your configured network rules.
- **Instant upload for new photos** (`MediaStore` `ContentUriTrigger` watcher) and **Upload new photos only** toggles in Synology Drive Sync settings, alongside the existing **Upload on Wi-Fi only** and 6-hour background auto-sync options.

### Changed
- Switched Synology uploads in `Sync.kt` to stream media via OkHttp `RequestBody` so large videos upload reliably without loading entire files into memory.
- Re-arms the `MediaStore` watcher after every sync run when instant camera sync is enabled.

## [1.9.1] - 2026-12-29

### Fixed
- Fixed clipped button text and off-screen horizontal overflow in the photo editor's **Mask** adjustment bar.
- Added **Brush** and active adjustment labels next to the **Mask** sliders.

## [1.9.0] - 2026-12-29

### Added
- **Built-in video editor** (AndroidX Media3): multi-clip timeline with trim, split, reorder, duplicate and replace, undo/redo and drafts.
- Speed 0.1x–10x with 8 speed curves, reverse, freeze frame, rotate, mirror, flip, crop, straighten, fit/fill, canvas ratios and backgrounds.
- 22 filters, 13 colour adjustments, 19 effects, 13 transitions, zoom animation, chroma key, 6 masks and opacity.
- Text, emoji stickers, shapes, photo and video picture-in-picture, in/out/loop animations, captions with `.srt` import.
- Music, sound effects, voiceover, text to speech, audio extraction, fades, voice changer, beat detection and cut-to-beat.
- Export to MP4 (480p to 4K, 24/30/60 fps, H.264 or HEVC) or GIF, and save a cover frame.
- **Photo editor:** tone curves, HSL mixer, text/sticker/shape layers, undo/redo, hold to compare, histogram, auto enhance, Whites, Blacks, Hue and Grain, filter strength, and save format/size/quality options.

### Changed
- **Edit** now opens Folio's own editor for photos and videos. Petal Clip is no longer launched; other editors remain under **More → Open in another editor**.
- The photo editor tool bar scrolls sideways so it fits narrow phones.
- The **All Photos** album cover shows the newest photo instead of a mosaic.

## [1.8.0] - 2026-12-27

### Added
- **Clarity** (midtone local contrast) and **Dehaze** (Dark Channel Prior atmospheric haze removal / mist addition) adjustments in the photo editor.
- **Exposure** support in local **Mask** adjustments.

### Changed
- Placed **Exposure**, **Highlights**, **Shadows**, **Clarity**, and **Dehaze** at the front of the photo editor's **Adjust** strip and expanded **Exposure** range to ±2.0 EV.

## [1.7.1] - 2026-12-26

### Changed
- Always show the **Reset** button in the top right of **Select album cover** so users can reset an album cover back to its latest image at any time.

## [1.7.0] - 2026-12-26

### Added
- **Blur** editor tool replacing Mosaic, with **Whole** image blur, **Radial** focus blur (adjustable strength, focus radius, and draggable center), and **Brush** blur with Undo.
- Expanded **Adjust** controls with **Exposure**, **Highlights**, **Shadows**, **Vibrance**, **Warmth**, **Tint**, **Fade**, **Sharpness**, and **Vignette**, plus live value readouts, active-change dots, and Reset / Reset all controls.
- Full **Color palette** picker in **Doodle** with a 2D saturation/value square, hue rainbow slider, editable hex code input, and curated swatch grid.
- Custom album cover picker (**Change album cover** / **Select album cover**), with automatic fallback to the latest image in the album when no custom cover is set or if it is removed.
- Album overflow actions matching the gallery workflow: **Sort** (**Time shot**, **Time created**, **File name**, **File size** with direction toggle and Reset), **Change album cover**, **Hide this album** (with "Don't remind me again" confirmation sheet), and **Show date** grouping.
- **Hidden vault lock** settings with a dedicated Keystore-backed strong biometric (fingerprint) lock invalidated on biometric enrollment changes, customizable prompt title/subtitle, per-hidden-album locking toggle, key re-bind option, and a salted SHA-256 custom **Vault PIN** fallback.

### Changed
- Album covers always resolve to the latest image (`timeMs`) when no valid custom cover is selected, across Albums, More albums, Others, Sort albums, and Hidden items.
- Hidden items and Vault PIN prompts now use Folio's dark bottom-sheet styling, and hidden albums can be opened directly from Hidden items.

### Removed
- **Auto retouch** tool from the photo editor.
- **Mosaic** tool from the photo editor.

## [1.6.0] - 2026-12-25

### Added
- Brush-based local masks in the photo editor with per-mask brightness, contrast, and saturation controls.

## [1.5.0] - 2026-12-24

### Added
- In-app video playback in the viewer with play/pause, seek bar, mute toggle, and automatic pause on swipe or background.
- Persistent face and scan caching so Discover scans all photos incrementally without re-scanning already indexed images.

### Changed
- Discover now automatically scans all photos in the library for people (previously capped at 120 photos and manual trigger only).
- Tapping **Edit** on a photo opens Huawei's built-in photo editor when installed, falling back to Folio's editor (also available under **More → Edit in Folio**).
- Tapping **Edit** on a video launches **Petal Clip** (`com.huawei.videoeditor`).

### Removed
- **Highlights** tab and `HighlightsUi.kt` (navigation now has Photos, Albums, and Discover).

## [1.4.0] - 2026-12-23

### Added
- Selection mode with item checkboxes, preview, select all and a Share, Compare, Create, Delete and More bar.
- Compare view for two to four photos.
- Share sheet with previews, privacy options, app targets, Huawei Share, Copy and Print.
- Photo details panel with exposure data, histogram, device model and path.
- On-device "Extract text" for photos.
- Editor tools for crop, straighten, rotate, mirror, auto retouch, adjust, filter, doodle and mosaic.
- Save as new or replace original, with replaced originals moved to Recently deleted.
- Optional media management access so deleting and replacing need no second system prompt.

### Changed
- The viewer is redesigned with swipe paging, date and place header, and a Share, Favourite, Edit, Delete and More bar.
- Edit opens Folio's editor for photos. Other editors are under More.
- Delete and discard confirmations use bottom sheets.

### Fixed
- Edited photos keep their orientation, capture date and location metadata.

## [1.3.0] - 2026-12-23

### Added
- Photos timeline grouped by day with place names, item counts, search bar and map shortcut.
- All photos mosaic cover, "More albums" list, "Others" albums and "Recently deleted" entry on the Albums screen.
- Sort albums screen with drag-to-reorder and sorting by name or item count.
- "My favourites" album and a favourite button in the viewer.
- Settings and About screens.
- Highlights memory cards that play as slideshows.
- Discover screen with Create story, Petal Clip and Create collage tiles, plus People, Places and Miscellaneous rows.
- Slide transitions between screens.

### Changed
- Albums overflow menu now lists Sort albums, Hidden items, Settings and About.
- Hidden items, Recently deleted and the New album dialog are redesigned.
- Hidden items asks for authentication each time it holds content.
- Media is ordered by capture time.
- Synology Drive sync moved into Settings.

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