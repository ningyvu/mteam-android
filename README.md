# M-Team Android

基于原生 **Kotlin + Jetpack Compose (Material Design 3)** 构建的 M-Team (馒头) 站点浏览客户端。

## 核心功能

- **安全 API 配置**：使用 M-Team 官方 REST API (`https://api.m-team.cc`) 与 `x-api-key` 鉴权，支持自定义域名与 User-Agent，凭证通过 Android Keystore (`EncryptedSharedPreferences`) 本地加密存储。
- **种子浏览与检索**：支持综合 / 电影 / 电视 / 官组（及可选成人专区）分类切换、关键词搜索、优惠筛选（FREE / 2xFREE / 50% / 30%）、下拉刷新与分页加载，并自动展示下载历史状态（已完成 / 下载中）。
- **种子详情与媒体预览**：封面轮播、手势缩放全屏看图、原生 BBCode 简介渲染（支持图文混排、链接跳转、引用与 MediaInfo 代码块）、分页评论浏览。
- **收藏与下载**：一键收藏 / 取消收藏、实时生成临时下载链接（`/api/torrent/genDlToken`）、复制链接或直接下载 `.torrent` 文件到系统 `Download/MTeam/` 目录。
- **个人数据看板**：展示用户名、分享率、上传量、下载量、魔力值、时魔（每小时魔力）与做种体积。

## 获取 M-Team API Key

1. 登录 M-Team 网页版。
2. 进入 **控制台 → 实验室 → 存取令牌**。
3. 点击生成新令牌并复制到 App 的连接配置页面即可完成验证。

## 本地构建

### Debug 构建
```bash
./gradlew assembleDebug
```

### Release 签名构建
在项目根目录创建 `keystore.properties`（已被 `.gitignore` 忽略，切勿提交到仓库）：

```properties
storeFile=keystore/mteam-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=mteam
keyPassword=YOUR_KEY_PASSWORD
```

然后运行：
```bash
./gradlew testDebugUnitTest assembleRelease
```

## 技术栈

- **UI**: Kotlin 2.0, Jetpack Compose, Material 3, Navigation Compose, Coil
- **网络与序列化**: OkHttp 4, Retrofit 2, Kotlinx Serialization
- **安全存储**: AndroidX Security Crypto (`EncryptedSharedPreferences`)
- **测试**: JUnit 4, Coroutines Test, OkHttp MockWebServer
