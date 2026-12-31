package io.github.starchaser.jmclient.data.parser

import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AlbumDetail
import io.github.starchaser.jmclient.data.model.CheckInInfo
import io.github.starchaser.jmclient.data.model.DailyTask
import io.github.starchaser.jmclient.data.model.FavoriteFolder
import io.github.starchaser.jmclient.data.model.ForumThread
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.model.Chapter
import io.github.starchaser.jmclient.data.model.ChapterImages
import io.github.starchaser.jmclient.data.model.Comment
import io.github.starchaser.jmclient.data.model.TagItem
import io.github.starchaser.jmclient.data.model.TagType
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * 站点 HTML 解析。选择器统一写在这里，站点改版只改这个文件。
 * 解析策略偏宽松：优先用结构特征（链接、图片）而非脆弱的 class 名。
 */
object JmParser {

    private val ALBUM_HREF = Regex("""/album/(\d+)""")
    private val CHAPTER_HREF = Regex("""/(?:chapter|photo)/(\d+)""")

    /** 从页面抓所有作品卡片。用于首页、搜索、分类页。 */
    /**
     * 首页热门标签。
     * 站点结构（2026-12-09 实测）：
     *   <div class="tag-hot tag-block">
     *     <a href="/search/photos?search_query=XXX" class="btn btn-sm tag-block" title="XXX">
     * 标签文字在 title 属性里，href 里是 URL 编码的。
     */
    fun parseHotTags(doc: Document): List<String> =
        doc.select("div.tag-hot a.tag-block")
            .mapNotNull { it.attr("title").trim().takeIf { t -> t.isNotBlank() } }
            .distinct()
            .take(30)

    fun parseAlbumList(doc: Document, limit: Int = Int.MAX_VALUE): List<Album> {
        val result = LinkedHashMap<String, Album>()

        // 真实结构：div.thumb-overlay-albums > a[href=/album/id/title] > img[data-src]
        val candidates = doc.select("a[href*=/album/]")
        for (a in candidates) {
            if (result.size >= limit) break
            val href = a.attr("href")
            // 排除 ?series_sort= 等查询链接和 /albums 列表链接，必须是 /album/{数字}/ 作品链接
            if (href.startsWith("?") || href.startsWith("#")) continue
            // 链接路径必须是 /album/{数字}（可带尾斜杠或 slug），排除 /albums 与 /album/{id}?query
            if (!Regex("""(?:^https?://[^/]+)?/album/\d+(?:[/?#]|$)""").containsMatchIn(href)) continue
            val m = ALBUM_HREF.find(href) ?: continue
            val id = m.groupValues[1]
            if (id.isBlank()) continue

            val img = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
            // 排除导航图标 / 占位图
            val imgEl = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
            val rawSrc = imgEl?.let { el ->
                sequenceOf("data-src", "data-original", "src")
                    .map { k -> el.attr(k).trim() }
                    .firstOrNull { v -> v.isNotBlank() && !v.contains("blank.jpg") && !v.contains("phicon") && !v.endsWith(".svg") }
            }
            val srcRaw = rawSrc
            val srcAttr = when {
                imgEl == null || srcRaw == null -> "src"
                imgEl.attr("data-src") == srcRaw -> "data-src"
                imgEl.attr("data-original") == srcRaw -> "data-original"
                else -> "src"
            }
            if (result.containsKey(id)) continue
            if (srcRaw == null && img != null) continue

            // 用 Jsoup 标准相对 URL 解析，正确处理 /media/...（之前字符串拼接丢了斜杠变成 18comic.vipmedia）
            val cover = normalizeCoverUrl(srcRaw, img, srcAttr)

            // 标题优先级：img[title] > img[alt] > 同行 .video-title > URL slug > a[title]
            val slug = href.substringAfter("/album/$id", "").trim('/').substringBefore("/")
            if (img == null && a.parent()?.selectFirst("img") == null) continue
            val cardTitle = (if (a.text().trim().let { it.isNotBlank() && !it.startsWith("?") && it.length >= 4 }) a.text().trim() else null)
                ?: a.parent()?.parent()?.selectFirst(".video-title")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: a.parent()?.selectFirst(".video-title")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: a.parent()?.parent()?.selectFirst("h3, h4, .title-truncate")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: a.parent()?.selectFirst("h3, h4, .title-truncate")?.text()?.trim()?.takeIf { it.isNotBlank() }
            val imgTitle = (img?.attr("title")?.trim().takeIf { !it.isNullOrBlank() && !it.startsWith("?") }
                ?: img?.attr("alt")?.trim().takeIf { !it.isNullOrBlank() })
            val title = cardTitle
                ?: imgTitle?.takeIf { it.length >= 4 && !it.startsWith("第") }
                ?: imgTitle
                ?: slug.takeIf { it.isNotBlank() }
                    ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                ?: a.attr("title").takeIf { it.isNotBlank() }
                ?: "未命名"

            // 章节/更新时间提示
            val meta = a.parent()?.parent()?.selectFirst(".title-truncate-index.hidden-xs, .label-latest")?.text()?.trim()
                ?.takeIf { it.isNotBlank() }

            // 分类角标：div.category-icon > div.label-category[style=background-color: #xxxxxx] > 文本
            // 站点结构实测（2026-12-09），标签本身在 a 的父节点 thumb-overlay-albums 里
            val card = a.parent() ?: a
            val badge = card.selectFirst("div.label-category")
                ?: card.parent()?.selectFirst("div.label-category")
            val badgeText = badge?.text()?.trim()?.takeIf { it.isNotBlank() }
            val badgeColor = badge?.attr("style")
                ?.let { Regex("background-color\\s*:\\s*(#[0-9a-fA-F]{3,8})").find(it)?.groupValues?.get(1) }

            val cleanTitle = org.jsoup.parser.Parser.unescapeEntities(title, true)
                .trim()
            result[id] = Album(
                id = id,
                title = cleanTitle,
                cover = cover,
                updateText = meta,
                category = badgeText,
                categoryColor = badgeColor,
            )
        }
        return result.values.toList()
    }

