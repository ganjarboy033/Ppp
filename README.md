# Mori (Android — Kotlin & Jetpack Compose)

**Save anything, from anywhere.**  
Native Material 3 Android rewrite of **Mori**, built in Kotlin with Jetpack Compose, Room, DataStore, OkHttp, Jsoup, Coil, and Media3.

## Features
- **Multi-Platform Link Analyzer**: Supports TikTok, Instagram, YouTube, X/Twitter, Facebook, Pinterest, Spotify, Apple Music, RedNote, Douyin, Bilibili, Threads, Bandcamp, Pixiv, Reddit, and TeraBox share text parsing, with single-link, carousel PDF export, and Batch Queue modes.
- **Quick Save Share Sheet (`ShareActivity`)**: Share any link from external apps directly to Mori for instant stream analysis and background download.
- **Background Download Queue & Foreground Service**: Concurrent queue with retry logic, anti-403 header guard, MediaStore / custom SAF folder output, floating progress bubble, and completion chimes/haptics.
- **Offline Gallery & Fullscreen Player**: Scoped storage scanner (`MediaStore`, custom SAF folder, and app downloads), category filters, sort controls, favorites sync, zoomable image viewer, PDF page renderer, and ExoPlayer video/audio playback.
- **10-Tool Utility Suite**: Video Compressor, Video-to-Audio (M4A), FPS Converter (Media3 Transformer), Image Converter (JPEG/PNG/WebP), PDF Compressor, Web Media Sniffer + Live Browser Capture, Safelinku Resolver, TikTok User Finder, Anime Scene Search (`trace.moe`), and Username Availability Checker.
- **History & Privacy Lock**: Local Room history database with incognito mode, auto-retention cleanup, and 4-digit PIN / Biometric tab locking.
- **Adaptive Editorial UI**: Warm paper-cream and obsidian dark palettes, 8 interactive live canvas backgrounds, customizable fonts, corner radius, glassmorphism, and responsive `NavigationBar` / `NavigationRail`.
