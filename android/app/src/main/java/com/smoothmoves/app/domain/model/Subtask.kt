package com.smoothmoves.app.domain.model

data class Subtask(
    val id: String,
    val title: String,
    val done: Boolean,
) {
    companion object {
        const val MAX_TITLE_LENGTH = 120
    }
}
