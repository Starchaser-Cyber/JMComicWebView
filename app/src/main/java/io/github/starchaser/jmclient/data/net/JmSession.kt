package io.github.starchaser.jmclient.data.net

import android.content.Context
import android.webkit.CookieManager

/**
 * 登录态管理。
 * 不存密码，只依赖 WebView 里的会话 Cookie；登录与否以站点页面为准。
 */
object JmSession {

    private const val PREF = "jm_session"
    private const val KEY_NAME = "user_name"
    private const val KEY_AVATAR = "user_avatar"

    fun savedName(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_NAME, null)

    fun savedAvatar(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_AVATAR, null)

    fun saveProfile(context: Context, name: String, avatar: String?) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY_NAME, name)
            .putString(KEY_AVATAR, avatar)
            .apply()
    }

    fun logout(context: Context) {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        // 必须同步清本地用户名，否则账号页会一直显示「已登录」
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** 只清 Cookie，保留登录名（设置页的「清除 Cookie」用） */
    fun clearCookiesOnly() {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    /** 站点是否还有可用会话 Cookie（不保证有效，需页面校验） */
    fun hasSessionCookie(host: String = "18comic.vip"): Boolean {
        val raw = CookieManager.getInstance().getCookie("https://$host") ?: return false
        return raw.contains("AVS=") || raw.contains("ipb_member_id")
    }

    fun cookieDump(host: String = "18comic.vip"): String =
        CookieManager.getInstance().getCookie("https://$host") ?: ""
}
