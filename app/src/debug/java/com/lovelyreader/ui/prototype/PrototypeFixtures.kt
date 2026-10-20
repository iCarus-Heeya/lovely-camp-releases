package com.lovelyreader.ui.prototype

data class PrototypeBook(
    val id: String,
    val title: String,
    val author: String,
    val summary: String,
    val progress: Int,
    val latestChapter: String
)

data class PrototypeEpisode(val number: Int, val title: String)

data class PrototypeDrama(
    val id: String,
    val title: String,
    val year: String,
    val region: String,
    val genres: String,
    val summary: String,
    val episodes: List<PrototypeEpisode>
)

data class PrototypeUpdateManifest(val versionName: String, val notes: String, val sizeMb: Int)

internal val prototypeBooks = listOf(
    PrototypeBook(
        id = "book-jiulong",
        title = "九龙盘满",
        author = "辰起琉璃",
        summary = "盘古开天，混沌初分，九龙自混沌中诞生。少年偶得御九龙之命，踏上逆天崛起之路。",
        progress = 32,
        latestChapter = "第1286章 九龙归一"
    ),
    PrototypeBook(
        id = "book-linglong",
        title = "夜半玲珑局",
        author = "墨染青灯",
        summary = "一桩离奇命案牵出层层迷局，真相藏于人心，也藏于时间的缝隙之中。",
        progress = 0,
        latestChapter = "第96章 月下旧案"
    )
)

internal val prototypeDramas = listOf(
    PrototypeDrama(
        id = "drama-nanbu",
        title = "南部档案馆",
        year = "2025",
        region = "中国大陆",
        genres = "悬疑 · 剧情",
        summary = "一座临海档案馆保存着城市最隐秘的往事，年轻修复师在旧卷宗中发现了未完的真相。",
        episodes = (1..12).map { PrototypeEpisode(it, "第${it}集") }
    ),
    PrototypeDrama(
        id = "drama-jiumen",
        title = "九门",
        year = "2024",
        region = "中国大陆",
        genres = "动作 · 冒险",
        summary = "旧城九门各守一段秘密，少年在一次意外中卷入横跨数十年的谜局。",
        episodes = (1..8).map { PrototypeEpisode(it, "第${it}集") }
    )
)

internal val prototypeUpdateManifest = PrototypeUpdateManifest(
    versionName = "0.9.41",
    notes = "优化页面切换、阅读控制栏和追剧播放状态。",
    sizeMb = 86
)
