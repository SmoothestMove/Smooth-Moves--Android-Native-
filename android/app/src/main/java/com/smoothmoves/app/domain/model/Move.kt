package com.smoothmoves.app.domain.model

import java.time.Instant

data class Provenance(
    val createdAt: Instant?,
    val createdBy: String,
    val updatedAt: Instant?,
    val updatedBy: String,
)

data class Move(
    val id: String,
    val name: String,
    val ownerUid: String,
    val moveDate: String?,
    val currency: String,
    val budgetTotalMinor: Long?,
    val memberCount: Int,
    val templateVersion: Int,
    val schemaVersion: Int,
    val provenance: Provenance,
)

data class MoveRef(
    val moveId: String,
    val role: MoveRole,
    val joinedAt: Instant?,
)

data class JoinCodeInfo(
    val code: String,
    val expiresAt: Instant?,
    val createdAt: Instant?,
    val memberCode: String? = code,
    val memberCodeExpiresAt: Instant? = expiresAt,
    val helperCode: String = code,
    val helperCodeExpiresAt: Instant? = expiresAt,
)
