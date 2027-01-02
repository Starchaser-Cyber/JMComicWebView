package io.github.starchaser.jmclient.ui.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.ContentType
import io.github.starchaser.jmclient.data.model.SortOrder
import io.github.starchaser.jmclient.data.model.TimeRange
import io.github.starchaser.jmclient.data.repo.JmRepository
import io.github.starchaser.jmclient.data.repo.RepoException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 分类页状态：列表、页码、筛选条件、滚动位置全部收进 ViewModel。
 *
 * 解决 1.3.0 的「返回丢位置」：
 * ViewModel 在配置变更和页面回退时都活着，数据留在内存里，
 * 回退时直接命中缓存，列表位置和内容都不动。
 */
data class CategoryState(
    val albums: List<Album> = emptyList(),
    val page: Int = 1,
    val totalPage: Int = 1,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreError: Boolean = false,
    val endReached: Boolean = false,
    val refreshing: Boolean = false,
    val error: AppError? = null,
    val type: ContentType = ContentType.All,
    val sort: SortOrder = SortOrder.Popular,
    val range: TimeRange = TimeRange.All,
    val activeTag: String? = null,
    val hotTags: List<String> = emptyList(),
    /** 滚动位置：ViewModel 存活期间保持，回退时恢复 */
    val firstVisibleIndex: Int = 0,
    val firstVisibleOffset: Int = 0,
)

class CategoryViewModel(
    private val repo: JmRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CategoryState())
    val state: StateFlow<CategoryState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var moreJob: Job? = null
    private var hotTagsJob: Job? = null

    /** 快照键：四个筛选维度决定一份列表 */
    val cacheKey: String
        get() = with(_state.value) { "${type.name}|${sort.name}|${range.name}|${activeTag ?: ""}" }

    /** 首次进入或筛选变更时加载 */
    fun load(force: Boolean = false) {
        if (!force && (_state.value.albums.isNotEmpty() || _state.value.loading)) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val r = with(_state.value) {
                    activeTag?.let { repo.byTag(it, 1) }
                        ?: repo.category(type, sort, range, 1)
                }
                _state.update {
                    it.copy(
                        albums = r.albums,
                        page = 1,
                        totalPage = r.totalPage.coerceAtLeast(1),
                        loading = false,
                        loadingMore = false,
                        loadMoreError = false,
                        endReached = r.albums.isEmpty() || r.totalPage <= 1,
                        // 新列表加载成功后，如果之前有保存的位置且是同一筛选，保留位置
                        // 否则重置到顶部（筛选变更时应该回顶）
                        firstVisibleIndex = if (force) 0 else it.firstVisibleIndex,
                        firstVisibleOffset = if (force) 0 else it.firstVisibleOffset,
                    )
                }
            } catch (e: RepoException) {
                _state.update { it.copy(loading = false, error = e.error) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.update { it.copy(loading = false, refreshing = false) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = io.github.starchaser.jmclient.data.repo.ErrorMapper.map(e)) }
            }
        }
    }

    /** 下拉刷新：强制重拉并回顶 */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(refreshing = true, error = null) }
            try {
                val r = with(_state.value) {
                    activeTag?.let { repo.byTag(it, 1) }
                        ?: repo.category(type, sort, range, 1)
                }
                _state.update {
                    it.copy(
                        albums = r.albums,
                        page = 1,
                        totalPage = r.totalPage.coerceAtLeast(1),
                        refreshing = false,
                        loadingMore = false,
                        loadMoreError = false,
                        endReached = r.albums.isEmpty() || r.totalPage <= 1,
                        firstVisibleIndex = 0,
                        firstVisibleOffset = 0,
                    )
                }
            } catch (e: RepoException) {
                _state.update { it.copy(refreshing = false, error = e.error) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.update { it.copy(refreshing = false) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(refreshing = false, error = io.github.starchaser.jmclient.data.repo.ErrorMapper.map(e)) }
            }
        }
    }

    /** 加载更多（追加） */
    fun loadMore() {
        val s0 = _state.value
        if (s0.loading || s0.refreshing || s0.loadingMore || s0.endReached) return
        if (s0.page >= s0.totalPage) {
            _state.update { it.copy(endReached = true) }
            return
        }
        if (moreJob?.isActive == true) return
        val expectedKey = cacheKey
        moreJob = viewModelScope.launch {
            val startPage = _state.value.page.coerceAtLeast(1)
            _state.update { it.copy(loadingMore = true, loadMoreError = false) }
            try {
                val r = if (s0.activeTag != null) repo.byTag(s0.activeTag, startPage + 1)
                else repo.category(s0.type, s0.sort, s0.range, startPage + 1)
                val nextPage = startPage + 1
                if (cacheKey != expectedKey) return@launch
                _state.update { cur ->
                    val merged = (cur.albums + r.albums).distinctBy { a -> a.id }
                    val allDup = r.albums.isEmpty() || merged.size == cur.albums.size
                    val tp = if (allDup) nextPage else r.totalPage.coerceAtLeast(nextPage)
                    cur.copy(
                        albums = merged,
                        page = if (allDup) cur.page else nextPage,
                        totalPage = tp,
                        loadingMore = false,
                        loadMoreError = false,
                        endReached = allDup || nextPage >= tp,
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _state.update { it.copy(loadingMore = false) }
                throw e
            } catch (_: Exception) {
                if (cacheKey == expectedKey) {
                    _state.update { it.copy(loadingMore = false, loadMoreError = true) }
                }
            }
        }
    }

    /** 更新筛选条件 */
    fun updateFilter(
        type: ContentType? = null,
        sort: SortOrder? = null,
        range: TimeRange? = null,
        activeTag: String? = null,
        clearTag: Boolean = false,
    ) {
        _state.update {
            it.copy(
                type = type ?: it.type,
                sort = sort ?: it.sort,
                range = range ?: it.range,
                activeTag = when {
                    clearTag -> null
                    activeTag != null -> activeTag
                    else -> it.activeTag
                },
                // 筛选变更时清空列表和位置，重新加载
                albums = emptyList(),
                page = 1,
                totalPage = 1,
                loadingMore = false,
                loadMoreError = false,
                endReached = false,
                firstVisibleIndex = 0,
                firstVisibleOffset = 0,
            )
        }
        load(force = true)
    }

    /** 保存滚动位置（页面销毁或切 tab 时调用） */
    fun saveScrollPosition(index: Int, offset: Int) {
        _state.update { it.copy(firstVisibleIndex = index, firstVisibleOffset = offset) }
    }

    /** 热门标签只拉一次 */
    fun loadHotTags() {
        if (_state.value.hotTags.isNotEmpty() || hotTagsJob?.isActive == true) return
        hotTagsJob = viewModelScope.launch {
            runCatching { repo.hotTags() }.onSuccess { tags ->
                _state.update { it.copy(hotTags = tags) }
            }
        }
    }

    override fun onCleared() {
        loadJob?.cancel()
        hotTagsJob?.cancel()
        super.onCleared()
    }
}
