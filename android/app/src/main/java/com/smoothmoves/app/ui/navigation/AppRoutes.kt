package com.smoothmoves.app.ui.navigation

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.smoothmoves.app.R
import com.smoothmoves.app.ui.theme.SmoothMovesIcons

object AppRoutes {
    const val AUTH = "auth"
    const val MOVES = "moves"

    const val HOME = "home"
    const val BOXES = "boxes"
    const val SCAN = "scan"
    const val PLAN = "plan"
    const val BUDGET = "budget"

    const val BOX_ID_ARG = "boxId"
    const val BOX_DETAIL = "box/{$BOX_ID_ARG}"
    const val PEOPLE = "people"
    const val LABELS = "labels"
    const val MOVE_SETTINGS = "move/settings"
    const val MOVE_MEMBERS = "move/members"
    const val ACCOUNT = "account"

    fun boxDetail(boxId: String): String = "box/${Uri.encode(boxId)}"
}

enum class TopLevelDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
    @param:StringRes val titleRes: Int,
) {
    HOME(
        route = AppRoutes.HOME,
        labelRes = R.string.nav_home,
        iconRes = SmoothMovesIcons.Home,
        titleRes = R.string.title_home,
    ),
    BOXES(
        route = AppRoutes.BOXES,
        labelRes = R.string.nav_boxes,
        iconRes = SmoothMovesIcons.Box,
        titleRes = R.string.title_boxes,
    ),
    SCAN(
        route = AppRoutes.SCAN,
        labelRes = R.string.nav_scan,
        iconRes = SmoothMovesIcons.QrScanner,
        titleRes = R.string.title_scan,
    ),
    PLAN(
        route = AppRoutes.PLAN,
        labelRes = R.string.nav_plan,
        iconRes = SmoothMovesIcons.Checklist,
        titleRes = R.string.title_plan,
    ),
    BUDGET(
        route = AppRoutes.BUDGET,
        labelRes = R.string.nav_budget,
        iconRes = SmoothMovesIcons.Wallet,
        titleRes = R.string.title_budget,
    ),
    ;

    companion object {
        fun fromRoute(route: String?): TopLevelDestination? =
            entries.firstOrNull { it.route == route }
    }
}
