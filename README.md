<div align="center">

<img src="docs/images/hero.svg" alt="HKBus — Hong Kong bus, MTR, minibus and ferry arrival times" width="100%" />

# HKBus

**Your next bus, at a glance.**

A free and open-source Hong Kong public transport arrival app — buses, green minibuses, Light Rail, MTR and ferries in one native Android app, reimplemented with Kotlin + Jetpack Compose from the open-source [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) web app. Same features, native implementation.

**English** · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-HK.md)

[![Download APK (CN mirror)](https://img.shields.io/badge/Download-CN%20mirror%20APK-0284C7?style=flat-square&logo=android&logoColor=white)](https://a83183c17e2d64af9.app.workbuddy.host/HkBus-2.0.0-release-signed.apk?sharecode=EVPRYPWUKR)
[![GitHub Release](https://img.shields.io/badge/GitHub-Release-181717?style=flat-square&logo=github&logoColor=white)](https://github.com/ldlywt/HkBus/releases)

[![License](https://img.shields.io/badge/license-GPL--3.0-orange?style=flat-square)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#-build-from-source)

</div>

## ✨ Why HKBus

| | |
|---|---|
| 🚌 **Every operator** | KMB, Long Win, Citybus, NLB, MTR Bus, green minibuses, Light Rail, MTR and ferries (Sun Ferry, HKKF, Fortune Ferry) — real-time arrivals in one place |
| 📍 **Nearby first** | Open the app and see the stops around you with the next departures; pin the services you take every day |
| ⭐ **Favourites that fit your day** | Favourite stops and routes in two blocks with one-tap unfavourite |
| 🗺️ **Real maps** | MapLibre maps with route polylines and stop markers, built on OpenStreetMap data |
| 🔀 **Plan across town** | Point-to-point journey planning with up to two transfers, walking legs, fares and address search |
| 🎨 **Made to look good** | Light-gray canvas, white cards, 5 accent colours, dark mode, 3 languages (English / 简体中文 / 繁體中文), system font |
| 🔒 **No tracking** | No account, no analytics, no Firebase — your favourites stay on your device |

<div align="center">
<img src="docs/images/phone-home.svg" width="32%" alt="Home: service notices, nearby range and route arrivals at Hong Kong Science Park" />
<img src="docs/images/phone-favorites.svg" width="32%" alt="Favourites grouped by boarding stop" />
<img src="docs/images/phone-search.svg" width="32%" alt="Search routes by number or destination" />
<br/>
<img src="docs/images/phone-stops.svg" width="32%" alt="Stops: map and nearby stops" />
<img src="docs/images/phone-plan.svg" width="32%" alt="Journey planning with transfers and fares" />
</div>

## 📋 Features

Five bottom tabs — **Home, Favourites, Search, Stops, Plan** — with Settings at the top-right of Home.

**Arrivals** — Real-time ETAs for KMB, Citybus, NLB, green minibuses, MTR, Light Rail, MTR Bus, Sun Ferry and HKKF; Fortune Ferry shows scheduled sailings (its official ETA feed is unavailable, same as the web version) · ETA display as minutes, clock time, or both · Scheduled departures annotated · Auto-refresh with adjustable interval

**Home & favourites** — Service notices and Hong Kong Observatory weather warnings · Nearby stops with every route's next departure · Pinned services floating above the tab bar · Favourite stops and favourite routes/services in two blocks with empty-state guidance

**Search & stops** — Search by route number or destination across bus / MTR / minibus / ferry · Route-number keypad · Recent searches · MapLibre map with nearby stop markers and stop-name search · Stop detail with map, all routes and arrivals, one-tap favourite

**Route detail** — Map with route polyline and stops · Stop timeline with per-stop ETAs, remarks and platforms · Reverse direction and joint-operator switching · Timetable and journey time · Official route page · Stop dialog with fares (incl. holiday fares) · Favourite a service or pin it

**Journey planning** — Direct routes plus up to two transfers (500 m walking radius) · Start/end by stop, address search (Lands Department) or your location · Total time, fare, walking distance and every leg spelled out

**More** — Service notices and Transport Department special traffic news · Import/export your data as JSON with the same fields as the web version (file or clipboard) · Settings for language, accent colour, dark mode, energy-saving mode, platform mode, keypad order, operator sorting, font size, nearby range and vibration

Web-only features are intentionally not ported: cookie consent, Google Analytics, PWA install, SEO, and the web version's LZUTF8-compressed export links (Android imports/exports the same JSON in plain text).

## 🛠️ Build from source

Requires JDK 17 and Android SDK 35; minimum Android 8.0 (API 26).

```bash
# Open the android/ folder in Android Studio and Run, or from the CLI:
./android/gradlew -p android :app:assembleDebug
```

Release builds produce per-ABI split APKs (`arm64-v8a`, `armeabi-v7a`) plus a universal APK; most phones only need the `arm64-v8a` one, which is several MB smaller. For store distribution, build an AAB (`:app:bundleRelease`) so each device downloads only its ABI/language/density slices. Debugging on an x86_64 emulator: add `-PnoSplits`.


If `android/gradle/wrapper/gradle-wrapper.jar` is missing, regenerate the wrapper first: `cd android && gradle wrapper --gradle-version 8.9`.

Stack: Kotlin + Jetpack Compose (Material 3), Retrofit + OkHttp + Kotlinx Serialization + Coroutines/Flow, MapLibre Android SDK with OpenFreeMap tiles (OpenStreetMap data). The route database is cached locally with an update-marker check; Simplified Chinese stop names are converted on-device with a built-in character mapping, no extra dependency. Package name: `com.ldlywt.hkbuseta`.

## 📡 Data sources

- Routes, stops and fares: HK Bus Crawling route database, cached locally
- Real-time arrivals: [data.gov.hk](https://data.gov.hk) and the operators' public APIs — KMB, Citybus, NLB, green minibuses, MTR, Light Rail, MTR Bus, Sun Ferry, HKKF
- Weather warnings: Hong Kong Observatory open data
- Notices: notice.hkbus.app and Transport Department special traffic news
- Address search: Lands Department (map.gov.hk)
- Map tiles: OpenFreeMap (© OpenStreetMap contributors)

Data belongs to its providers; this app only queries and displays it.

## ☕️ Support

HKBus is free and open source, and every feature is free. If it helps your daily commute, you can buy the author a coffee — completely optional, and thank you either way.

<a href="https://ko-fi.com/ldlywt"><img src="https://storage.ko-fi.com/cdn/kofi3.png?v=3" alt="Support me on Ko-fi" height="36" /></a>

Or scan the WeChat Pay or Alipay code (any amount):

<img src="docs/images/wechat-pay.svg" alt="WeChat Pay code" width="220" /> <img src="docs/images/alipay.svg" alt="Alipay code" width="220" />

## 🙏 Acknowledgements

Thanks to [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) by chunlaw and all its contributors (including LOOHP, chakflying, chengkeith, cswbrian, evnchn, hk-ng, kkoyung, lifehome, louiscklaw, lzwn128, sdip15fa, skpracta, thomassth, maruk0chan and more). This project is a fork of it, with the features reimplemented in Jetpack Compose. The HKBus Android app, UI redesign and Simplified Chinese support are by ldlywt. This is not an official release of the original project, and the app icon is hand-drawn — the original project's logo is not used.

## 🧾 License

[GNU GPL v3.0](LICENSE) — please follow the license and keep the original authors' attribution when using or redistributing.
