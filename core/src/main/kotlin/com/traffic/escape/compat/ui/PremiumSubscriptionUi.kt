package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.traffic.escape.compat.subscription.SubscriptionEntitlement
import com.traffic.escape.compat.subscription.SubscriptionOffer
import com.traffic.escape.compat.subscription.SubscriptionOperation
import com.traffic.escape.compat.subscription.SubscriptionUiState
import com.traffic.escape.compat.subscription.yearlySubscriptionSavingsPercent
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal data class PremiumSubscriptionLayout(
    val panel: UiBounds,
    val backButton: UiBounds,
    val closeButton: UiBounds,
    val scrollViewport: UiBounds,
    val hero: UiBounds,
    val benefits: UiBounds,
    val monthlyPlan: UiBounds,
    val yearlyPlan: UiBounds,
    val status: UiBounds,
    val subscribeButton: UiBounds,
    val restoreButton: UiBounds,
    val manageButton: UiBounds,
    val footer: UiBounds,
    val contentHeight: Float,
    val maxScrollOffset: Float,
    val scrollOffset: Float,
    val scale: Float
)

internal fun premiumSubscriptionLayout(
    width: Float,
    height: Float,
    scrollOffset: Float = 0f
): PremiumSubscriptionLayout {
    require(width > 0f && height > 0f)
    require(scrollOffset >= 0f)

    val scale = min(width / 410f, height / 860f).coerceIn(0.7f, 1.25f)
    val panel = UiBounds(0f, 0f, width, height)
    val buttonSize = max(MIN_UI_TOUCH_TARGET, min(52f * scale, width * 0.12f))
    val buttonInset = max(8f * scale, width * 0.035f)
    val backButton = UiBounds(
        panel.left + buttonInset,
        panel.top - buttonInset - buttonSize,
        buttonSize,
        buttonSize
    )
    val closeButton = UiBounds(
        panel.right - buttonInset - buttonSize,
        backButton.bottom,
        buttonSize,
        buttonSize
    )
    val footerHeight = max(38f, 38f * scale)
    val topReserved = 12f * scale
    val bottomReserved = footerHeight + 30f * scale
    val contentWidth = min(width * 0.84f, 880f)
    val contentLeft = (width - contentWidth) / 2f
    val scrollViewport = UiBounds(
        contentLeft + 6f * scale,
        panel.bottom + bottomReserved,
        contentWidth - 12f * scale,
        (panel.height - topReserved - bottomReserved).coerceAtLeast(80f)
    )

    val heroHeight = 172f * scale
    val benefitsHeight = 118f * scale
    val monthlyHeight = 122f * scale
    val yearlyHeight = 122f * scale
    val statusHeight = 32f * scale
    val subscribeHeight = 62f * scale
    val actionHeight = max(MIN_UI_TOUCH_TARGET, 44f * scale)
    val actionGap = 4f * scale
    val secondaryActionsHeight = actionHeight * 2f + actionGap
    val sectionHeight = heroHeight + benefitsHeight + monthlyHeight + yearlyHeight +
        statusHeight + subscribeHeight + secondaryActionsHeight
    val baseGap = max(6f, 8f * scale)
    val gap = if (sectionHeight < scrollViewport.height) {
        min(
            25f * scale,
            max(baseGap, (scrollViewport.height - sectionHeight) / 6f)
        )
    } else {
        baseGap
    }
    val contentHeight = sectionHeight + gap * 6f
    val maxScrollOffset = (contentHeight - scrollViewport.height).coerceAtLeast(0f)
    val clampedScrollOffset = scrollOffset.coerceIn(0f, maxScrollOffset)
    val contentTopInset = (scrollViewport.height - contentHeight).coerceAtLeast(0f) / 2f
    var cursorTop = scrollViewport.top - contentTopInset + clampedScrollOffset

    fun section(sectionHeight: Float): UiBounds {
        val bounds = UiBounds(
            scrollViewport.left,
            cursorTop - sectionHeight,
            scrollViewport.width,
            sectionHeight
        )
        cursorTop = bounds.bottom - gap
        return bounds
    }

    val hero = section(heroHeight)
    val benefits = section(benefitsHeight)
    val monthlyPlan = section(monthlyHeight)
    val yearlyPlan = section(yearlyHeight)
    val status = section(statusHeight)
    val subscribeButton = section(subscribeHeight)
    val secondaryActions = section(secondaryActionsHeight)
    val restoreButton = UiBounds(
        secondaryActions.left,
        secondaryActions.bottom + actionHeight + actionGap,
        secondaryActions.width,
        actionHeight
    )
    val manageButton = UiBounds(
        secondaryActions.left,
        secondaryActions.bottom,
        secondaryActions.width,
        actionHeight
    )
    val footer = UiBounds(
        panel.left + 12f * scale,
        panel.bottom + 20f * scale,
        panel.width - 24f * scale,
        footerHeight
    )

    return PremiumSubscriptionLayout(
        panel = panel,
        backButton = backButton,
        closeButton = closeButton,
        scrollViewport = scrollViewport,
        hero = hero,
        benefits = benefits,
        monthlyPlan = monthlyPlan,
        yearlyPlan = yearlyPlan,
        status = status,
        subscribeButton = subscribeButton,
        restoreButton = restoreButton,
        manageButton = manageButton,
        footer = footer,
        contentHeight = contentHeight,
        maxScrollOffset = maxScrollOffset,
        scrollOffset = clampedScrollOffset,
        scale = scale
    )
}

