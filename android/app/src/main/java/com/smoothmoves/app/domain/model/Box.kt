package com.smoothmoves.app.domain.model

import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.QrPayload
import com.smoothmoves.app.domain.rules.BoxStatus
import java.time.Instant

data class Box(
    val id: String,
    val shortCode: String,
    val name: String,
    val items: List<String>,
    val notes: String,
    val status: BoxStatus,
    val personId: String?,
    val destinationSpaceId: String?,
    val printedAt: Instant?,
    val provenance: Provenance,
    val stagingLocation: String = "",
    val destinationLocation: String = "",
    val boxIconBase64: String? = null,
    val hasContentsPhoto: Boolean = false,
) {
    val formattedShortCode: String
        get() = Codes.formatShortCode(shortCode)

    val qrPayload: String
        get() = QrPayload.format(shortCode)

    val activityLabel: String
        get() = if (name.isNotBlank()) {
            "${name.trim()} ($formattedShortCode)"
        } else {
            formattedShortCode
        }

    companion object {
        const val MAX_NAME_LENGTH = 80
        const val MAX_ITEMS_COUNT = 100
        const val MAX_ITEM_LENGTH = 120
        const val MAX_NOTES_LENGTH = 500
        const val MAX_LOCATION_LENGTH = 80
        const val MAX_ICON_BASE64_LENGTH = 40_000
        const val MAX_CONTENTS_PHOTO_BASE64_LENGTH = 350_000
        const val CONTENTS_PHOTO_DOC_ID = "contents"
    }
}
