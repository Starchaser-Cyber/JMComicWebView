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
    suspend fun home(): List<HomeSection> = guard {
        coroutineScope {
            val jobs = mutableListOf<Deferred<HomeSection?>>()

            jobs += async {
                fetchSection("最近更新", "latest") { http.fetchDoc(Endpoints.HOME, ttlMs = CacheManager.TTL_LIST) }
            }
            listOf(
                Triple("日排行", "mv", "t"),
                Triple("周排行", "mv", "w"),
                Triple("月排行", "mv", "m"),
                Triple("最多喜欢", "tf", "a"),
                Triple("最多观看", "mv", "a"),
            ).forEach { (title, order, time) ->
                jobs += async {
                    fetchSection(title, "$order-$time") {
                        http.fetchDoc(Endpoints.albums(order, time), ttlMs = CacheManager.TTL_LIST)
                    }
                }
            }

            jobs.awaitAll().filterNotNull()
        }
    }

    /** 拉一个分组；失败返回 null（不影响其它分组） */
    private suspend fun fetchSection(
        title: String,
        key: String,
        fetch: suspend () -> Document,
    ): HomeSection? = try {
        val list = JmParser.parseAlbumList(fetch(), 20)
        if (list.isEmpty()) null else HomeSection(title, list, key)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }

    /** 某个分组「查看更多」：按分页拉 */
    suspend fun section(section: HomeSection, page: Int): SearchResult = guard {
        // 基础路径不含 page，必须在这里统一拼上，否则翻页永远拉同一页
        val base = section.morePath.ifBlank { Endpoints.albums("mv", "a", 1).substringBefore("&page=") }
        val path = if (section.pageable) {
            base + (if (base.contains('?')) "&" else "?") + "page=$page"
        } else base
        val doc = http.fetchDoc(path, ttlMs = CacheManager.TTL_LIST)
        SearchResult(
            albums = JmParser.parseAlbumList(doc, 60),
            totalPage = JmParser.parseTotalPage(doc),
            currentPage = page,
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
        val doc = http.fetchDoc(Endpoints.albumsOfType(type.path, order.value, time.value, page), ttlMs = CacheManager.TTL_LIST)
        SearchResult(
            albums = JmParser.parseAlbumList(doc),
            totalPage = JmParser.parseTotalPage(doc),
            currentPage = page,
        )
    }

    /** 标签搜索：附加筛选用（漢化/日語/CG圖集/禁漫去碼/禁漫上色）。 */
    suspend fun byTag(tag: String, page: Int = 1): SearchResult = guard {
        val doc = http.fetchDoc(Endpoints.tagSearch(tag, page), ttlMs = CacheManager.TTL_LIST)
        SearchResult(
            albums = JmParser.parseAlbumList(doc),
            totalPage = JmParser.parseTotalPage(doc),
            currentPage = page,
        )
    }

    /** 首页热门标签。站点容器是 div.tag-hot 里的 a.tag-block，文字在 title 属性。 */
    suspend fun hotTags(): List<String> = guard {
        JmParser.parseHotTags(http.fetchDoc(Endpoints.HOME, ttlMs = CacheManager.TTL_LIST))
    }

    // ---------- 搜索 ----------

    suspend fun search(
        keyword: String,
        page: Int = 1,
        filter: SearchFilter = SearchFilter(),
    ): SearchResult = guard {
        val path = when {
            // 只选筛选不输关键词：走榜单页
            keyword.isBlank() -> Endpoints.albums(filter.order.value, filter.timeRange, page)

            filter.scope == SearchScope.Work ->
                Endpoints.search(
                    Endpoints.SEARCH_PHOTOS, enc(keyword),
                    filter.order.value, filter.timeRange, page,
                )

            // 其它范围也要带排序参数（原来丢掉了）
            else -> Endpoints.search(
                scopePath(filter.scope), enc(keyword),
                filter.order.value, filter.timeRange, page,
            )
        }
        val doc = http.fetchDoc(path, ttlMs = CacheManager.TTL_LIST)
        SearchResult(
            albums = JmParser.parseAlbumList(doc),
            totalPage = JmParser.parseTotalPage(doc),
            currentPage = page,
        )
    }

    private fun scopePath(scope: SearchScope): String = when (scope) {
        SearchScope.Work -> Endpoints.SEARCH_PHOTOS
        SearchScope.Author -> Endpoints.SEARCH_AUTHOR
        SearchScope.Tag -> Endpoints.SEARCH_TAG
        SearchScope.Actor -> Endpoints.SEARCH_ACTOR
        SearchScope.Site -> Endpoints.SEARCH_SITE
    }

    // ---------- 详情 / 章节 ----------

    suspend fun album(id: String): AlbumDetail = guard {
        JmParser.parseAlbumDetail(http.fetchDoc(Endpoints.album(id), ttlMs = CacheManager.TTL_DETAIL), id)
    }

    /**
     * 章节图片。
     * @param id 章节（photo）id，不是作品 id
     */
    suspend fun chapter(id: String, name: String): ChapterImages = guard {
        JmParser.parseChapterImages(http.fetchDoc(Endpoints.photo(id), ttlMs = CacheManager.TTL_CHAPTER), id, name)
    }

    // ---------- 榜单 / 论坛 ----------

    suspend fun ranking(): List<HomeSection> = guard {
        JmParser.parseRanking(http.fetchDoc(Endpoints.albums("mv", "m"), ttlMs = CacheManager.TTL_LIST))
    }

    suspend fun forum(page: Int = 1): List<ForumThread> = guard {
        JmParser.parseForum(http.fetchDoc(Endpoints.forum(page), ttlMs = CacheManager.TTL_LIST))
    }

    // ---------- 工具 ----------

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
