![Memories Banner](app/src/main/res/drawable/login_banner.jpg)

# Memories

**Memories** is a Jetpack Compose Android app for backing up, organizing, and browsing your photos and videos using Telegram Saved Messages via TDLib.

## Features

- **Google Photos–Style Timeline**: Large Icons default grid (pinch to switch between Large, Medium, and Small icons) grouped by **Month** and **Day**, sorted by original EXIF creation date with the latest media on top, plus day-level location subtitles and a draggable **Month/Year scrollbar** with haptic feedback.
- **Auto-Sync (`DCIM/Camera`)**: Automatically detects and backs up new photos and videos in the foreground and every 15 minutes in the background via `WorkManager`, skipping already-uploaded files, `2 GB+` files, and items deleted in the app.
- **Live Upload & Download Notifications**: Status bar progress notifications with **Cancel** support for uploads, and **Open Folder** support for downloads saved to `Pictures/Memories` with full EXIF metadata preserved.
- **Multi-Select Batch Actions**: Long-press any cloud item to select multiple items (or **Select All** / per-day checkboxes) for batch **Download**, **Move to Locked** / **Unlock**, or **Delete** with confirmation dialogs.
- **Memories**: Surfaces throwback photos from the same 3-day window last year.
- **Locked Folder**: Automatically triggers biometric/device-credential authentication when opened, keeping private photos and videos hidden from the main Photos timeline.
- **Media Preview & EXIF Info**: Pinch-to-zoom image viewer, Media3 ExoPlayer video streaming, **3-dots** options menu (Share, Media Info, Download, Lock/Unlock, Delete, Back up now), and a swipe-up **Media Information** sheet with Creation Date, Uploaded Date, Resolution, Camera, Location name, an interactive **OpenStreetMap** mini-map, Size, MIME Type, and Backup Status.
- **Account Keep-Alive**: Automatically sets Telegram's account inactivity TTL to **18 months** and maintains `online = true` on startup.

## Privacy & Security

- **Stored Exclusively in Your Telegram Saved Messages**: All backed-up photos and videos are uploaded directly from your device to your own private Telegram **Saved Messages** chat using the official Telegram Database Library (**TDLib**).
- **No Third-Party Servers & Zero Developer Access**: Memories does not use any external backend, database, or intermediary server. No one else—including the developer—can view, access, or collect your photos, videos, or account credentials.
- **Direct Telegram Authentication**: Login (phone number, Telegram verification code, and optional 2FA password) is handled directly with Telegram's servers via TDLib, and your session data stays locally on your device.
- **Locked Folder Protection**: Private photos and videos moved to **Locked** are hidden from the main **Photos** timeline and require your device's biometric or PIN authentication to open.
- **Open Source**: The entire codebase is publicly available in this repository so you can inspect and verify how your media is handled.
