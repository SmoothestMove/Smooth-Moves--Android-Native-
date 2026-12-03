package com.smoothmoves.app.domain.model

import com.smoothmoves.app.domain.rules.BoxStatus
import java.time.Instant

data class ActivityEntry(
    val id: String,
    val boxId: String,
    val boxLabel: String,
    val fromStatus: BoxStatus?,
    val toStatus: BoxStatus,
    val source: ActivitySource,
    val at: Instant?,
    val by: String,
    val provenance: Provenance,
)
