package io.github.starchaser.jmclient.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** 路由。不用导航库，避免额外依赖与版本风险。 */
sealed interface Route {
    data object Home : Route
    data object Category : Route
    data object Search : Route

    /**
     * 带关键词进搜索页。
     *
     * [scope] 是搜索范围：all / works / author / tag / actor / site。
     * 详情页点词条跳转时按词条类型带上对应范围
     * （见 TagType.scope），避免「点作者却按标签搜」。
     */
    data class SearchWithKeyword(val keyword: String, val scope: String = "all") : Route
    data object Shelf : Route
    data object Me : Route
    data object Settings : Route
    data object CheckIn : Route
    data object Forum : Route
    data object Ranking : Route
    data object Account : Route
    data object Login : Route
    data object Downloads : Route
    data object Notifications : Route
    data class Announcement(val title: String, val content: String, val link: String) : Route
    data class Detail(val albumId: String, val title: String? = null) : Route

    /** 漫画号不存在（REQ-07）。只在确认编号无效时进这里。 */
    data class AlbumNotFound(val albumId: String) : Route
    data class Reader(
        val chapterId: String,
        val chapterName: String,
        val albumId: String,
        val albumTitle: String = "",
        val localOffline: Boolean = false,
    ) : Route
    data class Web(val url: String, val title: String, val isLogin: Boolean = false) : Route
    data class Comments(val albumId: String, val title: String) : Route
    data class Section(val section: io.github.starchaser.jmclient.data.model.HomeSection) : Route
    data class AuthorPage(val name: String) : Route
    data class TagPage(val name: String) : Route
    data class Favorites(val folderId: String = "0") : Route
    data object History : Route
}

/**
 * 底部五个主 tab。
 *
 * 「书架」是本机数据（收藏/历史/下载），不依赖登录；
 * 「我的」是账号相关（登录/签到/设置）。两者分开，
 * 未登录时书架依然可用。
 */
enum class MainTab(val label: String) {
    Home("首页"),
    Category("分类"),
    Search("搜索"),
    Shelf("书架"),
    Me("我的"),
}

class NavController {
    var tab by mutableStateOf(MainTab.Home)
        private set

    /**
     * 路由栈。每个 push 进来的页面带一个自增 id，
     * 作为 SaveableStateProvider 的 key。
     * 用 Route.toString() 当 key 会让两个同名详情页串状态，所以必须用 id。
     */
    private data class Entry(val id: Long, val route: Route)

    private var nextId = 1L
    private val stack = mutableStateListOf<Entry>()

    /** 页面出栈时回调它的状态 key，交给 rememberSaveableStateHolder 释放保存的状态。 */
    var onEntryRemoved: ((String) -> Unit)? = null

    val current: Route get() = stack.lastOrNull()?.route ?: tabRoute(tab)

    private val identityKeys = java.util.IdentityHashMap<Route, String>()

    /**
     * 为 AnimatedContent 分支计算稳定保位 key：
     * 同一个 Route 对象实例（含 push 进栈、pop 后退场动画中的实例）始终映射到同一个 key，
     * 避免出栈后 key 变成 route_hash 造成退出/进入两分支状态交叉覆盖。
     */
    fun keyForRoute(r: Route): String {
        identityKeys[r]?.let { return it }
        stack.lastOrNull { it.route === r || it.route == r }?.let { e ->
            return "entry_${e.id}".also { identityKeys[r] = it }
        }
        val isTab = r is Route.Home || r is Route.Category || r is Route.Search || r is Route.Shelf || r is Route.Me
        if (isTab) return "tab_${r.javaClass.simpleName}"
        return "entry_tabroot_${r.toString().hashCode()}"
    }

    /** 判断该路由是否为当前可见顶层路由（后台转场中或保位分支返回 false，不挂共享 key） */
    fun isCurrentRoute(r: Route): Boolean = current == r

    /** 根据保位 key 获取对应路由 */
    fun routeForKey(key: String): Route {
        if (key.startsWith("tab_")) {
            return when (key.removePrefix("tab_")) {
                "Category" -> Route.Category
                "Search" -> Route.Search
                "Shelf" -> Route.Shelf
                "Me" -> Route.Me
                else -> Route.Home
            }
        }
        val id = key.removePrefix("entry_").toLongOrNull()
        return stack.lastOrNull { it.id == id }?.route ?: current
    }
    val canGoBack: Boolean get() = stack.isNotEmpty()
    val depth: Int get() = stack.size

    /**
     * 当前页面稳定的状态 key：
     * 栈顶页面用 Entry.id，tab 根页面用 "tab_<name>"。
     * 返回时同一个 Entry 还在栈里，key 不变，保存的滚动位置才能还原。
     */
    val currentKey: String
        get() = stack.lastOrNull()?.let { "entry_${it.id}" } ?: "tab_${tab.name}"

    private fun tabRoute(t: MainTab): Route = when (t) {
        MainTab.Home -> Route.Home
        MainTab.Category -> Route.Category
        MainTab.Search -> Route.Search
        MainTab.Shelf -> Route.Shelf
        MainTab.Me -> Route.Me
    }

    /** 切 tab：清空回退栈，回到该 tab 的根。 */
    fun selectTab(t: MainTab) {
        tab = t
        clearStack()
    }

    fun push(route: Route) {
        val e = Entry(nextId++, route)
        identityKeys[route] = "entry_${e.id}"
        stack.add(e)
    }

    fun pop(): Boolean {
        if (stack.isEmpty()) return false
        val e = stack.removeAt(stack.size - 1)
        onEntryRemoved?.invoke("entry_${e.id}")
        return true
    }

    /** 登录成功回到账号页：只弹掉顶部的 Web 登录页与原生登录页，不会多弹到其它页面。 */
    fun popLoginFlow() {
        var removed = 0
        while (stack.isNotEmpty() && removed < 2) {
            val top = stack.last().route
            val isLoginLayer = (top is Route.Web && top.isLogin) || top is Route.Login
            if (!isLoginLayer) break
            val e = stack.removeAt(stack.size - 1)
            onEntryRemoved?.invoke("entry_${e.id}")
            removed++
        }
    }

    fun popToTop() {
        clearStack()
    }

    private fun clearStack() {
        for (e in stack) onEntryRemoved?.invoke("entry_${e.id}")
        stack.clear()
    }
}

@Composable
fun rememberNavController(): NavController = remember { NavController() }