    /**
     * 详情页。
     *
     * 真实结构（2026-12-11 抓 `/album/{id}/` 完整页核实，约 440KB）：
     *
     * ```
     * <div class="nav-tab-content" id="intro-block">
     *   <ul class="intro-toolbar">  收藏 / 喜欢 / 连载追踪 / 观看数 </ul>
     *   <h2 class="p-t-5 p-b-5">叙述：</h2>          ← 简介标题，其后是简介正文
     *   <div class="p-t-5 p-b-5">
     *     <h2 class="h2_info">上传者：</h2>蚀刻同情   ← 上传者是纯文本，无 data-type
     *   </div>
     *   <div class="tag-block">
     *     <h2 class="h2_info">作品：</h2>
     *     <span itemprop="author" data-type="works">
     *       <a href="/search/photos?search_query=非全百" class="btn phone-work-tag">非全百</a>
     *     </span>
     *   </div>
     *   <div class="tag-block">
     *     <h2 class="h2_info">登场人物：</h2>
     *     <span itemprop="author" data-type="actor"> … </span>   ← 可能为空
     *   </div>
     *   <div class="tag-block">
     *     <h2 class="h2_info">分类标签：</h2>
     *     <span itemprop="author" data-type="tags"> … </span>
     *   </div>
     *   <div class="tag-block">
     *     <h2 class="h2_info">作者：</h2>
     *     <span itemprop="author" data-type="author"> … </span>
     *   </div>
     * </div>
     * ```
     *
     * 词条链接一律是 `/search/photos?search_query=XXX`，
     * **不是** `/theme/`（导航栏的 `<a href="/theme/">类别</a>` 才是）。
     * 1.1 之前这里 select `a[href*=/theme/]`，结果是：
     * 一个词条都抓不到，反而把导航栏的「类别」当成了唯一的词条 ——
     * 这就是「词条全是一个叫分类的词条」的根因。
     */
    fun parseAlbumDetail(doc: Document, albumId: String): AlbumDetail {
        // 编号不存在：站点返回 HTTP 200 + 普通页面（不是 404），
        // 特征是没有作品信息区 `#intro-block`，也没有 `album_id` 隐藏域。
        // 实测 400000 / 100001 / 500000 三个无效编号都满足这个特征。
        val hasIntro = doc.selectFirst("#intro-block") != null
        val hasAlbumId = doc.selectFirst("#album_id") != null
        if (!hasIntro && !hasAlbumId) {
            throw io.github.starchaser.jmclient.data.repo.RepoException(
                io.github.starchaser.jmclient.data.model.AppError.AlbumNotFound(albumId)
            )
        }

        // 真实标题在 <h1 id="book-name">；og:title 常带「话数-」前缀不可用
        val bookName = doc.selectFirst("#book-name, h1.book-name")?.text()?.trim()
        val title = (bookName ?: doc.title().substringBefore("Comics").trim())
            .replace(Regex("""RGDESC\w*"""), "")
            .replace(Regex("""\s*-\s*禁漫天堂$"""), "")
            .trim()
            .ifBlank { "JM$albumId" }

        val author = doc.select("a[href*=/author/]").firstOrNull()?.text()
            ?: doc.select(".author").firstOrNull()?.text()

        val cover = listOf(".thumb img", "#album_photo_cover img", ".img-wrap img")
            .mapNotNull { doc.selectFirst(it) }
            .firstOrNull()
            ?.let { it.absUrl("data-src").takeIf { u -> u.isNotBlank() } ?: it.absUrl("data-original").takeIf { u -> u.isNotBlank() } ?: it.absUrl("src") }

        // 简介：站点没有 #intro / .intro（1.1 的假设不成立，所以简介恒为空）。
        // 真实位置是 `#intro-block` 里「叙述：」标题之后、第一个 h2_info 之前的文本。
        val description = parseDescription(doc)

        // 结构化词条：按 data-type 分组
        val tagItems = parseTagItems(doc)

        // 兼容字段：扁平词条文案，给旧数据/旧 UI 兜底
        val tags = tagItems.map { it.value }.distinct()

        // 作者优先取结构化词条里的 AUTHOR，回退到旧选择器
        val authorFromTags = tagItems.firstOrNull { it.type == TagType.AUTHOR }?.value

        val likeText = doc.selectFirst("#album_like")?.text() ?: ""
        val likes = Regex("""(\d[\d,]*)""").find(likeText)?.groupValues?.get(1)
            ?.replace(",", "")?.toIntOrNull() ?: 0

        // 章节列表
        val skipWords = setOf("開始閱讀", "开始阅读", "分頁閱讀", "分页阅读", "詳情", "详情", "目錄", "目录")
        val chapters = doc.select("a[href*=/chapter/], a[href*=/photo/]").mapNotNull { a ->
            val m = CHAPTER_HREF.find(a.attr("href")) ?: return@mapNotNull null
            val raw = a.text().trim().ifBlank { a.attr("title").trim() }
            if (raw in skipWords) return@mapNotNull null
            val name = cleanChapterName(raw).ifBlank { "第 1 话" }
            Chapter(id = m.groupValues[1], name = name)
        }.distinctBy { it.id }

        val indexed = chapters.mapIndexed { i, c -> c.copy(index = chapters.size - i) }

        val album = Album(
            id = albumId,
            title = title.trim(),
            author = authorFromTags ?: author?.trim(),
            cover = cover,
            tags = tags,
            tagItems = tagItems,
            description = description,
            chapterCount = chapters.size,
            likes = likes,
        )

        // 推荐：详情页底部其它 album 链接
        val recommend = parseAlbumList(doc, 40)
            .filter { it.id != albumId }
            .take(6)

        return AlbumDetail(album = album, chapters = indexed, recommend = recommend)
    }

