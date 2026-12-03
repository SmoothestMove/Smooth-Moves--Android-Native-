package com.smoothmoves.app.core

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

sealed interface MoveCountdown {
    data object Unset : MoveCountdown
    data class DaysUntil(val days: Long) : MoveCountdown
    data object MoveDay : MoveCountdown
    data class DaysSince(val days: Long) : MoveCountdown
}

object DateMath {
    private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

    fun parseDate(isoDate: String?): LocalDate? {
        if (isoDate == null || !ISO_DATE_REGEX.matches(isoDate)) return null
        return try {
            LocalDate.parse(isoDate)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun formatDate(date: LocalDate): String = date.toString()

    fun isValidIsoDate(isoDate: String?): Boolean = parseDate(isoDate) != null

    fun computeDueDate(moveDate: String, offsetDays: Int): String {
        val parsed = parseDate(moveDate)
            ?: throw IllegalArgumentException("Invalid ISO-8601 moveDate")
        return formatDate(parsed.plusDays(offsetDays.toLong()))
    }

    fun daysBetween(fromIso: String, toIso: String): Long {
        val start = parseDate(fromIso) ?: throw IllegalArgumentException("Invalid start date")
        val end = parseDate(toIso) ?: throw IllegalArgumentException("Invalid end date")
        return ChronoUnit.DAYS.between(start, end)
    }

    fun countdown(clock: Clock, moveDate: String?): MoveCountdown {
        val target = parseDate(moveDate) ?: return MoveCountdown.Unset
        val delta = ChronoUnit.DAYS.between(clock.today(), target)
        return when {
            delta > 0L -> MoveCountdown.DaysUntil(delta)
            delta == 0L -> MoveCountdown.MoveDay
            else -> MoveCountdown.DaysSince(-delta)
        }
    }
}
