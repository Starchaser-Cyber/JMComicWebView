package io.github.starchaser.jmclient.data.net

/**
 * 站点路径集中定义。
 *
 * 原来 21 处魔法字符串散在 JmRepository 各方法里，改站点路径要全文搜索。
 * 集中到这里后，站点改版只需要改这一个文件。
 */
object Endpoints {

    // ---------- 页面 ----------
    const val HOME = "/"
    const val LOGIN = "/login"

    /** 榜单/分类列表：o=排序 t=时间 */
    fun albums(order: String, time: String, page: Int = 1): String =
        "/albums?o=$order&t=$time&page=$page"

    /**
     * 内容类型列表。typePath 为空走主榜单页，否则走 /albums/{typePath}。
     * 站点对两种路径都接受 o= / t= / page=（2026-12-09 实测）。
     */
    fun albumsOfType(typePath: String, order: String, time: String, page: Int = 1): String {
        val base = if (typePath.isBlank()) "/albums" else "/albums/$typePath"
        return "$base?o=$order&t=$time&page=$page"
    }

    /** 统一搜索：main_tag 0=名称 1=作品 2=作者 3=标签 4=人物 */
    fun searchPhotos(keyword: String, mainTag: Int, order: String = "mr", time: String = "a", page: Int = 1, category: String = ""): String {
        val enc = java.net.URLEncoder.encode(keyword, "UTF-8")
        val mt = if (mainTag < 0) "" else "&main_tag=$mainTag"
        val typePath = if (category.isBlank()) "" else "/$category"
        return "/search/photos$typePath?search_query=$enc$mt&o=$order&t=$time&page=$page"
    }

    fun searchBlogs(keyword: String, page: Int = 1): String {
        val enc = java.net.URLEncoder.encode(keyword, "UTF-8")
        return "/search/blogs?search_query=$enc&page=$page"
    }

    /** 标签搜索：main_tag=3 表示按标签搜 */
    fun tagSearch(tag: String, page: Int = 1): String = searchPhotos(tag, 3, page = page)

    /**
     * 详情页。
     *
     * 尾斜杠不能省：实测 `/album/1198981`（无尾斜杠）只返回约 100KB 的残缺页，
     * 里面没有 `#intro-block`，词条、简介、章节全部缺失；
     * 带尾斜杠才返回约 440KB 的完整页（2026-12-11 实测）。
     */
    fun album(id: String): String = "/album/$id/"

    /** 章节页。站点用 /photo/{id}，不是 /chapter/{id} */
    fun photo(id: String): String = "/photo/$id"

    // ---------- 搜索 ----------
    const val SEARCH_PHOTOS = "/search/photos"
    const val SEARCH_AUTHOR = "/search/author"
    const val SEARCH_TAG = "/search/tag"
    const val SEARCH_ACTOR = "/search/actor"
    const val SEARCH_SITE = "/search/site"

    fun search(path: String, keyword: String, order: String, time: String, page: Int): String =
        "$path?search_query=$keyword&page=$page&o=$order&t=$time"

    // ---------- 账号（站点真实路径：带用户名段） ----------
    fun favorites(folderId: String, page: Int, username: String? = null): String {
        val base = if (!username.isNullOrBlank()) "/user/${java.net.URLEncoder.encode(username, "UTF-8")}/favorite/albums"
                   else "/favorite/albums"
        val fp = if (folderId == "0" || folderId.isBlank()) "" else "&folder=$folderId"
        return "$base?page=$page$fp"
    }

    fun history(page: Int, username: String? = null): String {
        val base = if (!username.isNullOrBlank()) "/user/${java.net.URLEncoder.encode(username, "UTF-8")}/favorite/watchlist"
                   else "/user/history"
        return "$base?page=$page"
    }

    // ---------- 论坛 ----------
    fun forum(page: Int): String = "/forum?page=$page"

    // ---------- AJAX ----------
    const val AJAX_FAVORITE_ADD = "/ajax/favorite_album"
    const val AJAX_FAVORITE_REMOVE = "/ajax/delete_favorite_album"
    const val AJAX_COMMENT = "/ajax/album_comment"
    const val AJAX_COMMENT_LIKE = "/ajax/comment_like"

    fun ajaxDailyEvent(dailyId: String): String = "/ajax/user_daily_event?daily_id=$dailyId"
    const val AJAX_DAILY_SIGN = "/ajax/user_daily_sign"

    // ---------- 站点脚本（调试/取证用） ----------
    const val JS_PHOTO = "/templates/frontend/airav/js/jquery.photo-0.6.js"
    const val JS_MD5 = "/templates/frontend/airav/js/md5.min.js"
}
