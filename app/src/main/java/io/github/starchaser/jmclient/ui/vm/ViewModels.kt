package io.github.starchaser.jmclient.ui.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AlbumDetail
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.ChapterImages
import io.github.starchaser.jmclient.data.model.HomeSection
import io.github.starchaser.jmclient.data.model.SearchFilter
import io.github.starchaser.jmclient.data.model.SearchResult
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 页面级缓存。
 *
 * 解决「点进去再退回来，全部重新刷新」：
 * ViewModel 在配置变更和页面回退时都活着，数据留在内存里，
 * 回退时直接命中缓存，列表位置和内容都不动。
 *
 * 缓存故意不做持久化：站点内容几分钟就变，
 * 冷启动拿一份几小时前的数据比重新拉更糟。
 */
/**
 * 分类页快照：回退时先用它把列表和位置一次性铺回去，再在后台静默刷新。
 *
 * 只放内存，不落盘。key = 「类型|排序|时间|标签」，四个维度一变就是另一份快照。
 */
data class CategorySnapshot(
    val albums: List<Album>,
    val page: Int,
    val firstVisibleIndex: Int = 0,
    val firstVisibleOffset: Int = 0,
)

object PageCache {
    private val home = HashMap<String, List<HomeSection>>()
    private val album = HashMap<String, AlbumDetail>()
    private val chapter = HashMap<String, ChapterImages>()
    private val section = HashMap<String, SearchResult>()
    private val category = LinkedHashMap<String, CategorySnapshot>()
    private val lock = Any()

    fun homeGet(key: String): List<HomeSection>? = synchronized(lock) { home[key] }
    fun homeClear() = synchronized(lock) { home.clear() }
    fun homePut(key: String, v: List<HomeSection>) = synchronized(lock) { home[key] = v }

    fun albumGet(id: String): AlbumDetail? = synchronized(lock) { album[id] }
    fun albumPut(id: String, v: AlbumDetail) = synchronized(lock) { album[id] = v }

    fun chapterGet(id: String): ChapterImages? = synchronized(lock) { chapter[id] }
    fun chapterPut(id: String, v: ChapterImages) = synchronized(lock) { chapter[id] = v }

    fun sectionGet(key: String): SearchResult? = synchronized(lock) { section[key] }
    fun sectionPut(key: String, v: SearchResult) = synchronized(lock) { section[key] = v }

    fun categoryGet(key: String): CategorySnapshot? = synchronized(lock) { category[key] }
    fun categoryPut(key: String, v: CategorySnapshot) = synchronized(lock) { category[key] = v }

    /**
     * 内存上限：详情页和章节图占得多，超了就整体清一次。
     * 不做 LRU —— 简单清空比维护淘汰队列更省事，
     * 用户重新点进来最多多等一次请求。
     */
    fun trimIfNeeded() {
        synchronized(lock) {
            if (album.size > 40 || chapter.size > 12 || section.size > 20 || category.size > 12) {
                album.clear()
                chapter.clear()
                section.clear()
                if (category.size > 12) category.clear()
            }
        }
    }

    fun clear() = synchronized(lock) {
        home.clear(); album.clear(); chapter.clear(); section.clear(); category.clear()
    }
}

/** 首页状态 */
data class HomeState(
    val sections: List<HomeSection> = emptyList(),
    val loading: Boolean = true,
    /** 已有内容时的刷新：不清空列表，只在顶部转圈 */
    val refreshing: Boolean = false,
    val error: AppError? = null,
)

class HomeViewModel(private val repo: JmRepository) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    private var job: Job? = null

    init { load(force = false) }

    /** @param force true=清缓存重拉；false=有缓存就直接用 */
    fun load(force: Boolean) {
        job?.cancel()
        if (!force) {
            PageCache.homeGet("home")?.let { cached ->
                _state.value = HomeState(sections = cached, loading = false)
                return
            }
        }
        val hasContent = _state.value.sections.isNotEmpty()
        job = viewModelScope.launch {
            _state.update { it.copy(loading = !hasContent, refreshing = hasContent, error = null) }
            try {
                // force=true 时同时绕过内存首页缓存与磁盘页缓存，确保下拉刷到最新榜单
                if (force) PageCache.homeClear()
                val r = repo.home(force)
                PageCache.homePut("home", r)
                PageCache.trimIfNeeded()
                _state.value = HomeState(
                    sections = r,
                    loading = false,
                    error = if (r.isEmpty()) AppError.Parse("首页") else null,
                )
            } catch (e: RepoException) {
                _state.update { it.copy(loading = false, refreshing = false, error = e.error) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, refreshing = false, error = AppError.Unknown(e.message))
                }
            }
        }
    }
}

/** 详情页状态 */
data class DetailState(
    val detail: AlbumDetail? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: AppError? = null,
    val favorite: Boolean = false,
)

