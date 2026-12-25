# 🚫 请不要在任何公开平台宣传本软件

本软件不接受任何形式的公开宣传。若出现公开宣传、搬运或引流，仓库维护者可能随时归档或隐藏仓库，并删除已编译的发行版。

# 🌸 JMComic+

**🔞 R18 警告：未满 18 岁禁止下载和使用。**

JMComic+ 是一个使用 Kotlin 开发的 Android 客户端，用于浏览、搜索、阅读和管理禁漫天堂（JMComic）公开的漫画内容。

当前项目以 Jetpack Compose、Material 3、ViewModel、StateFlow、OkHttp、Jsoup、kotlinx.serialization 为主要技术栈，围绕漫画浏览、详情、阅读、搜索、分类、收藏、历史、下载、登录、签到、评论、设置和隐私保护等功能组织。

- **无广告**：不含任何广告 SDK，不弹窗、不埋点。
- **轻量化**：只用必要依赖，不塞与阅读无关的功能。
- **本应用没有任何官方网站**。GitHub Release 是唯一下载及更新渠道。
- 这是独立开源项目，与禁漫天堂站点**没有任何隶属或合作关系**。所有漫画内容版权归原作者与原站所有。

## 📱 应用截图

Windows 模拟器截图（统一 1080×2400，已去除状态栏），覆盖 1.1 新增功能。

| 首页 | 分类 | 详情 |
| --- | --- | --- |
| ![首页](docs/screenshots/home.png) | ![分类](docs/screenshots/category.png) | ![详情](docs/screenshots/detail.png) |

| 阅读器 | 搜索（漫画号直达） | 书架 |
| --- | --- | --- |
| ![阅读器](docs/screenshots/reader.png) | ![搜索](docs/screenshots/search.png) | ![书架](docs/screenshots/shelf.png) |

| 设置 | 通知详情 |
| --- | --- |
| ![设置](docs/screenshots/settings.png) | ![通知详情](docs/screenshots/notification.png) |

## 📜 目前做了什么

### 浏览与阅读

- 首页聚合最近更新与日/周/月排行、最多喜欢、最多观看，分组横滑。
- 分类页：内容类型 × 排序 × 时间段三级筛选，筛选区吸顶，可一键折叠，三列网格（可在设置切换 2/3/4 列）；下滑到底自动加载，到底显示「已经到底了」，不再有「加载更多」按钮。
- 详情页：封面、简介、章节目录、评论、收藏，支持点击词条跳转搜索。
- 阅读器：左右翻页 / 上下滚动，四种背景，图片清晰度可选，预载下一章，屏幕常亮；底部进度条可拖动/点击跳转任意页，页码与画面实时同步。
- 完整实现站点分块乱序还原算法，长图降采样防 OOM；图片走自管管线，绝不 `recycle()` 正在显示的位图。

### 搜索与发现

- 搜索支持作品/作者/标签/演员/站点范围与排序、时间段筛选。
- 搜索历史本地保存，可单条删除与清空。
- 热门标签、排行榜、论坛入口。

### 账号与本地数据

- 账密登录与内置网页登录，自动处理 Cloudflare 人机验证。
- 登录后可同步收藏与历史、签到、发评论。
- 收藏、历史、阅读进度、下载全部存本机，未登录也能用书架。

### 页面切换与返回

- 五个主 tab 与详情/阅读/搜索等二级页之间切换无闪烁，返回时列表位置、筛选折叠状态、滚动进度原样保留。
- 二级页顶栏正确避让状态栏，独立页面均带可见返回箭头。

### 网络与缓存

- 多级缓存：列表/详情/章节按 TTL 落盘，五档上限可配（300 MB / 500 MB / 1 GB / 2 GB / 不限制），断网也能回看已加载内容。
- 镜像自动轮换，请求带 Referer 防盗链。

### 更新与通知

- 启动检查新版本，下载后校验 SHA-256 再安装，全流程可追溯。
- 站点公告、新版本提醒统一收进通知中心（最多 100 条）。

### 设置

- 17 项设置：主题、动态取色、翻页方式、图片清晰度、背景、预载、屏幕常亮、缓存档位与清理、仅 Wi-Fi 下载、并发数、列表列数、自动更新等。

