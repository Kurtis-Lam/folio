# Folio

A clean, modern Android photo and video gallery built with Jetpack Compose and Material 3, with private background sync to **Synology Drive**.

## Features

- **Timeline & Albums** — Browse your photos and videos in a fast, organized layout
- **Viewer & Slideshow** — View media full-screen or play slideshows
- **Trash** — Manage deleted items directly from `MediaStore`
- **Synology Drive Sync** — Automatically back up media to your NAS in the background using WorkManager and the File Station API
- **Secure Credentials** — Stores sync credentials securely with AndroidX `security-crypto`
- **Adaptive & Themed Icon** — Includes Android 13+ monochrome launcher icon support

## Tech Stack

- **Kotlin 2.0** & **Jetpack Compose** (Material 3)
- **Android Gradle Plugin 8.7.3** (minSdk 30, targetSdk 35)
- **WorkManager** — Background media sync
- **OkHttp** — Synology Drive / File Station API client
- **Coil** (`coil-compose` & `coil-video`) — Image and video loading
- **AndroidX Security Crypto** — Encrypted credential storage

## Project Structure

```text
.
├── .github/workflows/build.yml   # Builds a debug APK on push and uploads folio-apk
├── build.gradle.kts              # Android app build configuration (com.folio)
├── settings.gradle.kts           # Gradle project settings (Folio)
├── gradle.properties             # AndroidX & JVM memory settings
└── src/
    └── main/
        └── res/
            ├── values/strings.xml
            ├── mipmap-anydpi-v26/
            │   ├── ic_launcher.xml
            │   └── ic_launcher_round.xml
            └── drawable/
                ├── ic_launcher_background.xml
                ├── ic_launcher_foreground.xml
                └── ic_launcher_monochrome.xml
```

## Building

Requires **JDK 17** and **Gradle 8.9** (or Android Studio):

```bash
gradle assembleDebug
```

Debug APKs are also built automatically on every push via GitHub Actions and uploaded as the `folio-apk` artifact.

## License

This project is licensed under the [MIT License](LICENSE).
