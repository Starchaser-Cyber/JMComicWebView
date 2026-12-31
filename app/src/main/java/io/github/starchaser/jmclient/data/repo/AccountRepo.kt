package io.github.starchaser.jmclient.data.repo

import io.github.starchaser.jmclient.data.model.Album
import io.github.starchaser.jmclient.data.model.AppError
import io.github.starchaser.jmclient.data.model.CheckInInfo
import io.github.starchaser.jmclient.data.model.Comment
import io.github.starchaser.jmclient.data.model.FavoriteFolder
import io.github.starchaser.jmclient.data.model.UserProfile
import io.github.starchaser.jmclient.data.net.Endpoints
import io.github.starchaser.jmclient.data.net.JmHttp
import io.github.starchaser.jmclient.data.net.JmSession
import io.github.starchaser.jmclient.data.net.SiteHttp
import io.github.starchaser.jmclient.data.parser.JmParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request

/**
 * 账号类业务：登录、资料、收藏、签到、评论。
 *
 * 这里的操作会改站点数据，调用方要注意登录态。
 */
class AccountRepo(private val http: SiteHttp) {

    // ---------- 登录 ----------

    /**
     * 账号密码登录。站点表单：POST /login {username, password}。
     *
     * 注意：站点有 Cloudflare 防护，OkHttp 直连通常会被 403 拦截，
     * 所以这个接口在实际环境里多半会失败，登录应走内置 WebView。
     * 这里保留它，但成功判定必须严格：不能只看「没返回登录表单」。
     */
    suspend fun login(username: String, password: String): Boolean = guard {
        val ok = withContext(Dispatchers.IO) {
            val base = http.activeMirror
            val form = FormBody.Builder()
                .add("username", username)
                .add("password", password)
                .add("id_remember", "on")
                .add("submit_login", "1")
                .build()
            val req = Request.Builder()
                .url(base.trimEnd('/') + Endpoints.LOGIN)
                .header("User-Agent", JmHttp.UA)
                .header("Referer", base + Endpoints.LOGIN)
                .header("Origin", base)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-Requested-With", "XMLHttpRequest")
                .post(form)
                .build()
            JmHttp.client().newCall(req).execute().use { resp ->
                // 403 是 Cloudflare 挑战页，不是密码错。
                // 原来这里直接 return false，UI 层就显示「用户名或密码错误」——
                // 用户密码完全正确却看到密码错的提示（实测误报）。
                if (resp.code == 403) throw RepoException(AppError.Cloudflare)
                if (resp.code >= 500) throw RepoException(AppError.Http(resp.code))
                if (!resp.isSuccessful && !resp.isRedirect) return@withContext false
                val html = resp.body?.string().orEmpty()
                // 站点 AJAX 登录返回 JSON：status=1 表示成功，status=2/3/4 才是账号密码错误
                val trimmed = html.trim()
                if (trimmed.startsWith("{")) {
                    val obj = runCatching { org.json.JSONObject(trimmed) }.getOrNull()
                    if (obj != null) return@withContext obj.optInt("status", 0) == 1
                }
                val looksLikeLoginPage = html.contains("login_password") ||
                    html.contains("name=\"password\"")
                !looksLikeLoginPage
            }
        }
        if (!ok) return@guard false

        // 二次确认：真的能拿到用户信息才算成功
        val profile = profile()
        if (profile == null) return@guard false
        io.github.starchaser.jmclient.data.net.SessionStore.saveProfile(JmHttp.appContext!!, profile)
        true
    }

    // ---------- 资料 ----------

    suspend fun chapterCountById(id: String): io.github.starchaser.jmclient.data.model.AlbumDetail = guard {
        JmParser.parseAlbumDetail(http.fetchDoc(Endpoints.album(id), ttlMs = io.github.starchaser.jmclient.data.cache.CacheManager.CACHE_ON), id)
    }

