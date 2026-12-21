package com.traffic.escape.compat.data

data class LevelPack(
    val number: Int,
    val firstLevel: Int,
    val lastLevel: Int,
    val requiredCompletedThrough: Int?
) {
    val id: String
        get() = "pack-$number"

    val levelCount: Int
        get() = lastLevel - firstLevel + 1
}

data class LevelPackProgress(
    val pack: LevelPack,
    val unlocked: Boolean,
    val completedCount: Int,
    val progressTotal: Int
) {
    val progressLabel: String
        get() = "$completedCount/$progressTotal levels completed"
}

object LevelPackCatalog {
    val packs = listOf(
        LevelPack(number = 1, firstLevel = 1, lastLevel = 30, requiredCompletedThrough = null),
        LevelPack(number = 2, firstLevel = 31, lastLevel = 50, requiredCompletedThrough = 30),
        LevelPack(number = 3, firstLevel = 51, lastLevel = 80, requiredCompletedThrough = 50),
        LevelPack(number = 4, firstLevel = 81, lastLevel = 100, requiredCompletedThrough = 80),
        LevelPack(number = 5, firstLevel = 101, lastLevel = 130, requiredCompletedThrough = 100)
    )

    fun packForLevel(levelNumber: Int): LevelPack? =
        packs.firstOrNull { levelNumber in it.firstLevel..it.lastLevel }

    fun levelNumber(levelId: String): Int? =
        levelId.substringAfterLast('-').toIntOrNull()?.takeIf { it > 0 }
}
