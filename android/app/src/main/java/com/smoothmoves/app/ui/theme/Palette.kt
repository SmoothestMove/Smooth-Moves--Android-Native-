package com.smoothmoves.app.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.smoothmoves.app.R

@Immutable
data class StatusColorPair(
    val container: Color,
    val content: Color,
    val isOutlined: Boolean = false,
)

@Immutable
data class StatusColorRamp(
    val prepared: StatusColorPair,
    val packed: StatusColorPair,
    val loaded: StatusColorPair,
    val unloaded: StatusColorPair,
    val delivered: StatusColorPair,
    val unpacked: StatusColorPair,
    val unknown: StatusColorPair,
) {
    fun orderedPipeline(): List<StatusColorPair> = listOf(
        prepared,
        packed,
        loaded,
        unloaded,
        delivered,
        unpacked,
    )
}

internal val LightStatusColors = StatusColorRamp(
    prepared = StatusColorPair(
        container = Color(0xFFEEF1F4),
        content = Color(0xFF2A312F),
        isOutlined = true,
    ),
    packed = StatusColorPair(
        container = Color(0xFFD6E2FF),
        content = Color(0xFF0A1F4D),
    ),
    loaded = StatusColorPair(
        container = Color(0xFFA9C3FF),
        content = Color(0xFF0A1F4D),
    ),
    unloaded = StatusColorPair(
        container = Color(0xFF8CAEFF),
        content = Color(0xFF05163F),
    ),
    delivered = StatusColorPair(
        container = Color(0xFF6F95F0),
        content = Color(0xFF001236),
    ),
    unpacked = StatusColorPair(
        container = Color(0xFF1B6B2F),
        content = Color(0xFFFFFFFF),
    ),
    unknown = StatusColorPair(
        container = Color(0xFFE7EBF1),
        content = Color(0xFF424B57),
        isOutlined = true,
    ),
)

internal val DarkStatusColors = StatusColorRamp(
    prepared = StatusColorPair(
        container = Color(0xFF2A312F),
        content = Color(0xFFD5DBD9),
        isOutlined = true,
    ),
    packed = StatusColorPair(
        container = Color(0xFF2B4486),
        content = Color(0xFFE4ECFF),
    ),
    loaded = StatusColorPair(
        container = Color(0xFF4767C4),
        content = Color(0xFFFFFFFF),
    ),
    unloaded = StatusColorPair(
        container = Color(0xFF6A8BE3),
        content = Color(0xFF000C29),
    ),
    delivered = StatusColorPair(
        container = Color(0xFF7C9DF0),
        content = Color(0xFF05163F),
    ),
    unpacked = StatusColorPair(
        container = Color(0xFF8FD99B),
        content = Color(0xFF0B2A12),
    ),
    unknown = StatusColorPair(
        container = Color(0xFF212A35),
        content = Color(0xFFB4BECC),
        isOutlined = true,
    ),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatusColors }

enum class PaletteSwatch(
    val fill: Color,
    val onFill: Color,
    val argbInt: Int,
    @param:StringRes val spokenNameRes: Int,
) {
    BLUE(
        fill = Color(0xFF0369A1),
        onFill = Color(0xFFFFFFFF),
        argbInt = 0xFF0369A1.toInt(),
        spokenNameRes = R.string.color_blue,
    ),
    RED(
        fill = Color(0xFFB91C1C),
        onFill = Color(0xFFFFFFFF),
        argbInt = 0xFFB91C1C.toInt(),
        spokenNameRes = R.string.color_red,
    ),
    GREEN(
        fill = Color(0xFF15803D),
        onFill = Color(0xFFFFFFFF),
        argbInt = 0xFF15803D.toInt(),
        spokenNameRes = R.string.color_green,
    ),
    PURPLE(
        fill = Color(0xFF7E22CE),
        onFill = Color(0xFFFFFFFF),
        argbInt = 0xFF7E22CE.toInt(),
        spokenNameRes = R.string.color_purple,
    ),
    ORANGE(
        fill = Color(0xFFC2410C),
        onFill = Color(0xFFFFFFFF),
        argbInt = 0xFFC2410C.toInt(),
        spokenNameRes = R.string.color_orange,
    ),
    TEAL(
        fill = Color(0xFF0F766E),
        onFill = Color(0xFFFFFFFF),
        argbInt = 0xFF0F766E.toInt(),
        spokenNameRes = R.string.color_teal,
    ),
    PINK(
        fill = Color(0xFFBE185D),
        onFill = Color(0xFFFFFFFF),
        argbInt = 0xFFBE185D.toInt(),
        spokenNameRes = R.string.color_pink,
    ),
    SLATE(
        fill = Color(0xFF475569),
        onFill = Color(0xFFFFFFFF),
        argbInt = 0xFF475569.toInt(),
        spokenNameRes = R.string.color_slate,
    ),
    ;

    companion object {
        val DEFAULT_ASSIGNMENT_ORDER: List<PaletteSwatch> = listOf(
            ORANGE,
            BLUE,
            PURPLE,
            SLATE,
            GREEN,
            RED,
            TEAL,
            PINK,
        )

        fun fromStorageKey(key: String?): PaletteSwatch =
            entries.firstOrNull { it.name == key } ?: SLATE
    }
}
