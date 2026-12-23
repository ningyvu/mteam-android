package com.ningyvu.mteam.data.model

data class AppConfig(
    val apiKey: String = "",
    val baseUrl: String = DEFAULT_BASE_URL,
    val userAgent: String = DEFAULT_USER_AGENT,
    val showAdult: Boolean = false,
    val includePrerelease: Boolean = true,
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() && baseUrl.isNotBlank()

    companion object {
        const val DEFAULT_BASE_URL = "https://api.m-team.cc"
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
    }
}

data class MemberProfile(
    val username: String,
    val uploadedBytes: Long,
    val downloadedBytes: Long,
    val shareRate: Double,
    val bonus: Double,
    val bonusPerHour: Double? = null,
    val seedingSizeBytes: Long? = null,
    val lastBrowse: String? = null,
)

enum class DiscountType(val rawCode: String, val label: String) {
    NORMAL("NORMAL", ""),
    FREE("FREE", "FREE"),
    TWO_X_FREE("_2X_FREE", "2xFREE"),
    TWO_X_UP("_2X", "2xUP"),
    TWO_X_PERCENT_50("_2X_PERCENT_50", "2x50%"),
    PERCENT_10("PERCENT_10", "10%"),
    PERCENT_20("PERCENT_20", "20%"),
    PERCENT_30("PERCENT_30", "30%"),
    PERCENT_40("PERCENT_40", "40%"),
    PERCENT_50("PERCENT_50", "50%"),
    PERCENT_60("PERCENT_60", "60%"),
    PERCENT_70("PERCENT_70", "70%"),
    PERCENT_80("PERCENT_80", "80%"),
    PERCENT_90("PERCENT_90", "90%");

    val isHighlighted: Boolean
        get() = this != NORMAL

    val isFree: Boolean
        get() = this == FREE || this == TWO_X_FREE

    companion object {
        fun fromRaw(raw: String?): DiscountType {
            val normalized = raw?.trim()?.uppercase() ?: return NORMAL
            return when (normalized) {
                "FREE" -> FREE
                "_2X_FREE", "2XFREE", "2X_FREE" -> TWO_X_FREE
                "_2X", "2XUP", "2X_UP" -> TWO_X_UP
                "_2X_PERCENT_50", "2X50%", "2X_50%" -> TWO_X_PERCENT_50
                "PERCENT_10" -> PERCENT_10
                "PERCENT_20" -> PERCENT_20
                "PERCENT_30" -> PERCENT_30
                "PERCENT_40" -> PERCENT_40
                "PERCENT_50" -> PERCENT_50
                "PERCENT_60" -> PERCENT_60
                "PERCENT_70" -> PERCENT_70
                "PERCENT_80" -> PERCENT_80
                "PERCENT_90" -> PERCENT_90
                else -> NORMAL
            }
        }
    }
}

enum class DiscountFilter(val label: String, val apiValue: String?) {
    ALL("全部优惠", null),
    FREE("FREE", "FREE"),
    TWO_X_FREE("2xFREE", "_2X_FREE"),
    PERCENT_50("50%", "PERCENT_50"),
    PERCENT_30("30%", "PERCENT_30"),
}

enum class TorrentCategory(
    val id: String,
    val label: String,
    val mode: String,
    val teams: List<String> = emptyList(),
    val isAdult: Boolean = false,
) {
    NORMAL("normal", "全部", "normal"),
    MOVIE("movie", "电影", "movie"),
    TVSHOW("tvshow", "电视", "tvshow"),
    OFFICIAL("official", "官组", "normal", teams = listOf("44", "9", "43")),
    ADULT("adult", "成人", "adult", isAdult = true),
}

data class CategoryNode(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val order: Int = 0,
    val isAdult: Boolean = false,
)

data class CategoryGroup(
    val id: String,
    val name: String,
    val mode: String,
    val teams: List<String> = emptyList(),
    val isAdult: Boolean = false,
    val children: List<CategoryNode> = emptyList(),
)

data class CategoryTree(
    val groups: List<CategoryGroup> = emptyList(),
    val nameById: Map<String, String> = emptyMap(),
    val modeById: Map<String, String> = emptyMap(),
) {
    fun resolveMode(group: CategoryGroup, subCategoryId: String?): String {
        if (!subCategoryId.isNullOrBlank()) {
            modeById[subCategoryId]?.let { return it }
        }
        return group.mode
    }

    fun resolveCategories(group: CategoryGroup, subCategoryId: String?): List<String> {
        if (!subCategoryId.isNullOrBlank()) {
            return listOf(subCategoryId)
        }
        // Top-level shortcut modes (all / official / all-adult) don't need explicit category IDs
        if (group.id == GROUP_ID_ALL || group.id == GROUP_ID_OFFICIAL || group.id == GROUP_ID_ADULT_ALL) {
            return emptyList()
        }
        return if (group.children.isNotEmpty()) {
            group.children.map { it.id }
        } else if (group.id.toIntOrNull() != null) {
            listOf(group.id)
        } else {
            emptyList()
        }
    }

    companion object {
        const val GROUP_ID_ALL = "_all"
        const val GROUP_ID_OFFICIAL = "_official"
        const val GROUP_ID_ADULT_ALL = "_adult_all"

        fun defaultFallback(): CategoryTree = CategoryTree(
            groups = listOf(
                CategoryGroup(id = GROUP_ID_ALL, name = "全部", mode = "normal"),
                CategoryGroup(id = GROUP_ID_OFFICIAL, name = "官组", mode = "normal", teams = listOf("44", "9", "43")),
                CategoryGroup(id = "movie", name = "电影", mode = "movie"),
                CategoryGroup(id = "tvshow", name = "电视", mode = "tvshow"),
                CategoryGroup(id = "music", name = "音乐", mode = "music"),
                CategoryGroup(id = "adult", name = "成人", mode = "adult", isAdult = true),
            ),
        )
    }
}

