<div align="center">

<img src="docs/images/hero.zh-HK.svg" alt="HKBus — 香港巴士、港鐵、小巴、渡輪到站預報" width="100%" />

# HKBus

**下一班車，一眼就知。**

免費開源的香港公共交通到站預報 App——巴士、綠色小巴、輕鐵、港鐵同渡輪都在一個原生 Android 應用入面。佢將開源項目 [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) 嘅 React 網頁版功能，用 Kotlin + Jetpack Compose 重新實現：功能保持一致，實現方式換成原生。

[English](README.md) · [简体中文](README.zh-CN.md) · **繁體中文**

[![下載 APK（國內鏡像）](https://img.shields.io/badge/%E4%B8%8B%E8%BC%89-%E5%9C%8B%E5%85%A7%E9%8F%A1%E5%83%8F%20APK-0284C7?style=flat-square&logo=android&logoColor=white)](https://a83183c17e2d64af9.app.workbuddy.host/HkBus-2.0.0-release-signed.apk?sharecode=EVPRYPWUKR)
[![GitHub 發行版](https://img.shields.io/badge/GitHub-%E7%99%BC%E8%A1%8C%E7%89%88-181717?style=flat-square&logo=github&logoColor=white)](https://github.com/ldlywt/HkBus/releases)

[![License](https://img.shields.io/badge/license-GPL--3.0-orange?style=flat-square)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#-編譯運行)

</div>

## ✨ 點解用 HKBus

| | |
|---|---|
| 🚌 **營辦商齊全** | 九巴、龍運、城巴、嶼巴、港鐵巴士、綠色小巴、輕鐵、港鐵同渡輪（新渡輪、港九小輪、富裕小輪），實時到站一處睇齊 |
| 📍 **附近優先** | 一開就係身邊嘅車站同下一班車；每日搭嘅班次可以置頂 |
| ⭐ **貼合日常嘅收藏** | 收藏車站同路線分兩塊，點星標即可取消收藏 |
| 🗺️ **真實地圖** | MapLibre 地圖畫路線折線同車站，數據來自 OpenStreetMap |
| 🔀 **跨區規劃** | 點對點轉乘規劃（最多兩次轉乘），連步行段、車費同地址搜尋 |
| 🎨 **好睇好用** | 淺灰底、白卡片、五色主題、深色模式、三語言（English / 简体中文 / 繁體中文）、系統預設字體 |
| 🔒 **不追蹤** | 無帳戶、無統計、無 Firebase，收藏數據只存喺本機 |

<div align="center">
<img src="docs/images/phone-home.zh-HK.svg" width="32%" alt="首頁：服務通告、附近範圍與香港科學園路線到站" />
<img src="docs/images/phone-favorites.zh-HK.svg" width="32%" alt="收藏：按上車站分組" />
<img src="docs/images/phone-search.zh-HK.svg" width="32%" alt="搜尋：按路線號或目的地查找" />
<br/>
<img src="docs/images/phone-stops.zh-HK.svg" width="32%" alt="車站：地圖與附近車站" />
<img src="docs/images/phone-plan.zh-HK.svg" width="32%" alt="規劃：轉乘方案與車費" />
</div>

## 📋 功能

底部五個 tab：**首頁、收藏、搜尋、車站、規劃**；設定喺首頁右上角。

**實時到站** — 九巴、城巴、嶼巴、綠色小巴、港鐵、輕鐵、港鐵巴士、新渡輪、港九小輪實時 ETA；富裕小輪官方接口不可用，按時刻表顯示預定班次（同網頁版相同）· 到站顯示可揀分鐘 / 時刻 / 兩者 · 預定班次有標註 · 自動刷新間隔可調

**首頁與收藏** — 服務通告、天文台天氣警告 · 附近車站及該站各路線到站時間 · 置頂班次浮條 · 收藏車站與收藏路線/班次分兩塊，連空狀態引導

**搜尋與車站** — 按路線號或目的地搜尋，巴士 / 港鐵 / 小巴 / 渡輪分類 · 路線號數字鍵盤 · 最近搜尋 · MapLibre 地圖 + 附近車站標記、按站名搜尋 · 車站詳情睇地圖同所有路線到站時間，一鍵收藏

**路線詳情** — 地圖畫路線折線同車站 · 車站時間線、逐站到站時間與備註/月台 · 切換方向、聯營公司切換 · 時刻表與行程時間 · 官方路線頁 · 車站詳情（票價/假日票價）· 收藏班次、置頂

**點對點規劃** — 直達 + 最多兩次轉乘（步行半徑 500 米）· 起點/終點可揀車站、地址搜尋（地政總署）或我的位置 · 總時長、車費、步行距離同每段路線一目了然

**更多** — 服務通告、運輸署特別交通消息· 數據匯入/匯出與網頁版相同欄位的 JSON（檔案/剪貼簿）· 設定：語言、主題色、深色模式、省電模式、月台模式、數字鍵盤順序、營辦商排序、字體大小、附近範圍、震動

純網頁專屬功能不移植：Cookie 同意、Google Analytics、PWA 安裝、SEO、網頁版匯出連結的 LZUTF8 壓縮格式（Android 用同一份 JSON 明文匯入/匯出）。

## 🛠️ 編譯運行

需要 JDK 17 + Android SDK 35；最低 Android 8.0（API 26）。

```bash
# 用 Android Studio 開啟 android/ 目錄，等同步後 Run；或命令列：
./android/gradlew -p android :app:assembleDebug
```

Release 會生成分 ABI 嘅 split APK（`arm64-v8a`、`armeabi-v7a`）同一個通用包；大多數手機只需 `arm64-v8a` 包，體積細幾 MB。商店分發建議打 AAB（`:app:bundleRelease`），每部裝置只下載自己嘅 ABI/語言/密度分片。x86_64 模擬器調試加 `-PnoSplits`。


如果 `android/gradle/wrapper/gradle-wrapper.jar` 缺失，先補生成 wrapper：`cd android && gradle wrapper --gradle-version 8.9`。

技術棧：Kotlin + Jetpack Compose（Material 3）、Retrofit + OkHttp + Kotlinx Serialization + Coroutines/Flow、MapLibre Android SDK + OpenFreeMap 瓦片（OpenStreetMap 數據）。路線庫本地快取並以更新標記判斷刷新；簡體中文站名以內置繁簡字符映射即時轉換，無額外依賴。包名：`com.ldlywt.hkbuseta`。

## 📡 數據來源

- 路線、車站、票價：HK Bus Crawling 路線數據庫，本地快取
- 實時到站：[香港政府資料一站通 data.gov.hk](https://data.gov.hk) 及各營運商公開接口——九巴、城巴、嶼巴、綠色小巴、港鐵、輕鐵、港鐵巴士、新渡輪、港九小輪
- 天氣警告：香港天文台開放數據
- 通告：notice.hkbus.app、運輸署特別交通消息
- 地址搜尋：地政總署 map.gov.hk
- 地圖瓦片：OpenFreeMap（© OpenStreetMap contributors）

數據版權歸各提供方所有，本項目僅作查詢展示。

## ☕️ 支持作者

HKBus 免費開源，所有功能都免費開放。如果佢幫到你日常出行，可以請作者飲杯咖啡——完全自願，無論如何都多謝你使用。

<a href="https://ko-fi.com/ldlywt"><img src="https://storage.ko-fi.com/cdn/kofi3.png?v=3" alt="Support me on Ko-fi" height="36" /></a>

亦可以掃微信或支付寶收款碼，金額隨意：

<img src="docs/images/wechat-pay.svg" alt="微信收款碼" width="220" /> <img src="docs/images/alipay.svg" alt="支付寶收款碼" width="220" />

## 🙏 感謝

感謝開源項目 [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) 的作者 chunlaw 及所有貢獻者（包括 LOOHP、chakflying、chengkeith、cswbrian、evnchn、hk-ng、kkoyung、lifehome、louiscklaw、lzwn128、sdip15fa、skpracta、thomassth、maruk0chan 等）。本項目 fork 自該項目，功能用 Jetpack Compose 重新實現；HKBus Android 版、UI 改版與簡體中文支援由 ldlywt 完成。本項目不是原項目的官方發布，App 圖標為自繪，不使用原項目 Logo。

## 🧾 許可證

[GNU GPL v3.0](LICENSE)——使用或再分發請遵循協議並保留原作者署名。
