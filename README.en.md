<p align="center">
  <img src="docs/images/hero.svg" alt="HKBus — Hong Kong bus, MTR, minibus and ferry arrival times" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/License-GPL--3.0-orange" alt="GPL-3.0">
  <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Android-minSdk%2026-3DDC84?logo=android&logoColor=white" alt="Android">
</p>

<p align="center"><a href="README.md">简体中文</a> · <strong>English</strong></p>

**HKBus** is a free, ad-free Hong Kong public transport arrival app for Android. It re-implements the React web app [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) as a native Android app with Kotlin + Jetpack Compose — same features, native implementation. Live ETA for buses (KMB, LWB, Citybus, NLB, MTR Bus), green minibuses, Light Rail, MTR and ferries (Sun Ferry, Hong Kong &amp; Kowloon Ferry, Fortune Ferry): open it and see how many minutes until the next departure.

- Package: `com.ldlywt.hkbuseta`
- UI: light grey background, white cards, warm-orange accent (five switchable theme colours), dark mode, system default font
- Languages: Simplified Chinese / Traditional Chinese / English — UI text, stop names and destinations all follow the selected language
- No Firebase, no ads, no analytics

<p align="center">
  <img src="docs/images/phone-home.svg" alt="Home: nearby stop Hong Kong Science Park with route ETAs" width="260">
  <img src="docs/images/phone-favorites.svg" alt="Favourites: stops and routes sections" width="260">
  <img src="docs/images/phone-route-map.svg" alt="Route detail: route 43P on a Hong Kong map" width="260">
</p>

## Features

Five bottom tabs: **Home, Favourites, Search, Stops, Plan**; Settings lives at the top-right of Home.

- **Home**: service notices, Hong Kong Observatory weather warnings, nearby stop with per-route ETA, pinned ETA bar
- **Favourites**: two sections — stops and routes — each with an empty-state guide; saved stops, saved routes, saved ETAs (Common), and named collections with weekly schedules (smart-ordered by time of day)
- **Search**: by route number or destination; Bus / MTR / Minibus / Ferry filters, route-number pad, recent searches
- **Stops**: real MapLibre map (OpenStreetMap data), nearby stops, stop search; stop detail with map and every route's ETA, save stops
- **Plan**: point-to-point journey planning (direct + up to two transfers, 500 m walking radius); endpoints can be stops, address search (Lands Department) or my location; total time, fare, walking distance and per-leg details
- **Route detail**: route polyline and stops on the map, stop timeline, per-stop ETA with remarks/platform, save, reverse direction, joint-operator switch, timetable and journey time, official route page, stop dialog (fare/holiday fare), save ETA, pin, add to collection
- **Live ETA**: KMB, Citybus, NLB, green minibus, MTR, Light Rail, MTR Bus, Sun Ferry, Hong Kong &amp; Kowloon Ferry; Fortune Ferry's official API is unavailable, so scheduled departures are shown (same as the web version)
- **Notices**: service notices, Transport Department special traffic news, HKO weather warnings
- **Mood check-in**: same Emotion feature as the web version, local records, history chart, support links
- **Import/export**: same JSON fields as the web version (file/clipboard) for favourites, collections and settings
- **Settings**: three languages, five theme colours, dark mode, ETA format (minutes/clock/both), auto-refresh interval, energy saving, platform mode, annotate scheduled, only routes running now, number-pad order, operator order, font size, nearby range, vibration

Web-only features are not ported: cookie consent, Google Analytics, PWA install, SEO, and the LZUTF8-compressed export URL (Android imports/exports the same JSON uncompressed).

## Tech stack

| Layer | Choice |
|---|---|
| UI | Kotlin + Jetpack Compose (Material 3), minSdk 26 / targetSdk 35 |
| Networking | Retrofit + OkHttp + Kotlinx Serialization + Coroutines/Flow |
| Map | MapLibre Android SDK, OpenFreeMap tiles (OpenStreetMap data) |
| Data | Route database cached locally (upstream marker check), user data persisted on device |

Simplified Chinese stop names are converted on the fly with a built-in Traditional→Simplified character map, no extra dependency.

## Build &amp; run

Requires JDK 17 + Android SDK 35.

```bash
# Open the android/ directory in Android Studio, wait for sync, then Run
# Or from the command line:
./android/gradlew -p android :app:assembleDebug
```

If `android/gradle/wrapper/gradle-wrapper.jar` is missing, regenerate the wrapper first:

```bash
cd android && gradle wrapper --gradle-version 8.9
```

## Data sources

- Route, stop and fare data: the HK Bus Crawling route database, cached locally and refreshed when the upstream marker changes
- Live ETA: [DATA.GOV.HK](https://data.gov.hk) and the operators' public APIs — KMB, Citybus, NLB, green minibus, MTR, Light Rail, MTR Bus, Sun Ferry, Hong Kong &amp; Kowloon Ferry
- Weather warnings: Hong Kong Observatory open data
- Notices: notice.hkbus.app and Transport Department special traffic news
- Address search: Lands Department map.gov.hk
- Map tiles: OpenFreeMap (© OpenStreetMap contributors)

Data remains the property of its providers; this project only displays it for lookup.

## Support the author

HKBus is free, has no ads, and every feature stays free. If it helps your daily trips, you can buy the author a coffee — completely voluntary, and thank you either way.

- **Ko-fi**: [ko-fi.com/ldlywt](https://ko-fi.com/ldlywt)
- **WeChat Pay**: scan the QR code below, any amount

<img src="docs/images/wechat-pay.svg" alt="WeChat Pay QR code" width="220" />

## Acknowledgements

Thanks to chunlaw, author of the open-source project [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta), and to all its contributors (including LOOHP, chakflying, chengkeith, cswbrian, evnchn, hk-ng, kkoyung, lifehome, louiscklaw, lzwn128, sdip15fa, skpracta, thomassth and maruk0chan). This project is a fork of that project, with its features re-implemented in Jetpack Compose.

Changes in this repository (the HKBus Android app, UI redesign, Simplified Chinese support) are by ldlywt. The whole project remains open source under **GPL-3.0** — see [LICENSE](LICENSE). Please follow the licence and keep the original attribution when using or redistributing. This is not an official release of the original project; the app icon is drawn from scratch and does not use the original logo.