enum class DownloadStatus {
    NONE,
    DOWNLOADING,
    COMPLETED,
}

enum class TorrentTag(val label: String, val colorHex: Long) {
    HOT("热门", 0xFFFF7043),
    OFFICIAL("官方", 0xFF3B82F6),
    CHINESE("中字", 0xFF10B981),
    CHINESE_TRAD("繁体", 0xFF059669),
    MANDARIN("国语", 0xFF0EA5E9),
    DIY("DIY", 0xFF8D6E63),
    COMPLETE("完结", 0xFF7C3AED),
    FOUR_K("4K", 0xFFF59E0B),
    EIGHT_K("8K", 0xFF06B6D4),
    P1080("1080p", 0xFF2563EB),
    HDR("HDR", 0xFF9333EA),
    DOVI("DOVI", 0xFFEC4899),
    H265("H265", 0xFF0284C7),
    WEB_DL("WEB-DL", 0xFFA855F7),
    BLURAY("Blu-ray", 0xFFEF4444);

    companion object {
        private val regexMatchers: List<Pair<TorrentTag, Regex>> = listOf(
            FOUR_K to Regex("""\b(4K|2160p)\b""", RegexOption.IGNORE_CASE),
            EIGHT_K to Regex("""\b8K\b""", RegexOption.IGNORE_CASE),
            P1080 to Regex("""\b1080p\b|(?:\d+)?x1080""", RegexOption.IGNORE_CASE),
            HDR to Regex("""\b(HDR|HDR10\+?|HLG)\b""", RegexOption.IGNORE_CASE),
            DOVI to Regex("""\b(DOVI|DV)\b|Dolby\s*Vision|杜比视界""", RegexOption.IGNORE_CASE),
            H265 to Regex("""\b(H\.?265|HEVC|x265)\b""", RegexOption.IGNORE_CASE),
            WEB_DL to Regex("""\b(WEB-DL|WEBDL|WEB\.DL)\b""", RegexOption.IGNORE_CASE),
            BLURAY to Regex("""\b(Blu-?Ray|Remux)\b""", RegexOption.IGNORE_CASE),
            COMPLETE to Regex("""完结|全[^\s]+集"""),
        )

        private val labelMap: Map<String, TorrentTag> = mapOf(
            "热门" to HOT,
            "熱門" to HOT,
            "官方" to OFFICIAL,
            "中字" to CHINESE,
            "中文" to CHINESE,
            "简体" to CHINESE,
            "簡體" to CHINESE,
            "繁体" to CHINESE_TRAD,
            "繁體" to CHINESE_TRAD,
            "国语" to MANDARIN,
            "國語" to MANDARIN,
            "国配" to MANDARIN,
            "普通话" to MANDARIN,
            "中配" to MANDARIN,
            "diy" to DIY,
            "自定义" to DIY,
            "完结" to COMPLETE,
            "合集" to COMPLETE,
        )

        fun extract(name: String, labelsNew: List<String>): List<TorrentTag> {
            val result = linkedSetOf<TorrentTag>()
            for (raw in labelsNew) {
                val key = raw.trim().lowercase()
                labelMap[raw.trim()]?.let { result.add(it) }
                    ?: labelMap[key]?.let { result.add(it) }
            }
            for ((tag, regex) in regexMatchers) {
                if (regex.containsMatchIn(name)) {
                    result.add(tag)
                }
            }
            return result.toList()
        }
    }
}

data class TorrentItem(
    val id: String,
    val name: String,
    val smallDescr: String,
    val categoryId: String? = null,
    val sizeBytes: Long,
    val seeders: Int,
    val leechers: Int,
    val comments: Int,
    val discount: DiscountType,
    val discountEndTime: String? = null,
    val isTop: Boolean = false,
    val imageList: List<String> = emptyList(),
    val tags: List<TorrentTag> = emptyList(),
    val rawLabels: List<String> = emptyList(),
    val downloadStatus: DownloadStatus = DownloadStatus.NONE,
    val isCollected: Boolean = false,
    val createdDate: String? = null,
    val doubanRating: String? = null,
    val imdbRating: String? = null,
) {
    val coverUrl: String?
        get() = imageList.firstOrNull { it.isNotBlank() }
}

data class TorrentSearchResult(
    val pageNumber: Int,
    val pageSize: Int,
    val total: Int,
    val totalPages: Int,
    val items: List<TorrentItem>,
)

data class TorrentDetail(
    val id: String,
    val name: String,
    val smallDescr: String,
    val descr: String,
    val sizeBytes: Long,
    val seeders: Int,
    val leechers: Int,
    val comments: Int,
    val discount: DiscountType,
    val discountEndTime: String? = null,
    val isTop: Boolean = false,
    val imageList: List<String> = emptyList(),
    val tags: List<TorrentTag> = emptyList(),
    val isCollected: Boolean = false,
    val createdDate: String? = null,
    val doubanRating: String? = null,
    val imdbRating: String? = null,
    val doubanUrl: String? = null,
    val imdbUrl: String? = null,
)

data class TorrentComment(
    val id: String,
    val author: String,
    val text: String,
    val createdDate: String?,
    val lastModifiedDate: String?,
    val editedBy: String?,
)

data class TorrentCommentList(
    val pageNumber: Int,
    val pageSize: Int,
    val total: Int,
    val totalPages: Int,
    val comments: List<TorrentComment>,
)

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val isPrerelease: Boolean,
    val publishedAt: String?,
    val htmlUrl: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String? = null,
)
