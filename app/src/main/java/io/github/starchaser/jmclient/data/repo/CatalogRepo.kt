package io.github.starchaser.jmclient.data.repo

import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AlbumDetail
import io.github.starchaser.jmclient.data.model.ChapterImages
import io.github.starchaser.jmclient.data.model.ForumThread
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.model.SearchFilter
import io.github.starchaser.jmclient.data.model.SearchResult
import io.github.starchaser.jmclient.data.model.SearchScope
import io.github.starchaser.jmclient.data.cache.CacheManager
import io.github.starchaser.jmclient.data.net.Endpoints
import io.github.starchaser.jmclient.data.net.SiteHttp
import io.github.starchaser.jmclient.data.parser.JmParser
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.jsoup.nodes.Document
import java.net.URLEncoder

/**
 * 目录类业务：首页、搜索、详情、章节、论坛。
 *
 * 只读，不改站点数据。账号相关操作在 AccountRepo。
 */
class CatalogRepo(private val http: SiteHttp) {

    // ---------- 首页 ----------

    /**
     * 首页多个横向分组。
     *
     * 6 个分组并发拉取：原来串行 6 次整页请求（每页 500-700 KB），
     * 首屏要 20-30 秒；并发后接近单次请求耗时。
     * 单个分组失败不影响其它分组。
     */
    /**
     * @param force true 时忽略内存里的首页结果强制重拉
     */
    suspend fun home(force: Boolean = false): List<HomeSection> = guard {
        coroutineScope {
            // 榜单/最近更新都是时效数据，不走永久页缓存（CACHE_ON 在同一进程内永不过期，
            // 会把「月初第一天的 1 本月榜」一直钉在首页和「查看更多」里）。
            // 同时「最近更新」直接拉 o=mr 列表页，比首页 HTML 更全且带分页。
            val latest = async { fetchSection("最近更新", "latest") { fetchDocFresh(Endpoints.albums("mr", "a", 1), 24) } }
            val day = async { fetchSection("日排行", "mv-t") { fetchRankPage("mv", "t", 1).albums } }
            val week = async { fetchSection("周排行", "mv-w") { fetchDocFresh(Endpoints.albums("mv", "w", 1), 24) } }
            val month = async { fetchSection("月排行", "mv-m") { fetchRankPage("mv", "m", 1).albums } }
            val likes = async { fetchSection("最多喜欢", "tf-a") { fetchDocFresh(Endpoints.albums("tf", "a", 1), 24) } }
            val views = async { fetchSection("最多观看", "mv-a") { fetchDocFresh(Endpoints.albums("mv", "a", 1), 24) } }
            listOfNotNull(latest.await(), day.await(), week.await(), month.await(), likes.await(), views.await())
        }
    }

    private suspend fun fetchDocFresh(path: String, limit: Int): List<Album> =
        JmParser.parseAlbumList(http.fetchDoc(path, ttlMs = 0L), limit)

    /**
     * 日/月榜在窗口初期（尤其每月 1 号、每天零点刚过）站内上榜作品本身就很少，
     * 实测 t=m 全站只有 2 部、t=t 12 部（与排序方式无关，换 o=tf/tr/mp 也一样）。
     * 此时按同排序并入更宽时间窗（周榜 → 总榜）补齐，保证列表可用，
     * 并通过 [SearchResult.note] 告知用户，不伪装成原始榜单。
     */
    private suspend fun fetchRankPage(order: String, time: String, page: Int): SearchResult {
        val p = page.coerceAtLeast(1)
        val primaryDoc = http.fetchDoc(Endpoints.albums(order, time, p), ttlMs = 0L)
        val primary = JmParser.parseAlbumList(primaryDoc, 80)
        val primaryPages = JmParser.parseTotalPage(primaryDoc).coerceAtLeast(1)
        if (time !in setOf("t", "m") || primary.size >= 30) {
            return SearchResult(primary, primaryPages, p)
        }

        val merged = LinkedHashMap<String, Album>()
        primary.forEach { merged[it.id] = it }
        val addedWindows = mutableListOf<String>()
        for ((label, t) in listOf("周榜" to "w", "总榜" to "a")) {
            if (merged.size >= 120) break
            runCatching {
                val doc = http.fetchDoc(Endpoints.albums(order, t, 1), ttlMs = 0L)
                val list = JmParser.parseAlbumList(doc, 80)
                val before = merged.size
                list.forEach { a -> if (!merged.containsKey(a.id)) merged[a.id] = a }
                if (merged.size > before) addedWindows.add(label)
            }
        }
        val all = merged.values.toList()
        val perPage = 60
        val totalPages = ((all.size + perPage - 1) / perPage).coerceAtLeast(1)
        val from = ((p - 1) * perPage).coerceAtMost(all.size)
        val to = (from + perPage).coerceAtMost(all.size)
        val note = if (addedWindows.isNotEmpty()) {
            val windowName = if (time == "m") "本月" else "今日"
            "${windowName}上榜仅 ${primary.size} 部，已按热度并入${addedWindows.joinToString("、")}作品"
        } else ""
        return SearchResult(all.subList(from, to), totalPages, p.coerceAtMost(totalPages), note)
    }

