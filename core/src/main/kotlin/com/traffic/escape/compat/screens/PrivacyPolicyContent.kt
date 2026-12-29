package com.traffic.escape.compat.screens

data class PrivacyPolicySection(
    val heading: String,
    val paragraphs: List<String>,
    val linkLabel: String? = null
)

object PrivacyPolicyContent {
    const val LAST_UPDATED = "December 27, 2026"
    const val GOOGLE_PRIVACY_POLICY_URL = "https://policies.google.com/privacy"
    const val DEVELOPER_SUPPORT_EMAIL = "[DEVELOPER_SUPPORT_EMAIL]"

    val sections = listOf(
        PrivacyPolicySection(
            "1. Introduction",
            listOf(
                "This Privacy Policy explains how Car Parking Puzzle collects, uses, stores, and protects information when you use the game."
            )
        ),
        PrivacyPolicySection(
            "2. Information We Collect",
            listOf(
                "The game does not require account registration or sign-in. Gameplay progress, coins, achievements, and preferences are saved on your device.",
                "The game itself does not ask you to submit personal details. However, Google advertising and other services used by the game may process information such as device and advertising identifiers, IP address, consent choices, and app interactions as described in their own policies."
            )
        ),
        PrivacyPolicySection(
            "3. Advertising and AdMob",
            listOf(
                "The game may show advertisements through Google AdMob, including banner, interstitial, and optional rewarded ads. Google and its advertising partners may process device identifiers, advertising identifiers, IP address, app interaction information, and other information to provide, measure, and protect advertising.",
                "Ads may be personalized or non-personalized depending on your consent, location, age-related requirements, and device or account settings. Google's consent messaging service may present choices where applicable.",
                "Rewarded ads are optional. An in-game reward is granted only after the advertising SDK confirms completion through its reward callback.",
                "For Google's advertising privacy information, see the Google Privacy Policy linked below."
            )
        ),
        PrivacyPolicySection(
            "4. Data Storage and Security",
            listOf(
                "Game progress, coins, settings, achievements, and reminder preferences are stored locally using the app's private preferences and storage. The game does not sync gameplay progress to a game account.",
                "A limited subscription entitlement cache is stored locally with Android Keystore-backed encryption. Advertising and purchase services may process information on their own systems; therefore, not all information handled while playing remains only on your device.",
                "The app uses Android's private application storage and platform protections. The locally cached subscription entitlement is encrypted using Android Keystore-backed encryption. We take reasonable steps to protect information, but no electronic storage or transmission method can guarantee absolute security.",
                "Locally stored game data can generally be removed by clearing the app's storage in Android settings or uninstalling the game. This removes local progress and preferences from the device.",
                "Information processed or retained by Google or another service provider is governed by that provider's policies and retention practices. Removing the game does not itself delete information already held by those providers."
            )
        ),
        PrivacyPolicySection(
            "5. Google Play Billing and Subscriptions",
            listOf(
                "If you make a subscription purchase, Google Play processes purchase information. The game may send the purchase token and purchase context securely to its configured subscription verification service to confirm entitlement."
            )
        ),
        PrivacyPolicySection(
            "6. Third-Party Services",
            listOf(
                "The game integrates Google Mobile Ads (AdMob) and Google's User Messaging Platform for advertising and consent. Google Play Billing is used for optional subscriptions. A configured game subscription verification service may process purchase tokens when a purchase is verified.",
                "Those providers process information under their own privacy policies and terms.",
                "The INTERNET permission is used for ads, Google Play purchase flows, and subscription verification. ACCESS_NETWORK_STATE lets the app check whether a network is available.",
                "VIBRATE supports optional haptic feedback when enabled. POST_NOTIFICATIONS allows reminders and achievement notifications when you enable them and grant Android permission.",
                "RECEIVE_BOOT_COMPLETED allows the app to restore scheduled local reminders after the device restarts. Android may ask for notification permission before notifications can be shown.",
                "The Google Mobile Ads SDK also declares AD_ID and Android Privacy Sandbox ad-service permissions (ACCESS_ADSERVICES_AD_ID, ACCESS_ADSERVICES_ATTRIBUTION, and ACCESS_ADSERVICES_TOPICS) for advertising identifiers and ad selection or measurement. Google Play Billing declares com.android.vending.BILLING for purchases.",
                "Google services and their background-work components may declare WAKE_LOCK and FOREGROUND_SERVICE for SDK operations. These SDK permissions are generally managed by Android and are not runtime permission prompts.",
                "Information may be shared with service providers when needed to provide advertising, consent management, Google Play purchases, and subscription verification. Google AdMob, Google Play, and the configured verification service may process information as described in their respective privacy policies."
            ),
            linkLabel = "GOOGLE PRIVACY POLICY"
        ),
        PrivacyPolicySection(
            "7. Children's Privacy",
            listOf(
                "The game has no account sign-in and does not knowingly collect personal information directly from children through account or profile fields. Advertising SDKs may nevertheless process device or app information as described above.",
                "The game does not independently verify a player's age. The Google Play audience designation for each release and Google's applicable age, consent, and Families requirements govern which advertising and protections apply. Parents or guardians may contact us with questions or concerns."
            )
        ),
        PrivacyPolicySection(
            "8. Your Privacy Choices",
            listOf(
                "Open Settings > Privacy in the game to view this policy and, when Google requires it for your location, open Google's ad privacy options. Consent choices may affect whether ads are personalized or non-personalized.",
                "You can also review advertising or privacy controls in Android and your Google account, including advertising identifier controls where available; available options vary by device and region. An optional ad-free subscription disables in-game advertising while its entitlement is active."
            )
        ),
        PrivacyPolicySection(
            "9. Policy Changes",
            listOf(
                "We may update this Privacy Policy periodically. The latest version and its last-updated date will be made available to players in the game."
            )
        ),
        PrivacyPolicySection(
            "10. Contact Information",
            listOf(
                "For privacy questions or requests, contact the developer at $DEVELOPER_SUPPORT_EMAIL."
            )
        )
    )
}