    /**
     * 简介。
     *
     * 取 `#intro-block` 里「叙述：」标题之后、第一个 `h2_info` 分组标题之前的文本。
     * 站点在无简介时这里直接跟「上传者：」，中间没有内容，返回 null。
     */
    private fun parseDescription(doc: Document): String? {
        val block = doc.selectFirst("#intro-block") ?: return null
        val marker = block.select("h2").firstOrNull { it.text().trim().startsWith("叙述") }
            ?: return null
        // 从「叙述：」标题的父节点往后收集，直到撞上下一个 h2_info
        val sb = StringBuilder()
        var node = marker.nextSibling()
        while (node != null) {
            if (node is Element) {
                if (node.select("h2.h2_info").isNotEmpty() || node.hasClass("h2_info")) break
                if (node.tagName() == "div" && node.selectFirst("h2.h2_info") != null) break
                val text = node.text().trim()
                if (text.isNotBlank()) {
                    sb.append(text)
                    break
                }
            } else {
                val text = node.outerHtml().trim()
                if (text.isNotBlank() && !text.startsWith("<")) {
                    sb.append(text)
                    break
                }
            }
            node = node.nextSibling()
        }
        val desc = sb.toString().trim()
        return desc.takeIf { isRealDescription(it) }
    }

    /** 站点占位词 / 空简介判定 */
    private val DESC_PLACEHOLDERS = setOf(
        "詳情", "详情", "簡介", "简介", "叙述", "敘述", "無", "无", "暂无", "暫無", "-", "—", "N/A",
    )