internal fun isSubscriptionOperationBusy(operation: SubscriptionOperation): Boolean =
    operation in setOf(
        SubscriptionOperation.LOADING,
        SubscriptionOperation.PURCHASING,
        SubscriptionOperation.RESTORING,
        SubscriptionOperation.VERIFYING
    )

internal fun selectedSubscriptionBasePlanId(
    preferredBasePlanId: String?,
    offers: List<SubscriptionOffer>,
    entitlement: SubscriptionEntitlement = SubscriptionEntitlement()
): String? {
    val availablePlans = offers.mapTo(mutableSetOf()) { it.basePlanId }
    val entitledPlan = entitlement.basePlanId
        ?.takeIf { entitlement.grantsAdFree() && it in availablePlans }
    return when {
        entitledPlan != null -> entitledPlan
        preferredBasePlanId != null && preferredBasePlanId in availablePlans -> preferredBasePlanId
        SubscriptionEntitlement.YEARLY_BASE_PLAN_ID in availablePlans ->
            SubscriptionEntitlement.YEARLY_BASE_PLAN_ID
        SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID in availablePlans ->
            SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID
        else -> null
    }
}

internal object PremiumSubscriptionRenderer {
    private const val SETTINGS_GEAR_ICON_PATH = "ui/icons/settings/settings-gear.png"
    private val PANEL_EDGE = Color.valueOf("087BC5")
    private val PANEL_FACE = Color.valueOf("061B3A")
    private val BLUE_BORDER = Color.valueOf("12609D")
    private val BLUE_FACE = Color.valueOf("0A2850")
    private val BLUE_FACE_DARK = Color.valueOf("061D3D")
    private val GOLD = Color.valueOf("FFC93E")
    private val MUTED = Color.valueOf("A9C0E0")

