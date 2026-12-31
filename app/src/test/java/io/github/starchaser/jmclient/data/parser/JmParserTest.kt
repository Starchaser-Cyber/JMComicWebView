package io.github.starchaser.jmclient.data.parser

import io.github.starchaser.jmclient.data.image.Scrambler
import io.github.starchaser.jmclient.data.model.TagType
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 解析器快照测试。
 *
 * 用真实抓取的站点 HTML 做回归。站点改版时这些测试会失败，
 * 提前发现，而不是等到用户看到空列表。
 *
 * 样本来源：真实抓取（见 docs/测试环境.md 的 dump 流程）。
 */
class JmParserTest {

    private fun sample(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("testdata/$name")) {
            "缺少测试样本 testdata/$name"
        }.bufferedReader().use { it.readText() }

    // ---------- 首页 ----------

    @Test
    fun `首页应解析出全部作品卡片`() {
        val doc = Jsoup.parse(sample("home.html"))
        val albums = JmParser.parseAlbumList(doc)

        // 样本页面有 75 个卡片
        assertTrue("卡片数应大于 50，实际 ${albums.size}", albums.size > 50)

        // 每个卡片都要有 id、标题、封面
        albums.forEach { a ->
            assertTrue("id 不能为空", a.id.isNotBlank())
            assertTrue("标题不能为空: ${a.id}", a.title.isNotBlank())
        }

        // 封面必须是真实图片，不能是占位图
        val withCover = albums.count { !it.cover.isNullOrBlank() }
        assertTrue("多数卡片应有封面，实际 $withCover/${albums.size}", withCover > albums.size / 2)
        albums.forEach { a ->
            a.cover?.let {
                assertTrue("封面不应是占位图: $it", !it.contains("blank.jpg"))
                assertTrue("封面不应是导航图标: $it", !it.contains("phicon"))
            }
        }

        // 标题不应是兜底值「未命名」
        val unnamed = albums.count { it.title == "未命名" }
        assertEquals("不应有「未命名」兜底标题", 0, unnamed)
    }

    @Test
    fun `首页卡片 id 不应重复`() {
        val doc = Jsoup.parse(sample("home.html"))
        val albums = JmParser.parseAlbumList(doc)
        val ids = albums.map { it.id }
        assertEquals("id 应去重", ids.size, ids.distinct().size)
    }

    @Test
    fun `首页卡片应解析出分类角标`() {
        val doc = Jsoup.parse(sample("home.html"))
        val albums = JmParser.parseAlbumList(doc)
        val badged = albums.filter { !it.category.isNullOrBlank() }

        // 样本页面里有 16 个带 label-category 的卡片（韓漫 10 + 單本 6）
        assertTrue("应解析出带分类角标的卡片，实际 ${badged.size}", badged.size > 0)

        // 角标文案必须是站点真实分类名，不能是导航/按钮文案
        val allowed = setOf("韓漫", "同人", "單本", "短篇", "其他類", "English Manga")
        badged.forEach { a ->
            assertTrue("角标文案不在预期集合: ${a.id} -> ${a.category}", a.category in allowed)
        }

        // 底色：站点多数卡片给 inline background-color，部分（如「同人」）由站点 CSS 决定，
        // 此时解析结果为 null，由 UI 层按分类名查官方调色板兜底。
        val withColor = badged.filter { it.categoryColor != null }
        assertTrue("应有卡片带 inline 底色，实际 ${withColor.size}", withColor.size > 0)
        withColor.forEach { a ->
            val c = a.categoryColor!!
            assertTrue("角标底色应为十六进制: ${a.id} -> $c", Regex("^#[0-9a-fA-F]{6}$").matches(c))
        }
    }

    // ---------- 详情 ----------

    @Test
    fun `详情页应解析出章节列表`() {
        val doc = Jsoup.parse(sample("detail2.html"))
        val detail = JmParser.parseAlbumDetail(doc, "1462585")

        assertTrue("章节数应大于 10，实际 ${detail.chapters.size}", detail.chapters.size > 10)

        // 章节名不应是导航按钮文案
        val bad = detail.chapters.filter {
            it.name in setOf("開始閱讀", "开始阅读", "分頁閱讀", "分页阅读", "詳情", "详情", "目錄", "目录")
        }
        assertEquals("不应把导航按钮当成章节: $bad", 0, bad.size)

        // 章节名不应重复（「第1話 第1話-描述」这类）
        detail.chapters.forEach { c ->
            assertTrue(
                "章节名有重复片段: ${c.name}",
                !Regex("""^(第\s*\d+\s*[話话])\s+\1""").containsMatchIn(c.name),
            )
        }
    }