    private fun isRealDescription(s: String): Boolean {
        val t = s.trim()
        if (t.isBlank()) return false
        if (t in DESC_PLACEHOLDERS) return false
        // 只剩分组标题（「上传者：」这类）说明没有正文
        if (t.length <= 6 && t.endsWith("：")) return false
        return true
    }

    /**
     * 结构化词条。
     *
     * 按 `#intro-block` 里 `<span data-type="...">` 分组，
     * 词条链接统一是 `/search/photos?search_query=XXX`。
     * data-type 取值：works / actor / tags / author。
     * 上传者没有 data-type，是 `h2_info` 后的纯文本，单独兜底。
     */
    private fun parseTagItems(doc: Document): List<TagItem> {
        val block = doc.selectFirst("#intro-block") ?: return emptyList()
        val out = mutableListOf<TagItem>()

        val typeMap = mapOf(
            "works" to TagType.WORKS,
            "actor" to TagType.ACTOR,
            "tags" to TagType.TAGS,
            "author" to TagType.AUTHOR,
        )

        for ((raw, type) in typeMap) {
            val span = block.selectFirst("span[data-type=$raw]") ?: continue
            // 扩展选择器：不只认 /search/photos，作者/角色/标签链接都要提取
            span.select("a[href*=/search/]").forEach { a ->
                val value = a.text().trim()
                if (value.isBlank()) return@forEach
                val href = a.attr("href")
                // 从完整 href 提取 search_query，保留其他参数（如 main_tag=3）
                val query = SEARCH_QUERY.find(href)?.groupValues?.get(1)
                    ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
                    ?: value
                // 保存完整搜索路径，供跳转时直接使用
                val mtMatch = Regex("""[?&]main_tag=(\d+)""").find(href)
                val searchPath = when {
                    mtMatch != null -> "main_tag=" + mtMatch.groupValues[1]
                    href.contains("/search/author") -> "main_tag=2"
                    href.contains("/search/actor") -> "main_tag=4"
                    else -> ""
                }
                out += TagItem(type = type, value = value, query = query, searchPath = searchPath)
            }
        }

        // 上传者：<h2 class="h2_info">上传者：</h2>蚀刻同情
        block.select("h2.h2_info").firstOrNull {
            it.text().trim().startsWith("上传者") || it.text().trim().startsWith("上傳者")
        }?.let { h ->
            // 上传者文本紧跟在 </h2> 之后的文本节点里（不在标签内），找第一个非空文本兄弟节点
            var sib = h.nextSibling()
            while (sib != null) {
                val txt = sib.outerHtml()
                if (txt.isBlank()) {
                    sib = sib.nextSibling()
                    continue
                }
                val clean = org.jsoup.Jsoup.parseBodyFragment(txt).text().trim()
                if (clean.isNotBlank() && !clean.startsWith("<") && clean.length <= 30 &&
                    !clean.startsWith("作品") && !clean.startsWith("分類")) {
                    out += TagItem(type = TagType.UPLOADER, value = clean)
                }
                break
            }
        }

        // 去重（同一 type + value 只留一个），保持站点原顺序
        return out.distinctBy { it.type to it.value }
    }

