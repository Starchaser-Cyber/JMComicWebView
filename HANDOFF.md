# JM Client 2.1 — 交接包

第三方 Android 客户端（禁漫天堂站点），Kotlin + Jetpack Compose。
本包用于交给**其他 agent 或工程师**在任意一台机器上独立完成编译、测试、修复。

---

## 0. 当前状态一句话

上一版 release APK 已交付（`JMClient-2.1.0-release.apk`，49.9 MB，V2 签名通过）。
**本包内含一处尚未编译验证的改动**（顶栏顶部空白修复，见 §4），需要编译 + 模拟器实测后重新出包。

---

## 1. 工具链要求

| 项目 | 版本 | 说明 |
|---|---|---|
| JDK | **21** | 必须，编译目标 JavaVersion.VERSION_21 |
| Gradle | **9.9.3** | wrapper 已带，`./gradlew` 会自动下载 |
| AGP | 9.5.3 | 版本目录 `gradle/libs.versions.toml` |
| Kotlin | 2.5.0 | |
| compileSdk | **37 (minorApiLevel 2)** | 需要较新的 build-tools |
| minSdk / targetSdk | 29 / 37 | |
| build-tools | 37.0.0 | `apksigner` 在这里 |
| Android SDK | API 37 平台 + build-tools 37 | |

装 JDK 21 和 Android SDK 后，写 `local.properties`：

```properties
sdk.dir=/你的/Android/Sdk
```

> Windows 路径必须用**正斜杠**，且文件**不能带 BOM**，否则 Gradle 解析失败。

### 内存限制

`gradle.properties` 默认按 24 GB 机器配的：

```properties
org.gradle.jvmargs=-Xmx2560m -XX:MaxMetaspaceSize=768m
org.gradle.parallel=true
org.gradle.workers.max=4
```

**如果你在 8 GB 机器上编译**，改成这样，否则 dex merge 阶段会被 OOM 杀：

```properties
org.gradle.jvmargs=-Xmx1100m -XX:MaxMetaspaceSize=384m
org.gradle.workers.max=1
org.gradle.parallel=false
```

---

## 2. 编译

```bash
# 单元测试（13 个解析器快照测试，全绿才算过）
./gradlew :app:testDebugUnitTest --no-daemon --console=plain

# debug 包
./gradlew :app:assembleDebug --no-daemon --console=plain

# release 包（签名见 §3）
./gradlew :app:assembleRelease --no-daemon --console=plain
```

产物：`app/build/outputs/apk/{debug,release}/`

### Windows 上的已知坑

**PATH 里有含空格的项**（如 `C:\Program Files\WSL\`）会让测试进程启动失败：

```
ClassNotFoundException: Files
```

`app/build.gradle.kts` 里已经加了 `tasks.withType<Test>` 自动过滤含空格的 PATH 项。
如果还是失败，把 JDK / Gradle 装到**无空格路径**（原构建机用 `D:\JM\toolchain\`）。

**PowerShell `Invoke-WebRequest` 抓站点会被 Cloudflare 403**。
所有站点 HTML 探测必须走 app 内的 OkHttp（在模拟器里跑），不要用 PowerShell 直接抓。

---

## 3. 签名

签名凭据**不硬编码**，从环境变量或 `local.properties` 读：

```bash
export JM_KEYSTORE=/路径/jm-release.jks
export JM_KEYSTORE_PASS=你的口令
export JM_KEY_ALIAS=jmclient
export JM_KEY_PASS=你的口令
```

或者写进 `local.properties`：

```properties
jm.keystore=/路径/jm-release.jks
jm.keystore.pass=你的口令
jm.key.alias=jmclient
jm.key.pass=你的口令
```

**缺失时 release 会回退到 debug 签名并打印警告**——构建不会中断，但产物不能用于正式发布。

生成新 keystore：

```bash
keytool -genkeypair -v -keystore jm-release.jks -alias jmclient \
  -keyalg RSA -keysize 2048 -validity 10000