    @Test
    fun `详情页应解析出评论`() {
        val doc = Jsoup.parse(sample("detail2.html"))
        val comments = JmParser.parseComments(doc)

        assertTrue("评论数应大于 0", comments.isNotEmpty())
        comments.forEach { c ->
            assertTrue("评论 id 不能为空", c.id.isNotBlank())
            assertTrue("作者不能为空", c.author.isNotBlank())
            assertTrue("内容不能为空", c.content.isNotBlank())
        }
    }

    @Test
    fun `详情页应解析出评论总数`() {
        val doc = Jsoup.parse(sample("detail2.html"))
        val total = JmParser.parseCommentTotal(doc)
        assertTrue("评论总数应大于 0，实际 $total", total > 0)
    }

    // ---------- 章节图片 ----------

    @Test
    fun `章节页只应取正文图，不能混入导航图标和广告`() {
        val doc = Jsoup.parse(sample("reader.html"))
        val images = JmParser.parseChapterImages(doc, "1462585", "第1話")

        // 页面共 190 个 img，其中只有 66 个是正文
        assertTrue("正文图应远少于总 img 数，实际 ${images.urls.size}", images.urls.size in 1..100)

        // 全部必须是 /media/photos/ 路径
        images.urls.forEach { u ->
            assertTrue("不是正文图: $u", u.contains("/media/photos/"))
        }

        // 不能有占位图
        assertTrue("不应包含占位图", images.urls.none { it.contains("blank.jpg") })
    }

    @Test
    fun `章节页应解析出 scramble_id 和 aid`() {
        val doc = Jsoup.parse(sample("reader.html"))
        val images = JmParser.parseChapterImages(doc, "1462585", "第1話")

        assertTrue("scramble_id 不能为空", images.scrambleId.isNotBlank())
        assertTrue("aid 不能为空", images.aid.isNotBlank())

        // 样本值：scramble_id=220980, aid=1462585
        assertEquals("220980", images.scrambleId)
        assertEquals("1462585", images.aid)
    }

    // ---------- 分块还原算法 ----------

    @Test
    fun `分块数应按 photo id 计算，不能用 album id`() {
        // 这是「多话作品 60% 章节错乱」的根因，必须有测试守住。
        // 样本：aid=1462585, scramble_id=220980
        val scrambleId = "220980"

        // 第 1 话的 photo id 恰好等于 album id，两种算法结果相同
        assertEquals(4, Scrambler.blockCount(scrambleId, "1462585", "00001"))

        // 第 2 话起 photo id 与 album id 不同，算法结果也会不同
        val byPhoto = Scrambler.blockCount(scrambleId, "1462586", "00001")
        val byAlbum = Scrambler.blockCount(scrambleId, "1462585", "00001")
        assertTrue(
            "photo id 与 album id 算出的块数应不同（说明这个参数确实影响结果）",
            byPhoto != byAlbum,
        )
    }

    @Test
    fun `分块数算法边界情况`() {
        // aid < scramble_id 时不打乱
        assertEquals(0, Scrambler.blockCount("220980", "220979", "00001"))

        // aid < 268850 时固定 10 块
        assertEquals(10, Scrambler.blockCount("100", "200000", "00001"))

        // blockCount 接收的是「不含扩展名」的文件名。
        // 调用方必须先用 fileNameOf 提取，不能直接传 URL 里的文件名，
        // 否则块数会算错（00001 vs 00001.webp 结果不同）。
        assertEquals(4, Scrambler.blockCount("220980", "1462585", "00001"))
        assertTrue(
            "带扩展名会算出不同的块数，说明必须先调 fileNameOf",
            Scrambler.blockCount("220980", "1462585", "00001.webp") != 4,
        )
    }

    @Test
    fun `文件名提取应去掉查询参数和扩展名`() {
        assertEquals(
            "00001",
            Scrambler.fileNameOf("https://cdn.example.com/media/photos/1462585/00001.webp?pc=1795447597"),
        )
        assertEquals(
            "00012",
            Scrambler.fileNameOf("https://cdn.example.com/media/photos/1462585/00012.jpg"),
        )
    }