    private val SEARCH_QUERY = Regex("""[?&]search_query=([^&]+)""")

    /**
     * 章节图片。
     *
     * 真实结构：div.scramble-page > img[data-original]（src 是 blank.jpg 占位）。
     * 页面里另有大量导航图标/分类封面/广告同样带 data-original，
     * 所以必须先锁定 scramble-page 容器，再取其中的 img，且只认 /media/photos/ 路径。
     *
     * scramble_id 在内联脚本里：var scramble_id = 220980;
     */
    fun parseChapterImages(doc: Document, chapterId: String, chapterName: String): ChapterImages {
        val html = doc.html()

        val scrambleId = Regex("""var\s+scramble_id\s*=\s*(\d+)""").find(html)?.groupValues?.get(1)
            ?: doc.selectFirst("[data-chapter]")?.attr("data-chapter")?.takeIf { it.isNotBlank() }
            ?: ""

        val aid = Regex("""var\s+aid\s*=\s*(\d+)""").find(html)?.groupValues?.get(1)
            ?: doc.selectFirst("[data-aid]")?.attr("data-aid")?.takeIf { it.isNotBlank() }
            ?: chapterId

        val urls = LinkedHashSet<String>()
        for (page in doc.select("div.scramble-page")) {
            val img = page.selectFirst("img") ?: continue
            val u = img.attr("data-original").ifBlank { img.attr("data-src") }
            if (u.isBlank() || !u.contains("/media/photos/")) continue
            urls.add(u)
        }

        // 兜底：容器没识别出来时全局抓，但仍只认正文路径
        if (urls.isEmpty()) {
            for (img in doc.select("img[data-original], img[data-src]")) {
                val u = img.attr("data-original").ifBlank { img.attr("data-src") }
                if (u.contains("/media/photos/")) urls.add(u)
            }
        }

        return ChapterImages(
            chapterId = chapterId,
            chapterName = chapterName,
            urls = urls.toList(),
            scrambleId = scrambleId,
            aid = aid,
        )
    }

    /**
     * 评论列表。
     *
     * 真实结构（详情页 #video_comments_{aid} 内）：
     *   div.timeline[data-cid]
     *     ├ div.timeline-left  > a[href=/user/xxx] > img.timeline-avatar
     *     │                   > div.timeline-user-level  (Lv.6)
     *     └ div.timeline-right
     *         ├ span.timeline-username
     *         ├ div.timeline-date          (Dec  8, 2026)
     *         ├ div.timeline-content       (正文)
     *         └ div.timeline-info          > span.timeline-info-reply（回覆）
     *                                     > div.timeline-ft small（第N話）
     */
    fun parseComments(doc: Document): List<Comment> {
        val list = mutableListOf<Comment>()
        for (node in doc.select("div.timeline[data-cid]")) {
            val cid = node.attr("data-cid").trim()
            if (cid.isBlank()) continue

            val content = node.selectFirst(".timeline-content")?.text()?.trim().orEmpty()
            if (content.isBlank()) continue

            val author = node.selectFirst(".timeline-username")?.text()?.trim()
                ?.takeIf { it.isNotBlank() } ?: "匿名"
            val time = node.selectFirst(".timeline-date")?.text()?.trim().orEmpty()
            val level = node.selectFirst(".timeline-user-level")?.text()?.trim().orEmpty()
            val avatar = node.selectFirst("img.timeline-avatar")?.absUrl("src")?.takeIf { it.isNotBlank() }
            val userLink = node.selectFirst(".timeline-left a[href*=/user/]")?.attr("href").orEmpty()
            val uid = userLink.substringAfterLast('/').takeIf { it.isNotBlank() }

            // 楼层：回复数 / 点赞数站点没在 DOM 里给，保留 0
            list.add(
                Comment(
                    id = cid,
                    author = author,
                    avatar = avatar,
                    content = content,
                    time = time,
                    likes = 0,
                    floor = level.takeIf { it.isNotBlank() },
                    uid = uid,
                )
            )
            if (list.size >= 60) break
        }
        return list
    }

