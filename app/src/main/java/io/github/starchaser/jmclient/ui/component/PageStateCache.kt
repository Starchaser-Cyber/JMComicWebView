package io.github.starchaser.jmclient.ui.component

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * 页面级内存状态仓（按 entry key 隔离）。
 *
 * 背景：本项目 Compose 1.13.1 下 rememberSaveable 在 AnimatedContent 分支切换
 * （尤其 push 子页再返回）时存在「已存入 savedStates 但重进不触发 restore」的问题，
 * 导致 Section/评论/搜索等页面的列表与滚动位置丢失并重载第 1 页。
 *
 * 这里改为应用自管的内存仓：进入时同步读取初值（第一帧就有数据与位置，零闪动、不重拉），
 * 组合期间持续快照写回、退出组合时同步兜底写回。页面真正出栈时由 MainActivity 清理其 key。
 */
object PageStateCache {
    private val store = HashMap<String, Any?>()
    private val order = ArrayDeque<String>()
    private const val MAX_PAGES = 60

    @Synchronized
    fun get(key: String): Any? = store[key]

    @Synchronized
    @Suppress("UNCHECKED_CAST")
    fun <T> get(key: String, default: T): T = (store[key] as? T) ?: default

    @Synchronized
    fun put(key: String, value: Any?) {
        store[key] = value
        val entryPrefix = key.substringBefore("::")
        if (entryPrefix !in order) order.addLast(entryPrefix)
        while (order.size > MAX_PAGES) {
            val evict = order.removeFirst()
            val it = store.keys.iterator()
            val toRemove = mutableListOf<String>()
            for (k in store.keys) if (k.startsWith("$evict::")) toRemove.add(k)
            toRemove.forEach { store.remove(it.toString()) }
        }
    }

    @Synchronized
    fun clearEntry(entryKey: String) {
        val it = store.keys.iterator()
        val toRemove = mutableListOf<String>()
        for (k in store.keys) if (k.startsWith("$entryKey::")) toRemove.add(k)
        toRemove.forEach { store.remove(it.toString()) }
        order.removeAll { it == entryKey }
    }

    @Synchronized
    fun clearAll() {
        store.clear()
        order.clear()
    }
}

/** 读取当前分支的 entry key（由 AppRoot 通过 CompositionLocal 注入，MainScaffold 内 tab 也覆盖） */
val LocalPageEntryKey = androidx.compose.runtime.staticCompositionLocalOf<String> { "default" }

@Composable
fun rememberPageKey(extra: String): String {
    val base = LocalPageEntryKey.current
    return "$base::$extra"
}

/**
 * 持久化的 LazyGridState：初值来自内存仓，滚动时与退出时写回内存仓。
 */
@Composable
fun rememberCachedGridState(slot: String): LazyGridState {
    val pageKey = rememberPageKey(slot)
    val state = remember(pageKey) {
        val idx = PageStateCache.get("$pageKey::idx", 0)
        val off = PageStateCache.get("$pageKey::off", 0)
        LazyGridState(firstVisibleItemIndex = idx, firstVisibleItemScrollOffset = off)
    }

    DisposableEffect(pageKey, state) {
        onDispose {
            PageStateCache.put("$pageKey::idx", state.firstVisibleItemIndex)
            PageStateCache.put("$pageKey::off", state.firstVisibleItemScrollOffset)
        }
    }
    LaunchedEffect(pageKey, state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collectLatest { (i, o) ->
                PageStateCache.put("$pageKey::idx", i)
                PageStateCache.put("$pageKey::off", o)
            }
    }
    return state
}

/**
 * 持久化的 LazyListState：初值来自内存仓，滚动时与退出时写回内存仓。
 */
@Composable
fun rememberCachedListState(slot: String): LazyListState {
    val pageKey = rememberPageKey(slot)
    val state = remember(pageKey) {
        val idx = PageStateCache.get("$pageKey::idx", 0)
        val off = PageStateCache.get("$pageKey::off", 0)
        LazyListState(firstVisibleItemIndex = idx, firstVisibleItemScrollOffset = off)
    }
    DisposableEffect(pageKey, state) {
        onDispose {
            PageStateCache.put("$pageKey::idx", state.firstVisibleItemIndex)
            PageStateCache.put("$pageKey::off", state.firstVisibleItemScrollOffset)
        }
    }
    LaunchedEffect(pageKey, state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collectLatest { (i, o) ->
                PageStateCache.put("$pageKey::idx", i)
                PageStateCache.put("$pageKey::off", o)
            }
    }
    return state
}

/**
 * 可放入内存仓的状态封装：用普通 mutableStateOf 承载，组合期间写回内存仓，重进同步取回。
 */
class CachedState<T>(initial: T) : androidx.compose.runtime.MutableState<T> {
    private val backing = androidx.compose.runtime.mutableStateOf(initial)
    override var value: T
        get() = backing.value
        set(v) { backing.value = v }
    override fun component1(): T = value
    override fun component2(): (T) -> Unit = { value = it }
}

@Composable
fun <T> rememberCachedValue(slot: String, default: () -> T): androidx.compose.runtime.MutableState<T> {
    val pageKey = rememberPageKey(slot)
    val state = remember(pageKey) {
        @Suppress("UNCHECKED_CAST")
        val init = PageStateCache.get(pageKey, null as Any?)
        @Suppress("UNCHECKED_CAST")
        val v = (init as? T) ?: default()
        CachedState<T>(v)
    }
    LaunchedEffect(pageKey, state) {
        snapshotFlow { state.value }
            .collectLatest { PageStateCache.put(pageKey, it) }
    }
    DisposableEffect(pageKey, state) {
        onDispose { PageStateCache.put(pageKey, state.value) }
    }
    return state
}
