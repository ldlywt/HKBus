# HK Bus ETA 巴士到站

[简体中文](README.md)

Free, ad-free arrival times for Hong Kong public transport: buses (KMB, Long Win, Citybus, NLB, MTR Bus), green minibuses, Light Rail and MTR, in a direct interface that shows how many minutes the next departure is away.

This is the version maintained by [ldlywt](https://github.com/ldlywt), with two clients:

- **Android app**: native Kotlin + Jetpack Compose, package `com.ldlywt.hkbuseta`, in [`android/`](android/).
- **Web app**: React + Material-UI, in `src/` at the repository root.

Both clients share the same route data and live ETA sources, and the same design: light-grey background, white cards, warm-orange accent (five switchable theme colours), system default font.

## Features

- **Home**: nearby stop with live ETAs, saved routes
- **Search**: by route number or destination, with Bus / MTR / Minibus filters
- **Stops**: nearby stops and stop-name search; open a stop to see every route's ETA
- **Plan**: pick origin and destination to find direct routes (transfer planning not yet available)
- **Route detail**: stop timeline with per-stop ETA, save route, reverse direction
- **Three languages**: Simplified Chinese / Traditional Chinese / English, including stop and destination names
- **Five theme colours + dark mode**: warm orange (default), blue, green, red, purple; dark mode can follow the system

Not yet integrated (not claimed as done): map, transfer planning, ferry live ETA, weather notices (Android).

## Android app

- Package: `com.ldlywt.hkbuseta`
- Kotlin, Jetpack Compose (Material 3), minSdk 26 / targetSdk 35
- Minimal dependencies: `HttpURLConnection` for networking, `org.json` for JSON; no map SDK, no Firebase, no ads or analytics

Build locally:

```bash
# Open android/ in Android Studio, let it sync, then Run.
# Or from the command line (JDK 17 + Android SDK 35 required):
cd android
./gradlew :app:assembleDebug
```

Note: `android/gradle/wrapper/gradle-wrapper.jar` is currently missing from the repository. Android Studio can sync and build with its bundled Gradle; for the command-line `./gradlew`, first run `gradle wrapper --gradle-version 8.9` inside `android/` to regenerate it.

## Web app

Requires Node.js and yarn:

```bash
yarn install
npx vite        # dev server (the package.json start script is a Windows .cmd; use this instead)
npx vite build  # production build into build/
```

## Data sources

- Routes, stops and fares: the [HK Bus Crawling](https://github.com/hkbus/hk-bus-crawling) route database (`routeFareList.min.json`, primary `data.hkbus.app`, fallback `hkbus.github.io/hk-bus-crawling`), cached locally with md5 change detection
- Live ETA: [data.gov.hk](https://data.gov.hk) and the operators' public APIs — KMB, Citybus, NLB, green minibus, MTR, Light Rail and MTR Bus; ferries have no live data yet

Data remains the property of its providers; this project only displays it.

## Tech stack

- Android: Kotlin, Jetpack Compose, Material 3, Coroutines
- Web: React, TypeScript, Material-UI, Vite, i18next
- Simplified Chinese: UI strings generated offline with OpenCC (`scripts/generate-zh-hans.py`); stop/destination names converted at runtime with a bundled character map, no extra dependency

## Licence and attribution

This project is a derivative of the open-source [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta), initiated by [chunlaw](https://github.com/chunlaw), with contributors including LOOHP, chakflying, chengkeith, cswbrian, evnchn, hk-ng, kkoyung, lifehome, louiscklaw, lzwn128, sdip15fa, skpracta, thomassth and maruk0chan.

Changes in this repository (IdeaMemo-style UI, Simplified Chinese support, the Android Compose app, etc.) are by ldlywt. The whole project remains open source under **GPL-3.0**; see [LICENSE](LICENSE). Use and redistribution must follow the licence and keep the original attribution. This is not an official release of the original project; the app icon is drawn for this version and does not use the original logo.
