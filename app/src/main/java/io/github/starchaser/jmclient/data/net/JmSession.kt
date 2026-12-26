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
    private const val KEY_UID = "user_uid"
    private const val KEY_HOST = "session_host"

    fun savedName(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_NAME, null)

    fun savedAvatar(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_AVATAR, null)

    fun savedProfile(context: Context): io.github.starchaser.jmclient.data.model.UserProfile? {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val name = sp.getString(KEY_NAME, null)?.takeIf {
            it.isNotBlank() && it != "已登录用户"
        } ?: return null
        return io.github.starchaser.jmclient.data.model.UserProfile(
            name = name,
            avatar = sp.getString(KEY_AVATAR, null),
            uid = sp.getString(KEY_UID, null),
        )
    }

    fun saveProfile(context: Context, name: String, avatar: String?, uid: String? = null) {
        if (name.isBlank() || name == "已登录用户") return
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY_NAME, name)
            .putString(KEY_AVATAR, avatar)
            .putString(KEY_UID, uid)
            .apply()
    }

    fun saveSessionHost(context: Context, host: String?) {
        if (!host.isNullOrBlank()) context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_HOST, host).apply()
    }

    fun savedSessionHost(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_HOST, null)

    fun clearSavedProfile(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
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
    /**
     * 站点 2026 起会话存在 AVS Cookie（登录后服务端会下发新 AVS 覆盖匿名 AVS），
     * 同时兼容老版的 ipb_member_id / ipb_pass_hash。
     * 注意：AVS 存在只代表可能有会话，最终是否已登录由页面是否显示「退出/會員登錄」决定。
     */
    fun hasSessionCookie(host: String = "18comic.vip"): Boolean {
        val hosts = buildList {
            add(host)
            add(JmHttp.activeMirror)
            add("18comic.vip")
            JmHttp.appContext?.let { savedSessionHost(it)?.let(::add) }
        }.mapNotNull { value ->
            runCatching {
                if (value.startsWith("http")) android.net.Uri.parse(value).host else value
            }.getOrNull()
        }.filterNotNull().distinct()
        return hosts.any { h ->
            val raw = CookieManager.getInstance().getCookie("https://$h").orEmpty()
            hasSessionCookieString(raw)
        }
    }

    fun hasSessionCookieString(raw: String): Boolean {
        val map = parseUniqueCookieString(raw)
        if ((map["ipb_member_id"] ?: "0") != "0") return true
        return !map["ipb_pass_hash"].isNullOrBlank() || !map["AVS"].isNullOrBlank()
    }

    /** CookieManager 可能同时返回 host-only 与 .domain 两个同名 Cookie；后出现的（更精确的 host）覆盖先出现的 */
    fun parseUniqueCookieString(raw: String): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        for (part in raw.split(";")) {
            val seg = part.trim()
            val idx = seg.indexOf('=')
            if (idx <= 0) continue
            map[seg.substring(0, idx).trim()] = seg.substring(idx + 1).trim()
        }
        return map
    }

    /**
     * 清理 .domain 与 host-only 重名冲突：把过期/匿名 AVS 清掉，并把最新会话 Cookie
     * 同步到当前 OkHttp 请求用的镜像 host，避免多域名下请求带错 Cookie。
     */
    /**
     * WebView 登录成功后调用：把当前页面的会话 Cookie 统一到 .domain（不带 www 根域）与活跃镜像 host，
     * 并清理非当前活跃域上的旧匿名 AVS，避免服务端收到两份 AVS 而误判未登录。
     */
    fun consolidateSessionCookies(pageUrl: String?, activeMirror: String) {
        runCatching {
            val cm = CookieManager.getInstance()
            val pageHost = runCatching { android.net.Uri.parse(pageUrl ?: "").host }.getOrNull() ?: return@runCatching
            val rootDomain = pageHost.removePrefix("www.")
            // 1. 取出当前 host 上的有效会话 Cookie（取最后一个非空值）
            val raw = cm.getCookie("https://$pageHost").orEmpty()
            val avsValues = Regex("""(?:^|;\s*)AVS=([^;]+)""").findAll(raw).map { it.groupValues[1] }.filter { it.isNotBlank() }.toList()
            val latestAvs = avsValues.lastOrNull() ?: return@runCatching
            val cfRaw = cm.getCookie("https://$pageHost").orEmpty()
            val cfValues = Regex("""(?:^|;\s*)cf_clearance=([^;]+)""").findAll(cfRaw).map { it.groupValues[1] }.filter { it.isNotBlank() }.toList()
            val latestCf = cfValues.lastOrNull()

            // 2. 对所有相关域名先清掉 AVS（domain 级与 host-only 各清一次），再写入同一份新值
            val candidateDomains = listOf(rootDomain, ".$rootDomain", pageHost, ".18comic.vip", "18comic.vip")
                .distinct()
            for (dom in candidateDomains) {
                cm.setCookie("https://$rootDomain", "AVS=expired; Domain=$dom; Path=/; Max-Age=0")
                cm.setCookie("https://$pageHost", "AVS=expired; Domain=$dom; Path=/; Max-Age=0")
            }
            cm.flush()

            // 3. 写入干净的一份：根域 .rootDomain 让 OkHttp 发往任意 18comic.vip 镜像都能携带
            cm.setCookie("https://$pageHost", "AVS=$latestAvs; Domain=.$rootDomain; Path=/; Secure; HttpOnly; SameSite=Lax")
            latestCf?.let {
                cm.setCookie("https://$pageHost", "cf_clearance=$it; Domain=.$rootDomain; Path=/; Secure; HttpOnly")
            }
            cm.flush()
            val activeHost = android.net.Uri.parse(activeMirror).host ?: rootDomain
            saveSessionHost(JmHttp.appContext ?: return@runCatching, activeHost)
        }
    }

    fun cookieDump(host: String = "18comic.vip"): String =
        CookieManager.getInstance().getCookie("https://$host") ?: ""
}
