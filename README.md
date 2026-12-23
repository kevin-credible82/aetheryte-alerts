# Aetheryte Alerts

An unofficial Android fan app for Final Fantasy XIV players: seasonal events, maintenance notices, reset countdowns, and Gold Saucer timers — with local notifications that actually remind you *before* things end.

Built because the official companion app charges a subscription on top of the game subscription and still doesn't warn you before maintenance. This one doesn't charge a subscription at all.

## Features
- **Events** — current seasonal events with time-left bars, from Lodestone news/topic feeds with offline cache + bundled seed fallback; tap a card to open the Lodestone notice
- **Maintenance alerts** — exact-alarm notifications 1 hour before and at start, per-category toggles (events ending / maintenance / Fashion Report judging), in-app list of armed alerts so you can verify what's scheduled
- **Saucer** — GATE countdowns (every 20 minutes), Mini/Jumbo Cactpot timers, Fashion Report judging countdown
- **Resets** — daily/weekly/GC turn-in countdowns computed locally in your timezone
- **Character** — look up public Lodestone characters (name + server search), save multiple characters/alts, portraits and job levels, auto-refresh on open. No Square Enix login, ever
- Dark (Crystal) + light (Clean Modern) themes auto-switching with system; alarms survive reboot

## How it works
Pure Java, zero dependencies, programmatic UI. Data comes from the public Lodestone Atom feeds (`news.xml` / `topics.xml`) and public character pages; notifications use `AlarmManager` exact alarms with a boot receiver to re-arm after restart. Event-date parsing from feed text is best-effort, with seed entries covering known windows.

## Build
`./build.sh` — manual aapt2 + javac + d8 + zipalign + apksigner, no Gradle. Needs JDK 17 and Android platform/build-tools 34; point `TOOLS` in `build.sh` at your SDK. minSdk 29 / targetSdk 34 (API 36 + .aab planned for Play Store).

## Roadmap
Play Store release (no subscription — light ads + one-time Pro + tip jar), Ocean Fishing timers, Eorzea time/weather.

*Unofficial fan project. Not affiliated with Square Enix. FINAL FANTASY XIV © SQUARE ENIX. No game assets are used; name and icon are original.*
