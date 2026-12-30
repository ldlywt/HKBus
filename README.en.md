# HkBus

[简体中文](README.md)

A free, ad-free Hong Kong public transport arrival app for Android: live ETA for buses (KMB, LWB, Citybus, NLB, MTR Bus), green minibuses, Light Rail and MTR — open it and see how many minutes until the next departure.

- Package: `com.ldlywt.hkbuseta`
- Built with Kotlin + Jetpack Compose (Material 3), minSdk 26 / targetSdk 35
- UI: light grey background, white cards, warm-orange accent (five switchable theme colours), dark mode, system default font

## Features (parity with the React version)

- **Home**: weather warnings, service notices, nearby stop with per-route ETA, saved ETAs, collections (smart-ordered by schedule), saved stops, saved routes
- **Search**: by route number or destination; Bus / MTR / Minibus / Ferry filters, route-number pad, recent searches
- **Stops**: real MapLibre map (OpenStreetMap data), nearby stops, stop search, stop detail with map and every route's ETA, save stops
- **Plan**: point-to-point journey planning with transfers (500 m walking radius); endpoints can be stops, address search (Lands Department) or my location; total time, fare, walking distance and per-leg details
- **Route detail**: route map, stop timeline, per-stop ETA with remarks/platform, save, reverse direction, joint-operator switch, timetable and journey time, official route page, stop dialog (fare/holiday fare), save ETA, pin, add to collection
- **Collections**: saved routes, saved ETAs (Common), saved stops, named collections with weekly schedules, pinned ETA bar
- **Notices**: service notices (notice.hkbus.app), Transport Department special traffic news, HKO weather warnings
- **Mood check-in**: same Emotion feature as the web version, local records, history chart, support links
- **Import/export**: same JSON fields as the web version (file/clipboard) for collections and settings
- **Settings**: three languages, five theme colours, dark mode, ETA format (minutes/clock/both), auto-refresh interval, energy saving, platform mode, annotate scheduled, only routes running now, number-pad order, operator order, font size, nearby range, vibration

Web-only features are not ported: cookie consent, Google Analytics, PWA install, SEO, and the LZUTF8-compressed export URL (Android imports/exports the same JSON uncompressed).

## Build & run

Requires JDK 17 + Android SDK 35.

```bash
# Open the repository root in Android Studio, wait for sync, then Run
# Or from the command line:
./android/gradlew -p android :app:assembleDebug
```

Dependencies are kept minimal: networking via `Retrofit + OkHttp + Kotlinx Serialization + Coroutines`, JSON via `org.json`; no maps SDK, no Firebase, no ads or analytics. Simplified Chinese stop names are converted on the fly with a built-in Traditional→Simplified character map, no extra dependency.

## Data sources

- Route, stop and fare data: the HK Bus Crawling route database, cached locally and refreshed when the upstream marker changes
- Live ETA: DATA.GOV.HK and the operators' public APIs — KMB, Citybus, NLB, green minibus, MTR, Light Rail and MTR Bus; ferries have no live data yet

Data remains the property of its providers; this project only displays it for lookup.

## Licence & attribution

This project is a derivative work of the open-source hkbus/hk-independent-bus-eta, initiated by chunlaw, with contributors including LOOHP, chakflying, chengkeith, cswbrian, evnchn, hk-ng, kkoyung, lifehome, louiscklaw, lzwn128, sdip15fa, skpracta, thomassth and maruk0chan.

Changes in this repository (the HkBus Android app, UI redesign, Simplified Chinese support) are by ldlywt. The whole project remains open source under **GPL-3.0** — see [LICENSE](LICENSE). Please follow the licence and keep the original attribution when using or redistributing. This is not an official release of the original project; the app icon is drawn from scratch and does not use the original logo.
