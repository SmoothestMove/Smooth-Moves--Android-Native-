package com.smoothmoves.app.testutil

import com.smoothmoves.app.core.Clock
import java.time.Instant
import java.time.LocalDate

class FakeClock(
    var currentDate: LocalDate = LocalDate.of(2027, 3, 10),
    var currentInstant: Instant = Instant.parse("2027-03-10T12:00:00Z"),
) : Clock {
    override fun today(): LocalDate = currentDate

    override fun now(): Instant = currentInstant

    fun advanceMillis(millis: Long) {
        currentInstant = currentInstant.plusMillis(millis)
    }

    fun advanceDays(days: Long) {
        currentDate = currentDate.plusDays(days)
    }
}
