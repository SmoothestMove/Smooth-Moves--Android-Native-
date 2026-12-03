package com.smoothmoves.app.domain.model

data class Expense(
    val id: String,
    val categoryId: String,
    val amountMinor: Long,
    val date: String,
    val merchant: String,
    val note: String,
    val provenance: Provenance,
) {
    companion object {
        const val MAX_MERCHANT_LENGTH = 80
        const val MAX_NOTE_LENGTH = 500
    }
}
