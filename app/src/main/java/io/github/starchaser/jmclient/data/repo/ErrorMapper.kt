package io.github.starchaser.jmclient.data.repo

import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.net.SiteHttp
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * 异常 → AppError 的唯一映射点。
 *
 * UI 只认 AppError，所以所有网络失败都必须经过这里收敛。
 * 从原 JmRepository 拆出，让仓库类只关心业务。
 */
object ErrorMapper {

    fun map(e: Throwable): AppError = when (e) {
        is SiteHttp.CloudflareSignal -> AppError.Cloudflare
        is RepoException -> e.error
        is SiteHttp.HttpSignal ->
            if (e.code == 403) AppError.Cloudflare else AppError.Http(e.code)
        is SocketTimeoutException -> AppError.Timeout()
        is UnknownHostException -> AppError.Offline()
        is IOException -> AppError.Offline()
        else -> AppError.Unknown(e.message)
    }
}

/** 业务层异常，携带已归类的 AppError。 */
class RepoException(val error: AppError) : Exception(error.message)

/**
 * 统一异常收敛。
 *
 * 必须先放行 CancellationException：否则页面销毁后请求仍会跑完
 * （execute() 是阻塞调用，不响应取消），而且 UI 会显示错误态而不是静默取消。
 */
inline fun <T> guard(block: () -> T): T = try {
    block()
} catch (e: RepoException) {
    throw e
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Throwable) {
    throw RepoException(ErrorMapper.map(e))
}
