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
            val m = ALBUM_HREF.find(href) ?: continue
            val id = m.groupValues[1]

            val img = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
            // 排除导航图标 / 占位图
            val srcRaw = img?.attr("data-src")?.takeIf { it.isNotBlank() }
                ?: img?.attr("data-original")?.takeIf { it.isNotBlank() }
                ?: img?.attr("src")?.takeIf { it.isNotBlank() && !it.contains("blank.jpg") && !it.contains("phicon") && !it.endsWith(".svg") }
            if (result.containsKey(id)) continue
            // 没有可用封面且不是作品链接的，跳过（导航图标类）
            if (srcRaw == null && img != null) continue

            val cover = when {
                srcRaw == null -> null
                srcRaw.startsWith("http") -> srcRaw
                else -> a.absUrl("href").substringBefore("/album/") + srcRaw.trimStart('/')
            }

            // 标题优先级：img[title] > img[alt] > 同行 .video-title > URL slug > a[title]
            val slug = href.substringAfter("/album/$id", "").trim('/').substringBefore("/")
            val title = img?.attr("title")?.takeIf { it.isNotBlank() }
                ?: img?.attr("alt")?.takeIf { it.isNotBlank() }
                ?: a.parent()?.parent()?.selectFirst(".video-title")?.text()?.takeIf { it.isNotBlank() }
                ?: a.parent()?.selectFirst(".video-title")?.text()?.takeIf { it.isNotBlank() }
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

            result[id] = Album(
                id = id,
                title = title.trim(),
                cover = cover,
                updateText = meta,
                category = badgeText,
                categoryColor = badgeColor,
            )
        }
        return result.values.toList()
    }

    /** 详情页 */
    fun parseAlbumDetail(doc: Document, albumId: String): AlbumDetail {
        val title = doc.selectFirst("h2")?.text()
            ?: doc.selectFirst("h1")?.text()
            ?: doc.title().substringBefore("|").trim()

        val author = doc.select("a[href*=/author/]").firstOrNull()?.text()
            ?: doc.select(".author").firstOrNull()?.text()

        val cover = listOf(".thumb img", "#album_photo_cover img", ".img-wrap img")
            .mapNotNull { doc.selectFirst(it) }
            .firstOrNull()
            ?.let { it.absUrl("data-src").takeIf { u -> u.isNotBlank() } ?: it.absUrl("data-original").takeIf { u -> u.isNotBlank() } ?: it.absUrl("src") }

        val tags = doc.select("a[href*=/theme/]").mapNotNull { it.text().trim().takeIf { t -> t.isNotEmpty() } }
            .distinct().take(10)

        val desc = doc.selectFirst("#intro")?.text()
            ?: doc.select(".intro").firstOrNull()?.text()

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
            author = author?.trim(),
            cover = cover,
            tags = tags,
            description = desc?.trim(),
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

    /** 解析当前是否已登录 + 用户名 */
    fun parseUserProfile(doc: Document): Pair<Boolean, String?> {
        // 未登录：页面导航里有「會員登錄/註冊」入口
        val html = doc.html()
        if (html.contains("會員登錄/註冊") || html.contains("会员登录/注册")) {
            return false to null
        }
        val userA = doc.selectFirst(".user-name")
            ?: doc.selectFirst("a[href*=/user/].user-text")
        val raw = userA?.text()?.trim()
        val bad = setOf("我的", "登录", "註冊", "注册", "", "會員登錄")
        if (raw == null || raw in bad || raw.length > 30) return false to null
        return true to raw
    }

    /** 用户头像 */
    fun parseUserAvatar(doc: Document): String? =
        doc.selectFirst("a[href*=/user/] img")?.absUrl("src")?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst(".user-avatar img")?.absUrl("src")?.takeIf { it.isNotBlank() }

    /** 收藏夹列表（含文件夹） */
    fun parseFavorites(doc: Document): Pair<List<Album>, List<FavoriteFolder>> {
        val albums = parseAlbumList(doc)
        val folders = mutableListOf(FavoriteFolder("0", "全部", albums.size))
        for (a in doc.select("a[href*=/favorite/albums], a[href*=/favorite_album]")) {
            val txt = a.text().trim()
            if (txt.isBlank() || txt.length > 30) continue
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
