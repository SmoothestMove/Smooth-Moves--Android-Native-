package com.smoothmoves.app.core

import java.time.Instant
import java.time.LocalDate

interface Clock {
    fun today(): LocalDate

    fun todayIso(): String = DateMath.formatDate(today())

    fun now(): Instant

    fun nowEpochMillis(): Long = now().toEpochMilli()
}

object SystemClock : Clock {
    override fun today(): LocalDate = LocalDate.now()

    override fun now(): Instant = Instant.now()
}
