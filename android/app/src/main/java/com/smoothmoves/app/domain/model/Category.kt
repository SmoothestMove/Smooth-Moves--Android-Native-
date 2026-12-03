package com.smoothmoves.app.domain.model

data class Category(
    val id: String,
    val name: String,
    val plannedMinor: Long,
    val color: ColorKey,
    val icon: String,
    val systemKey: String?,
    val provenance: Provenance,
) {
    companion object {
        const val MAX_NAME_LENGTH = 60
    }
}
