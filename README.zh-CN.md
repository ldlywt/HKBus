<div align="center">

<img src="docs/images/hero.zh-CN.svg" alt="HKBus — 香港巴士、港铁、小巴、渡轮到站预报" width="100%" />

# HKBus

**下一班车，一眼就知道。**

免费开源的香港公共交通到站预报 App——巴士、绿色小巴、轻铁、港铁和渡轮都在一个原生安卓应用里。它把开源项目 [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) 的 React 网页版功能，用 Kotlin + Jetpack Compose 重新实现：功能保持一致，实现方式换成原生。

[English](README.md) · **简体中文** · [繁體中文](README.zh-HK.md)

[![下载 APK（国内镜像）](https://img.shields.io/badge/%E4%B8%8B%E8%BD%BD-%E5%9B%BD%E5%86%85%E9%95%9C%E5%83%8F%20APK-0284C7?style=flat-square&logo=android&logoColor=white)](https://a83183c17e2d64af9.app.workbuddy.host/HkBus-2.0.0-release-signed.apk?sharecode=EVPRYPWUKR)
[![GitHub 发行版](https://img.shields.io/badge/GitHub-%E5%8F%91%E8%A1%8C%E7%89%88-181717?style=flat-square&logo=github&logoColor=white)](https://github.com/ldlywt/HkBus/releases)

[![License](https://img.shields.io/badge/license-GPL--3.0-orange?style=flat-square)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#-编译运行)

</div>

## ✨ 为什么用 HKBus

| | |
|---|---|
| 🚌 **营办商齐全** | 九巴、龙运、城巴、屿巴、港铁巴士、绿色小巴、轻铁、港铁和渡轮（新渡轮、港九小轮、富裕小轮），实时到站一处看齐 |
| 📍 **附近优先** | 打开就是身边的车站和下一班车；每天坐的班次可以置顶 |
| ⭐ **贴合日常的收藏** | 收藏车站和线路分两块，点星标即可取消收藏 |
| 🗺️ **真实地图** | MapLibre 地图画路线折线和站点，数据来自 OpenStreetMap |
| 🔀 **跨区规划** | 点对点换乘规划（最多两次换乘），含步行段、车费和地址搜索 |
| 🎨 **好看好用** | 浅灰底、白卡片、五色主题、深色模式、三语言（English / 简体中文 / 繁體中文）、系统默认字体 |
| 🔒 **不追踪** | 无账号、无统计、无 Firebase，收藏数据只存在本机 |

<div align="center">
<img src="docs/images/phone-home.zh-CN.svg" width="32%" alt="首页：服务通告、附近范围与香港科学园路线到站" />
<img src="docs/images/phone-favorites.zh-CN.svg" width="32%" alt="收藏：按上车站分组" />
<img src="docs/images/phone-search.zh-CN.svg" width="32%" alt="搜索：按路线号或目的地查找" />
<br/>
<img src="docs/images/phone-stops.zh-CN.svg" width="32%" alt="车站：地图与附近车站" />
<img src="docs/images/phone-plan.zh-CN.svg" width="32%" alt="规划：换乘方案与车费" />
</div>

## 📋 功能

底部五个 tab：**首页、收藏、搜索、车站、规划**；设置在首页右上角。

**实时到站** — 九巴、城巴、屿巴、绿色小巴、港铁、轻铁、港铁巴士、新渡轮、港九小轮实时 ETA；富裕小轮官方接口不可用，按时刻表显示预定班次（与网页版相同）· 到站显示可选分钟 / 时刻 / 两者 · 预定班次有标注 · 自动刷新间隔可调

**首页与收藏** — 服务通告、天文台天气警告 · 附近车站及该站各路线到站时间 · 置顶班次浮条 · 收藏车站与收藏线路/班次分两块，带空状态引导

**搜索与车站** — 按路线号或目的地搜索，巴士 / 港铁 / 小巴 / 渡轮分类 · 路线号数字键盘 · 最近搜索 · MapLibre 地图 + 附近车站标记、按站名搜索 · 车站详情看地图和所有路线到站时间，一键收藏

**路线详情** — 地图画路线折线和站点 · 站点时间线、逐站到站时间与备注/月台 · 切换方向、联营公司切换 · 时刻表与行程时间 · 官方路线页 · 站点详情（票价/假日票价）· 收藏班次、置顶

**点对点规划** — 直达 + 最多两次换乘（步行半径 500 米）· 起点/终点可选车站、地址搜索（地政总署）或我的位置 · 总时长、车费、步行距离和每段路线一目了然

**更多** — 服务通告、运输署特别交通消息· 数据导入/导出与网页版相同字段的 JSON（文件/剪贴板）· 设置：语言、主题色、深色模式、省电模式、月台模式、数字键盘顺序、营办商排序、字体大小、附近范围、震动

纯网页专属功能不移植：Cookie 同意、Google Analytics、PWA 安装、SEO、网页版导出链接的 LZUTF8 压缩格式（Android 用同一份 JSON 明文导入/导出）。

## 🛠️ 编译运行

需要 JDK 17 + Android SDK 35；最低 Android 8.0（API 26）。

```bash
# 用 Android Studio 打开 android/ 目录，等待同步后 Run；或命令行：
./android/gradlew -p android :app:assembleDebug
```

Release 会生成分 ABI 的 split APK（`arm64-v8a`、`armeabi-v7a`）和一个通用包；大多数手机只需 `arm64-v8a` 包，体积小几 MB。商店分发建议打 AAB（`:app:bundleRelease`），每台设备只下载自己的 ABI/语言/密度分片。x86_64 模拟器调试加 `-PnoSplits`。


如果 `android/gradle/wrapper/gradle-wrapper.jar` 缺失，先补生成 wrapper：`cd android && gradle wrapper --gradle-version 8.9`。

技术栈：Kotlin + Jetpack Compose（Material 3）、Retrofit + OkHttp + Kotlinx Serialization + Coroutines/Flow、MapLibre Android SDK + OpenFreeMap 瓦片（OpenStreetMap 数据）。路线库本地缓存并以更新标记判断刷新；简体中文站名以内置繁简字符映射即时转换，无额外依赖。包名：`com.ldlywt.hkbuseta`。

## 📡 数据来源

- 路线、车站、票价：HK Bus Crawling 路线数据库，本地缓存
- 实时到站：[香港政府资料一站通 data.gov.hk](https://data.gov.hk) 及各营运商公开接口——九巴、城巴、屿巴、绿色小巴、港铁、轻铁、港铁巴士、新渡轮、港九小轮
- 天气警告：香港天文台开放数据
- 通告：notice.hkbus.app、运输署特别交通消息
- 地址搜索：地政总署 map.gov.hk
- 地图瓦片：OpenFreeMap（© OpenStreetMap contributors）

数据版权归各提供方所有，本项目仅作查询展示。

## ☕️ 支持作者

HKBus 免费开源，所有功能都免费开放。如果它帮到了你的日常出行，可以请作者喝杯咖啡——完全自愿，无论如何都感谢你使用。

<a href="https://ko-fi.com/ldlywt"><img src="https://storage.ko-fi.com/cdn/kofi3.png?v=3" alt="Support me on Ko-fi" height="36" /></a>

也可以扫微信或支付宝收款码，金额随意：

<img src="docs/images/wechat-pay.svg" alt="微信收款码" width="220" /> <img src="docs/images/alipay.svg" alt="支付宝收款码" width="220" />

## 🙏 感谢

感谢开源项目 [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) 的作者 chunlaw 及所有贡献者（包括 LOOHP、chakflying、chengkeith、cswbrian、evnchn、hk-ng、kkoyung、lifehome、louiscklaw、lzwn128、sdip15fa、skpracta、thomassth、maruk0chan 等）。本项目 fork 自该项目，功能用 Jetpack Compose 重新实现；HKBus 安卓版、UI 改版与简体中文支持由 ldlywt 完成。本项目不是原项目的官方发布，App 图标为自绘，不使用原项目 Logo。

## 🧾 许可证

[GNU GPL v3.0](LICENSE)——使用或再分发请遵循协议并保留原作者署名。
