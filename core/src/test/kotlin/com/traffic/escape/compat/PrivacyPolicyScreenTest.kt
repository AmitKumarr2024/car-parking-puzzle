package com.traffic.escape.compat

import com.traffic.escape.compat.screens.PrivacyPolicyContent
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.screens.PrivacyPolicyItemKind
import com.traffic.escape.compat.screens.buildPrivacyPolicyItems
import com.traffic.escape.compat.screens.privacyPolicyScreenLayout
import com.traffic.escape.compat.screens.wrapPrivacyPolicyParagraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PrivacyPolicyScreenTest {
    @Test
    fun `policy covers requested sections and provider details`() {
        assertEquals(
            listOf(
                "1. Introduction",
                "2. Information We Collect",
                "3. Advertising and AdMob",
                "4. Data Storage and Security",
                "5. Google Play Billing and Subscriptions",
                "6. Third-Party Services",
                "7. Children's Privacy",
                "8. Your Privacy Choices",
                "9. Policy Changes",
                "10. Contact Information"
            ),
            PrivacyPolicyContent.sections.map { it.heading }
        )
        assertEquals(27, PrivacyPolicyContent.sections.sumOf { it.paragraphs.size })
        assertEquals(
            "https://policies.google.com/privacy",
            PrivacyPolicyContent.GOOGLE_PRIVACY_POLICY_URL
        )
        assertEquals("[DEVELOPER_SUPPORT_EMAIL]", PrivacyPolicyContent.DEVELOPER_SUPPORT_EMAIL)
        val policyText = PrivacyPolicyContent.sections
            .flatMap { it.paragraphs }
            .joinToString(" ")
        assertTrue(policyText.contains("Google AdMob"))
        assertTrue(policyText.contains("reward callback"))
        assertTrue(policyText.contains("subscription verification service"))
        assertTrue(policyText.contains("RECEIVE_BOOT_COMPLETED"))
        assertTrue(policyText.contains("Android Keystore-backed encryption"))
        assertTrue(policyText.contains("The game does not independently verify a player's age"))
        assertTrue(policyText.contains("uninstalling the game"))
        assertTrue(policyText.contains("advertising identifier controls"))
        assertTrue(policyText.contains("latest version and its last-updated date"))
        assertTrue(policyText.contains(PrivacyPolicyContent.DEVELOPER_SUPPORT_EMAIL))
    }

    @Test
    fun `paragraph wrapping preserves words and fits requested character width`() {
        PrivacyPolicyContent.sections.flatMap { it.paragraphs }.forEach { paragraph ->
            val maxCharacters = 44
            val lines = wrapPrivacyPolicyParagraph(paragraph, maxCharacters)
            assertTrue(lines.all { it.length <= maxCharacters })
            assertEquals(
                paragraph.trim().split(Regex("\\s+")).joinToString(" "),
                lines.joinToString(" ")
            )
        }
    }

    @Test
    fun `policy layout stays inside portrait screens and content can scroll`() {
        listOf(
            320f to 400f,
            360f to 800f,
            412f to 915f,
            720f to 1600f,
            800f to 480f
        ).forEach { (width, height) ->
            val layout = privacyPolicyScreenLayout(width, height)
            assertTrue(layout.panel.left >= 0f && layout.panel.right <= width)
            assertTrue(layout.panel.bottom >= 0f && layout.panel.top <= height)
            assertTrue(layout.backButton.left >= 0f && layout.backButton.right <= width)
            assertTrue(layout.backButton.bottom >= 0f && layout.backButton.top <= height)
            assertTrue(layout.shieldEmblem.left >= 0f && layout.shieldEmblem.right <= width)
            assertTrue(layout.shieldEmblem.bottom >= 0f && layout.shieldEmblem.top <= height)
            assertTrue(layout.titleRibbon.left >= layout.panel.left)
            assertTrue(layout.titleRibbon.right <= layout.panel.right)
            assertTrue(layout.updatedDate.left >= layout.panel.left)
            assertTrue(layout.updatedDate.right <= layout.panel.right)
            assertTrue(layout.bottomDecoration.left == layout.panel.left)
            assertTrue(layout.bottomDecoration.bottom == layout.panel.bottom)
            assertTrue(layout.bottomDecoration.right == layout.panel.right)
            assertTrue(layout.scrollTrack.left > layout.content.right)
            assertTrue(
                layout.content.left >= layout.panel.left &&
                    layout.content.right <= layout.panel.right &&
                    layout.content.bottom > layout.panel.bottom &&
                    layout.content.top < layout.panel.top &&
                    layout.content.width > 0f &&
                    layout.content.height >= 80f
            )

            val items = buildPrivacyPolicyItems(
                layout.content.width,
                layout.textScale,
                layout.lineHeight
            )
            val totalContentHeight = items.fold(12f) { total, item ->
                total + item.height + item.gapAfter
            }
            assertTrue(
                totalContentHeight > layout.content.height,
                "Policy should be scrollable at ${width}x$height."
            )
            val itemsWithPrivacyOptions = buildPrivacyPolicyItems(
                layout.content.width,
                layout.textScale,
                layout.lineHeight,
                includePrivacyOptions = true
            )
            assertEquals(
                1,
                itemsWithPrivacyOptions.count { it.kind == PrivacyPolicyItemKind.PRIVACY_OPTIONS }
            )
        }
    }

    @Test
    fun `policy back route returns to settings`() {
        val navigation = ScreenNavigation(ScreenRoute.SETTINGS)

        navigation.navigate(ScreenRoute.PRIVACY_POLICY)

        assertEquals(ScreenRoute.SETTINGS, navigation.back())
    }
}