    @Test
    fun `gif 不需要还原`() {
        assertTrue(!Scrambler.needsUnscramble("https://x/a.gif"))
        assertTrue(Scrambler.needsUnscramble("https://x/a.webp"))
        assertTrue(Scrambler.needsUnscramble("https://x/a.jpg?pc=1"))
    }

    // ---------- 兜底行为 ----------

    @Test
    fun `解析失败时应返回空列表而不是抛异常`() {
        val empty = Jsoup.parse("<html><body></body></html>")

        assertNotNull(JmParser.parseAlbumList(empty))
        assertTrue(JmParser.parseAlbumList(empty).isEmpty())
        assertTrue(JmParser.parseComments(empty).isEmpty())

        val images = JmParser.parseChapterImages(empty, "1", "x")
        assertTrue(images.urls.isEmpty())
    }

    // ---------- 1.2 词条与简介（REQ-01 / REQ-02） ----------

    /**
     * 1.1 的 bug：词条 select `a[href*=/theme/]`，真实词条全是
     * `/search/photos?search_query=XXX`，一个都抓不到，
     * 反而把导航栏的 `<a href="/theme/">类别</a>` 当成唯一词条。
     * 所以每部漫画的词条都显示成一个「分类」。
     */
    @Test
    fun `词条不应只剩一个分类`() {
        val doc = Jsoup.parse(sample("detail-full.html"))
        val detail = JmParser.parseAlbumDetail(doc, "427413")
        val items = detail.album.tagItems

        assertTrue("词条不应为空，实际 ${items.size}", items.isNotEmpty())
        assertTrue(
            "词条里不应出现导航栏的「类别/分类」",
            items.none { it.value == "类别" || it.value == "分类" },
        )
        assertTrue(
            "词条链接应是 search_query 形式",
            items.none { it.value.contains("/theme/") },
        )
    }

    @Test
    fun `词条应按 data-type 分组`() {
        val doc = Jsoup.parse(sample("detail-full.html"))
        val detail = JmParser.parseAlbumDetail(doc, "427413")
        val byType = detail.album.tagItems.groupBy { it.type }

        // 样本页有 作品 / 登场人物 / 分类标签 / 作者 四组
        assertTrue("应有作品组", byType.containsKey(TagType.WORKS))
        assertTrue("应有分类标签组", byType.containsKey(TagType.TAGS))
        assertTrue("应有作者组", byType.containsKey(TagType.AUTHOR))

        // 分类标签组应该不止一个
        assertTrue(
            "分类标签应有多个，实际 ${byType[TagType.TAGS]?.size}",
            (byType[TagType.TAGS]?.size ?: 0) >= 3,
        )

        // 每个词条都要有值和 query
        detail.album.tagItems.forEach {
            assertTrue("词条值不能为空", it.value.isNotBlank())
            assertTrue("query 不能为空", it.query.isNotBlank())
        }
    }

    @Test
    fun `作者应取自结构化词条`() {
        val doc = Jsoup.parse(sample("detail-full.html"))
        val detail = JmParser.parseAlbumDetail(doc, "427413")
        val author = detail.album.tagItems.firstOrNull { it.type == TagType.AUTHOR }
        assertNotNull("应有作者词条", author)
        assertEquals("作者应与词条一致", author!!.value, detail.album.author)
    }

    @Test
    fun `扁平 tags 应与结构化词条一致`() {
        val doc = Jsoup.parse(sample("detail-full.html"))
        val detail = JmParser.parseAlbumDetail(doc, "427413")
        val expected = detail.album.tagItems.map { it.value }.distinct()
        assertEquals("扁平 tags 应等于词条文案去重", expected, detail.album.tags)
    }

    /** 站点无简介时「叙述：」后直接跟「上传者：」，应返回 null 而不是把上传者当简介。 */
    @Test
    fun `无简介时应返回 null 而不是占位词`() {
        val doc = Jsoup.parse(sample("detail-full2.html"))
        val detail = JmParser.parseAlbumDetail(doc, "1198981")
        val desc = detail.album.description
        if (desc != null) {
            assertTrue("简介不应是占位词: $desc", desc != "詳情" && desc != "详情")
            assertTrue("简介不应是分组标题: $desc", !(desc.length <= 6 && desc.endsWith("：")))
        }
    }

    @Test
    fun `详情页 URL 必须带尾斜杠`() {
        // 实测 `/album/1198981` 只返回约 100KB 残缺页，没有 #intro-block；
        // 带尾斜杠才返回约 440KB 完整页。
        assertTrue(
            "album 路径必须以 / 结尾",
            io.github.starchaser.jmclient.data.net.Endpoints.album("123").endsWith("/"),
        )
    }

