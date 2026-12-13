# Hentai Park Miuix (OS4 Edition)

基于 HentaiPark v0.15.6 原项目布局与 JS 插件协议（`Park.register` / `apiVersion = 2`），采用原生 Kotlin + Jetpack Compose + Miuix 0.9.5-rc06（HyperOS 4 Glass 风格）重写的 Android 应用。

## 核心特性

- **Miuix HyperOS 4 风格**：
  - `GlassTopAppBar`（渐进模糊顶栏）+ `GlassNavigationBar`（毛玻璃底栏）+ `GlassSegmentedTabRow` + `GlassBottomSheet` + `OverlayDialog`
  - 完整保留原版 Warm Neutral（`#F5F3EF` / `#11100F`）与六款强调色（陶土 `#C96442`、琥珀、青苔、靛蓝、梅紫、樱粉），并支持 Monet 动态取色、OLED 纯黑深色模式与一键关闭毛玻璃回退
  - `NavDisplay` + `HorizontalPager`，主标签与返回首页采用 `springAnimateToPage`，二级页使用 `MiuixDefault` 转场
  - Hanime1 在浏览页顶部选择默认类型；顶栏刷新和下拉刷新均重新请求当前栏目的第一页
- **原版功能与生态继承**：
  - 复用全部 100+ 原版 JS 站点插件（`assets/sources/*.js` + `assets/runtime/park_runtime.js`），通过隔离的 Android WebView 沙箱 + OkHttp + 分站点 CookieJar + CryptoBridge 执行
  - **四栏主架构**：发现（聚合搜索入口、维度/媒体筛选、继续阅读、站点书架、排行榜、站点目录）、收藏（收藏夹分类/网格列表切换、更新、本地作者收藏）、下载（队列与进度管理）、我的（无痕模式、外观与动效、阅读器、网络代理、隐私防窥、缓存清理）
  - 独立包名 `com.hentaipark.hentai_park.miuix`，可与原版或作者收藏版并存安装

## 本地构建

```bash
./gradlew :app:assembleDebug :app:assembleRelease
```
