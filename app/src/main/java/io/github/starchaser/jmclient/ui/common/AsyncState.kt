package io.github.starchaser.jmclient.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.repo.ErrorMapper
import io.github.starchaser.jmclient.data.repo.RepoException

/**
 * 统一的异步加载状态。
 *
 * 原来 12 个页面各写一遍「loading → 请求 → 成功/失败 → loading=false」，
 * 全项目 24 个 LaunchedEffect + 35 个 catch 块在重复同一套逻辑。
 * 收成这一个组件后，页面里只剩三行。
 */
sealed interface AsyncState<out T> {
    /** 还没开始加载 */
    data object Idle : AsyncState<Nothing>

    /** 加载中 */
    data object Loading : AsyncState<Nothing>

    /** 成功，携带数据 */
    data class Success<T>(val data: T) : AsyncState<T>

    /** 失败，携带已归类的错误 */
    data class Failure(val error: AppError) : AsyncState<Nothing>
}

/**
 * 声明式异步加载。
 *
 * 用法：
 * ```
 * val state by rememberAsync(albumId) { repo.album(albumId) }
 * when (val s = state) {
 *     is AsyncState.Loading -> LoadingBox()
 *     is AsyncState.Failure -> ErrorBox(s.error, onRetry = { retryKey++ })
 *     is AsyncState.Success -> Content(s.data)
 *     AsyncState.Idle -> Unit
 * }
 * ```
 *
 * 关键点：
 *  - [key] 变化时自动重新加载
 *  - 组件离开组合树时 LaunchedEffect 自动取消，请求立刻停下
 *  - CancellationException 必须放行，否则页面销毁后请求还会跑完，
 *    而且 UI 会显示错误态而不是静默取消
 *
 * @param key 依赖键，变化时重新加载
 * @param block 挂起函数，返回要加载的数据
 */
@Composable
fun <T> rememberAsync(
    key: Any?,
    block: suspend () -> T,
): State<AsyncState<T>> {
    val state = remember { mutableStateOf<AsyncState<T>>(AsyncState.Idle) }

    LaunchedEffect(key) {
        state.value = AsyncState.Loading
        state.value = try {
            AsyncState.Success(block())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: RepoException) {
            AsyncState.Failure(e.error)
        } catch (e: Throwable) {
            AsyncState.Failure(ErrorMapper.map(e))
        }
    }

    return state
}

/**
 * 带缓存的异步加载。
 *
 * [cacheKey] 命中时不重新请求，直接返回缓存值。
 * 这是解决「返回要全部重新刷新」的关键：页面跳走再回来，
 * 只要 ViewModel 里的缓存还在，就不用再拉一次。
 *
 * @param cache 外部传入的缓存容器（通常在 ViewModel 里持有）
 */
@Composable
fun <T> rememberAsyncCached(
    key: Any?,
    cache: MutableMap<Any, T>,
    block: suspend () -> T,
): State<AsyncState<T>> {
    val state = remember { mutableStateOf<AsyncState<T>>(AsyncState.Idle) }

    LaunchedEffect(key) {
        // key 是 Any?，缓存 Map 的键是 Any，null 时直接走加载分支
        val cached = key?.let { cache[it] }
        if (cached != null) {
            state.value = AsyncState.Success(cached)
            return@LaunchedEffect
        }
        state.value = AsyncState.Loading
        state.value = try {
            val data = block()
            if (key != null) cache[key] = data
            AsyncState.Success(data)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: RepoException) {
            AsyncState.Failure(e.error)
        } catch (e: Throwable) {
            AsyncState.Failure(ErrorMapper.map(e))
        }
    }

    return state
}
