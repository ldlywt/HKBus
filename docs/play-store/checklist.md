# HKBus Google Play 上架填报清单

版本：V0.0.1（versionCode 1），包名 `com.ldlywt.hkbuseta`。

## 商店资料
- 应用名：HKBus；分类：地图和导航（Maps & Navigation）
- 文案：`listing/en-US|zh-CN|zh-HK/`（标题/简短/完整介绍/更新说明）
- 图标 512×512、特色图 1024×500、手机截图 5 张×三语：SVG 源在 `docs/play-store/graphics/`，
  PNG 成品由本地生成（见该目录 README 说明的路径）
- 隐私政策 URL：https://github.com/ldlywt/HKBus/blob/master/docs/privacy-policy.md
- 联系邮箱：开发者账号邮箱；网站：https://github.com/ldlywt/HKBus

## 数据安全表单（Data safety）
- 是否收集或分享用户数据：**否**（不收集、不分享）
- 数据是否加密传输：是（全部 HTTPS 接口；无自有服务器）
- 用户能否请求删除数据：不适用——无账号、无云端数据；本机数据卸载即删
- 说明：定位仅在本机处理、不上传，按 Play 定义不属于「收集」；网络请求直达运营商
  公开接口与地图瓦片，请求不含个人标识

## 权限声明
- 精确/大致位置（ACCESS_FINE/COARSE_LOCATION）：核心功能——显示附近车站路线、
  以当前位置规划行程；仅前台使用、仅本机处理、不上传。声明文案：
  “Location is used only on-device to show nearby stops/routes and plan journeys
  from your current position. It is never collected, stored on a server, or shared.”
- 无后台定位、无通知、无通讯录等其他敏感权限

## 广告声明
- 含广告：**否**；无广告 SDK
- AndroidManifest 已加 `com.google.android.gms.permission.AD_ID` 的
  `tools:node="remove"`，防止依赖传递带入广告 ID 权限（与 IdeaMemo 同法）；
  打包后用 aapt2/清单合并报告复核最终权限只有 INTERNET + 两个定位

## 目标受众与内容分级
- 目标年龄：13 岁以上（或 18+ 以避开儿童政策额外要求）；非面向儿童设计
- 内容分级问卷：无暴力/性/赌博/受控物质/用户生成内容/位置分享给其他用户；
  有「与他人分享位置」选否（定位不离开设备）；数字购买选否
  （捐赠为外部自愿打赏、不解锁任何功能；见下方风险说明）
- 预期分级：Everyone / 3+

## 捐赠链接风险说明
- App 内「支持作者」含 Ko-fi 外链、微信收款码、支付宝跳转，均为自愿打赏，
  不解锁功能、不构成数字商品购买，原则上不触发 Play 结算政策
- 风险：审核可能对外部支付链接敏感。若被拒：先申诉说明非购买性质；
  备选方案为 Play 版隐藏微信/支付宝、仅留 Ko-fi，或整页只保留 GitHub 链接
- 商店文案与截图不出现捐赠字样，降低误判

## 提交前自查
- [ ] AAB 签名与 IdeaMemo 同一上传密钥体系；versionCode 2（1 已上传被占用，不可复用）
- [x] 目标 API 级别满足当年 Play 要求（当前 targetSdk 36）
- [ ] 真机装 release 包走一遍：定位授权/拒绝、附近、收藏、规划、捐赠跳转
- [ ] 隐私政策链接无登录可打开；App 内设置页隐私政策入口可达
- [ ] 数据安全、权限、广告、受众、分级五份表单与本清单一致