internal enum class PrivacyPolicyItemKind {
    HEADING,
    PARAGRAPH,
    LINK,
    PRIVACY_OPTIONS
}

internal data class PrivacyPolicyItem(
    val text: String,
    val kind: PrivacyPolicyItemKind,
    val height: Float,
    val gapAfter: Float
)

internal fun buildPrivacyPolicyItems(
    contentWidth: Float,
    bodyFontScale: Float,
    bodyLineHeight: Float,
    includePrivacyOptions: Boolean = false
): List<PrivacyPolicyItem> {
    require(contentWidth > 0f && bodyFontScale > 0f && bodyLineHeight > 0f)
    val averageCharacterWidth = bodyFontScale * 7.5f
    val maxCharacters = (contentWidth / averageCharacterWidth).toInt().coerceAtLeast(18)
    val sectionGap = bodyLineHeight * 0.45f
    val paragraphGap = bodyLineHeight * 0.35f
    val items = mutableListOf<PrivacyPolicyItem>()

    PrivacyPolicyContent.sections.forEach { section ->
        items += PrivacyPolicyItem(
            section.heading,
            PrivacyPolicyItemKind.HEADING,
            maxOf(40f, bodyLineHeight * 1.65f),
            bodyLineHeight * 0.2f
        )
        section.paragraphs.forEach { paragraph ->
            val lines = wrapPrivacyPolicyParagraph(paragraph, maxCharacters)
            lines.forEachIndexed { index, line ->
                items += PrivacyPolicyItem(
                    line,
                    PrivacyPolicyItemKind.PARAGRAPH,
                    bodyLineHeight,
                    if (index == lines.lastIndex) paragraphGap else 0f
                )
            }
        }
        if (section.linkLabel != null) {
            items += PrivacyPolicyItem(
                section.linkLabel,
                PrivacyPolicyItemKind.LINK,
                maxOf(40f, bodyLineHeight * 2.2f),
                paragraphGap
            )
        }
        if (includePrivacyOptions && section.heading.startsWith("8.")) {
            items += PrivacyPolicyItem(
                "AD PRIVACY OPTIONS",
                PrivacyPolicyItemKind.PRIVACY_OPTIONS,
                maxOf(42f, bodyLineHeight * 2.2f),
                paragraphGap
            )
        }
        items[items.lastIndex] = items.last().copy(gapAfter = sectionGap)
    }
    return items
}

internal fun wrapPrivacyPolicyParagraph(text: String, maxCharacters: Int): List<String> {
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
