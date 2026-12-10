package com.smoothmoves.app.domain.model

import java.time.Instant

data class Member(
    val uid: String,
    val role: MoveRole,
    val displayName: String,
    val joinedAt: Instant?,
    val linkedPersonId: String?,
    val initials: String = "",
)

data class RosterMember(
    val id: String,
    val name: String,
    val initials: String,
    val color: ColorKey,
    val personId: String,
    val claimedByUid: String?,
    val claimedAt: Instant?,
    val provenance: Provenance,
) {
    val isClaimed: Boolean
        get() = !claimedByUid.isNullOrBlank()
}
