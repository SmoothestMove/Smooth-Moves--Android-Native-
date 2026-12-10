package com.smoothmoves.app.data.repo

import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceIcon
import com.smoothmoves.app.domain.model.SpaceKind
import kotlinx.coroutines.flow.Flow

data class SpaceUpdates(
    val name: String? = null,
    val kind: SpaceKind? = null,
    val color: ColorKey? = null,
    val icon: String? = null,
)

interface SpaceRepository {
    fun observeSpaces(moveId: String): Flow<List<Space>>

    fun createSpace(
        moveId: String,
        spaceId: String,
        name: String,
        kind: SpaceKind,
        color: ColorKey,
        actorUid: String,
        icon: String = SpaceIcon.OTHER_ROOM.storageKey,
    )

    fun updateSpace(
        moveId: String,
        spaceId: String,
        updates: SpaceUpdates,
        actorUid: String,
    )

    fun archiveSpace(
        moveId: String,
        spaceId: String,
        actorUid: String,
    )

    fun restoreSpace(
        moveId: String,
        spaceId: String,
        actorUid: String,
    )
}