    fun draw(
        ui: ScreenUi,
        layout: PremiumSubscriptionLayout,
        state: SubscriptionUiState?,
        selectedBasePlanId: String?,
        managerAvailable: Boolean,
        animationElapsed: Float,
        pressedBounds: Set<UiBounds>
    ) {
        drawBackground(ui, layout.panel)
        drawPinnedButtons(ui, layout, pressedBounds)

        val offers = state?.offers.orEmpty().associateBy { it.basePlanId }
        val monthlyOffer = offers[SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID]
        val yearlyOffer = offers[SubscriptionEntitlement.YEARLY_BASE_PLAN_ID]
        val entitlement = state?.entitlement ?: SubscriptionEntitlement()
        val busy = state?.let { isSubscriptionOperationBusy(it.operation) } ?: false
        val premiumActive = entitlement.grantsAdFree()
        val selectedOffer = when (selectedBasePlanId) {
            SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID -> monthlyOffer
            SubscriptionEntitlement.YEARLY_BASE_PLAN_ID -> yearlyOffer
            else -> null
        }
        val canPurchase = managerAvailable && selectedOffer != null && !busy && !premiumActive
        val canRestore = managerAvailable && !busy
        val canManage = managerAvailable
        val pulse = 0.5f + 0.5f * sin(animationElapsed * 2.4f)
        val pressed = pressedBounds

        ui.drawClipped(layout.scrollViewport) {
            drawHero(ui, layout.hero, layout.scale)
            drawBenefits(ui, layout.benefits, layout.scale)
            drawPlanCard(
                ui,
                layout.monthlyPlan,
                "MONTHLY",
                monthlyOffer,
                SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
                selectedBasePlanId,
                selected = selectedBasePlanId == SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
                yearly = false,
                savingsPercent = null,
                pulse = pulse,
                pressed = layout.monthlyPlan in pressed,
                scale = layout.scale
            )
            drawPlanCard(
                ui,
                layout.yearlyPlan,
                "YEARLY",
                yearlyOffer,
                SubscriptionEntitlement.YEARLY_BASE_PLAN_ID,
                selectedBasePlanId,
                selected = selectedBasePlanId == SubscriptionEntitlement.YEARLY_BASE_PLAN_ID,
                yearly = true,
                savingsPercent = yearlySubscriptionSavingsPercent(monthlyOffer, yearlyOffer),
                pulse = pulse,
                pressed = layout.yearlyPlan in pressed,
                scale = layout.scale
            )
            drawStatus(ui, layout.status, state, premiumActive, offers.isEmpty(), layout.scale)
            drawSubscribeButton(
                ui,
                layout.subscribeButton,
                state,
                canPurchase,
                premiumActive,
                pressed = layout.subscribeButton in pressed,
                scale = layout.scale
            )
            drawSecondaryActions(
                ui,
                layout.restoreButton,
                layout.manageButton,
                canRestore,
                canManage,
                pressed,
                layout.scale
            )
        }
        drawFooter(ui, layout.footer, layout.scale)
        registerAccessibility(
            ui,
            layout,
            monthlyOffer,
            yearlyOffer,
            selectedBasePlanId,
            canPurchase,
            canRestore,
            canManage
        )
    }

    private fun drawBackground(ui: ScreenUi, bounds: UiBounds) {
        ui.drawSolidRoundedRect(bounds, Color.valueOf("06172F"), 0f)
    }

