# 香港 - 獨立巴士預報 HK Bus ETA

[![React](https://badges.aleen42.com/src/react.svg)](http://reactjs.org/)
[![Test](https://github.com/hkbus/hk-independent-bus-eta/actions/workflows/node.js.yml/badge.svg)](https://hkbus.app)

無廣告的巴士預報站整合了香港巴士（九巴、龍運、城巴、嶼巴、港鐵巴士）、綠色小巴、輕鐵及港鐵的到站預報，介面清晣直接，力求讓用戶快速獲得所需資訊。

An ad-free bus ETA site for Hong Kong, with arrival times from KMB, LWB, CTB, NLB, green minibus, light rail, and MTR, with a clutter-free UI that lets you get what you need, fast.

## About this fork 關於此 Fork

This repository is a fork of [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta), modified by [ldlywt](https://github.com/ldlywt). It remains licensed under **GPL-3.0** (see [LICENSE](LICENSE)), with the original authors' attribution kept below.

Changes in this fork:

- **IdeaMemo-style UI**: light grey background, white rounded cards, warm-orange accent (five switchable theme colours in Settings), minimal outline icons, system default font.
- **Simplified Chinese （简体中文）** in addition to Traditional Chinese and English. UI strings are generated offline with OpenCC (`scripts/generate-zh-hans.py`); stop/destination names from the data are converted at runtime with a bundled character map, no extra dependency.
- Bottom navigation reorganised to Home / Search / Stops / Plan / Settings (Notices and Heart moved into Settings).

本倉庫是 [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) 的 fork，由 [ldlywt](https://github.com/ldlywt) 二次開發，繼續以 **GPL-3.0** 授權（見 [LICENSE](LICENSE)），並保留原作者署名（見下方 Contributors）。改動包括：IdeaMemo 風格 UI（淺灰底、白卡片、暖橙主題色，設定內可切換五色、極簡線條圖標、系統默認字體）、新增簡體中文（界面文案由 OpenCC 離線生成，站名/目的地以內置字符映射即時轉換）、底部導航改為首頁/搜尋/車站/規劃/設定（通告與 Heart 移入設定）。

## Android 版（Jetpack Compose）

`android/` 目錄是原生 Android 版，Kotlin + Jetpack Compose (Material 3) 編寫，包名 `com.ldlywt.hkbuseta`，minSdk 26 / targetSdk 35。五個分頁（首頁/搜尋/車站/規劃/設定）、簡體中文/繁體中文/English 三語言、五色主題、深色模式，UI 按 IdeaMemo 風格（淺灰底、白卡片、暖橙主題色、系統默認字體）。

- 構建：用 Android Studio 打開 `android/` 目錄，等待 Gradle 同步後 Run；或命令列在 `android/` 下執行 `./gradlew :app:assembleDebug`（需要 JDK 17 與 Android SDK 35）。
- 數據來源：路線/車站/票價數據庫與網頁版相同（HK Bus Crawling 的 `routeFareList.min.json`，主站 data.hkbus.app，備用 hkbus.github.io/hk-bus-crawling，本地緩存並以 md5 判斷更新）；實時到站來自 data.gov.hk 及各營運商接口（九巴、城巴、嶼巴、綠色小巴、港鐵、輕鐵、港鐵巴士；渡輪暫無實時數據）。
- 無地圖 SDK、無 Firebase、無廣告/統計；網絡用 HttpURLConnection、JSON 用 org.json，依賴保持最少。
- 本 Android 版同樣以 **GPL-3.0** 授權（見 [LICENSE](LICENSE)），基於 hkbus/hk-independent-bus-eta 二次開發，保留原作者署名（見下方 Contributors）。App 圖標為自繪，未使用原項目 Logo。

Android app in `android/`: Kotlin + Jetpack Compose (Material 3), package `com.ldlywt.hkbuseta`, minSdk 26 / targetSdk 35. Open `android/` in Android Studio to build, or run `./gradlew :app:assembleDebug` inside `android/` (JDK 17 + Android SDK 35 required). Same data sources as the web version; GPL-3.0 with original attribution kept.

## 常見問題 FAQ

[常見問題 FAQ](https://github.com/hkbus/hk-independent-bus-eta/wiki/%E5%B8%B8%E8%A6%8B%E5%95%8F%E9%A1%8C-FAQ)

## 資料來源 Data Sources

本網站一切到站預報資料均來自[資料一站通](https://data.gov.hk)、[空間數據共享平台](https://portal.csdi.gov.hk/csdi-webpage/)及相關機構，路線及收費資料來自[HK Bus Crawling](https://github.com/hkbus/hk-bus-crawling/)

ETA data is from [DATA.GOV.HK](https://data.gov.hk), [Common Data Spatial Infrastructure](https://portal.csdi.gov.hk/csdi-webpage/) and respective providers. Route and fare data from [HK Bus Crawling](https://github.com/hkbus/hk-bus-crawling/).

## Note

The project is a [React](https://reactjs.org/) web app with [Material-UI](https://material-ui.com/). You can clone the project and host it by your own, for personal use. Please note that there are specific setups for `package.json` (i.e., **_homepage_**) and Google Analytics Measure ID in `public/index.html`.

## Docker

See `docker.md` for more information about using docker for deployment / development.

## Setup a Development Environment locally

To run this project, you need `nodejs` and `yarn`.

Go ahead to [https://nodejs.org](https://noejs.org) to download and install nodejs on your system.

Once you have nodejs installed, you can run:

### `npm install -g yarn`

which would install yarn in your system.

## Install Dependency

If you have `yarn` installed, go to the project directory, run the following command:

### `yarn install`

This command downloads all the dependencies required to run this app and save them in the `node_modules` sub-directory.

You only need to do this once, unless the project has been updated and the required dependencies have changed.

## Start the app

With the dependencies downloaded, in the project directory, you can run:

### `yarn start`

This runs the app in development mode.\
Open [https://localhost:443](http://localhost:443) (or simply [https://localhost](http://localhost)) to view it in your browser.

The page will reload if you make edits.\
You will also see lint errors in the console.

## Build the app

In the project directory, you can run:

### `yarn build`

This command builds the app for production to the `build` folder.\
It correctly bundles React in production mode and optimizes the build for the best performance.

The build is minified and the filenames include the hashes.\
Your app is ready to be deployed!

See the section about [deployment](https://facebook.github.io/create-react-app/docs/deployment) for more information.

### `yarn production-build`

Build the app with SEO optimized pages.

## Contributors

Project owner [chunlaw](https://github.com/chunlaw) is the initiator of the whole project. Everyone is welcome to contribute. Other contributors are listed below (ordered by alphabetical order):

[LOOHP](https://github.com/LOOHP)

[chakflying](https://github.com/chakflying)

[chengkeith](https://github.com/chengkeith)

[cswbrian](https://github.com/cswbrian)

[evnchn](https://github.com/evnchn)

[hk-ng](https://github.com/hk-ng)

[kkoyung](https://github.com/kkoyung)

[lifehome](https://github.com/lifehome)

[louiscklaw](https://github.com/louiscklaw)

[lzwn128](https://github.com/lzwn128)

[sdip15fa](https://github.com/sdip15fa)

[skpracta](https://github.com/skpracta)

[thomassth](https://github.com/thomassth)

[maruk0chan](https://github.com/maruk0chan)