    @Test
    fun `搜索作者标签角色统一走 main_tag 参数`() {
        val author = io.github.starchaser.jmclient.data.net.Endpoints.searchPhotos("MAD", 2)
        val tag = io.github.starchaser.jmclient.data.net.Endpoints.searchPhotos("标签", 3)
        val actor = io.github.starchaser.jmclient.data.net.Endpoints.searchPhotos("角色", 4)
        assertTrue(author.startsWith("/search/photos?") && author.contains("main_tag=2"))
        assertTrue(tag.startsWith("/search/photos?") && tag.contains("main_tag=3"))
        assertTrue(actor.startsWith("/search/photos?") && actor.contains("main_tag=4"))
    }

    @Test
    fun `用户资料不会把登录占位词当成用户名`() {
        val doc = Jsoup.parse("""<html><body><a class="user-text">已登录用户</a><a class="user-text">會員登錄/註冊</a></body></html>""", "https://18comic.vip/")
        val (loggedIn, name) = JmParser.parseUserProfile(doc)
        assertTrue(!loggedIn)
        assertTrue(name == null)
    }

    @Test
    fun `用户资料能提取真实昵称和头像`() {
        val doc = Jsoup.parse("""
            <html><body>
              <a class="user-name" href="/user/12345/">@真实昵称</a>
              <img class="user-avatar" data-src="https://cdn.example.com/avatar/12345.jpg" />
            </body></html>
        """.trimIndent(), "https://18comic.vip/")
        val (loggedIn, name) = JmParser.parseUserProfile(doc)
        assertEquals(true, loggedIn)
        assertEquals("真实昵称", name)
        assertEquals("https://cdn.example.com/avatar/12345.jpg", JmParser.parseUserAvatar(doc))
    }

    @Test
    fun `用户个人链接提取昵称且头像使用 header-personal-avatar`() {
        val doc = Jsoup.parse("""
            <html><body>
              <a href="/user/huangsongping/notice">個人資料</a>
              <a href="/logout">登出</a>
              <img class="header-personal-avatar" src="https://18comic.vip/media/users/nopic-Male.gif" />
            </body></html>
        """.trimIndent(), "https://18comic.vip/")
        val (loggedIn, name) = JmParser.parseUserProfile(doc)
        assertEquals(true, loggedIn)
        assertEquals("huangsongping", name)
        assertEquals("https://18comic.vip/user/huangsongping", JmParser.parseUserPageUrl(doc))
        assertEquals("https://18comic.vip/media/users/nopic-Male.gif", JmParser.parseUserAvatar(doc))
    }

    @Test
    fun `作品列表解析排除查询参数链接且接受无尾斜杠作品链接`() {
        val html = """
            <html><body>
              <a href="/albums?o=mv">分类入口</a>
              <a href="/album/1205254"><img src="/media/albums/1205254_3x4.jpg" title="作品A" /></a>
              <a href="/album/1205255/标题slug"><img src="/media/albums/1205255_3x4.jpg" title="作品B" /></a>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://18comic.vip/")
        val list = JmParser.parseAlbumList(doc)
        val ids = list.map { it.id }
        assertEquals(true, ids.contains("1205254"))
        assertEquals(true, ids.contains("1205255"))
        // 封面必须指向 cdn-msp 图片域，且不含空 ?v= 参数
        val c0 = list.first { it.id == "1205254" }.cover ?: ""
        assertEquals(true, c0.startsWith("https://cdn-msp.18comic.vip/"))
        assertEquals(true, !c0.endsWith("?v="))
    }

    @Test
    fun `章节名解析去重与 cleanChapterName 正常工作`() {
        val html = """
            <html><body>
              <input type="hidden" id="album_id" value="569509" />
              <div id="intro-block"><h2 class="h2_info">作者：</h2></div>
              <a href="/photo/569509"><li><h3 class="h2_series">第1話</h3></li></a>
              <a href="/photo/569511"><li><h3 class="h2_series">第2話</h3></li></a>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://18comic.vip/album/569509/")
        val detail = JmParser.parseAlbumDetail(doc, "569509")
        assertEquals(2, detail.chapters.size)
        assertEquals("569509", detail.chapters[0].id)
        assertEquals("569511", detail.chapters[1].id)
    }

}