    private fun drawPinnedButtons(
        ui: ScreenUi,
        layout: PremiumSubscriptionLayout,
        pressed: Set<UiBounds>
    ) {
        val backBounds = ui.configuredButtonBounds(layout.backButton)
        val closeBounds = ui.configuredButtonBounds(layout.closeButton)
        val inset = 2f * layout.scale
        val visualSize = min(backBounds.width * 0.82f, 36f * layout.scale)
        val visualBackBounds = UiBounds(
            backBounds.left + (backBounds.width - visualSize) / 2f,
            backBounds.bottom + (backBounds.height - visualSize) / 2f,
            visualSize,
            visualSize
        )
        val visualCloseBounds = UiBounds(
            closeBounds.left + (closeBounds.width - visualSize) / 2f,
            closeBounds.bottom + (closeBounds.height - visualSize) / 2f,
            visualSize,
            visualSize
        )
        ui.drawSolidRoundedRect(
            visualBackBounds,
            PANEL_EDGE,
            visualSize / 2f
        )
        ui.drawSolidRoundedRect(
            UiBounds(
                visualBackBounds.left + inset,
                visualBackBounds.bottom + inset,
                visualBackBounds.width - inset * 2f,
                visualBackBounds.height - inset * 2f
            ),
            if (layout.backButton in pressed) BLUE_FACE else PANEL_FACE,
            visualSize / 2f - inset
        )
        val backIconSize = visualSize * 0.60f
        ui.drawFittedSpriteExact(
            SETTINGS_ICON_BACK_PATH,
            UiBounds(
                visualBackBounds.left + (visualSize - backIconSize) / 2f,
                visualBackBounds.bottom + (visualSize - backIconSize) / 2f,
                backIconSize,
                backIconSize
            ),
            tint = Color.WHITE
        )
        ui.drawSolidRoundedRect(
            visualCloseBounds,
            PANEL_EDGE,
            visualSize / 2f
        )
        ui.drawSolidRoundedRect(
            UiBounds(
                visualCloseBounds.left + inset,
                visualCloseBounds.bottom + inset,
                visualCloseBounds.width - inset * 2f,
                visualCloseBounds.height - inset * 2f
            ),
            if (layout.closeButton in pressed) BLUE_FACE else PANEL_FACE,
            visualSize / 2f - inset
        )
        ui.drawText(
            "X",
            visualCloseBounds.left + visualCloseBounds.width / 2f,
            visualCloseBounds.bottom + visualCloseBounds.height * 0.72f,
            Color.WHITE,
            layout.scale * 1.3f,
            visualSize * 0.55f,
            visualSize * 0.60f,
            bold = true,
            boldOffsetPixels = 0.6f
        )
        ui.registerAccessibleButton("Back to Settings", layout.backButton)
        ui.registerAccessibleButton("Close premium subscription", layout.closeButton)
    }

    private fun drawHero(ui: ScreenUi, bounds: UiBounds, scale: Float) {
        val centerX = bounds.left + bounds.width / 2f
        val crownSize = min(bounds.height * 0.28f, 42f * scale)
        val crownBottom = bounds.top - crownSize
        val dividerY = crownBottom + crownSize * 0.43f
        val dividerGap = crownSize / 2f + 8f * scale
        val dividerWidth = min(bounds.width * 0.22f, (bounds.width - dividerGap * 2f) / 2f)
        ui.drawSolidRoundedRect(
            UiBounds(centerX - dividerGap - dividerWidth, dividerY, dividerWidth, 1.2f * scale),
            Color.valueOf("7F6B3F"),
            1f
        )
        ui.drawSolidRoundedRect(
            UiBounds(centerX + dividerGap, dividerY, dividerWidth, 1.2f * scale),
            Color.valueOf("7F6B3F"),
            1f
        )
        ui.drawFittedSpriteExact(
            PREMIUM_ICON_CROWN_GOLD_PATH,
            UiBounds(centerX - crownSize / 2f, crownBottom, crownSize, crownSize)
        )
        val titleY = bounds.top - crownSize - 14f * scale
        ui.drawText(
            "AD-FREE",
            centerX - bounds.width * 0.19f,
            titleY,
            Color.WHITE,
            scale * 1.58f,
            bounds.width * 0.43f,
            27f * scale,
            bold = true,
            boldOffsetPixels = 0.8f
        )
        ui.drawText(
            "PREMIUM",
            centerX + bounds.width * 0.19f,
            titleY,
            GOLD,
            scale * 1.58f,
            bounds.width * 0.43f,
            27f * scale,
            bold = true,
            boldOffsetPixels = 0.8f
        )
        ui.drawText(
            "Enjoy a clean, uninterrupted",
            centerX,
            bounds.bottom + 35f * scale,
            Color.valueOf("A9C9F4"),
            scale * 1.0f,
            bounds.width * 0.92f,
            bounds.height * 0.16f,
            bold = true,
            boldOffsetPixels = 0.55f
        )
        ui.drawText(
            "parking puzzle experience!",
            centerX,
            bounds.bottom + 16f * scale,
            Color.valueOf("A9C9F4"),
            scale * 0.88f,
            bounds.width * 0.92f,
            bounds.height * 0.16f,
            bold = true,
            boldOffsetPixels = 0.55f
        )
        ui.registerAccessibleText(
            "Ad-Free Premium. Enjoy a clean, uninterrupted parking puzzle experience.",
            bounds
        )
    }

