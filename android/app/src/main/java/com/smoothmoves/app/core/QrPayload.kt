package com.smoothmoves.app.core

object QrPayload {
    const val PREFIX = "SM1-"
    private val PAYLOAD_REGEX = Regex("^SM1-[0-9A-HJKMNP-TV-Z]{8}$")

    fun format(shortCode: String): String {
        require(Codes.isValidShortCode(shortCode)) {
            "Invalid canonical short code for QR payload"
        }
        return "$PREFIX$shortCode"
    }

    fun parse(raw: String?): String? {
        if (raw == null) return null
        if (!PAYLOAD_REGEX.matches(raw)) return null
        return raw.substring(PREFIX.length)
    }
}
