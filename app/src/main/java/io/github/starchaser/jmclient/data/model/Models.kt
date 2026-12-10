package io.github.starchaser.jmclient.data.model

import kotlinx.serialization.Serializable

/** 一部作品（相册）的摘要信息 */
@Serializable
data class Album(
    val id: String,
    val title: String,
    val author: String? = null,
    val cover: String? = null,
    val tags: List<String> = emptyList(),
    val description: String? = null,
    val chapterCount: Int = 0,
    val updateText: String? = null,
    val likes: Int = 0,
    val isLiked: Boolean = false,
    val folderId: String? = null,
    /** 封面右上角分类角标文案，如「韓漫」「單本」；站点无该节点时为空 */
    val category: String? = null,
    /** 分类角标底色（站点 inline style 给的十六进制，如 #ff7a00） */
    val categoryColor: String? = null,
)

/** 章节 */
@Serializable
data class Chapter(
    val id: String,
    val name: String,
    val index: Int = 0,
)

/** 详情页聚合数据 */
@Serializable
data class AlbumDetail(
    val album: Album,
    val chapters: List<Chapter> = emptyList(),
    val recommend: List<Album> = emptyList(),
)

/** 章节图片 */
data class ChapterImages(
    val chapterId: String,
    val chapterName: String,
    val urls: List<String>,
    val scrambleId: String,
    /** 作品 id，分块还原要用；为空时回退到 chapterId */
    val aid: String = "",
)

/** 评论 */
@Serializable
data class Comment(
    val id: String,
    val author: String,
    val avatar: String? = null,
    val content: String,
    val time: String = "",
    val likes: Int = 0,
    val isLiked: Boolean = false,
    val floor: String? = null,
    val replies: List<Comment> = emptyList(),
    /** 用户 id（用于点头像跳转） */
    val uid: String? = null,
)

/** 首页一个区块 */
data class HomeSection(
    val title: String,
    val items: List<Album>,
    /** 分组标识，用于「查看更多」时复现同一列表 */
    val key: String = "",
) {
    /** 该分组「查看更多」的基础路径（不含 page，分页由仓库统一拼接） */
    val morePath: String get() = when (key) {
        "latest" -> ""
        "mv-t" -> "/albums?o=mv&t=t"
        "mv-w" -> "/albums?o=mv&t=w"
        "mv-m" -> "/albums?o=mv&t=m"
        "tf-a" -> "/albums?o=tf&t=a"
        "mv-a" -> "/albums?o=mv&t=a"
        else -> ""
    }

    /** 该分组是否支持翻页（首页「最近更新」没有分页参数） */
    val pageable: Boolean get() = key != "latest"
}

/** 搜索结果页 */
data class SearchResult(
    val albums: List<Album>,
    val totalPage: Int = 1,
    val currentPage: Int = 1,
)

/** 搜索范围：作品 / 作者 / 标签 / 角色 / 站点 */
enum class SearchScope(val label: String, val path: String) {
    Work("作品", "/search/photos"),
    Author("作者", "/search/author"),
    Tag("标签", "/search/tag"),
    Actor("角色", "/search/actor"),
    Site("站点", "/search/site"),
}

/**
 * 排序方式。6 个值全部来自站点筛选区的真实链接（2026-12-09 抓取确认）：
 *   /albums?t=a&o=mr  最新的
 *   /albums?t=a&o=mv  最多點閱的
 *   /albums?t=a&o=mp  最多圖片
 *   /albums?t=a&o=tr  最高評分的
 *   /albums?t=a&o=md  最多評論的
 *   /albums?t=a&o=tf  最多愛心
 */
enum class SortOrder(val label: String, val value: String) {
    Latest("最新", "mr"),
    Popular("最多點閱", "mv"),
    Pictures("最多圖片", "mp"),
    Rating("最高評分", "tr"),
    Comments("最多評論", "md"),
    Likes("最多愛心", "tf"),
}

/**
 * 内容类型。9 个值来自站点导航和筛选区的真实路径。
 * path 为空表示主榜单页 /albums，其余是 /albums/{path}。
 * 全部类型页都支持 o= 和 t= 参数（已验证 /albums/single?o=mv&t=m）。
 */
enum class ContentType(val label: String, val path: String) {
    All("全部", ""),
    Another("其他類", "another"),
    Doujin("同人", "doujin"),
    Hanman("韓漫", "hanman"),
    Meiman("English Manga", "meiman"),
    Short("短篇", "short"),
    Single("單本", "single"),
}

/** 时间段。站点筛选区的真实参数。 */
enum class TimeRange(val label: String, val value: String) {
    All("全部", "a"),
    Today("今天", "t"),
    Week("這週", "w"),
    Month("本月", "m"),
}

/** 分类筛选条件 */
data class SearchFilter(
    val scope: SearchScope = SearchScope.Work,
    val order: SortOrder = SortOrder.Latest,
    val timeRange: String = "a",   // a=全部 t=今天 w=本周 m=本月
    val category: String = "",     // 空=全部
    /** 内容类型。空字符串等同 ContentType.All */
    val contentType: ContentType = ContentType.All,
)

/** 登录用户 */
@Serializable
data class UserProfile(
    val name: String,
    val avatar: String? = null,
    val level: String? = null,
    val uid: String? = null,
    val isLoggedIn: Boolean = true,
)

/** 收藏夹分组 */
@Serializable
data class FavoriteFolder(
    val id: String,
    val name: String,
    val count: Int = 0,
)

/** 签到信息 */
@Serializable
data class CheckInInfo(
    val alreadyCheckedIn: Boolean = false,
    val streakDays: Int = 0,
    val totalPoints: Int = 0,
    val message: String = "",
    val tasks: List<DailyTask> = emptyList(),
    val checkedDaysThisMonth: List<Int> = emptyList(),
    /** 签到用：站点 #bouns-popup 的 data-dailyid */
    val dailyId: String = "",
)

/** 每日任务 */
@Serializable
data class DailyTask(
    val name: String,
    val progress: Int = 0,
    val target: Int = 0,
    val reward: String = "",
    val done: Boolean = false,
)

/** 论坛帖子 */
@Serializable
data class ForumThread(
    val id: String,
    val title: String,
    val author: String = "",
    val replyCount: Int = 0,
    val time: String = "",
    val url: String = "",
)

/** 下载任务 */
@Serializable
data class DownloadTask(
    val chapterId: String,
    val albumId: String,
    val albumTitle: String,
    val chapterName: String,
    val totalPages: Int = 0,
    val donePages: Int = 0,
    val status: Int = 0,       // 0=等待 1=下载中 2=完成 3=失败 4=暂停
    val dir: String = "",
    val createdAt: Long = 0L,
)

/** 统一的加载状态 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val error: AppError) : UiState<Nothing>
    data object Empty : UiState<Nothing>
}

/** 错误分类：每种都能给用户一个可操作的出口 */
sealed class AppError(val message: String) {
    class Offline : AppError("网络不可用")
    class Timeout : AppError("请求超时")
    class Http(val code: Int) : AppError("服务器返回 $code")
    object Cloudflare : AppError("站点需要人机验证，请点「打开网页」完成验证")
    object LoginExpired : AppError("登录已过期，请重新登录")
    object NotLoggedIn : AppError("需要登录后才能使用")
    class Parse(val where: String) : AppError("页面解析失败（$where），站点可能已改版")
    class Unknown(val detail: String?) : AppError(detail ?: "未知错误")
}
