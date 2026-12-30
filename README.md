<p align="center">
  <img src="docs/images/hero.svg" alt="HKBus — 香港巴士、港铁、小巴、渡轮到站预报" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/License-GPL--3.0-orange" alt="GPL-3.0">
  <img src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Android-minSdk%2026-3DDC84?logo=android&logoColor=white" alt="Android">
</p>

<p align="center"><strong>简体中文</strong> · <a href="README.en.md">English</a></p>

**HKBus** 是免费、无广告的香港公共交通到站预报 Android App。它把开源项目 [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) 的 React 网页版功能，用 Kotlin + Jetpack Compose 重新实现为原生安卓应用：功能保持一致，实现方式换成原生。整合巴士（九巴、龙运、城巴、屿巴、港铁巴士）、绿色小巴、轻铁、港铁和渡轮（新渡轮、港九小轮、富裕小轮）的实时到站时间，打开就能查下一班车还有几分钟。

- 包名：`com.ldlywt.hkbuseta`
- 界面：浅灰底、白卡片、暖橙主题色（可切换五色）、深色模式、系统默认字体
- 语言：简体中文 / 繁体中文 / English，界面文案、站名和目的地都随语言切换
- 无 Firebase、无广告、无统计

<p align="center">
  <img src="docs/images/phone-home.svg" alt="首页：附近车站香港科学园与路线到站时间" width="260">
  <img src="docs/images/phone-favorites.svg" alt="收藏：车站与线路两块" width="260">
  <img src="docs/images/phone-route-map.svg" alt="路线详情：香港地图上的 43P 路线与站点" width="260">
</p>

## 功能

底部五个 tab：**首页、收藏、搜索、车站、规划**；设置在首页右上角。

- **首页**：服务通告、天文台天气警告、附近车站及该站各路线到站时间；置顶班次浮条
- **收藏**：分「车站」和「线路」两块，都有空状态引导；收藏车站、收藏路线、收藏班次（常用），以及命名集合 + 每周时段排程（按时段智能排序）
- **搜索**：按路线号或目的地搜索，巴士 / 港铁 / 小巴 / 渡轮分类，路线号数字键盘、最近搜索
- **车站**：MapLibre 真实地图（OpenStreetMap 数据）+ 附近车站、按站名搜索；车站详情看地图和所有路线到站时间，可收藏车站
- **规划**：点对点换乘规划（直达 + 最多两次换乘，步行半径 500 米），起点/终点可选车站、地址搜索（地政总署）或我的位置，显示总时长、车费、步行距离和每段路线
- **路线详情**：地图画路线折线和站点、站点时间线、逐站到站时间与备注/月台、收藏、切换方向、联营公司切换、时刻表与行程时间、官方路线页、站点详情（票价/假日票价）、收藏班次、置顶、加入集合
- **实时到站**：九巴、城巴、屿巴、绿色小巴、港铁、轻铁、港铁巴士、新渡轮、港九小轮；富裕小轮官方接口不可用，按时刻表显示预定班次（与网页版相同）
- **通告**：服务通告、运输署特别交通消息、天文台天气警告
- **心情打卡**：与网页版相同的 Emotion 功能，本地记录与历史图表、情绪支持链接
- **数据导入/导出**：与网页版相同字段的 JSON（文件/剪贴板），收藏、集合和设置可迁移
- **设置**：三语言、五色主题、深色模式、到站显示格式（分钟/时刻/两者）、自动刷新间隔、省电模式、月台模式、标注预定班次、只显示现正行驶路线、数字键盘顺序、营办商排序、字体大小、附近范围、震动

纯网页专属功能不移植：Cookie 同意、Google Analytics、PWA 安装、SEO、网页版导出链接的 LZUTF8 压缩格式（Android 用同一份 JSON 明文导入/导出）。

## 技术栈

| 层 | 选型 |
|---|---|
| UI | Kotlin + Jetpack Compose（Material 3），minSdk 26 / targetSdk 35 |
| 网络 | Retrofit + OkHttp + Kotlinx Serialization + Coroutines/Flow |
| 地图 | MapLibre Android SDK，OpenFreeMap 瓦片（OpenStreetMap 数据） |
| 数据 | 路线库本地缓存（更新标记校验），用户数据本地持久化 |

简体中文站名以内置繁简字符映射即时转换，无额外依赖。

## 编译运行

需要 JDK 17 + Android SDK 35。

```bash
# 用 Android Studio 打开 android/ 目录，等待同步后 Run
# 或命令行：
./android/gradlew -p android :app:assembleDebug
```

如果 `android/gradle/wrapper/gradle-wrapper.jar` 缺失，先补生成 wrapper：

```bash
cd android && gradle wrapper --gradle-version 8.9
```

## 数据来源

- 路线、车站、票价数据：HK Bus Crawling 路线数据库，本地缓存并以更新标记判断是否刷新
- 实时到站：[香港政府资料一站通 data.gov.hk](https://data.gov.hk) 及各营运商公开接口——九巴、城巴、屿巴、绿色小巴、港铁、轻铁、港铁巴士、新渡轮、港九小轮
- 天气警告：香港天文台开放数据
- 通告：notice.hkbus.app、运输署特别交通消息
- 地址搜索：地政总署 map.gov.hk
- 地图瓦片：OpenFreeMap（© OpenStreetMap contributors）

数据版权归各提供方所有，本项目仅作查询展示。

## 支持作者

HKBus 免费、无广告，所有功能都免费开放。如果它帮到了你的日常出行，可以请作者喝杯咖啡——完全自愿，无论如何都感谢你使用。

- **Ko-fi**：[ko-fi.com/ldlywt](https://ko-fi.com/ldlywt)
- **微信收款**：扫下面的收款码，金额随意

<img src="docs/images/wechat-pay.svg" alt="微信收款码" width="220" />

## 感谢

感谢开源项目 [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) 的作者 chunlaw 及所有贡献者（包括 LOOHP、chakflying、chengkeith、cswbrian、evnchn、hk-ng、kkoyung、lifehome、louiscklaw、lzwn128、sdip15fa、skpracta、thomassth、maruk0chan 等）。本项目 fork 自该项目，功能用 Jetpack Compose 重新实现。

本仓库的改动（HKBus 安卓版、UI 改版、简体中文支持等）由 ldlywt 完成。整个项目继续以 **GPL-3.0** 开源，见 [LICENSE](LICENSE)；使用或再分发请遵循协议并保留原作者署名。本项目不是原项目的官方发布，App 图标为自绘，不使用原项目 Logo。
