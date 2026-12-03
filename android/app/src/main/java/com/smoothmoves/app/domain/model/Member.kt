package com.smoothmoves.app.domain.model

import java.time.Instant

data class Member(
    val uid: String,
    val role: MoveRole,
    val displayName: String,
    val joinedAt: Instant?,
    val linkedPersonId: String?,
)
