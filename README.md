# JMComic+

一个 **禁漫天堂（JMComic）第三方安卓客户端**。无广告、轻量化，只为把阅读这件事做得顺手。

这是独立的开源项目，与禁漫天堂站点没有任何隶属或合作关系。所有漫画内容版权归原作者与原站所有。

## 特性

- **无广告**：不含任何广告 SDK，不弹窗、不埋点。
- **轻量化**：只用必要的依赖，不塞与阅读无关的功能。
- **登录稳**：支持账密登录与内置网页登录，自动处理 Cloudflare 人机验证。
- **三列网格**：分类、搜索、榜单统一三列布局，也可在设置里切换 2/3/4 列。
- **图片正确还原**：完整实现站点分块乱序还原算法，长图降采样防 OOM，绝不 `recycle()` 正在显示的位图。
- **多级缓存**：列表/详情/章节按 TTL 落盘，五档缓存上限可配，断网也能回看已加载内容。
- **自动更新**：启动检查新版本，下载后校验 SHA-256 再安装，全流程可追溯。
- **公告与通知**：站点公告、新版本提醒统一收进通知中心。
- **阅读体验**：左右翻页 / 上下滚动、四种背景、图片清晰度、预载下一章、屏幕常亮。
- **本地数据**：收藏、历史、阅读进度、下载全部存在本机，未登录也能用书架。

## 截图

真实模拟器运行截图（Android 15 / 1080×2400）。

<div align="center">
<img src="docs/screenshots/z-01-home.png" width="270" alt="首页"/>
<img src="docs/screenshots/z-02-category.png" width="270" alt="分类"/>
<img src="docs/screenshots/w-01-search.png" width="270" alt="搜索"/>
</div>

<div align="center">
<img src="docs/screenshots/z-07-detail-catalog.png" width="270" alt="详情"/>
<img src="docs/screenshots/z-10-reader-clean.png" width="270" alt="阅读器"/>
<img src="docs/screenshots/z-05-shelf.png" width="270" alt="书架"/>
</div>

<div align="center">
<img src="docs/screenshots/s5-10-settings-top.png" width="270" alt="设置"/>
</div>

## 下载

前往 [Releases](https://github.com/Starchaser-Cyber/JMComicWebView/releases) 下载最新 APK。

安装时系统会提示「允许安装未知来源应用」，这是安卓对非应用商店安装包的正常提示，按需授权即可。

## 构建

环境要求：

- JDK 21
- Android SDK（compileSdk 37 / build-tools 37.0.0）
- Android Studio 或命令行 Gradle

步骤：

```bash
git clone https://github.com/Starchaser-Cyber/JMComicWebView.git
cd JMComicWebView
```

用 Android Studio 打开，同步 Gradle 后直接运行 `app` 模块。

命令行构建：

```bash
./gradlew :app:assembleDebug
```

产物在 `app/build/outputs/apk/debug/app-debug.apk`。

### 签名（可选）

正式发布需要自己的签名密钥。在项目根目录 `local.properties` 中配置（该文件已被 `.gitignore` 忽略，绝不提交）：

```
jm.keystore=/path/to/your.jks
jm.keystore.pass=你的库密码
jm.key.alias=你的别名
jm.key.pass=你的密钥密码
```

然后通过环境变量或 Gradle 属性注入同样的值也可。缺少签名配置时 release 构建会回退到 debug 签名并给出警告。

## 技术栈

- Kotlin + Jetpack Compose + Material 3
- OkHttp（站点请求与图片，统一带 Referer 防盗链）
- Jsoup（HTML 解析）
- kotlinx.serialization（配置与本地数据）
- 无 Coil、无 Glide：图片走自管管线，避免位图回收崩溃

## 项目结构

```
app/src/main/java/io/github/starchaser/jmclient/
├── data/
│   ├── cache/       # 页面缓存与图片预算
│   ├── image/       # 分块还原 + 图片加载
│   ├── net/         # OkHttp / 镜像 / Cookie
│   ├── parser/      # HTML 解析
│   ├── remote/      # 更新、公告、通知
│   ├── repo/        # 业务仓库
│   └── store/       # 本地偏好存储
└── ui/              # Compose 页面与组件
```

## 免责声明

1. 本项目是技术学习与个人使用目的的第三方客户端，**与禁漫天堂站点无任何官方关联**。
2. 项目本身不托管、不存储任何漫画内容，仅向站点发起请求并解析展示。内容版权归原权利人或原站所有。
3. 请遵守你所在地区的法律法规。使用本项目产生的任何后果由使用者自行承担。
4. 项目不含任何广告、 tracking 或盈利行为。

## 许可证

[GPL-3.0](LICENSE)