class DetailViewModel(
    private val repo: JmRepository,
    private val albumId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(DetailState())
    val state: StateFlow<DetailState> = _state.asStateFlow()

    private var job: Job? = null

    init { load(force = false) }

    fun load(force: Boolean) {
        job?.cancel()
        if (!force) {
            PageCache.albumGet(albumId)?.let { cached ->
                _state.value = DetailState(detail = cached, loading = false)
                return
            }
        }
        val hasContent = _state.value.detail != null
        job = viewModelScope.launch {
            _state.update { it.copy(loading = !hasContent, refreshing = hasContent, error = null) }
            try {
                val d = repo.album(albumId)
                PageCache.albumPut(albumId, d)
                PageCache.trimIfNeeded()
                _state.value = DetailState(
                    detail = d,
                    loading = false,
                    favorite = d.album.isLiked,
                )
            } catch (e: RepoException) {
                _state.update { it.copy(loading = false, refreshing = false, error = e.error) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, refreshing = false, error = AppError.Unknown(e.message))
                }
            }
        }
    }
}

/** 阅读器状态 */
data class ReaderState(
    val images: ChapterImages? = null,
    val loading: Boolean = true,
    val error: AppError? = null,
)

class ReaderViewModel(
    private val repo: JmRepository,
    private val chapterId: String,
    private val chapterName: String,
) : ViewModel() {

    private val _state = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private var job: Job? = null

    init { load(force = false) }

    fun load(force: Boolean) {
        job?.cancel()
        if (!force) {
            PageCache.chapterGet(chapterId)?.let { cached ->
                _state.value = ReaderState(images = cached, loading = false)
                return
            }
        }
        job = viewModelScope.launch {
            _state.value = ReaderState(loading = true)
            try {
                val r = repo.chapter(chapterId, chapterName)
                PageCache.chapterPut(chapterId, r)
                PageCache.trimIfNeeded()
                _state.value = ReaderState(
                    images = r,
                    loading = false,
                    error = if (r.urls.isEmpty()) AppError.Parse("章节图片") else null,
                )
            } catch (e: RepoException) {
                _state.value = ReaderState(loading = false, error = e.error)
            } catch (e: Exception) {
                _state.value = ReaderState(loading = false, error = AppError.Unknown(e.message))
            }
        }
    }
}

/** 列表页（分类 / 分组 / 搜索）状态 */
data class ListState(
    val albums: List<Album> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: AppError? = null,
    val page: Int = 1,
    val totalPage: Int = 1,
)

class ListViewModel(
    private val repo: JmRepository,
    private val cacheKey: String,
    private val fetcher: suspend (page: Int) -> SearchResult,
) : ViewModel() {

    private val _state = MutableStateFlow(ListState())
    val state: StateFlow<ListState> = _state.asStateFlow()

    private var job: Job? = null

    init { loadFirst() }

    fun loadFirst() {
        job?.cancel()
        PageCache.sectionGet(cacheKey)?.let { cached ->
            _state.value = ListState(
                albums = cached.albums,
                loading = false,
                page = cached.currentPage,
                totalPage = cached.totalPage,
            )
            return
        }
        job = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val r = fetcher(1)
                PageCache.sectionPut(cacheKey, r)
                _state.value = ListState(
                    albums = r.albums,
                    loading = false,
                    page = 1,
                    totalPage = r.totalPage,
                )
            } catch (e: RepoException) {
                _state.update { it.copy(loading = false, error = e.error) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = AppError.Unknown(e.message)) }
            }
        }
    }

    /** 加载下一页；已到末页或正在加载时直接返回。 */
    fun loadMore() {
        val s = _state.value
        if (s.loading || s.loadingMore || s.page >= s.totalPage) return
        viewModelScope.launch {
            _state.update { it.copy(loadingMore = true) }
            try {
                val next = s.page + 1
                val r = fetcher(next)
                val known = _state.value.albums.map { it.id }.toSet()
                _state.update {
                    it.copy(
                        albums = it.albums + r.albums.filter { a -> a.id !in known },
                        page = next,
                        loadingMore = false,
                    )
                }
            } catch (_: Exception) {
                // 预取失败不弹错，下次滑动会再试
                _state.update { it.copy(loadingMore = false) }
            }
        }
    }
}

/** 供页面构造带参数的 ViewModel。 */
class VmFactory(private val creator: () -> ViewModel) :
    androidx.lifecycle.ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
}

/** 便捷构造：分类/分组/搜索都用 ListViewModel。 */
fun listVm(
    repo: JmRepository,
    cacheKey: String,
    fetcher: suspend (Int) -> SearchResult,
): ListViewModel = ListViewModel(repo, cacheKey, fetcher)
