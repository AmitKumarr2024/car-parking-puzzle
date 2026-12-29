package com.traffic.escape.compat.screens

internal data class AboutContentSection(
    val heading: String,
    val paragraphs: List<String>,
    val actions: List<AboutContentActionItem> = emptyList()
)

internal data class AboutContentActionItem(
    val label: String,
    val action: AboutContentAction
)

internal enum class AboutContentAction {
    CONTACT,
    RATE,
    SHARE
}

internal enum class AboutContentItemKind {
    HEADING,
    PARAGRAPH,
    ACTION
}

internal data class AboutContentItem(
    val text: String,
    val kind: AboutContentItemKind,
    val height: Float,
    val gapAfter: Float,
    val action: AboutContentAction? = null,
    val isBullet: Boolean = false,
    val showBulletMarker: Boolean = false
)

internal object AboutScreenContent {
    const val GAME_NAME = "Car Parking Puzzle"
    const val TAGLINE = "Think. Slide. Escape."

    fun sections(
        supportEmail: String = "[DEVELOPER_SUPPORT_EMAIL]"
    ): List<AboutContentSection> = listOf(
            AboutContentSection(
                "About the Game",
                listOf(
                    "Welcome to Car Parking Puzzle!",
                    "Enjoy a fun and challenging parking puzzle game where you move vehicles, solve tricky parking situations, and find your way to freedom."
                )
            ),
            AboutContentSection(
                "Key Features",
                listOf(
                    "- 130 challenging puzzle levels.",
                    "- Simple and intuitive controls.",
                    "- Fun parking and traffic challenges.",
                    "- Helpful hints and power-ups.",
                    "- Offline gameplay support.",
                    "- Optional rewarded ads for extra rewards."
                )
            ),
            AboutContentSection(
                "Our Goal",
                listOf("Enjoy relaxing puzzles, challenge your thinking, and become a parking master!"),
                listOf(
                    AboutContentActionItem(
                        "Email: ${supportEmail.trim().ifBlank { "[DEVELOPER_SUPPORT_EMAIL]" }}",
                        AboutContentAction.CONTACT
                    ),
                    AboutContentActionItem("Rate this game", AboutContentAction.RATE),
                    AboutContentActionItem("Share this game", AboutContentAction.SHARE)
                )
            )
        )
}

internal fun buildAboutContentItems(
    sections: List<AboutContentSection>,
    contentWidth: Float,
    bodyFontScale: Float,
    lineHeight: Float
): List<AboutContentItem> {
    require(contentWidth > 0f && bodyFontScale > 0f && lineHeight > 0f)
    val averageCharacterWidth = bodyFontScale * 7.5f
    val maxCharacters = (contentWidth / averageCharacterWidth).toInt().coerceAtLeast(18)
    val sectionGap = lineHeight * 0.12f
    val paragraphGap = lineHeight * 0.1f
    val items = mutableListOf<AboutContentItem>()

    sections.forEach { section ->
        items += AboutContentItem(
            section.heading,
            AboutContentItemKind.HEADING,
            maxOf(27f, lineHeight * 1.25f),
            lineHeight * 0.08f
        )
        section.paragraphs.forEach { paragraph ->
            val isBullet = paragraph.startsWith("- ")
            val text = if (isBullet) paragraph.removePrefix("- ") else paragraph
            val paragraphMaxCharacters = if (isBullet) {
                (maxCharacters - 4).coerceAtLeast(18)
            } else {
                maxCharacters
            }
            val lines = wrapAboutParagraph(text, paragraphMaxCharacters)
            lines.forEachIndexed { index, line ->
                items += AboutContentItem(
                    line,
                    AboutContentItemKind.PARAGRAPH,
                    lineHeight,
                    if (index == lines.lastIndex) paragraphGap else 0f,
                    isBullet = isBullet,
                    showBulletMarker = isBullet && index == 0
                )
            }
        }
        section.actions.forEach { action ->
            items += AboutContentItem(
                action.label,
                AboutContentItemKind.ACTION,
                maxOf(44f, lineHeight * 2.2f),
                paragraphGap,
                action.action
            )
        }
        items[items.lastIndex] = items.last().copy(gapAfter = sectionGap)
    }
    return items
}

internal fun wrapAboutParagraph(text: String, maxCharacters: Int): List<String> {
    require(maxCharacters > 0)
    val lines = mutableListOf<String>()
    var line = ""
    text.trim().split(Regex("\\s+")).forEach { word ->
        if (word.length > maxCharacters) {
            if (line.isNotEmpty()) {
                lines += line
                line = ""
            }
            word.chunked(maxCharacters).forEachIndexed { index, chunk ->
                if (index < word.length / maxCharacters) {
                    lines += chunk
                } else {
                    line = chunk
                }
            }
        } else {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && candidate.length > maxCharacters) {
                lines += line
                line = word
            } else {
                line = candidate
            }
        }
    }
    if (line.isNotEmpty()) lines += line
    return lines
}