    private fun drawBenefits(ui: ScreenUi, bounds: UiBounds, scale: Float) {
        val gap = 7f * scale
        val columnWidth = (bounds.width - gap * 2f) / 3f
        val iconSize = min(bounds.height * 0.38f, 40f * scale)
        val iconPaths = listOf(
            PREMIUM_ICON_NO_ADS_PATH,
            PREMIUM_ICON_INFINITY_PATH,
            PREMIUM_ICON_CROWN_PATH
        )
        val labels = listOf("NO ADS", "UNINTERRUPTED\nPLAY", "PREMIUM\nEXPERIENCE")
        for (index in 0..2) {
            val tileLeft = bounds.left + (columnWidth + gap) * index
            val tile = UiBounds(tileLeft, bounds.bottom, columnWidth, bounds.height)
            val radius = min(bounds.height * 0.18f, 16f * scale)
            ui.drawSolidRoundedRect(tile, Color.valueOf("0B3C69"), radius)
            ui.drawSolidRoundedRect(
                UiBounds(
                    tile.left + 1.4f * scale,
                    tile.bottom + 1.4f * scale,
                    tile.width - 2.8f * scale,
                    tile.height - 2.8f * scale
                ),
                Color.valueOf("081C37"),
                max(1f, radius - 1.4f * scale)
            )
            val centerX = tile.left + columnWidth / 2f
            val icon = UiBounds(
                centerX - iconSize / 2f,
                tile.bottom + bounds.height * 0.58f,
                iconSize,
                iconSize
            )
            ui.drawFittedSpriteExact(iconPaths[index], icon)
            ui.drawText(
                labels[index],
                centerX,
                tile.bottom + bounds.height * 0.36f,
                Color.WHITE,
                scale * 0.78f,
                columnWidth * 0.9f,
                bounds.height * 0.36f,
                bold = true,
                boldOffsetPixels = 0.55f
            )
        }
        ui.registerAccessibleText(
            "Premium benefits: no advertisements, uninterrupted gameplay, and a premium experience.",
            bounds
        )
    }