    /** 评论总数（详情页 #total_comments） */
    fun parseCommentTotal(doc: Document): Int =
        doc.selectFirst("#total_comments")?.text()?.trim()?.toIntOrNull() ?: 0


    /** 搜索结果总页数 */
    fun parseTotalPage(doc: Document): Int {
        val texts = doc.select(".pagination a, .pagination span, .page-link").map { it.text() }
        val nums = texts.mapNotNull { it.trim().toIntOrNull() }
        return nums.maxOrNull() ?: 1
    }

    /** 判断是否是 Cloudflare 挑战页 */
    fun isCloudflareChallenge(doc: Document): Boolean {
        val t = doc.title()
        if (t.contains("Just a moment", ignoreCase = true)) return true
        if (t.contains("请稍候", false)) return true
        return doc.selectFirst("#challenge-form, .cf-browser-verification") != null
    }

    /** 章节名去重：站点会把标题和章节名拼在一起 */
    private fun cleanChapterName(raw: String): String {
        val s = raw.replace(Regex("\\s+"), " ").trim()
        // 「第1話 第1話-描述」→「第1話 描述」
        Regex("""^(第\s*\d+\s*[話话])\s+第\s*\d+\s*[話话][-—_:：]?\s*(.*)$""").find(s)?.let { m ->
            val head = m.groupValues[1]
            val desc = m.groupValues[2].trim()
            return if (desc.isBlank()) head else "$head $desc"
        }
        // 「第9話 9」纯数字重复
        Regex("""^(第\s*\d+\s*[話话])\s+\d+$""").find(s)?.let { m ->
            return m.groupValues[1]
        }
        // 完全重复「第N話 X 第N話」
        Regex("""^(第\s*\d+\s*[話话])\s+(.+?)\s+\1$""").find(s)?.let { m ->
            return m.groupValues[1]
        }
        return s.take(40)
    }

    /**
     * 封面 URL 归一化：站点列表里的 /media/albums/... 必须挂在图片 CDN（cdn-msp.18comic.vip）上，
     * 直接拼主站 18comic.vip/media/... 会被拒绝连接。
     */
    private fun normalizeCoverUrl(srcRaw: String?, img: org.jsoup.nodes.Element?, srcAttr: String?): String? {
        if (srcRaw.isNullOrBlank()) return null
        val cleanRaw = srcRaw
            .replace(Regex("""[?&](?:v|u)=$"""), "")
            .replace(Regex("""[?&](?:v|u)=(&)"""), "$1")
        val path = when {
            cleanRaw.contains("/media/") -> cleanRaw.substring(cleanRaw.indexOf("/media/"))
            cleanRaw.startsWith("media/") -> "/" + cleanRaw
            else -> null
        }
        if (path != null) {
            val cleanPath = path.replace("?", "?").let { p ->
                if (p.endsWith("?")) p.dropLast(1) else p
            }
            return "https://cdn-msp.18comic.vip$cleanPath"
        }
        if (srcRaw.startsWith("http")) return srcRaw
        return runCatching { img?.absUrl(srcAttr ?: "src").orEmpty() }.getOrDefault("").ifBlank { null }
    }