```

验证签名：

```bash
$ANDROID_HOME/build-tools/37.0.0/apksigner verify --print-certs -v app-release.apk
# 必须看到：Verified using v2 scheme (APK Signature Scheme v2): true
```

> **本交接包不包含原 keystore。** 你需要自己生成一个，或向项目所有者索取。
> 原构建机上有 `D:\JM\jm-release.jks`，但它和源码一起留在那台机器里。

---

## 4. 本包内的未验证改动（必须编译验证）

### 问题

首页顶栏（品牌标记「禁」）离屏幕顶部**过远**，状态栏和顶栏之间有一大段空白。
用户实机截图（1256×2760，密度 3.05）量出来空白约 **205 px ≈ 68 dp**。
模拟器（1080×2400，密度 2.625）上同样存在：品牌标记距屏幕顶 114 dp，而状态栏只有 24 dp。

### 根因

**顶栏被垫了两次状态栏内边距。**

内层 `Scaffold` 已经设了 `contentWindowInsets = WindowInsets(0, 0, 0, 0)`
（为了不让内容区被垫），但 `TopAppBar` 本身仍按默认的
`TopAppBarDefaults.windowInsets` **自己再加一次**状态栏高度。

### 修法

给全部 **13 个页面**的 `TopAppBar` 显式传 `windowInsets = WindowInsets(0, 0, 0, 0)`，
状态栏只由外层 `Scaffold` 统一处理。

已改的文件（每个文件的 `TopAppBar(` 下一行）：

```
ui/home/HomeScreen.kt          ui/category/CategoryScreen.kt
ui/search/SearchScreen.kt      ui/library/LibraryScreen.kt
ui/account/AccountScreen.kt    ui/detail/DetailScreen.kt
ui/section/SectionScreen.kt    ui/misc/RankingForum.kt   ← 2 处 TopAppBar
ui/comments/CommentsScreen.kt  ui/checkin/CheckInScreen.kt
ui/settings/SettingsScreen.kt  ui/login/LoginScreen.kt
ui/webview/WebViewScreen.kt
```

每个文件都补了 `import androidx.compose.foundation.layout.WindowInsets`（无重复）。

### 验证标准

编译 debug 包，装到模拟器，进首页：

1. 截图，量**品牌标记「禁」方块的顶边**距屏幕顶的距离
2. 换算成 dp，**应该 ≈ 状态栏高度（24 dp 左右）+ 顶栏自身内边距**
3. 原来模拟器上是 **114 dp**，改后应该明显变小（预期 30–40 dp）
4. 五个 tab 逐个切一遍，确认顶栏都正常上移，没有被裁掉或压到状态栏下面

量法（Python + PIL）：

```python
from PIL import Image
im = Image.open('shot.png').convert('RGB'); px = im.load(); D = 2.625
# 琥珀色品牌方块：R>230, 150<G<200, B<80
f = [(x, y) for y in range(0, 600) for x in range(0, 400)
     if px[x, y][0] > 230 and 150 < px[x, y][1] < 200 and px[x, y][2] < 80]
print("brand top px", min(b for a, b in f), "=", round(min(b for a, b in f) / D, 1), "dp")
```

### 回归

改完必须跑：

```bash
./gradlew :app:testDebugUnitTest --no-daemon --console=plain
```

13 个测试必须全绿。再跑一遍五个 tab + 详情三标签 + 阅读器，确认没把别的页面顶坏。

---

## 5. 模拟器测试

### 模拟器必须这样启动，否则截图是白屏

```bash
emulator -avd <你的avd> -no-window -no-audio \
  -gpu swiftshader_indirect -no-snapshot -no-boot-anim
```

**`-gpu guest` 会让合成器坏掉**：`screencap` 出来的 PNG 只有约 24 KB 的纯白图，
但 `uiautomator dump` 的 UI 树数据是完整的——很容易误判成「页面空白」。
用 `swiftshader_indirect` 截图就是正常内容（1.5 MB 左右）。

Windows 上要通过 WMI 启动，否则 SSH 断开时进程跟着死：

```powershell
Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{
  CommandLine = '"C:\...\emulator.exe" -avd m3_api37 -no-window -no-audio -gpu swiftshader_indirect -no-snapshot -no-boot-anim'
  CurrentDirectory = 'C:\...\Android\Sdk\emulator'
}
```

### 包名

| 构建 | applicationId | Activity |
|---|---|---|
| debug | `io.github.starchaser.jmclient.debug` | `io.github.starchaser.jmclient.MainActivity` |
| release | `io.github.starchaser.jmclient` | 同上 |

装 / 启：

```bash
adb install -r -t app-debug.apk
adb shell am start -n io.github.starchaser.jmclient.debug/io.github.starchaser.jmclient.MainActivity
```

### 截图 + UI 树

```bash
adb shell screencap -p /sdcard/_s.png && adb pull /sdcard/_s.png ./shot.png
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml
```

**点控件前先 `uiautomator dump` 拿真实 bounds**，不要凭截图估坐标——
比如搜索 tab 的文本 bounds 是 `[511,2253][570,2295]`，中心点 (540, 2274)，
按截图估成 2230 就点不中。

崩溃检查：

```bash
adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime"
```

---

## 6. 代码结构

```
app/src/main/java/io/github/starchaser/jmclient/
├── MainActivity.kt              # 路由 + 底部五 tab（Scaffold / NavigationBar）
├── data/
│   ├── model/Models.kt          # Album / Chapter / AlbumDetail / SortOrder / ContentType / TimeRange
│   ├── net/
│   │   ├── Endpoints.kt         # 站点路径拼装（含 albumsOfType / tagSearch）
│   │   ├── JmHttp.kt / JmSession.kt
│   │   └── SiteHttp.kt          # 镜像表 + fetchDoc
│   ├── parser/JmParser.kt       # HTML 解析（Jsoup）
│   ├── repo/                    # CatalogRepo / JmRepository / AccountRepo / ErrorMapper
│   ├── store/LocalStore.kt      # SharedPreferences（搜索历史 / 收藏 / 设置）
│   ├── image/Scrambler.kt       # 图片管线 + 解扰算法
│   └── download/DownloadManager.kt
└── ui/
    ├── theme/                   # Color.kt（琥珀 #F7B319）/ Theme.kt
    ├── component/Common.kt      # AlbumCard / AlbumCardSmall / CoverFrame / CategoryBadge
    ├── home/ category/ search/ library/ account/
    ├── detail/ reader/ section/ settings/ login/
    ├── misc/RankingForum.kt     # 排行榜 / 论坛
    ├── comments/ checkin/ webview/ nav/ vm/
    └── vm/ViewModels.kt         # PageCache + 各 ViewModel + VmFactory
```

### 关键设计约束（改代码前先看）

**1. 绝对不要用 Coil 的 `AsyncImage`。**
Coil 3 的 bitmap 池会回收已经交给 Compose 节点的 Bitmap，重绘时命中已回收的图，
直接抛 `Canvas: trying to use a recycled bitmap` 闪退（实测复现过）。
统一走 `data/image/Scrambler.kt` 的 `JmImage` / `JmAsyncImage` / `BitmapCanvas` 管线：
同一个 OkHttp（带防盗链 header）+ 同一套**永不 recycle** 的缓存，RGB_565，
用 `Deferred` + `loadScope` 做 in-flight 去重。

**2. 图片解扰算法**（来自 `hect0x7/JMComic-Crawler-Python`）：

```
aid < scramble_id        → 0
aid < 268850             → 10
aid < 421926             → 10
否则                      → 8
num = ord(md5(f"{aid}{filename}")[-1]) % x
return num * 2 + 2
```

**3. 站点结构（2026-12-09 实测）**

```
筛选区      div.well.well-filters
卡片        div.thumb-overlay-albums  (在 div.col-xs-6.col-sm-6.col-md-4.col-lg-3.list-col 内)
封面角标    div.category-icon > div.label-category[style="background-color: #ff7a00"]
标题        span.video-title.title-truncate
作者        div.title-truncate.hidden-xs
标签        div.title-truncate.tags
热门标签    div.tag-hot a.tag-block   (文案在 title 属性里)
更新角标    div.label-latest          (CSS: position:absolute; left:5px; top:5px)
点赞数      div.label-loveicon
```

分类筛选 URL：`/albums/<type>?o=<order>&t=<time>&page=<n>`，
type ∈ {`` 全部, `another`, `doujin`, `hanman`, `meiman`, `short`, `single`}，
order ∈ {`mr`, `mv`, `mp`, `tr`, `md`, `tf`}，time ∈ {`a`, `t`, `w`, `m`}。

**4. 镜像**：`SiteHttp.DEFAULT_MIRRORS` 当前 3 个活的
（`18comic.vip` / `jmcomic-zzz.one` / `jmcomic1.me`）。
已剔除的：`18comic.org`（证书链无效）、`18comic.art`（Cloudflare）、
`jm-uu.cc`（404）、`18comic-god.club`（CLEARTEXT 被拦）。

**5. 设计规范**：白 + 琥珀 `#F7B319`，单强调色，**不用 emoji**，
**不用破折号（—）**，三级 token，实测对比度正文 17.73:1 / 主按钮 10.50:1。
底部五 tab 固定：首页 / 分类 / 搜索 / 书架 / 我的。

---

## 7. 测试数据

`app/src/test/resources/testdata/` 里有真实抓取的站点 HTML 快照：

| 文件 | 大小 | 用途 |
|---|---|---|
| `home.html` | 657 KB | 首页解析（>50 卡片、id 去重、角标） |
| `detail2.html` | 482 KB | 详情页（章节列表） |
| `reader.html` | 442 KB | 阅读器 |

测试类：`app/src/test/java/io/github/starchaser/jmclient/data/parser/JmParserTest.kt`
（13 个测试）。站点改版时这些会先失败，是提前预警机制。

---

## 8. 常见坑速查

| 症状 | 原因 | 处理 |
|---|---|---|
| 截图纯白约 24 KB，UI 树却完整 | `-gpu guest` 合成器坏 | 换 `-gpu swiftshader_indirect` |
| `ClassNotFoundException: Files` | Windows PATH 有含空格项 | 已自动过滤；仍失败则 JDK/Gradle 装到无空格路径 |
| dex merge 被 OOM 杀 | 8 GB 机器用了 24 GB 的 JVM 配置 | 改 `gradle.properties`（见 §1） |
| `Canvas: trying to use a recycled bitmap` | 用了 Coil AsyncImage | 换 `JmAsyncImage`（见 §6.1） |
| 详情页空白 / 封面 200 但 body 空 | 镜像失效 | 更新 `SiteHttp.DEFAULT_MIRRORS` |
| 站点抓取 403 | 用 PowerShell 抓的 | 走 app 内 OkHttp（在模拟器里跑） |
| tap 点不中 | 按截图估的坐标 | 先 `uiautomator dump` 拿 bounds |
| 阅读器 Canvas 高度 0 | 布局测量 | `autoHeight` 参数 |

---

## 9. 交付清单

改完验证通过后，应该产出：

1. **release APK**（V2 签名，`apksigner verify` 通过）
2. 源码备份（剔除 `local.properties` / `*.jks` / `build/` / `.gradle/`）
3. **凭据扫描**：`grep -rIn "口令\|密码\|keystore路径" .` 确认无残留

---

## 10. 安全提醒

- 本包**不含**任何 keystore、签名口令、服务器密码。
- `tools/p1login.py` 读环境变量 `JM_WINDOWS_PASS`，不硬编码。
- 之前分发过的 `JMClient-1.2.0-audit.zip` 里有凭据泄漏历史，
  如果你拿到过那份，建议项目所有者改掉相关密码并重新生成 keystore。