    /** 拉一个分组；失败重试一次仍失败返回 null（不影响其它分组） */
    private suspend fun fetchSection(
        title: String,
        key: String,
        fetch: suspend () -> List<Album>,
    ): HomeSection? {
        repeat(2) { attempt ->
            val list = try {
                fetch()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (!list.isNullOrEmpty()) return HomeSection(title, list.take(24), key)
            if (attempt == 0) kotlinx.coroutines.delay(600)
        }
        return null
    }

    /** 某个分组「查看更多」：按分页拉，绕过永久页缓存保证每次打开都是新数据 */
    suspend fun section(section: HomeSection, page: Int): SearchResult = guard {
        val p = page.coerceAtLeast(1)
        val key = section.key
        if (key == "mv-t" || key == "mv-m") {
            val t = if (key == "mv-t") "t" else "m"
            return@guard fetchRankPage("mv", t, p)
        }
        val base = section.morePath.ifBlank { "/albums?o=mv" }
        val path = base + (if (base.contains('?')) "&" else "?") + "page=$p"
        val doc = http.fetchDoc(path, ttlMs = 0L)
        val list = JmParser.parseAlbumList(doc, 80)
        SearchResult(
            albums = list,
            totalPage = JmParser.parseTotalPage(doc).coerceAtLeast(1),
            currentPage = p,
        )
    }

    /**
     * 分类列表：内容类型 × 排序 × 时间段。
     * 三级可组合，共 7 × 6 × 4 = 168 种，全部是站点真实支持的路径。
     */
    suspend fun category(
        type: io.github.starchaser.jmclient.data.model.ContentType,
        order: io.github.starchaser.jmclient.data.model.SortOrder,
        time: io.github.starchaser.jmclient.data.model.TimeRange,
        page: Int = 1,
    ): SearchResult = guard {
        val doc = http.fetchDoc(Endpoints.albumsOfType(type.path, order.value, time.value, page), ttlMs = CacheManager.CACHE_ON)
        SearchResult(
            albums = JmParser.parseAlbumList(doc),
            totalPage = JmParser.parseTotalPage(doc),
            currentPage = page,
        )
    }

    /** 标签搜索：附加筛选用（漢化/日語/CG圖集/禁漫去碼/禁漫上色）。 */
    suspend fun byTag(tag: String, page: Int = 1): SearchResult = guard {
        val doc = http.fetchDoc(Endpoints.tagSearch(tag, page), ttlMs = CacheManager.CACHE_ON)
        SearchResult(
            albums = JmParser.parseAlbumList(doc),
            totalPage = JmParser.parseTotalPage(doc),
            currentPage = page,
        )
    }

    /** 首页热门标签。站点容器是 div.tag-hot 里的 a.tag-block，文字在 title 属性。 */
    suspend fun hotTags(): List<String> = guard {
        JmParser.parseHotTags(http.fetchDoc(Endpoints.HOME, ttlMs = CacheManager.CACHE_ON))
    }

    // ---------- 搜索 ----------

    suspend fun search(
        keyword: String,
        page: Int = 1,
        filter: SearchFilter = SearchFilter(),
    ): SearchResult = guard {
        val path = when {
            keyword.isBlank() -> Endpoints.albums(filter.order.value, filter.timeRange, page)
            else -> Endpoints.searchPhotos(
                keyword, filter.scope.mainTag,
                filter.order.value, filter.timeRange, page, filter.category,
            )
        }
        val doc = http.fetchDoc(path, ttlMs = 0L)
        SearchResult(
            albums = JmParser.parseAlbumList(doc),
            totalPage = JmParser.parseTotalPage(doc),
            currentPage = page,
        )
    }

    // ---------- 详情 / 章节 ----------

    suspend fun chapterCountById(id: String): AlbumDetail = album(id)

    suspend fun album(id: String): AlbumDetail = guard {
        JmParser.parseAlbumDetail(http.fetchDoc(Endpoints.album(id), ttlMs = CacheManager.CACHE_ON), id)
    }

    /**
     * 章节图片。
     * @param id 章节（photo）id，不是作品 id
     */
    suspend fun chapter(id: String, name: String): ChapterImages = guard {
        JmParser.parseChapterImages(http.fetchDoc(Endpoints.photo(id), ttlMs = CacheManager.CACHE_ON), id, name)
    }

    // ---------- 榜单 / 论坛 ----------

    suspend fun ranking(): List<HomeSection> = guard {
        JmParser.parseRanking(http.fetchDoc(Endpoints.albums("mv", "m"), ttlMs = CacheManager.CACHE_ON))
    }

    suspend fun forum(page: Int = 1): List<ForumThread> = guard {
        JmParser.parseForum(http.fetchDoc(Endpoints.forum(page), ttlMs = CacheManager.CACHE_ON))
    }

    // ---------- 工具 ----------

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
