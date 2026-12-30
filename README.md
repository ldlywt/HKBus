# 巴士到站 HK Bus ETA

[English](README.en.md)

免费、无广告的香港公共交通到站预报：整合巴士（九巴、龙运、城巴、屿巴、港铁巴士）、绿色小巴、轻铁和港铁的实时到站时间，界面直接，打开就能查下一班车还有几分钟。

这是 [ldlywt](https://github.com/ldlywt) 维护的版本，包含两个客户端：

- **Android 版**：Kotlin + Jetpack Compose 原生开发，包名 `com.ldlywt.hkbuseta`，代码在 [`android/`](android/) 目录。
- **网页版**：React + Material-UI，代码在仓库根目录 `src/`。

两个版本共用同一套路线数据和实时到站接口，界面采用同一套设计：浅灰底、白卡片、暖橙主题色（可切换五色）、系统默认字体。

## 功能

- **首页**：附近车站及该站各路线到站时间、收藏路线
- **搜索**：按路线号或目的地搜索，巴士 / 港铁 / 小巴分类
- **车站**：附近车站列表、按站名搜索，点进车站看所有路线到站时间
- **规划**：选起点和终点，查找直达路线（换乘规划尚未接入）
- **路线详情**：站点时间线、逐站到站时间、收藏、切换方向
- **三语言**：简体中文 / 繁体中文 / English，界面文案和站名、目的地都随语言切换
- **五色主题 + 深色模式**：暖橙（默认）、蓝、绿、红、紫，深色可跟随系统

尚未接入（不冒充已实现）：地图、换乘规划、渡轮实时到站、天气提示（Android 版）。

## Android 版

- 包名：`com.ldlywt.hkbuseta`
- 技术：Kotlin、Jetpack Compose (Material 3)，minSdk 26 / targetSdk 35
- 依赖保持最少：网络用 `HttpURLConnection`，JSON 用 `org.json`；无地图 SDK、无 Firebase、无广告和统计

本地编译：

```bash
# 用 Android Studio 打开 android/ 目录，等待同步后 Run
# 或命令行（需要 JDK 17 + Android SDK 35）：
cd android
./gradlew :app:assembleDebug
```

注意：仓库里暂时缺 `android/gradle/wrapper/gradle-wrapper.jar`。用 Android Studio 打开时使用其自带 Gradle 即可同步构建；想用命令行 `./gradlew`，先在 `android/` 下执行 `gradle wrapper --gradle-version 8.9` 补上该文件。

## 网页版

需要 Node.js 和 yarn：

```bash
yarn install
npx vite        # 开发服务器（package.json 的 start 脚本是 Windows .cmd，跨平台请用这条）
npx vite build  # 生产构建，输出到 build/
```

## 数据来源

- 路线、车站、票价数据：[HK Bus Crawling](https://github.com/hkbus/hk-bus-crawling) 的路线数据库（`routeFareList.min.json`，主站 `data.hkbus.app`，备用 `hkbus.github.io/hk-bus-crawling`），本地缓存并以 md5 判断更新
- 实时到站：[data.gov.hk](https://data.gov.hk) 及各营运商公开接口——九巴、城巴、屿巴、绿色小巴、港铁、轻铁、港铁巴士；渡轮暂无实时数据

数据版权归各提供方所有，本项目仅作查询展示。

## 技术栈

- Android：Kotlin、Jetpack Compose、Material 3、Coroutines
- 网页：React、TypeScript、Material-UI、Vite、i18next
- 简体中文：界面文案由 OpenCC 离线生成（`scripts/generate-zh-hans.py`），站名等数据名以内置繁简字符映射即时转换，无额外依赖

## 协议与署名

本项目基于开源项目 [hkbus/hk-independent-bus-eta](https://github.com/hkbus/hk-independent-bus-eta) 二次开发，原项目由 [chunlaw](https://github.com/chunlaw) 发起，贡献者包括 LOOHP、chakflying、chengkeith、cswbrian、evnchn、hk-ng、kkoyung、lifehome、louiscklaw、lzwn128、sdip15fa、skpracta、thomassth、maruk0chan 等。

本仓库的改动（IdeaMemo 风格界面、简体中文支持、Android Compose 版等）由 ldlywt 完成。整个项目继续以 **GPL-3.0** 协议开源，见 [LICENSE](LICENSE)；使用和再发布请遵守协议并保留原作者署名。本项目不是原项目的官方发布，App 图标为自绘，未使用原项目 Logo。
