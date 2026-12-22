![Memories Banner](app/src/main/res/drawable/login_banner.jpg)

# Memories

**Memories** is a Jetpack Compose Android app for backing up, organizing, and browsing your photos and videos using Telegram Saved Messages via TDLib.

## Features

- **Google Photos–Style Timeline**: Default Large Icons grid (pinch to switch between Large, Medium, and Small icons) grouped by **Month** and **Day**, sorted by original EXIF creation date with the latest media on top.
- **Auto-Sync (`DCIM/Camera`)**: Automatically detects and backs up new photos and videos from `DCIM/Camera`, skipping already-uploaded files, 2 GB+ files, and items deleted in the app.
- **Backup & Queue Indicators**: Each tile displays a lower-left backed-up (`CloudDone`) or local-only (`CloudOff`) icon, plus a queued (`Schedule`) or circular progress indicator during uploads, with live status bar notifications and upload cancellation.
- **Memories**: Surfaces throwback photos from the same 3-day window last year.
- **Locked Folder**: Biometric/device-credential protected space for private photos and videos, hidden from the main Photos timeline.
- **Media Preview & EXIF Info**: Pinch-to-zoom image viewer, Media3 ExoPlayer video streaming, native Android Share, and a swipe-up Media Information sheet showing Creation Date, Uploaded Date, Resolution, Camera, Location (with Google Maps link), Size, MIME Type, and Backup Status.
