# 🚫 请不要在任何公开平台宣传本软件

本软件不接受任何形式的公开宣传。若出现公开宣传、搬运或引流，仓库维护者可能随时归档或隐藏仓库，并删除已编译的发行版。

# 🌸 JMComic+

**🔞 R18 警告：未满 18 岁禁止下载和使用。**

JMComic+ 是一款使用 Kotlin + Jetpack Compose 开发的 Android 第三方客户端，用于浏览、搜索、阅读和管理禁漫天堂（JMComic）公开的漫画内容。

- **无广告**：不含任何广告 SDK，不弹广告、不埋点、不统计用户行为。
- **轻量化**：只用必要依赖，原生 Kotlin 代码约 1.1 万行，安装包约 53 MB。
- **免费开源**：按 GNU GPLv3 协议开源，无任何内购或会员体系。
- **本应用没有任何官方网站**。GitHub Release 是唯一下载及更新渠道。
- 这是独立开源项目，与禁漫天堂站点**没有任何隶属或合作关系**。所有漫画内容版权归原作者与原站所有。

[![Latest Release](https://img.shields.io/github/v/release/Starchaser-Cyber/JMComicWebView?label=%E6%9C%80%E6%96%B0%E7%89%88%E6%9C%AC&color=F7B319)](https://github.com/Starchaser-Cyber/JMComicWebView/releases)
[![Android](https://img.shields.io/badge/Android-10%2B%20(minSdk%2029)-3DDC84?logo=android)](https://github.com/Starchaser-Cyber/JMComicWebView)
[![License](https://img.shields.io/badge/License-GPLv3-blue)](LICENSE)

---

## 📥 下载与安装

### 当前版本：**v1.3.3**（versionCode 16）

- **下载页面**：[GitHub Releases](https://github.com/Starchaser-Cyber/JMComicWebView/releases)
- **直接下载 APK**：[JMComic+-1.3.3-release.apk](https://github.com/Starchaser-Cyber/JMComicWebView/releases/download/v1.3.3/JMComic%2B-1.3.2-release.apk)

| 项目 | 值 |
| --- | --- |
| 文件名 | `JMComic+-1.3.3-release.apk` |
| 文件大小 | 53,168,166 字节（约 50.7 MB） |
| SHA-256 | `e642400057de984f233b3d8d5d5a7963deb043273ba0706fed31ddc0de1c9f7f` |
| 最低系统要求 | Android 10（API 29）及以上 |
| 目标系统版本 | Android 15+（compileSdk 37 / targetSdk 37） |

### 安装与升级说明

1. **允许未知来源**：安装时系统会提示「允许安装未知来源应用」，这是 Android 对非应用商店安装包的正常安全提示，按需授权即可。
2. **覆盖升级规则**：
   - 从 **1.1.0 及以上版本**（1.1.0 / 1.2.0 / 1.3.0 / 1.3.1）升级：使用统一签名证书，可直接覆盖安装，**收藏、历史、下载和设置全部保留**。
   - 从 **1.0.0** 升级：1.0.0 使用了开发期临时证书且私钥已丢失，签名与后续版本不一致，需要先卸载 1.0.0 再安装新版（**卸载会清空本地未同步的数据，请提前备份或先登录同步**）。
3. **应用内更新**：App 启动时会自动检查 GitHub `release-meta.json`（6 小时节流），发现新版本后弹窗提示，下载完成后自动校验 SHA-256，校验通过才允许调起系统安装器，防止安装包被篡改。

---

## 📱 应用截图

以下截图均为 **v1.3.2** 在 Windows 模拟器（1080×2400）实拍，已裁去系统状态栏。

### 浏览与发现

| 首页 | 分类 | 搜索（作品 / 作者 / 标签 / 角色） |
| --- | --- | --- |
| ![首页](docs/screenshots/home.png) | ![分类](docs/screenshots/category.png) | ![搜索](docs/screenshots/search.png) |

| 排行榜 | 标签聚合页 | 作者主页 |
| --- | --- | --- |
| ![排行榜](docs/screenshots/ranking.png) | ![标签聚合页](docs/screenshots/tag_page.png) | ![作者主页](docs/screenshots/author.png) |

### 详情、词条与阅读

| 作品详情 | 词条分组 | 章节目录与批量下载 |
| --- | --- | --- |
| ![作品详情](docs/screenshots/detail.png) | ![词条分组](docs/screenshots/tags.png) | ![章节目录](docs/screenshots/catalog.png) |

| 阅读器（左右翻页 + 进度条） | 评论区 |
| --- | --- |
| ![阅读器](docs/screenshots/reader.png) | ![评论区](docs/screenshots/comments.png) |

### 书架、账号与设置

| 书架（收藏 / 历史 / 下载） | 「我的」与账号入口 | 设置页 |
| --- | --- | --- |
| ![书架](docs/screenshots/shelf.png) | ![我的](docs/screenshots/me.png) | ![设置](docs/screenshots/settings.png) |

| 通知中心 |
| --- |
| ![通知中心](docs/screenshots/notification.png) |

---

## ✨ 功能特性

### 浏览与发现

- **首页聚合**：最近更新、日排行、周排行、月排行、最多喜欢、最多观看 6 个分组并发拉取，横滑浏览，点「查看更多」进入独立分组页。
- **分类浏览**：内容类型（全部 / 其他類 / 同人 / 韓漫 / English Manga / 短篇 / 單本）× 6 种排序（最新 / 最多點閱 / 最多圖片 / 最高評分 / 最多評論 / 最多愛心）× 4 种时间段（全部 / 今天 / 這週 / 本月）自由组合，共 168 种组合。
- **附加筛选与热门标签**：支持漢化、日語、CG圖集、禁漫去碼、禁漫上色一键标签筛选，以及站点热门标签直达；筛选区可一键折叠，折叠状态记忆保存。
- **无限下滑与下拉刷新**：滑到底自动加载（站点无更多数据时显示「已经到底了」，无「加载更多」按钮抽搐问题）；下拉手势刷新第一页；切换筛选后自动重新加载。
- **跨页面保位与零闪烁**：分类、首页、搜索、详情、排行榜等列表使用 ViewModel + `SaveableStateHolder` 保存状态，点进详情再返回时停在原来的位置，不重新请求、不跳回顶部。

### 搜索与词条跳转

- **四种搜索范围**：作品（默认名称搜索）、作者、标签、角色，全部对接站点真实的 `main_tag` 参数，返回真实作品结果。
- **六种排序与时间段筛选**：支持最新、最多點閱、最多圖片、最高評分、最多評論、最多愛心排序，支持时间段筛选和分页加载。
- **漫画号直达**：直接输入纯数字或 `JM` + 数字（如 `1114751` 或 `JM1114751`）直接按编号打开；编号不存在时显示明确的「未找到作品」提示页，支持按关键词继续搜索。
- **搜索历史**：自动保存最近 20 条搜索记录，支持单条删除和一键清空；搜索关键词、筛选条件和滚动位置跨页面保留。
- **详情页词条分组**：按站点 `data-type` 提取作品、登场人物、分类标签、作者、上传者五类词条并分组展示，点击词条直接跳转：
  - 作者词条 → 作者主页
  - 标签词条 → 标签聚合页
  - 作品 / 登场人物词条 → 对应范围的搜索结果页

### 详情与目录

- **详情页信息**：封面大图 + 标题、作者（点击直达作者主页）、话数、喜歡数、話數/章節统计、状态，可长按复制車號（JM 编号），完整简介与标签分组展示，底部相关推荐。
- **三个子标签**：漫畫介紹 / 目錄 / 評論。目录默认三列网格排列，支持**正序 / 倒序切换**，方便追更直接看最新话。
- **批量下载**：目录页点「批量下载」进入多选模式，可单选、全选多话一键加入下载队列，右上角「完成」开始下载。

### 阅读器

- **两种翻页方式**（设置页可切换，进出阅读器自动生效）：
  - **左右翻页**：基于 `HorizontalPager` 单页显示，滑动翻页，图片居中完整显示（`ContentScale.Fit`）。
  - **上下滚动**：长图流式排列，按原图宽高比自撑高度（`autoHeight`），无缝上下滑动。
- **可拖动进度条**：底部显示实时页码（如 `48 / 125`），支持点击任意位置跳转，也支持按住滑块拖动松手跳转；拖动期间锁定回写防止抖动，松手后平滑滚动到目标页。
- **阅读进度记忆**：自动按作品保存章节和页码，下次进入自动恢复到上次阅读位置（先恢复进度再允许写入，不会出现进度被覆盖成第 1 页的竞态）；详情页主按钮显示「继续阅读 第 N 话」。
- **图片与背景设置**：图片清晰度三档（标清 720px / 高清 1080px / 原图 1920px 解码宽度），四种阅读背景（纸白 / 米黄 / 深灰 / 纯黑），工具栏纯黑半透明浮层，页码带深色底衬保证亮图上也清晰可见。
- **屏幕常亮与预载**：开启「屏幕常亮」后阅读时窗口设置 `FLAG_KEEP_SCREEN_ON` 防锁屏；开启「预载下一章」后自动在后台预取下一章图片信息写入缓存，翻章更快。
- **长按保存与单话下载**：长按图片将**已还原乱序**的图片保存到相册；顶栏下载按钮可将当前话加入离线下载队列。

### 收藏、书架与离线

- **本机优先**：未登录也能收藏、记录历史、下载漫画，数据全部存本机 SharedPreferences（JSON 序列化）。
- **收藏分组管理**：书架页支持创建、删除自定义收藏分组，每个收藏卡片右上角「分组」按钮可将漫画移入指定分组，支持「全部 / 默认分组 / 自定义分组」一键筛选。删除分组时组内漫画自动回到默认分组，不会丢失收藏。
- **离线收藏同步**：未登录收藏标记为 `LOCAL_ONLY`，登录后自动同步到云端账号（`PENDING_UPLOAD` → `SYNCED`）；取消收藏在登录态下标记 `PENDING_REMOVE`，同步成功后再本地删除；同步失败保留本地状态下次重试，**任何一步失败都不丢本地收藏**。同步引擎支持翻页拉取云端全部收藏合并（最多 20 页）。
- **历史云端合并**：登录状态下进入书架，自动拉取云端浏览历史与本地历史合并去重，换设备后历史不丢。
- **离线下载**：图片下载前完成乱序还原并以 `.webp` 存到应用私有目录，支持断点续传（已存在文件跳过）、启动时自动恢复上次未完成的下载任务、失败任务一键「重试」、任意任务一键「删除」（同时清理本地文件）。
- **下载设置**：同时下载章节数（1~4，动态信号量门限实时生效）、仅 Wi-Fi 下载（开启后非 Wi-Fi/以太网环境自动暂停任务为等待状态）。

### 账号与社区

- **双路径登录**：原生账密登录（直接 `POST /login`，严格校验用户资料二次确认）+ 内置 WebView 网页登录（处理 Cloudflare 人机验证，登录成功后自动提取会话 Cookie 并关闭页面返回）。不保存明文密码。
- **会话与 Cookie 管理**：OkHttp 使用 `WebViewCookieJar` 直接读写系统 WebView 的 `CookieManager`，网页验证或网页登录拿到的 `cf_clearance` 与会话 Cookie 自动共享给所有 API 请求；支持完整 Cookie 属性保存（Domain / Path / Secure / HttpOnly / Expires / SameSite）。
- **登录后自动同步**：登录成功自动触发收藏上传与云端拉取合并。
- **签到与任务**：每日签到（读取 `daily_id` 与 `oldStep`，调用站点签到接口），显示本月签到日历和连续签到天数。
- **评论系统**：详情页评论入口进入独立评论页，列表展示作者、等级、时间、正文、点赞数和「回复」；分页加载时不遮挡已看评论；支持发表评论和回复评论（自动保留草稿，未登录时引导登录）；点赞支持本地即时反馈。
- **排行榜与论坛**：日/周/月热门作品榜单，论坛帖子列表与详情入口。
- **我的页面**：账号状态卡片、收藏/历史/下载数量统计、签到、排行榜、论坛、设置入口；右上角常驻设置按钮。

### 缓存、网络与安全

- **图片管线（自研 Scrambler / JmImage）**：
  - 完整实现站点分块乱序还原算法，按章节 photo id 和 scramble_id 计算切割块数并重组像素（多话作品严格使用章节 photo id，避免错位竖条）。
  - 使用 RGB_565 解码和 Canvas 自绘，绝不使用 Coil `AsyncImage`（避免 bitmap 池回收正在显示的图导致闪退），绝不 `recycle()` 正在使用的位图。
  - 同 URL 并发请求去重（`inFlight` Deferred 合并），防止同图并发拉取撞上限流。
- **页面缓存 Session 化**：详情/列表 HTML 按 sessionId 落盘缓存，本次运行期间**永不淘汰**（滑走滑回秒开，不重新加载）；下次启动 App 时只清理上一次运行留下的缓存。支持缓存总开关和五档磁盘/内存预算（300 MB / 500 MB / 1 GB / 2 GB / 不限制）及手动一键清空。
- **镜像轮换与防盗链**：内置多镜像域名池，请求失败自动切换下一个镜像并更新全局 `activeMirror`，图片请求自动带上当前镜像的 Referer 防盗链。
- **更新与公告**：启动检查更新（带版本号与 `apkUrl` 非空双重校验防误报）+ 后台公告轮询（每 5 分钟检查 `release-meta.json`，新公告写入通知中心但不打断当前阅读）+ 通知中心管理（全部已读、清空、点击跳转）。

### 设置项一览（全部实测生效）

| 分类 | 设置项 | 说明 |
| --- | --- | --- |
| 外观 | 主题（跟随系统 / 浅色 / 深色）、动态取色 | Material You 动态取色（Android 12+） |
| 阅读 | 翻页方式（左右翻页 / 上下滚动） | 切换后重新进入阅读器即生效 |
| 阅读 | 图片清晰度（标清 / 高清 / 原图） | 控制解码最大宽度 720 / 1080 / 1920 |
| 阅读 | 背景（纸白 / 米黄 / 深灰 / 纯黑） | 四种阅读背景色 |
| 阅读 | 预载下一章 | 后台预取下一章图片列表 |
| 阅读 | 屏幕常亮 | 阅读时保持屏幕常亮 |
| 缓存 | 页面缓存开关、磁盘预算五档、立即清除缓存 | 运行期不淘汰，跨启动清理 |
| 下载 | 仅 Wi-Fi 下载、同时下载章节数（1-4） | 实时控制下载并发与网络类型 |
| 显示 | 列表列数（2 / 3 / 4 列） | 控制分类页等网格列数 |
| 更新 | 启动时检查更新、立即检查 | 手动检查忽略节流 |
| 网络 | 当前线路显示、打开网页验证、清除 Cookie | 自助通过 CF 人机验证或重置 Cookie |

---

## 📝 更新记录

### v1.3.3（2026-12-26 · versionCode 16）

**账号登录与书架同步重构（修复登录闪烁、头像缺失、历史占位与收藏同步失败）**

- **统一登录态与书架数据源**：新增全局 `SessionStore` 与 `LibraryStore`（`StateFlow`），「我的」与「书架」观察同一份实时数据。登录后切 tab 不再闪回「未登录」，历史/收藏合并后数量即时联动。
- **修复登录后跳转错乱**：WebView 登录成功回调增加原子去重（`AtomicBoolean`），只触发一次 `onLoginSuccess`；新增 `NavController.popLoginFlow()` 只弹掉 Web 登录页与原生登录页两层，不再误弹到其它页面。
- **修复登录误判**：站点 2026 起会话存储在 `AVS` Cookie 中，不再使用旧版 `ipb_member_id`；原先按旧 Cookie 判定导致登录后不识别。同时处理 `.domain` 与 host-only 同名 `AVS` 重复导致的请求串 Cookie 问题，登录成功后自动收敛为唯一会话 Cookie。
- **修复原生登录误报「密码错误」**：改用站点真实 AJAX 登录协议（`submit_login=1` + `X-Requested-With`），按返回 JSON `status`（1=成功）判定结果。
- **真实昵称与头像**：昵称优先从个人中心链接 `/user/{name}` 或 `.user-name` 提取（不再误取「個人資料」「已登录用户」）；头像通过 `img.header-personal-avatar` 及 `/media/users/` 提取，个人主页 URL 修正与相对封面解析修复。
- **修复云端收藏同步失败**：站点真实收藏页路径为 `/user/{username}/favorite/albums`（原代码用 `/favorite/albums` 返回 404），历史路径为 `/user/{username}/favorite/watchlist`（原 `/user/history` 错误）。进入书架自动同步收藏，同步状态只在真正成功后显示「已同步 HH:mm」。
- **安全合并防误删**：收藏页与历史页校验登出链接存在且 URL 正确（防止把重定向到个人主页的页面误当成列表）；本地已有已同步收藏而云端返回空列表时中止合并并保留本地数据；退出登录只清会话 Cookie，不删除本地收藏。
- **历史分页拉取与元数据自动补全**：云端历史最多拉 5 页并去重；封面使用 `cdn-msp` 图片域并去除空 `?v=` 参数；占位标题、旧封面失效条目由 `AlbumMetadataHydrator` 自动请求详情补齐标题、作者和封面，无需点击即可正常显示。
- **其它**：绝对 URL 请求不再与镜像前缀重复拼接；网络请求超时/SSL 中断自动重试 3 次；启动公告弹窗同一内容只弹一次（通知中心仍保留记录）。

### v1.3.2（2026-12-25 · versionCode 15）

**新增与修复**

- **修复评论区经常显示「还没有评论」**：站点详情页已改为通过 AJAX 异步加载评论，原先请求 `/album/{id}/?page=N` 解析 HTML 中的 `div.timeline` 经常拿到不含评论的页面模板。现改为直接调用站点官方评论分页接口 `/ajax/album_pagination`（POST `video_id` / `page`），从返回 JSON 的 `code` 字段提取真实评论 HTML 并解析，评论展示稳定可靠。
- **修复详情页标题错误**：原先 `og:title` / URL slug 带有「第1話-」话数前缀，或误取页面第一个 `h2`（「敘述：」标题）导致标题变成「敘述：xxx」。现改为优先读取站点专用标题元素 `#book-name`（`<h1 class="book-name">`），并过滤 `RGDESCTOKEN` 模板占位符与「- 禁漫天堂 Comics」尾巴。
- **补全词条「上传者」提取**：原先只匹配简体中文「上传者」，漏掉站点实际使用的繁体「上傳者」，且未正确处理紧跟在 `</h2>` 后的纯文本节点。现同时匹配简繁标题，并严格从相邻 `TextNode` 提取上传者名字，避免误抓相邻 div 内容。

### v1.3.1（2026-12-25 · versionCode 14 · commit `b9956a3`）

**核心修复**

- **分类页返回丢位置根治（ViewModel 重构）**：新增 `CategoryViewModel`，将列表数据、页码、筛选条件、滚动索引统一收进 ViewModel 生命周期管理。返回时直接命中内存数据，不再自动重拉第一页替换列表；`rememberSaveable` 增加 `cacheKey` 隔离防止筛选状态串扰；页面销毁时同步回写滚动位置。
- **搜索功能修复（作者 / 标签 / 角色搜不到）**：定位到站点并不存在 `/search/author` 等独立路径（请求会 302 跳回首页），真实搜索统一走 `/search/photos` 并靠 `main_tag` 参数区分（0=名称、2=作者、3=标签、4=角色）。重写 `Endpoints` 与 `CatalogRepo` 搜索拼接逻辑；解析器选择器从只认 `/search/photos` 扩展到 `/search/` 所有链接，标签跳转使用正确的 `main_tag=3` 路径。
- **阅读进度重置竞态修复**：增加 `progressRestored` 标志，必须先完成历史进度恢复后才允许写入存储，避免进入阅读器时 `currentPage=0` 覆盖已保存进度。
- **失效设置项全部补全**：
  - 新增 `HorizontalReader`（`HorizontalPager` 左右翻页模式），`readerMode` 真正生效，顶栏提示文案跟随模式变化。
  - `keepScreenOn` 接入 `FLAG_KEEP_SCREEN_ON`（离开阅读器自动清除）。
  - `imageQuality` 接入 `JmAsyncImage.maxWidth`（标清 720 / 高清 1080 / 原图 1920）。
  - `preloadNextChapter` 实现后台预取下一章并写入 `PageCache`。
  - 下载并发改为动态信号量门限读取 `store.downloadParallel`；新增 `isOnWifi()` 网络检查实现「仅 Wi-Fi 下载」。
  - 阅读设置通过 `ON_RESUME` 生命周期事件监听刷新，修改设置返回后立即生效。
- **其他修复与体验优化**：
  - 评论页翻页 `loading` 拆分为首屏与加载更多两个状态，翻页不再整屏 Loading 遮挡已看评论；失败保留列表并提示重试。
  - 下载列表增加「删除」和「重试」按钮。
  - 「关于」页版本号改为读取 `BuildConfig.VERSION_NAME` / `VERSION_CODE`，不再写死 2.2.0。
  - 車號使用 `SelectionContainer` 支持长按复制。
  - 评论点赞后点赞数本地即时增减。
  - 分组页无限下滑增加列表大小 key 防抖；更新通知清理逻辑保留用户「稍后」的新版本提醒；阅读器页码文字加深色半透明底衬提高对比度。

**新增功能**

- **作者主页**：独立页面展示指定作者全部作品，支持网格浏览、分页加载和位置保留。
- **标签聚合页**：独立页面展示指定标签全部作品，走 `main_tag=3` 标签搜索，支持分页加载。
- **章节正序 / 倒序切换**：详情页目录支持一键切换排序，快速定位最新章节。
- **收藏分组管理**：支持创建、删除分组，单本收藏移入分组，按分组筛选展示。
- **批量下载**：详情页目录支持多选/全选后批量加入下载队列。
- **阅读历史云端合并**：登录后进入书架自动拉取云端历史与本地合并去重并写回本地。

### v1.3.0（2026-12-19 · versionCode 13 · commit `15ddb87`）

- **分类页刷新交互重做**：删除底部 `PageFooter`（上一页 / 下一页 / 加载更多按钮），只保留下拉刷新；滑到底自动加载下一页，彻底到底后显示静态「已经到底了」，无按钮抽搐；移除 `LocalStore.infiniteScroll` 开关。
- **跨页面保位方案 B2**：在 `AppRoot` 引入 `rememberSaveableStateHolder()` + `SaveableStateProvider(key)`（tab 使用 `tab_<name>`，栈内页面使用 `entry_<id>`），出栈时回调 `onEntryRemoved` 清理对应保存状态；首页、分类、详情、搜索、书架、排行、评论、通知列表滚动状态全部改用 `rememberSaveable(saver = ...)` 保存。
- **阅读器新增可拖动进度条**：底部新增 Material 3 `Slider`，支持拖拽跳转和页码同步；加入 `dragging` 闸门、`seekJob` 取消与 `dragGen` 代数保护，防止拖动与滚动回写互相干扰。
- **模拟器实测后追加修复**（commit `15ddb87`）：删除 `Slider` 的 `steps` 刻度点参数，避免 68 个刻度点糊住滑轨；修复详情页、设置、登录、签到、评论、排行、论坛、分区、未找到页等 12 处独立页面顶栏钻入状态栏的问题（移除 `windowInsets = WindowInsets(0,0,0,0)` 或按 `standalone` / `onBack != null` 区分 tab 与独立路由）；独立 push 的浏览历史和关键词搜索页补充可见返回箭头。
- **README 与 `release-meta.json` 更新至 1.3.0**（commit `df712dc`），发布 v1.3.0 Release APK。

### v1.2.0（2026-12-11 · versionCode 12 · commit `2b913cb`）

- **词条分组展示与简介修复**：详情页词条按作品 / 登场人物 / 分类标签 / 作者分组展示（`TagItem` / `TagType`），点击词条携带对应 `scope` 跳转搜索；详情页 URL 强制带尾斜杠 `/album/{id}/` 确保返回完整页面；简介改为解析 `#intro-block` 内「敘述：」之后的文本并过滤站点占位词。
- **离线收藏与同步引擎**：未登录也能收藏并保存到本机，新增 `SyncState`（`LOCAL_ONLY` / `PENDING_UPLOAD` / `PENDING_REMOVE` / `SYNCED`）与 `SyncEngine` 合并引擎；登录后自动推送本地待同步收藏并拉取云端收藏合并，拉取失败不改动本地数据。
- **漫画号搜索直达与未找到提示**：识别纯数字或 `JM` 前缀编号直接打开；确认编号不存在时进入 `AlbumNotFoundScreen` 明确提示，避免把首页推荐误当搜索结果。
- **缓存 Session 化**：引入 `CacheManager` / `CacheTier` 五档磁盘与内存预算，`PageCache` 只在下次启动 App 时清理上一次 session 的缓存，本次运行内不再按 TTL 过期。
- **全屏沉浸式网页验证与窗口弹窗**：网页验证改为全屏 WebView（`windowInsetsPadding(WindowInsets.statusBars)`），返回键支持网页内后退；启动公告、推广、更新弹窗统一交给 `PopupManager` 状态机管理（Idle / UpdatePrompt / Downloading / InstallReady / Promo / AnnouncementPopup）。
- **公告后台与通知中心**：上线独立公告管理后台（`notice.kiana.dpdns.org`），App 每 5 分钟轮询 `release-meta.json` 读取公告与新版本信息；通知中心统一收纳更新提醒与公告（上限 100 条，按标题 hash 去重）。
- **下载启动恢复**：`DownloadManager.resumePending` 在启动时自动恢复上次未完成的下载任务，避免永久卡在「下载中」。

### v1.1.0（2026-12-11 · versionCode 11 · commit `938cd7e`）

- **统一发布签名证书**：更换为正式签名证书（alias `jmclient`），此后 1.1.0 及以上版本均可直接覆盖升级（1.0.0 临时证书丢失无法直接覆盖）。
- **列表分页与保位**：修复分类页与搜索结果分页逻辑，切 tab / 进详情返回保留列表数据。
- **词条搜索与漫画号直达**：支持点击标签搜索、搜索栏输入 JM 编号直达详情。
- **网页登录回调改进**：内置 WebView 登录成功后回传结果并关闭页面。
- **窗口化弹窗**：公告与更新改为窗口对话框样式展示，更新 README 与应用截图。

### v1.0.0（2026-12-10 · versionCode 10 · commit `4616b82`）

- **首个正式开源版本**：基于 Kotlin、Jetpack Compose、Material 3 构建五大主 tab（首页、分类、搜索、书架、我的）。
- 实现详情页、章节阅读器（上下滚动、长按保存已还原图片）、分块乱序还原算法（`Scrambler`）与防盗链图片加载。
- 实现本地收藏、历史、阅读进度保存，账号密码登录、签到、评论基础框架，以及版本更新检查与 APK 下载 SHA-256 校验安装。

---

## ❓ 常见问题（FAQ）

### 1. 为什么打开后提示「站点需要人机验证」或「网络不可用」？

禁漫天堂使用 Cloudflare 防护，部分地区或网络环境下会拦截直连请求。

- 如果你本身有代理，请确保系统或代理软件已开启（模拟器/真机需在系统 Wi-Fi 设置中配置代理）。
- 也可以在 **设置 → 网络 → 打开网页验证** 中，用内置浏览器打开站点完成一次 Cloudflare 人机验证，验证通过后 `cf_clearance` Cookie 会自动共享给 App 的接口请求。
- App 内置了多个镜像域名，某个镜像故障时会自动切换其他镜像。

### 2. 为什么「原生账密登录」提示密码错误或失败？

站点原生登录接口同样受 Cloudflare 防护，非浏览器客户端直接 `POST /login` 经常被拦截或要求验证码。

**推荐点击登录页的「用网页登录（人机验证）」**：在内置 WebView 里像正常浏览网页一样输入账号密码（必要时完成人机验证），登录成功后 App 会自动获取会话并关闭页面，返回后自动同步你的收藏。

### 3. 收藏的漫画会丢失吗？

- 未登录时的收藏保存在手机本地，卸载 App 会清空（清空前建议先登录同步）。
- 登录后收藏的漫画会自动推送到你的站点账号；本地修改采用「先标记、同步成功再删除/确认」的策略，网络失败会保留待同步状态重试，不会直接抹掉本地数据。

### 4. 为什么登录后作者名显示「已登录用户」而不是我的用户名？

部分站点模板下 WebView 自动提取昵称的元素选择器匹配不到，会先用兜底名称显示。只要签到、评论、收藏同步等操作能正常执行，就代表登录会话是有效的；你也可以进入「我的」下拉刷新资料。

### 5. 为什么「仅 Wi-Fi 下载」开启时下载一直不动？

这是预期保护行为：当你处于移动数据网络下，任务会自动暂停并显示为「等待」状态，避免消耗流量。连接到 Wi-Fi 后，删除该任务重新下载或重进 App 即可继续（已下载的页会自动跳过，支持断点续传）。

### 6. 阅读进度条怎么用最方便？

进入阅读器后**轻点屏幕中央**呼出顶部/底部工具栏，底部滑轨即可拖动；直接点滑轨某处也能跳到对应位置。滑到底部标签页码实时显示当前页 / 总页数。

### 7. 为什么不能用手机浏览器直接访问 GitHub 下载链接？

GitHub Release 下载走 `github.com` 域名跳转，部分国内网络访问 GitHub 较慢或被重置，建议在开启代理的环境下下载，或使用手机浏览器自带的下载重试功能。

---

## 💡 使用技巧

1. **找本最快的方式**：如果知道車號（编号），直接在搜索框输入 `JM编号` 或纯数字回车，一秒直达作品页，不用翻页找。
2. **追更找最新话**：进入作品详情 → 切到「目錄」 → 点右上角「正序」切换成「倒序」，最新章节排在最前面。
3. **批量离线下载**：在「目錄」点「批量下载」→ 勾选想看的几话（或「全选」）→ 再点一次「完成」即可后台排队下载，下载完在「书架 → 下载」离线看。
4. **整理书架**：先在书架点「管理分组」新建几个分组（如「追更」「已看完」「待看」），然后在收藏的卡片右上角点「分组」把书放进去，之后一键筛选查看。
5. **顺藤摸瓜找同作者**：详情页点击作者名字（或「作者」词条组里的名字），直接进入该作者的全部作品列表。
6. **找同题材作品**：点击详情页「分类标签」里的任意标签胶囊，直接进入该标签聚合页浏览同标签作品。

---

## 🏗️ 技术架构

### 技术栈

- **语言与构建**：Kotlin 2.5.0、JDK 21、Gradle 9.9.3、AGP 9.5.3
- **UI**：Jetpack Compose、Material 3（Material Expressive 风格，白底 + 琥珀色 `#F7B319` 单一强调色）、`androidx.navigation` 自研轻量路由栈（`NavController`）
- **网络与解析**：OkHttp（自研 `WebViewCookieJar` 桥接 WebView Cookie）、Jsoup（HTML 解析）
- **序列化与存储**：kotlinx.serialization（JSON 存储）、SharedPreferences（配置/收藏/历史/进度）、磁盘文件缓存（页面 HTML 与图片）
- **状态管理**：ViewModel + StateFlow（首页、分类、详情、阅读器等）+ `rememberSaveableStateHolder`（跨路由状态保存）
- **Web 验证**：Android WebView（Cloudflare 人机验证与网页登录、Cookie 同步）

### 目录结构

```text
app/src/main/java/io/github/starchaser/jmclient/
├── MainActivity.kt                 # AppRoot、主 Scaffold、路由分发、BackHandler
├── data/
│   ├── net/                        # Endpoints 路径定义、JmHttp 客户端、SiteHttp 镜像轮换、JmSession
│   ├── parser/                     # JmParser（Jsoup 解析详情、列表、章节乱序参数、词条、评论）
│   ├── repo/                       # JmRepository 门面、CatalogRepo 目录业务、AccountRepo 账号业务、ErrorMapper
│   ├── image/                      # Scrambler 分块乱序还原算法、JmImage 缓存管线、JmAsyncImage
│   ├── cache/                      # CacheManager / PageCache session 化磁盘缓存与预算档位
│   ├── store/                      # LocalStore（收藏/分组/历史/进度/搜索历史/下载/草稿/设置）
│   ├── sync/                       # SyncEngine 收藏同步合并引擎
│   ├── download/                   # DownloadManager 离线下载队列、并发门限、Wi-Fi 检查与断点续传
│   └── remote/                     # RemoteMetaRepo、UpdateChecker、ApkDownloader、NotificationCenter
└── ui/
    ├── home/                       # 首页
    ├── category/                   # 分类页（无限下滑、下拉刷新）
    ├── search/                     # 搜索页（作品/作者/标签/角色 + 漫画号直达）
    ├── detail/                     # 详情页（词条分组、目录倒序/批量下载）、未找到页
    ├── aggregation/                # 作者主页、标签聚合页
    ├── reader/                     # 阅读器（左右翻页 / 上下滚动、可拖动进度条）
    ├── library/                    # 书架（收藏/历史/下载、分组管理）
    ├── account/                    # 我的页
    ├── login/                      # 登录页（原生 + 网页登录入口）
    ├── comments/                   # 评论区（分页追加、回复、草稿）
    ├── section/                    # 首页分组「查看更多」列表
    ├── checkin/                    # 每日签到与月历
    ├── misc/                       # 排行榜、论坛
    ├── settings/                   # 设置页
    ├── webview/                    # 内置全屏 WebView（验证与网页登录）
    ├── notification/               # 通知中心
    ├── popup/                      # PopupManager 弹窗状态机
    ├── component/                  # 通用组件（AlbumCard、EmptyBox、ErrorBox、EndOfList 等）
    └── vm/                         # ViewModel 与 PageCache
```

---

## 🔨 构建说明

### 环境要求

- **JDK 21**
- **Android SDK**：`compileSdk 37` / `targetSdk 37` / `build-tools 37.0.0`，最低支持 `minSdk 29`
- Android Studio 最新稳定版，或命令行 Gradle 9.9.3（使用项目自带 `./gradlew`）

### 命令行构建

```bash
# 克隆仓库
git clone https://github.com/Starchaser-Cyber/JMComicWebView.git
cd JMComicWebView

# 构建 Debug 包
./gradlew :app:assembleDebug

# 运行单元测试（解析器测试）
./gradlew :app:testDebugUnitTest
```

Debug 产物位于：`app/build/outputs/apk/debug/app-debug.apk`（debug 包 applicationId 带 `.debug` 后缀，可与正式版共存）。

### 签名配置（Release 构建）

正式发布请使用自己的 keystore。在 `local.properties`（已被 `.gitignore` 忽略，**绝不提交**）中配置：

```properties
sdk.dir=/path/to/Android/sdk
jm.keystore=/path/to/your.jks
jm.keystore.pass=你的库密码
jm.key.alias=你的别名
jm.key.pass=你的密钥密码
```

也可以在构建时通过 `-P` 参数注入（适用于 CI 或脚本）：

```bash
./gradlew :app:assembleRelease \
  -Pjm.keystore=/path/to/your.jks \
  -Pjm.keystore.pass=你的库密码 \
  -Pjm.key.alias=你的别名 \
  -Pjm.key.pass=你的密钥密码
```

缺少签名配置时，release 构建会回退到 debug 签名并给出警告。签名后可用 Android SDK `apksigner` 校验签名信息。

---

## 🤝 贡献说明

- 提交代码前请确保 `:app:assembleDebug` 和 `:app:testDebugUnitTest` 均通过。
- **图片加载铁律**：
  - 不要引入或使用 Coil 的 `AsyncImage` 加载站点图片。Coil 3 的 bitmap 池存在回收正在显示位图的闪退风险（"Canvas: trying to use a recycled bitmap"），统一使用项目自研的 `JmAsyncImage` / `JmImage` / `BitmapCanvas`。
  - 阅读器图片调用 `JmAsyncImage` 时必须保留 `autoHeight = true`（上下滚动模式）以自撑 Canvas 高度。
  - 乱序块数计算使用的 `aid` 必须是章节 `photo` id（`images.aid`），不能用作品 `albumId`。
- **状态保存约定**：二级页面（非 `MainScaffold` 包裹的页面）的 `TopAppBar` 不要写死 `windowInsets = WindowInsets(0,0,0,0)`，否则顶栏会钻进状态栏；列表滚动状态优先放进 ViewModel 或带 key 的 `rememberSaveable`。
- 修改网络、登录、Cookie、Cloudflare、更新或同步逻辑时，请说明实机验证方式与结果。
- **安全红线**：绝不提交 `local.properties`、`*.jks` 密钥库文件、任何账号密码或 GitHub Token。

## 🗺️ 后续规划（Roadmap）

以下功能已在功能对比计划中列出，按优先级逐步推进：

- 阅读器双指手势缩放与双击还原
- 阅读器亮度独立调节滑块
- 排行榜完整版（日榜 / 周榜 / 月榜 / 总榜 Tab 切换与名次展示）
- 最新更新按时间段筛选（今天 / 本周 / 本月）
- 用户详细资料主页展示
- 原生登录绕过 Cloudflare 的稳定性改进（降低对网页登录的依赖）

---

## ⚠️ 免责声明

1. 本项目是技术学习与个人使用目的的第三方客户端，**与禁漫天堂站点无任何官方关联**。
2. 项目本身不托管、不存储任何漫画内容，仅向站点发起请求并解析展示。内容版权归原权利人或原站所有。
3. 请遵守你所在地区的法律法规。使用本项目产生的任何后果由使用者自行承担。
4. 项目不含任何广告、tracking 或盈利行为。

## 📄 许可证

本项目按 [GNU GPLv3](LICENSE) 发布。