    suspend fun profile(): UserProfile? = guard {
        // 首页导航与个人主页两级解析；个人主页通常才有完整头像
        val home = http.fetchDoc(Endpoints.HOME)
        val (homeLoggedIn, homeName) = JmParser.parseUserProfile(home)
        val userUrl = JmParser.parseUserPageUrl(home)
        val detail = if (!userUrl.isNullOrBlank()) {
            runCatching { http.fetchDoc(userUrl) }.getOrNull()
        } else null
        val (detailLoggedIn, detailName) = detail?.let(JmParser::parseUserProfile) ?: (false to null)
        // 若个人主页抓不到昵称，用个人中心 URL 中的账号 ID
        val fallbackUidName = userUrl?.let { Regex("""/user/([^/?#]+)""").find(it)?.groupValues?.get(1) }
            ?.takeIf { it.isNotBlank() }
        val name = detailName ?: homeName ?: fallbackUidName
        if ((!homeLoggedIn && !detailLoggedIn) || name == null) return@guard null
        io.github.starchaser.jmclient.data.net.JmSession.consolidateSessionCookies(
            home.location(), io.github.starchaser.jmclient.data.net.JmHttp.activeMirror,
        )
        UserProfile(
            name = name,
            avatar = detail?.let(JmParser::parseUserAvatar) ?: JmParser.parseUserAvatar(home),
            uid = detail?.let(JmParser::parseUserUid) ?: JmParser.parseUserUid(home),
            level = detail?.let(JmParser::parseUserLevel) ?: JmParser.parseUserLevel(home),
            score = detail?.let(JmParser::parseUserScore),
        )
    }

    suspend fun favorites(
        folderId: String = "0",
        page: Int = 1,
    ): Pair<List<Album>, List<FavoriteFolder>> = guard {
        val user = io.github.starchaser.jmclient.data.net.SessionStore.state.value.profile?.uid
            ?: io.github.starchaser.jmclient.data.net.SessionStore.state.value.profile?.name
        val path = Endpoints.favorites(folderId, page, user)
        val doc = http.fetchDoc(path)
        requireAuthenticatedAccountPage(doc, "收藏")
        JmParser.parseFavorites(doc)
    }

    suspend fun history(page: Int = 1): List<Album> = guard {
        val user = io.github.starchaser.jmclient.data.net.SessionStore.state.value.profile?.uid
            ?: io.github.starchaser.jmclient.data.net.SessionStore.state.value.profile?.name
        val doc = http.fetchDoc(Endpoints.history(page, user))
        requireAuthenticatedAccountPage(doc, "历史")
        JmParser.parseAlbumList(doc)
    }

    /** 云端历史最多 5 页/200 条；重复页立即停止，避免死循环。 */
    suspend fun allHistory(maxPages: Int = 5): List<Album> = guard {
        val out = LinkedHashMap<String, Album>()
        for (page in 1..maxPages.coerceAtMost(5)) {
            val items = history(page)
            if (items.isEmpty()) break
            var fresh = 0
            for (album in items) if (out.put(album.id, album) == null) fresh++
            if (fresh == 0 || out.size >= 200) break
        }
        out.values.take(200)
    }

    private fun requireAuthenticatedAccountPage(doc: org.jsoup.nodes.Document, where: String) {
        val html = doc.html()
        // 注意：站点已登录页面的隐藏登录弹窗里仍含「會員登錄/註冊」和 login_password，
        // 所以用「有没有登出链接」作为登录凭证，而不是页面上有没有登录表单文本。
        val hasLogout = doc.selectFirst("a[href*=/logout], a[href*=signout]") != null ||
            html.contains(">登出<") || html.contains(">退出<")
        if (!hasLogout || JmParser.isCloudflareChallenge(doc)) {
            throw RepoException(AppError.NotLoggedIn)
        }
        val location = doc.location()
        // 收藏必须是 /favorite/albums，历史必须是 /favorite/watchlist；绝不能把重定向后的个人主页当列表页
        if (where == "收藏" && !location.contains("/favorite/albums")) {
            throw RepoException(AppError.Parse("收藏页面"))
        }
        if (where == "历史" && !location.contains("watchlist")) {
            throw RepoException(AppError.Parse("历史页面"))
        }
    }

    // ---------- 收藏 ----------

    suspend fun addFavorite(albumId: String): Boolean = guard {
        judgeWrite(
            http.postJson(Endpoints.AJAX_FAVORITE_ADD, mapOf("aid" to albumId)),
            listOf("success", "成功", "已收藏", "favorite"),
        )
    }

    suspend fun removeFavorite(albumId: String): Boolean = guard {
        judgeWrite(
            http.postJson(Endpoints.AJAX_FAVORITE_REMOVE, mapOf("aid" to albumId)),
            listOf("success", "成功", "已取消", "delete"),
        )
    }

    // ---------- 签到 ----------