## 📥 下载

前往 [Releases](https://github.com/Starchaser-Cyber/JMComicWebView/releases) 下载最新 APK。

当前版本 **v1.3.1**（versionCode 14）：[直接下载 APK](https://github.com/Starchaser-Cyber/JMComicWebView/releases/download/v1.3.1/JMComic%2B-1.3.1-release.apk)

| 项目 | 值 |
| --- | --- |
| 文件名 | `JMComic+-1.3.1-release.apk` |
| 大小 | 53119014 字节 |
| SHA-256 | `38ade278ef32346db30ab51e39554d4433d8e327a87d7e9eda20914e979826c3` |

1.3.1 更新要点：

1. 修复分类页下滑几行后进入详情再返回会回到最顶部的问题（改为 ViewModel 状态管理）。
2. 修复作者/标签/角色搜索：站点真实搜索统一走 `/search/photos` 加 `main_tag` 参数，原先 `/search/author` 等路径会被重定向到首页。
3. 阅读器新增左右翻页模式（HorizontalPager），修复重新进入时进度被重置为第 1 页。
4. 修复五个失效设置项：屏幕常亮、图片清晰度、同时下载章节数、仅 Wi-Fi 下载、预载下一章。
5. 修复评论翻页遮挡已看内容、关于页版本号写死、車號无法复制、详情标题误取「叙述：」的问题。
6. 新增功能：作者主页、标签聚合页、章节正序/倒序、收藏分组管理、批量下载、历史云端合并。

安装时系统会提示「允许安装未知来源应用」，这是安卓对非应用商店安装包的正常提示，按需授权即可。从 1.1.0 起使用统一签名证书，可直接覆盖升级。

## 🔨 构建

环境要求：JDK 21、Android SDK（compileSdk 37 / build-tools 37.0.0）、Android Studio 或命令行 Gradle。

```bash
git clone https://github.com/Starchaser-Cyber/JMComicWebView.git
cd JMComicWebView
./gradlew :app:assembleDebug
```

产物在 `app/build/outputs/apk/debug/app-debug.apk`。

用 Android Studio 打开直接运行 `app` 模块也可以。

### 签名（可选）

正式发布需要自己的签名密钥。在项目根目录 `local.properties` 中配置（该文件已被 `.gitignore` 忽略，绝不提交）：

```
jm.keystore=/path/to/your.jks
jm.keystore.pass=你的库密码
jm.key.alias=你的别名
jm.key.pass=你的密钥密码
```

也可通过环境变量 `JM_KEYSTORE` / `JM_KEYSTORE_PASS` / `JM_KEY_ALIAS` / `JM_KEY_PASS` 注入。缺少签名配置时 release 构建会回退到 debug 签名并给出警告。

## 🤝 贡献说明

- 提交代码前先确认可以通过 `:app:compileDebugKotlin` 和 13 个解析器单元测试。
- 修改分页、缓存或 Compose `Lazy*` 列表时检查重复 key 风险。
- 修改网络、登录、Cookie、Cloudflare、更新逻辑时，请说明验证方式。
- 不要提交 `local.properties`、`*.jks` 或任何凭据。

## 🧩 TODO

原 1.1 版本更新方案中的项目（分类无限下滑与翻页控件、网页登录修复、通知详情点击、窗口化弹窗、漫画号搜索、词条跳转、WebView 回调等）已在 1.2/1.3 陆续完成。剩余待办：原生登录与云端收藏拉取受站点 Cloudflare 挑战拦截，需继续寻找稳定方案。

## ⚠️ 免责声明

1. 本项目是技术学习与个人使用目的的第三方客户端，**与禁漫天堂站点无任何官方关联**。
2. 项目本身不托管、不存储任何漫画内容，仅向站点发起请求并解析展示。内容版权归原权利人或原站所有。
3. 请遵守你所在地区的法律法规。使用本项目产生的任何后果由使用者自行承担。
4. 项目不含任何广告、tracking 或盈利行为。

## 📄 许可证

本项目按 [GNU GPLv3](LICENSE) 发布。
