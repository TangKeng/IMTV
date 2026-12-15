package com.husir.whale.model

data class MockVideo(
    val title: String,
    val subtitle: String,
    val year: Int,
    val rating: Double,
    val tags: List<String>,
    val length: String,
)

/**
 * 首版本地假数据：不联网、不接 catvod。
 * 下一阶段由统一内容源 Provider 替换 [search] 的实现，UI 不需要改动。
 */
object MockCatalog {

    val all: List<MockVideo> = listOf(
        MockVideo("深海迷航", "第 1 季 · 蓝鲸摄制组", 2024, 9.1, listOf("纪录片", "自然", "海洋"), "8 集"),
        MockVideo("蓝鲸之歌", "剧情 · 海洋音乐", 2023, 8.4, listOf("剧情", "音乐"), "112 分钟"),
        MockVideo("星际漫游", "科幻 · 深空探索", 2025, 8.8, listOf("科幻", "冒险"), "128 分钟"),
        MockVideo("极夜列车", "悬疑 · 极地", 2022, 8.0, listOf("悬疑", "犯罪"), "104 分钟"),
        MockVideo("城市之光", "都市 · 群像", 2021, 7.6, listOf("都市", "剧情"), "96 分钟"),
        MockVideo("风起长林", "古装 · 权谋", 2020, 8.2, listOf("古装", "历史"), "48 集"),
        MockVideo("无声岛屿", "纪录片 · 手语", 2024, 8.9, listOf("纪录片", "人文"), "6 集"),
        MockVideo("雪原孤鲸", "动画 · 亲情", 2019, 9.0, listOf("动画", "家庭"), "88 分钟"),
    )

    /** 模拟语音识别返回的句子，供语音面板轮播。 */
    val voicePhrases: List<String> = listOf(
        "我想看《深海迷航》",
        "搜索 蓝鲸 纪录片",
        "来点科幻片",
    )

    fun search(raw: String): List<MockVideo> {
        val keyword = raw.trim()
        if (keyword.isEmpty()) return emptyList()
        val lower = keyword.lowercase()
        return all.filter { video ->
            video.title.lowercase().contains(lower) ||
                video.subtitle.lowercase().contains(lower) ||
                video.year.toString() == keyword ||
                video.tags.any { it.lowercase().contains(lower) }
        }
    }

    fun voiceSearchKeyword(): String = "深海迷航"
}