    /** 解析当前是否已登录 + 用户名。只接受明确的账号元素或 /user/{id} 个人链接。 */
    fun parseUserProfile(doc: Document): Pair<Boolean, String?> {
        val html = doc.html()
        // 存在登出链接即视为已登录（同时兼容新版「退出」与「登出」）
        val hasLogout = doc.selectFirst("a[href*=/logout], a[href*=signout]") != null ||
            html.contains(">登出<") || html.contains(">退出<")
        if (!hasLogout && (html.contains("會員登錄/註冊") || html.contains("会员登录/注册"))) {
            return false to null
        }
        // 1. 优先明确的用户名元素
        val selectors = listOf(
            ".user-name", ".profile-name", ".username:not(.dropdown-toggle)", ".user-text",
            "a[href*=/user/].user-text", ".navbar .user-text",
        )
        for (sel in selectors) {
            val raw = doc.selectFirst(sel)?.text()?.trim()?.removePrefix("@") ?: continue
            if (isValidAccountName(raw)) return true to raw
        }
        // 2. 从个人中心链接 /user/{name} 或 /user/{name}/notice 提取账号 ID 作为昵称
        for (a in doc.select("a[href*=/user/]")) {
            val href = a.attr("href")
            val m = Regex("""/user/([^/?#]+)(?:/(notice|info|profile))?$""").find(href)
            if (m != null) {
                val id = m.groupValues[1]
                val text = a.text().trim()
                // 如果链接文本本身是个人名而非「個人資料/收藏/历史」，优先用文本
                if (isValidAccountName(text) && !text.contains("資料") && !text.contains("资料")) return true to text
                if (isValidAccountId(id)) return true to id
            }
        }
        if (hasLogout) return true to null
        return false to null
    }

    private fun isValidAccountId(id: String): Boolean {
        if (id.isBlank() || id.length > 30) return false
        return id !in setOf("user", "notice", "history", "favorite")
    }

    private fun isValidAccountName(raw: String): Boolean {
        if (raw.isBlank() || raw.length > 40 || raw.contains('\n')) return false
        return raw !in setOf(
            "我的", "登录", "登錄", "註冊", "注册", "登出", "退出", "會員登錄", "會員登錄/註冊",
            "会员登录/注册", "已登录用户", "个人中心", "個人中心", "个人资料", "個人資料", "我的收藏",
        )
    }

    /** 个人中心资料页 URL：/user/{id} */
    fun parseUserPageUrl(doc: Document): String? {
        for (a in doc.select("a[href*=/user/]")) {
            val href = a.attr("href")
            val m = Regex("""/user/([^/?#]+)(?:/(notice|info|profile))?$""").find(href) ?: continue
            val id = m.groupValues[1]
            if (isValidAccountId(id)) {
                val full = a.absUrl("href")
                val base = full.substringBefore("/user/").takeIf { it.startsWith("http") }
                    ?: doc.location().substringBefore("/").ifBlank { "https://18comic.vip" }
                return "$base/user/$id"
            }
        }
        return null
    }

    /** 解析个人主页的等级（如 Lv.12）和积分/JCoins */
    fun parseUserLevel(doc: Document): String? {
        val html = doc.body().text()
        return Regex("""Lv\.\s*\d+|Lv\d+|等级\s*[:：]?\s*\d+""", RegexOption.IGNORE_CASE)
            .find(html)?.value?.replace(" ", "")?.take(12)
    }

    fun parseUserScore(doc: Document): String? {
        val html = doc.body().text()
        val m = Regex("""(?:JCoins|积分|金幣|金币)[:：]?\s*([0-9,]+)""", RegexOption.IGNORE_CASE).find(html)
            ?: Regex("""([0-9,]+)\s*(?:JCoins|积分|金幣)""", RegexOption.IGNORE_CASE).find(html)
        return m?.let { it.groupValues.getOrNull(1)?.takeIf { g -> g.isNotBlank() } ?: it.value }
    }

