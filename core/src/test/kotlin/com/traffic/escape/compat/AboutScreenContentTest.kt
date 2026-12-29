package com.traffic.escape.compat

import com.traffic.escape.compat.screens.AboutContentItemKind
import com.traffic.escape.compat.screens.AboutContentAction
import com.traffic.escape.compat.screens.AboutScreenContent
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.screens.aboutScreenLayout
import com.traffic.escape.compat.screens.buildAboutContentItems
import com.traffic.escape.compat.screens.wrapAboutParagraph
import com.traffic.escape.compat.ui.UiAssetCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AboutScreenContentTest {
    @Test
    fun `about content contains only the approved introduction features and goal`() {
        val sections = AboutScreenContent.sections("support@example.test")

        assertEquals(
            listOf("About the Game", "Key Features", "Our Goal"),
            sections.map { it.heading }
        )
        assertEquals(
            listOf(
                "Welcome to Car Parking Puzzle!",
                "Enjoy a fun and challenging parking puzzle game where you move vehicles, solve tricky parking situations, and find your way to freedom."
            ),
            sections[0].paragraphs
        )
        assertEquals(
            listOf(
                "- 130 challenging puzzle levels.",
                "- Simple and intuitive controls.",
                "- Fun parking and traffic challenges.",
                "- Helpful hints and power-ups.",
                "- Offline gameplay support.",
                "- Optional rewarded ads for extra rewards."
            ),
            sections[1].paragraphs
        )
        assertEquals(
            listOf("Enjoy relaxing puzzles, challenge your thinking, and become a parking master!"),
            sections[2].paragraphs
        )
        assertTrue(sections.take(2).all { it.actions.isEmpty() })
        assertEquals(
            listOf(
                "Email: support@example.test" to AboutContentAction.CONTACT,
                "Rate this game" to AboutContentAction.RATE,
                "Share this game" to AboutContentAction.SHARE
            ),
            sections.last().actions.map { it.label to it.action }
        )

        val content = sections.flatMap { it.paragraphs }.joinToString(" ")
        listOf("developer", "version", "how to play", "privacy", "subscription", "policy", "contact")
            .forEach { forbidden -> assertFalse(content.contains(forbidden, ignoreCase = true)) }
    }

    @Test
    fun `feature bullets expose one marker and keep wrapped lines indented`() {
        val sections = AboutScreenContent.sections()
        val layout = aboutScreenLayout(360f, 800f)
        val items = buildAboutContentItems(
            sections,
            layout.content.width - 10f,
            layout.textScale,
            layout.lineHeight
        )
        val bullets = items.filter { it.isBullet }

        assertEquals(
            sections.sumOf { section -> section.paragraphs.count { it.startsWith("- ") } },
            bullets.count { it.showBulletMarker }
        )
        assertTrue(bullets.none { it.text.startsWith("- ") })
        assertEquals(6, bullets.count { it.showBulletMarker })
    }

    @Test
    fun `about visual assets are registered for runtime loading`() {
        val requiredPaths = listOf(
            "ui/about/about-panel.png",
            "ui/about/about-footer-decoration.png",
            "ui/about/about-game-title.png",
            "ui/about/about-laurel-left.png",
            "ui/about/about-laurel-right.png",
            "ui/about/about-contact-button.png",
            "ui/about/about-rate-button.png",
            "ui/about/about-share-button.png",
            "ui/brand/game-icon.png",
            "ui/icons/star-gold.png",
            "ui/icons/settings/about.png",
            "ui/startup/checkmark.png"
        )

        assertTrue(requiredPaths.all { it in UiAssetCatalog.assetPaths })
        val checkmark = UiAssetCatalog.sprite("startup-checkmark")
        assertEquals(40, checkmark.width)
        assertEquals(40, checkmark.height)
    }

    @Test
    fun `about text fits portrait layouts and all action buttons remain scroll accessible`() {
        val sections = AboutScreenContent.sections()
        sections.flatMap { it.paragraphs }.forEach { paragraph ->
            val lines = wrapAboutParagraph(paragraph, 38)
            assertTrue(lines.all { it.length <= 38 })
            assertEquals(
                paragraph.trim().split(Regex("\\s+")).joinToString(" "),
                lines.joinToString(" ")
            )
        }

        listOf(
            320f to 400f,
            320f to 568f,
            360f to 800f,
            412f to 915f,
            720f to 1600f,
            800f to 480f,
            1280f to 720f
        ).forEach { (width, height) ->
            val layout = aboutScreenLayout(width, height)
            assertEquals(382f / 48f, layout.gameTitleRibbon.width / layout.gameTitleRibbon.height, 0.01f)
            assertEquals(
                312f / 50f,
                layout.footerDecoration.width / layout.footerDecoration.height,
                0.01f
            )
            assertTrue(layout.gameTitleRibbon.width <= 382f * layout.scale)
            assertTrue(layout.footerDecoration.width <= 312f * layout.scale)
            val items = buildAboutContentItems(
                sections,
                layout.content.width - 10f,
                layout.textScale,
                layout.lineHeight
            )
            val textHeight = items
                .filter { it.kind != AboutContentItemKind.ACTION }
                .sumOf { (it.height + it.gapAfter).toDouble() }
                .toFloat() + 12f
            val totalHeight = items.sumOf { (it.height + it.gapAfter).toDouble() }.toFloat() + 12f
            if (width == 320f && height == 568f) {
                assertTrue(
                    textHeight <= layout.content.height * 1.1f,
                    "About text should need at most a small scroll at ${width}x$height."
                )
            } else if (width to height in listOf(
                    360f to 800f,
                    412f to 915f,
                    720f to 1600f
                )
            ) {
                assertTrue(
                    textHeight <= layout.content.height,
                    "About text uses $textHeight px in ${layout.content.height}px at ${width}x$height."
                )
            }
            if (width == 320f && height == 568f) {
                assertTrue(totalHeight > layout.content.height, "Actions should scroll when space is limited.")
            }
            assertEquals(6, items.count { it.isBullet && it.showBulletMarker })
            assertEquals(3, items.count { it.kind == AboutContentItemKind.ACTION })
        }
    }

    @Test
    fun `privacy policy route returns to the previous screen`() {
        val navigation = ScreenNavigation(ScreenRoute.SETTINGS)
        navigation.navigate(ScreenRoute.ABOUT)
        navigation.navigate(ScreenRoute.PRIVACY_POLICY)

        assertEquals(ScreenRoute.ABOUT, navigation.back())
    }
}
