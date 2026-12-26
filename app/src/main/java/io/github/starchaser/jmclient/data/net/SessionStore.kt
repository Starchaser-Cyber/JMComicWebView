package io.github.starchaser.jmclient.data.net

import android.content.Context
import io.github.starchaser.jmclient.data.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局登录资料。页面只观察这里，不在每次重组时先清空再请求。
 * 网络失败保留已显示资料；只有明确退出或站点确认未登录才清除。
 */
data class SessionState(
    val status: Status = Status.Unknown,
    val profile: UserProfile? = null,
    val message: String? = null,
    val generation: Int = 0,
) {
    enum class Status { Unknown, LoggedOut, Refreshing, LoggedIn, Error }
    val loggedIn: Boolean get() = profile?.isLoggedIn == true && status != Status.LoggedOut
}

object SessionStore {
    private val mutable = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = mutable.asStateFlow()

    @Volatile private var appContext: Context? = null

    @Synchronized
    fun initialize(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val saved = JmSession.savedProfile(context)
        mutable.value = if (saved != null) SessionState(
            status = SessionState.Status.LoggedIn,
            profile = saved,
        ) else SessionState(status = SessionState.Status.LoggedOut)
    }

    fun markSessionCandidate(context: Context, host: String? = null) {
        initialize(context)
        JmSession.saveSessionHost(context, host)
        if (mutable.value.profile == null) {
            mutable.value = mutable.value.copy(status = SessionState.Status.Refreshing)
        }
    }

    fun refreshStarted() {
        val current = mutable.value
        if (current.profile != null) {
            mutable.value = current.copy(status = SessionState.Status.Refreshing, message = null)
        }
    }

    fun saveProfile(context: Context, profile: UserProfile) {
        initialize(context)
        if (profile.name.isBlank() || profile.name == "已登录用户") return
        val previous = mutable.value.profile
        val merged = profile.copy(avatar = profile.avatar ?: previous?.avatar)
        JmSession.saveProfile(context, merged.name, merged.avatar, merged.uid)
        mutable.value = SessionState(
            status = SessionState.Status.LoggedIn,
            profile = merged,
            generation = mutable.value.generation + 1,
        )
    }

    fun refreshFailed(message: String? = null) {
        val current = mutable.value
        mutable.value = if (current.profile != null) current.copy(
            status = SessionState.Status.LoggedIn,
            message = message,
        ) else current.copy(status = SessionState.Status.LoggedOut, message = message)
    }

    fun markLoggedOut(context: Context, clearCookies: Boolean = false) {
        initialize(context)
        if (clearCookies) JmSession.clearCookiesOnly()
        JmSession.clearSavedProfile(context)
        mutable.value = SessionState(status = SessionState.Status.LoggedOut, generation = mutable.value.generation + 1)
    }
}