    /**
     * 签到信息。站点流程（从页面 JS 反推）：
     *   1. GET  /ajax/user_daily_event?daily_id=xxx
     *      → { dateArray(已签), dateMiss(漏签), oldStep(已连续天数), error:'finished' }
     *   2. POST /ajax/user_daily_sign {daily_id, oldStep: oldStep+1}
     *      → { msg:"已經完成每日簽到", bonus?, error? }
     * daily_id 在首页 #bouns-popup 的 data-dailyid 上。
     */
    suspend fun checkInInfo(): CheckInInfo = guard {
        val doc = http.fetchDoc(Endpoints.HOME)
        val dailyId = doc.selectFirst("#bouns-popup")?.attr("data-dailyid").orEmpty()

        val eventJson = http.getJson(Endpoints.ajaxDailyEvent(dailyId))
        val already = eventJson.contains("\"error\":\"finished\"") ||
            eventJson.contains("已經完成每日簽到") ||
            eventJson.contains("今日已簽到")
        val oldStep = Regex(""""oldStep"\s*:\s*(\d+)""").find(eventJson)
            ?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val dateArray = Regex(""""dateArray"\s*:\s*\[([^\]]*)\]""").find(eventJson)
            ?.groupValues?.get(1)?.let { raw ->
                Regex("""(\d+)""").findAll(raw).map { it.groupValues[1].toIntOrNull() ?: 0 }.toList()
            } ?: emptyList()

        CheckInInfo(
            alreadyCheckedIn = already,
            streakDays = oldStep,
            totalPoints = 0,
            message = if (already) "今日已簽到" else "",
            checkedDaysThisMonth = dateArray,
            dailyId = dailyId,
        )
    }

    suspend fun doCheckIn(dailyId: String, oldStep: Int): CheckInInfo = guard {
        val body = http.postJson(
            Endpoints.AJAX_DAILY_SIGN,
            mapOf("daily_id" to dailyId, "oldStep" to (oldStep + 1).toString()),
        )
        val msg = Regex(""""msg"\s*:\s*"([^"]*)"""").find(body)?.groupValues?.get(1).orEmpty()
        val failed = body.contains("\"error\":\"finished\"")
        // 签完重新拉一次状态
        checkInInfo().copy(
            alreadyCheckedIn = !failed,
            message = when {
                failed -> "請勿重複簽到"
                msg.isNotBlank() -> msg
                else -> "簽到成功"
            },
        )
    }

    // ---------- 评论 ----------

    suspend fun comments(albumId: String, page: Int = 1): List<Comment> = guard {
        // 站点详情页已改为异步加载评论，内嵌 HTML 通常不含评论；走官方评论分页接口
        val body = http.postJson(
            "/ajax/album_pagination",
            mapOf("video_id" to albumId, "page" to page.toString(), "series" to "", "with_ad_wcm" to "1"),
        )
        val html = runCatching {
            org.json.JSONObject(body).optString("code", "")
        }.getOrDefault("")
        if (html.isBlank()) return@guard emptyList()
        JmParser.parseComments(org.jsoup.Jsoup.parse("<div>$html</div>"))
    }

    suspend fun commentTotal(albumId: String): Int = guard {
        JmParser.parseCommentTotal(http.fetchDoc(Endpoints.album(albumId)))
    }

    suspend fun postComment(
        albumId: String,
        content: String,
        replyTo: String? = null,
    ): Boolean = guard {
        val form = mutableMapOf(
            "video_id" to albumId,
            "comment" to content,
            "originator" to "",
            "status" to "true",
        )
        if (replyTo != null) {
            form.remove("status")
            form["comment_id"] = replyTo
            form["is_reply"] = "1"
            form["forum_subject"] = "1"
        }
        // 未登录时抛 NotLoggedIn，UI 据此引导登录而不是静默清空草稿
        judgeWrite(
            http.postJson(Endpoints.AJAX_COMMENT, form),
            listOf("success", "成功", "comment_id", "ok"),
        )
    }

    suspend fun likeComment(albumId: String, commentId: String): Boolean = guard {
        judgeWrite(
            http.postJson(
                Endpoints.AJAX_COMMENT_LIKE,
                mapOf("video_id" to albumId, "cid" to commentId),
            ),
            listOf("success", "成功", "ok"),
        )
    }

    // ---------- 内部 ----------

    /**
     * 写操作成功判定。
     *
     * 站点未登录时会返回登录页 HTML（既不含 "success" 也不含 "error"），
     * 所以不能靠「没出现 error」判成功，必须识别登录页并抛 NotLoggedIn。
     */
    private fun judgeWrite(body: String, okMarkers: List<String>): Boolean {
        if (body.isBlank()) return false
        if (body.contains("login_password") || body.contains("會員登錄") ||
            body.contains("Just a moment")
        ) throw RepoException(AppError.NotLoggedIn)
        if (body.contains("\"error\"", true) || body.contains("失敗") || body.contains("失败")) {
            return false
        }
        return okMarkers.any { body.contains(it, ignoreCase = true) }
    }

}
