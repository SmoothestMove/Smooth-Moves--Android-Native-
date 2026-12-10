package com.smoothmoves.app.data.repo

import com.smoothmoves.app.domain.model.JoinCodeInfo
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRef
import kotlinx.coroutines.flow.Flow

interface MoveRepository {
    fun observeMoveRefs(uid: String): Flow<List<MoveRef>>

    fun observeMove(moveId: String): Flow<Move?>

    fun observeJoinCode(moveId: String): Flow<JoinCodeInfo?>

    fun updateMoveName(
        moveId: String,
        name: String,
        actorUid: String,
    )

    fun updateMoveDate(
        moveId: String,
        moveDate: String?,
        actorUid: String,
    )

    fun updateBudgetTotal(
        moveId: String,
        budgetTotalMinor: Long?,
        actorUid: String,
    )
}
