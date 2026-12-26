# Changelog

All notable changes to Big Dick Radio are documented here and bundled directly into each APK build.

## v5.21 (build 71) — 2026-12-26
- feat(ai-doom): add AI World Domination section

## v5.20 (build 70) — 2026-12-26
- feat(soundboard): add Good Morning Howard Stern soundboard

## v5.19 (build 69) — 2026-12-26
- feat(ui): add support for refreshing missing update release notes

## v5.18 (build 68) — 2026-12-26
- feat(cuntybets): replace Radio Rumble with CuntyBets live football betting

## v5.17 (build 67) — 2026-12-26
- feat: add picture-in-picture support for video player

## v5.16 (build 66) — 2026-12-26
- feat(status): add Discord-style status bar, picker, and status manager

## v5.15 (build 65) — 2026-12-26
- fix(config): fall back to default Supabase key when .env.example placeholder is used

## v5.14 (build 64) — 2026-12-26
- chore(security): harden .gitignore, sanitize .env.example, scrub test PII, remove CI log

## v5.13 (build 63) — 2026-12-26
- Return insertedRaw from SupabaseClient.addQueueItem runApi lambda
- Fix KDoc nested comment in SupabaseClient and Custom Tabs session binder extra
- Remove leftover google-services Gradle plugin declaration
- Migrate Android app directly to Supabase Auth, PostgREST, Realtime, and synced Radio Web URL

## v5.12 (build 62) — 2026-12-26
- Add YouTube search omnibar with autocomplete previews and FM radio auto-stop

## v5.11 (build 61) — 2026-12-25
- feat: add swipeable navigation and automated changelog generation

## v5.10 (build 60) — 2026-12-25
### Swipe Navigation & Always-On Changelog
- Swipe left and right to switch smoothly between Home, Radio, Chat, Lounge, and Rumble screens.
- Added persistent changelog visible before downloading updates, in a What's New popup after updating, and anytime in App Updates & Settings.
- Automated changelog generation bundled into every APK build and GitHub Release.

## v5.9 (build 59) — 2026-12-24
### Live Soundboard Bar
- Added Going Big Dick and I'm Pissed split soundboard buttons with clip pickers above the studio player.
- Synced live room-wide soundboard audio playback and toast banners across connected devices.

## v5.8 (build 58) — 2026-12-23
### Video Sync & Background Alerts
- Improved big-screen video playback synchronization, auto-advance handling, and one-tap resync controls.
- Hardened background room sync and notification delivery for soundboard and room updates.

## v5.7 (build 57) — 2026-12-22
### In-App APK Updater
- Added automatic in-app APK update checks, header update badges, download progress, and one-tap installation.
- Added notification inbox, snooze/mute controls, and persistent foreground room monitor protection.

## v5.6 (build 56) — 2026-12-20
### Native Android Studio Port
- Native Android studio port of Big Dick Radio (Together On Air) built with Kotlin & Jetpack Compose.
- Live HTTPS radio streaming across 35 built-in stations (Portugal Live, Christmas FM, Japan & Anime, Deep Focus, Talk & News) with shuffle, favorites, sleep timer, and custom station support.
- Watch Queue with voting, sorting, reaction bursts (10+ hall of fame), Live Chat, Recommendations, Lounge status timers, Beer Cheers overlay, Water/Meals/Sleep tracking, Portugal Supermarket Deals, and Radio Rumble Arena.

## v5.5 (build 55) — 2026-12-18
### Responsive Studio Modes
- Mobile & tablet quick bar for Xmas, FFXIV & Party modes.
- Improved idle player slate, status play-by-play lines, and compact responsive cards.
