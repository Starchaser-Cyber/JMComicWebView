package io.github.starchaser.jmclient.data.repo

import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AlbumDetail
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.ChapterImages
import io.github.starchaser.jmclient.data.model.CheckInInfo
import io.github.starchaser.jmclient.data.model.Comment
import io.github.starchaser.jmclient.data.model.FavoriteFolder
import io.github.starchaser.jmclient.data.model.ForumThread
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.model.SearchFilter
import io.github.starchaser.jmclient.data.model.SearchResult
import io.github.starchaser.jmclient.data.model.UserProfile
import io.github.starchaser.jmclient.data.net.SiteHttp

/**
 * 统一门面：把 CatalogRepo 和 AccountRepo 合并成一个入口。
 *
 * 为什么保留这个类：12 个页面都持有 `JmRepository`，
 * 一次性全改要动 12 个文件，风险大。所以这里做转发，
 * 页面代码一行不用改，仓库实现已经拆干净了。
 *
 * 后续如果页面改用 ViewModel，可以逐步把 `repo.xxx()` 换成
 * `catalog.xxx()` / `account.xxx()`，最后删掉这个门面。
 */
class JmRepository {

    /** 底层 HTTP：镜像轮换、请求构造、响应校验 */
    val http = SiteHttp()

    /** 目录类只读业务：首页、搜索、详情、章节、榜单、论坛 */
    val catalog = CatalogRepo(http)

    /** 账号类业务：登录、资料、收藏、签到、评论 */
    val account = AccountRepo(http)

    // ---------- 镜像（页面和设置页在用） ----------

    val activeMirror: String get() = http.activeMirror

    val mirrors: List<String> get() = http.mirrors

    fun setMirror(url: String) { http.switchMirrorTo(url) }

    fun toError(e: Throwable): AppError = ErrorMapper.map(e)

    // ---------- 目录 ----------

    suspend fun home(force: Boolean = false): List<HomeSection> = catalog.home(force)

    suspend fun homeSection(key: String, force: Boolean = false): HomeSection? = catalog.homeSection(key, force)

    /** 分类列表：内容类型 × 排序 × 时间段 */
    suspend fun category(
        type: io.github.starchaser.jmclient.data.model.ContentType,
        order: io.github.starchaser.jmclient.data.model.SortOrder,
        time: io.github.starchaser.jmclient.data.model.TimeRange,
        page: Int = 1,
    ): SearchResult = catalog.category(type, order, time, page)

    /** 标签搜索（附加筛选用） */
    suspend fun byTag(tag: String, page: Int = 1): SearchResult = catalog.byTag(tag, page)

    suspend fun searchAuthor(name: String, page: Int = 1): SearchResult =
        catalog.search(name, page, io.github.starchaser.jmclient.data.model.SearchFilter(
            scope = io.github.starchaser.jmclient.data.model.SearchScope.Author,
        ))

    /** 首页热门标签 */
    suspend fun hotTags(): List<String> = catalog.hotTags()

    suspend fun section(section: HomeSection, page: Int): SearchResult =
        catalog.section(section, page)

    suspend fun search(
        keyword: String,
        page: Int = 1,
        filter: SearchFilter = SearchFilter(),
    ): SearchResult = catalog.search(keyword, page, filter)

    suspend fun ranking(): List<HomeSection> = catalog.ranking()

    suspend fun album(id: String): AlbumDetail = catalog.album(id)

    suspend fun chapter(id: String, name: String): ChapterImages = catalog.chapter(id, name)

    suspend fun forum(page: Int = 1): List<ForumThread> = catalog.forum(page)

    // ---------- 账号 ----------

    suspend fun login(username: String, password: String): Boolean =
        account.login(username, password)

    suspend fun allHistory(maxPages: Int = 5): List<Album> = account.allHistory(maxPages)

    suspend fun profile(): UserProfile? = account.profile()

    suspend fun favorites(
        folderId: String = "0",
        page: Int = 1,
    ): Pair<List<Album>, List<FavoriteFolder>> = account.favorites(folderId, page)

    suspend fun history(page: Int = 1): List<Album> = account.history(page)

    suspend fun addFavorite(albumId: String): Boolean = account.addFavorite(albumId)

    suspend fun removeFavorite(albumId: String): Boolean = account.removeFavorite(albumId)

    suspend fun checkInInfo(): CheckInInfo = account.checkInInfo()

    suspend fun doCheckIn(dailyId: String, oldStep: Int): CheckInInfo =
        account.doCheckIn(dailyId, oldStep)

    suspend fun comments(albumId: String, page: Int = 1): List<Comment> =
        account.comments(albumId, page)

    suspend fun commentTotal(albumId: String): Int = account.commentTotal(albumId)

    suspend fun postComment(
        albumId: String,
        content: String,
        replyTo: String? = null,
    ): Boolean = account.postComment(albumId, content, replyTo)

    suspend fun likeComment(albumId: String, commentId: String): Boolean =
        account.likeComment(albumId, commentId)
}
