package com.smoothmoves.app.ui.theme

import androidx.compose.ui.unit.dp

object SmoothMovesSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    val screenGutter = 16.dp
    val cardPadding = 16.dp
    val listRowVerticalPadding = 12.dp
    val targetGap = 8.dp
    val destructiveGap = 16.dp

    val borderWidth = 1.dp
    val swatchDarkRingWidth = 1.5.dp
    val maxContentWidth = 640.dp
    val standardIconSize = 24.dp
}

object SmoothMovesTargets {
    /** Tier 1 (10.2 mm): repeated full-hands actions (scan, advance status, Undo, task checkbox, primary form buttons). */
    val tier1 = 64.dp

    /** Tier 2 (8.9 mm): list rows, form fields, interactive chips, bottom navigation items. */
    val tier2 = 56.dp

    /** Floor (7.6 mm): secondary icon-only buttons, with >= 8 dp gap between neighbours. */
    val floor = 48.dp

    /** Avatar/swatch visual circle diameter inside >= 48 dp touch targets. */
    val avatarSize = 40.dp

    /** Read-only status badge minimum height. */
    val statusChipMinHeight = 32.dp

    /** On-screen QR code display size on Box Details. */
    val qrDisplaySize = 200.dp

    /** Framing guide square size on the Scanner screen. */
    val scannerGuideSize = 240.dp

    /** Milestone progress bar track height. */
    val progressBarHeight = 10.dp

    /** Exterior box icon/logo thumbnail size in lists and details. */
    val boxIconSize = 56.dp

    /** Box Detail header exterior icon size. */
    val boxDetailIconSize = 80.dp

    /** Contents photo preview card height on Box Detail. */
    val contentsPhotoHeight = 180.dp
}
