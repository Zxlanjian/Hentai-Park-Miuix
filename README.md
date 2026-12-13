# Hentai Park Miuix (OS4 Edition)

基于 HentaiPark 原项目布局与 JS 插件协议（`Park.register` / `apiVersion = 2`），采用原生 Kotlin + Jetpack Compose + Miuix 0.9.5-rc05（HyperOS 4 Glass 风格）重写的 Android 应用。

## 核心特性

- **Miuix 0.9.5-rc05 HyperOS 4 风格**：
  - `GlassTopAppBar`（渐进模糊顶栏）+ `GlassNavigationBar`（毛玻璃底栏）+ `GlassSegmentedTabRow` + `GlassBottomSheet` + `OverlayDialog`
  - 完整保留原版 Warm Neutral（`#F5F3EF` / `#11100F`）与六款强调色（陶土 `#C96442`、琥珀、青苔、靛蓝、梅紫、樱粉），并支持 Monet 动态取色、OLED 纯黑深色模式与一键关闭毛玻璃回退
  - `NavDisplay` + `HorizontalPager` + Intent-Lock 选页协调器，支持预测性返回与右滑退回
- **原版功能与生态继承**：
  - 复用全部 100+ 原版 JS 站点插件（`assets/sources/*.js` + `assets/runtime/park_runtime.js`），通过隔离的 Android WebView 沙箱 + OkHttp + 分站点 CookieJar + CryptoBridge 执行
  - **四栏主架构**：发现（聚合搜索、维度/媒体筛选、继续阅读、站点书架、排行榜、站点目录）、收藏（分类/网格列表切换、更新、本地作者收藏）、下载（队列、暂停/续传/重试、CBZ/PDF 导出、视频下载）、我的（无痕模式、外观与动效、阅读器、网络代理、隐私防窥、缓存清理）
  - **阅读与播放**：网漫/条漫阅读器、小说阅读器（分页/滚动、字号行高、暗色主题、朗读、整章翻译）、media3 视频播放（HLS/MP4、全屏、手势、选集、进度记忆、作者作品连播、直播弹幕与 HLS 录制）、继续阅读
  - **数据与订阅**：SQLite 书库、阅读进度与历史、站点订阅定时检查与通知、`.parkbak` 备份/恢复（书库/设置/站点/凭据）、离线阅读、词典联想
  - **扩展入口**：图片反搜（插件 reverseSearch 查询出处）、站点语音目录（media3 播放）、游戏资源服（直链/网盘链接复制）、酒馆角色扮演（OpenAI 兼容流式对话、世界书、JSON 导入导出）、应用内检查更新
  - 独立包名 `com.hentaipark.hentai_park.miuix`，可与原版或作者收藏版并存安装

## 本地构建

```bash
./gradlew :app:assembleDebug :app:assembleRelease
```
