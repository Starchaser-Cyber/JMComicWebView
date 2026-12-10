package io.github.starchaser.jmclient.data.parser

import io.github.starchaser.jmclient.data.image.Scrambler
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
}
