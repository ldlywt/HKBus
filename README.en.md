# HkBus

[简体中文](README.md)

A free, ad-free Hong Kong public transport arrival app for Android: live ETA for buses (KMB, LWB, Citybus, NLB, MTR Bus), green minibuses, Light Rail and MTR — open it and see how many minutes until the next departure.

- Package: `com.ldlywt.hkbuseta`
- Built with Kotlin + Jetpack Compose (Material 3), minSdk 26 / targetSdk 35
- UI: light grey background, white cards, warm-orange accent (five switchable theme colours), dark mode, system default font

## Features

- **Home**: nearby stops with live ETA per route, saved routes
- **Search**: by route number or destination, with Bus / MTR / Minibus filters
- **Stops**: nearby stop list and stop search; open a stop to see every route's ETA
- **Plan**: pick origin and destination to find direct routes (transfer planning not yet included)
- **Route detail**: stop timeline with per-stop ETA, save route, reverse direction
- **Three languages**: Simplified Chinese / Traditional Chinese / English — UI text, stop names and destinations all follow the selected language
- **Five theme colours + dark mode**: warm orange (default), blue, green, red, purple; dark mode can follow the system

Not yet included (not faked): maps, transfer planning, ferry live ETA, weather alerts.

## Build & run

Requires JDK 17 + Android SDK 35.

```bash
# Open the repository root in Android Studio, wait for sync, then Run
# Or from the command line:
./android/gradlew -p android :app:assembleDebug
```

Dependencies are kept minimal: networking via `HttpURLConnection`, JSON via `org.json`; no maps SDK, no Firebase, no ads or analytics. Simplified Chinese stop names are converted on the fly with a built-in Traditional→Simplified character map, no extra dependency.

## Data sources

- Route, stop and fare data: the HK Bus Crawling route database, cached locally and refreshed when the upstream marker changes
- Live ETA: DATA.GOV.HK and the operators' public APIs — KMB, Citybus, NLB, green minibus, MTR, Light Rail and MTR Bus; ferries have no live data yet

Data remains the property of its providers; this project only displays it for lookup.

## Licence & attribution

This project is a derivative work of the open-source hkbus/hk-independent-bus-eta, initiated by chunlaw, with contributors including LOOHP, chakflying, chengkeith, cswbrian, evnchn, hk-ng, kkoyung, lifehome, louiscklaw, lzwn128, sdip15fa, skpracta, thomassth and maruk0chan.

Changes in this repository (the HkBus Android app, UI redesign, Simplified Chinese support) are by ldlywt. The whole project remains open source under **GPL-3.0** — see [LICENSE](LICENSE). Please follow the licence and keep the original attribution when using or redistributing. This is not an official release of the original project; the app icon is drawn from scratch and does not use the original logo.