    private fun drawPlanCard(
        ui: ScreenUi,
        bounds: UiBounds,
        heading: String,
        offer: SubscriptionOffer?,
        basePlanId: String,
        selectedBasePlanId: String?,
        selected: Boolean,
        yearly: Boolean,
        savingsPercent: Int?,
        pulse: Float,
        pressed: Boolean,
        scale: Float
    ) {
        val radius = min(bounds.height * 0.18f, 18f * scale)
        if (selected) {
            ui.drawSolidRoundedRect(
                UiBounds(bounds.left - 2f * scale, bounds.bottom - 2f * scale,
                    bounds.width + 4f * scale, bounds.height + 4f * scale),
                Color(1f, 0.68f, 0.08f, 0.12f + pulse * 0.12f),
                radius + 3f * scale
            )
        } else if (yearly) {
            ui.drawSolidRoundedRect(
                UiBounds(bounds.left - 3f * scale, bounds.bottom - 3f * scale,
                    bounds.width + 6f * scale, bounds.height + 6f * scale),
                Color(1f, 0.72f, 0.16f, 0.09f),
                radius + 3f * scale
            )
        }
        val border = if (selected || yearly) GOLD else BLUE_BORDER
        ui.drawSolidRoundedRect(bounds, border, radius)
        val inset = 1.5f * scale
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left + inset, bounds.bottom + inset,
                bounds.width - inset * 2f, bounds.height - inset * 2f),
            if (pressed) Color.valueOf("062751") else BLUE_FACE,
            max(1f, radius - inset)
        )

        val textLeft = bounds.left + 15f * scale
        val actionWidth = min(bounds.width * 0.36f, 140f * scale)
        val textWidth = (bounds.width - actionWidth - 38f * scale).coerceAtLeast(40f)
        ui.drawText(
            heading,
            textLeft + textWidth / 2f,
            bounds.bottom + bounds.height * 0.82f,
            Color.WHITE,
            scale * 0.95f,
            textWidth,
            bounds.height * 0.24f,
            bold = true,
            leftAligned = true,
            boldOffsetPixels = 0.75f
        )
        val priceText = offer?.localizedPrice?.let {
            "$it / ${if (yearly) "year" else "month"}"
        } ?: "Plan unavailable"
        ui.drawText(
            priceText,
            textLeft + textWidth / 2f,
            bounds.bottom + bounds.height * 0.60f,
            if (offer == null) MUTED else Color.valueOf("F5F8FF"),
            scale * 0.88f,
            textWidth,
            bounds.height * 0.20f,
            bold = true,
            leftAligned = true
        )
        val planDescription = when {
            !yearly -> "Full premium access,\nno interruptions."
            savingsPercent != null -> "Save $savingsPercent% and enjoy\nad-free gaming all year."
            else -> "Ad-free gaming\nall year."
        }
        ui.drawText(
            planDescription,
            textLeft + textWidth / 2f,
            bounds.bottom + bounds.height * 0.36f,
            MUTED,
            scale * 0.72f,
            textWidth,
            bounds.height * 0.36f,
            leftAligned = true
        )

        val actionHeight = min(bounds.height * 0.42f, 42f * scale)
        val actionBounds = UiBounds(
            bounds.right - actionWidth - 12f * scale,
            bounds.bottom + (bounds.height - actionHeight) / 2f,
            actionWidth,
            actionHeight
        )
        ui.drawSolidRoundedRect(actionBounds, GOLD, actionHeight / 2f)
        ui.drawSolidRoundedRect(
            UiBounds(
                actionBounds.left + 2f * scale,
                actionBounds.bottom + 2f * scale,
                actionBounds.width - 4f * scale,
                actionBounds.height - 4f * scale
            ),
            BLUE_FACE_DARK,
            actionHeight / 2f
        )
        ui.drawText(
            if (offer == null) "Unavailable" else "Choose plan",
            actionBounds.left + actionBounds.width / 2f,
            actionBounds.bottom + actionBounds.height * 0.45f,
            if (offer == null) MUTED else GOLD,
            scale * 0.70f,
            actionBounds.width * 0.9f,
            actionBounds.height * 0.46f,
            bold = true,
            boldOffsetPixels = 0.4f
        )

        if (yearly && offer != null) {
            val badgeWidth = min(bounds.width * 0.34f, 108f * scale)
            val badgeHeight = 18f * scale
            val badge = UiBounds(
                bounds.right - badgeWidth - 8f * scale,
                bounds.top - badgeHeight * 0.55f,
                badgeWidth,
                badgeHeight
            )
            ui.drawSolidRoundedRect(badge, GOLD, badgeHeight / 2f)
            ui.drawText(
                "BEST VALUE",
                badge.left + badge.width / 2f,
                badge.bottom + badge.height * 0.24f,
                PANEL_FACE,
                scale * 0.56f,
                badge.width * 0.94f,
                badge.height * 0.65f,
                bold = true,
                boldOffsetPixels = 0.35f
            )
        }
        if (selected) {
            ui.drawSolidRoundedRect(
                UiBounds(bounds.left + 9f * scale, bounds.top - 12f * scale, 7f * scale, 7f * scale),
                GOLD,
                4f * scale
            )
        }

        ui.registerAccessibleButton(
            "$heading plan${offer?.let { ", ${it.localizedPrice}" } ?: ", unavailable"}" +
                if (selectedBasePlanId == basePlanId) ", selected" else "",
            bounds,
            enabled = offer != null
        )
    }

    private fun drawStatus(
        ui: ScreenUi,
        bounds: UiBounds,
        state: SubscriptionUiState?,
        premiumActive: Boolean,
        noOffers: Boolean,
        scale: Float
    ) {
        val operation = state?.operation ?: SubscriptionOperation.ERROR
        val message = when {
            premiumActive -> "Ad-free premium is active."
            state?.message != null -> state.message
            operation == SubscriptionOperation.LOADING -> "Loading current prices from Google Play..."
            noOffers -> "Subscription plans are temporarily unavailable."
            else -> "Choose a plan to continue."
        }
        val statusColor = when {
            premiumActive -> Color.valueOf("86E9A5")
            operation == SubscriptionOperation.ERROR -> Color.valueOf("FFB0A8")
            noOffers -> Color.valueOf("FFD974")
            else -> Color.valueOf("D1E8FF")
        }
        val background = when {
            premiumActive -> Color(0.05f, 0.3f, 0.16f, 0.55f)
            operation == SubscriptionOperation.ERROR -> Color(0.35f, 0.08f, 0.09f, 0.45f)
            else -> Color(0f, 0f, 0f, 0f)
        }
        if (background.a > 0f) {
            ui.drawSolidRoundedRect(bounds, background, bounds.height / 2f)
        }
        ui.drawText(
            wrapStatusMessage(message.orEmpty()),
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.2f,
            statusColor,
            scale * 0.66f,
            bounds.width * 0.92f,
            bounds.height * 0.74f,
            bold = operation == SubscriptionOperation.ERROR || premiumActive,
            boldOffsetPixels = 0.35f
        )
        ui.registerAccessibleText(message.orEmpty(), bounds)
    }

    private fun drawSubscribeButton(
        ui: ScreenUi,
        bounds: UiBounds,
        state: SubscriptionUiState?,
        enabled: Boolean,
        premiumActive: Boolean,
        pressed: Boolean,
        scale: Float
    ) {
        val operation = state?.operation
        val label = when {
            premiumActive -> "PREMIUM ACTIVE"
            isSubscriptionOperationBusy(operation ?: SubscriptionOperation.ERROR) ->
                when (operation) {
                    SubscriptionOperation.LOADING -> "LOADING PLANS"
                    SubscriptionOperation.RESTORING -> "RESTORING PURCHASES"
                    else -> "PROCESSING PURCHASE"
                }
            else -> "CONTINUE"
        }
        val radius = bounds.height / 2f
        val face = if (pressed) Color.valueOf("E8AC25") else GOLD
        ui.drawSolidRoundedRect(
            UiBounds(
                bounds.left - 4f * scale,
                bounds.bottom - 4f * scale,
                bounds.width + 8f * scale,
                bounds.height + 8f * scale
            ),
            Color(1f, 0.72f, 0.16f, 0.12f),
            radius + 4f * scale
        )
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left, bounds.bottom - 3f * scale, bounds.width, bounds.height),
            Color.valueOf("916019"),
            radius
        )
        ui.drawSolidRoundedRect(bounds, face, radius)
        ui.drawSolidRoundedRect(
            UiBounds(
                bounds.left + 2f * scale,
                bounds.bottom + 2f * scale,
                bounds.width - 4f * scale,
                bounds.height - 4f * scale
            ),
            Color.valueOf("FFD85C"),
            radius - 2f * scale
        )
        ui.drawTextCenteredInBounds(
            label,
            bounds,
            color = PANEL_FACE,
            fontScale = scale * 1.55f,
            maxWidth = bounds.width * 0.92f,
            maxHeight = bounds.height * 0.62f,
            bold = true
        )
        ui.registerAccessibleButton(
            if (premiumActive) "Ad-free premium active" else label,
            bounds,
            enabled
        )
    }

    private fun drawSecondaryActions(
        ui: ScreenUi,
        restoreBounds: UiBounds,
        manageBounds: UiBounds,
        canRestore: Boolean,
        canManage: Boolean,
        pressed: Set<UiBounds>,
        scale: Float
    ) {
        val restoreColor = when {
            !canRestore -> MUTED
            restoreBounds in pressed -> Color.WHITE
            else -> Color.valueOf("91B9F2")
        }
        val manageColor = when {
            !canManage -> MUTED
            manageBounds in pressed -> Color.WHITE
            else -> Color.valueOf("91B9F2")
        }
        ui.drawText(
            "Restore purchases",
            restoreBounds.left + restoreBounds.width / 2f,
            restoreBounds.bottom + restoreBounds.height * 0.34f,
            restoreColor,
            scale * 0.82f,
            restoreBounds.width * 0.9f,
            restoreBounds.height * 0.58f,
            bold = true
        )
        ui.drawText(
            "Manage subscription",
            manageBounds.left + manageBounds.width / 2f,
            manageBounds.bottom + manageBounds.height * 0.34f,
            manageColor,
            scale * 0.82f,
            manageBounds.width * 0.9f,
            manageBounds.height * 0.58f,
            bold = true
        )
        ui.registerAccessibleButton("Restore purchases", restoreBounds, canRestore)
        ui.registerAccessibleButton("Manage subscription in Google Play", manageBounds, canManage)
    }

    private fun drawFooter(ui: ScreenUi, bounds: UiBounds, scale: Float) {
        val dividerY = bounds.bottom + bounds.height * 0.1f
        val dividerWidth = bounds.width * 0.15f
        val dividerInset = bounds.width * 0.08f
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left + dividerInset, dividerY, dividerWidth, 1.2f * scale),
            Color.valueOf("155B98"),
            1f
        )
        ui.drawSolidRoundedRect(
            UiBounds(bounds.right - dividerInset - dividerWidth, dividerY, dividerWidth, 1.2f * scale),
            Color.valueOf("155B98"),
            1f
        )
        ui.drawText(
            "Auto-renews until canceled. You can manage your\nsubscription anytime in Google Play settings.",
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.47f,
            Color.valueOf("9DB8DD"),
            scale * 0.66f,
            bounds.width * 0.68f,
            bounds.height * 0.86f
        )
        ui.registerAccessibleText(
            "Auto-renews until canceled. You can manage your subscription anytime in Google Play settings.",
            bounds
        )
    }

    private fun registerAccessibility(
        ui: ScreenUi,
        layout: PremiumSubscriptionLayout,
        monthlyOffer: SubscriptionOffer?,
        yearlyOffer: SubscriptionOffer?,
        selectedBasePlanId: String?,
        canPurchase: Boolean,
        canRestore: Boolean,
        canManage: Boolean
    ) {
        val selectedName = when (selectedBasePlanId) {
            SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID -> "monthly"
            SubscriptionEntitlement.YEARLY_BASE_PLAN_ID -> "yearly"
            else -> "no"
        }
        ui.registerAccessibleText(
            "Subscription plans. $selectedName plan selected. " +
                "Monthly price ${monthlyOffer?.localizedPrice ?: "unavailable"}. " +
                "Yearly price ${yearlyOffer?.localizedPrice ?: "unavailable"}.",
            layout.panel
        )
        if (!canPurchase) {
            ui.registerAccessibleText(
                "Subscribe is unavailable until a plan is available and no billing operation is in progress.",
                layout.subscribeButton
            )
        }
        if (!canRestore || !canManage) {
            ui.registerAccessibleText("Some Google Play actions are unavailable.", layout.panel)
        }
    }

    private fun wrapStatusMessage(message: String): String {
        if (message.length <= STATUS_WRAP_LENGTH || '\n' in message) return message
        val splitAt = message.lastIndexOf(' ', STATUS_WRAP_LENGTH)
        if (splitAt <= 0) return message
        return message.substring(0, splitAt) + "\n" + message.substring(splitAt + 1)
    }

    private const val STATUS_WRAP_LENGTH = 52
}