    /** 用户头像：站点真实结构是 img.header-personal-avatar，支持 media/users/ 路径 */
    fun parseUserAvatar(doc: Document): String? {
        val candidates = doc.select(
            "img.header-personal-avatar, .header-personal-avatar, a[href*=/user/] img, " +
                ".user-avatar img, .avatar img, .profile-avatar img, img.user-avatar",
        )
        for (img in candidates) {
            val raw = sequenceOf("data-src", "data-original", "src")
                .map { img.attr(it).trim() }.firstOrNull { it.isNotBlank() } ?: continue
            if (raw.endsWith(".svg") || raw.contains("blank.jpg") || raw.contains("logo") ||
                raw.contains("phicon")
            ) continue
            val attr = when {
                img.hasAttr("data-src") && img.attr("data-src").trim() == raw -> "data-src"
                img.hasAttr("data-original") && img.attr("data-original").trim() == raw -> "data-original"
                else -> "src"
            }
            val absolute = if (raw.startsWith("http")) raw else runCatching { img.absUrl(attr) }.getOrDefault("")
            if (absolute.isNotBlank()) return absolute
        }
        // 兜底：任意指向 media/users/ 的图片都可能是头像
        val mediaImg = doc.selectFirst("img[src*=/media/users/], img[data-src*=/media/users/]")
        if (mediaImg != null) {
            val src = (mediaImg.attr("data-src").ifBlank { mediaImg.attr("src") })
            if (src.isNotBlank()) return if (src.startsWith("http")) src else mediaImg.absUrl(if (mediaImg.hasAttr("data-src")) "data-src" else "src")
        }
        return null
    }

    /** 用户 UID：从个人主页链接提取 */
    fun parseUserUid(doc: Document): String? {
        val href = parseUserPageUrl(doc) ?: return null
        return Regex("""/user/([^/?#]+)""").find(href)?.groupValues?.get(1)
            ?.takeIf(::isValidAccountId)
    }

    /** 收藏夹列表（含文件夹） */
    fun parseFavorites(doc: Document): Pair<List<Album>, List<FavoriteFolder>> {
        val albums = parseAlbumList(doc)
        val folders = mutableListOf(FavoriteFolder("0", "全部", albums.size))
        for (a in doc.select("a[href*=/favorite/albums], a[href*=/favorite_album], a[href*=/favorite?folder=]")) {
            val txt = a.text().trim()
            if (txt.isBlank() || txt.length > 30 || txt.contains("部")) continue
            val id = Regex("""folder=(\d+)""").find(a.attr("href"))?.groupValues?.get(1) ?: continue
            if (folders.none { it.id == id }) {
                folders.add(FavoriteFolder(id, txt, 0))
            }
        }
        return albums to folders
    }

    /** 论坛帖子列表 */
    fun parseForum(doc: Document): List<ForumThread> {
        val out = mutableListOf<ForumThread>()
        for (row in doc.select("div[class*=thread], li[class*=thread], .list-group-item")) {
            val a = row.selectFirst("a[href*=/forum/], a[href*=/thread]") ?: continue
            val title = a.text().trim()
            if (title.length < 4) continue
            val href = a.attr("href")
            // 不用 hashCode：可能为负或冲突，会导致 LazyColumn key 重复
            val id = Regex("""(\d+)""").find(href.substringAfterLast('/'))?.value
                ?: "f_${out.size}_${href.takeLast(24).filter { it.isLetterOrDigit() }}"
            val author = row.selectFirst(".author, .username, small")?.text()?.trim() ?: ""
            val replies = Regex("""(\d+)""").find(row.selectFirst(".reply, .comment-count")?.text() ?: "")
                ?.groupValues?.get(1)?.toIntOrNull() ?: 0
            out.add(
                ForumThread(
                    id = id, title = title, author = author,
                    replyCount = replies, url = a.absUrl("href"),
                )
            )
            if (out.size >= 30) break
        }
        return out
    }

    /** 排行榜：按区块切分 */
    fun parseRanking(doc: Document): List<HomeSection> {
        val sections = mutableListOf<HomeSection>()
        val albums = parseAlbumList(doc, 60)
        if (albums.isNotEmpty()) {
            sections.add(HomeSection("排行榜", albums))
        }
        return sections
    }

    }
