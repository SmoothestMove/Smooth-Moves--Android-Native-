package com.smoothmoves.app.core

class ScanDebouncer(
    private val clock: Clock,
    private val cooldownMillis: Long = DEFAULT_COOLDOWN_MILLIS,
) {
    private var lastPayload: String? = null
    private var lastAcceptedAtMillis: Long = 0L
    private var hasPrevious: Boolean = false

    fun shouldAccept(payload: String): Boolean {
        val now = clock.nowEpochMillis()
        if (hasPrevious && payload == lastPayload && now - lastAcceptedAtMillis < cooldownMillis) {
            return false
        }
        lastPayload = payload
        lastAcceptedAtMillis = now
        hasPrevious = true
        return true
    }

    fun reset() {
        lastPayload = null
        lastAcceptedAtMillis = 0L
        hasPrevious = false
    }

    companion object {
        const val DEFAULT_COOLDOWN_MILLIS = 1_500L
    }
}
