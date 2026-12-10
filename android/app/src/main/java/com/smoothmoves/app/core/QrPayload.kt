package com.smoothmoves.app.core

object QrPayload {
    const val PREFIX = "SM1-"
    private val PAYLOAD_REGEX = Regex("^SM1-[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$")

    fun format(shortCode: String): String {
        val canonical = Codes.normaliseBoxCode(shortCode)
        require(canonical != null && Codes.isValidShortCode(canonical)) {
            "Invalid canonical short code for QR payload: $shortCode"
        }
        return "$PREFIX$canonical"
    }

    fun parse(raw: String?): String? {
        if (raw == null) return null
        if (!PAYLOAD_REGEX.matches(raw)) return null
        return raw.substring(PREFIX.length)
    }
}
