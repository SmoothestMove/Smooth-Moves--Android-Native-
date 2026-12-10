package com.smoothmoves.app.data.repo

import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.rules.BoxStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

data class BoxFieldUpdates(
    val name: String? = null,
    val items: List<String>? = null,
    val notes: String? = null,
    val personId: String? = null,
    val updatePersonId: Boolean = false,
    val destinationSpaceId: String? = null,
    val updateDestinationSpaceId: Boolean = false,
    val stagingLocation: String? = null,
    val destinationLocation: String? = null,
    val boxIconBase64: String? = null,
    val updateBoxIcon: Boolean = false,
    val hasContentsPhoto: Boolean? = null,
    val shortCodeReplacement: String? = null,
)

data class NewPreparedBoxSpec(
    val boxId: String,
    val activityEntryId: String,
    val shortCode: String,
    val personId: String?,
    val destinationSpaceId: String?,
)

interface BoxRepository {
    fun observeBoxes(moveId: String): Flow<List<Box>>

    fun observeRecentActivity(moveId: String, limit: Int = 50): Flow<List<ActivityEntry>>

    fun observeBoxActivity(moveId: String, boxId: String): Flow<List<ActivityEntry>>

    fun observeBoxContentsPhoto(moveId: String, boxId: String): Flow<String?> = flowOf(null)

    fun saveBoxContentsPhoto(
        moveId: String,
        boxId: String,
        imageBase64: String,
        actorUid: String,
    ) = Unit

    fun deleteBoxContentsPhoto(
        moveId: String,
        boxId: String,
        actorUid: String,
    ) = Unit

    fun createBox(
        moveId: String,
        boxId: String,
        activityEntryId: String,
        shortCode: String,
        name: String,
        status: BoxStatus,
        personId: String?,
        destinationSpaceId: String?,
        source: ActivitySource,
        actorUid: String,
    )

    fun createPreparedBoxesBatch(
        moveId: String,
        specs: List<NewPreparedBoxSpec>,
        actorUid: String,
    )

    fun updateBox(
        moveId: String,
        boxId: String,
        updates: BoxFieldUpdates,
        actorUid: String,
    )

    fun changeBoxStatus(
        moveId: String,
        boxId: String,
        activityEntryId: String,
        boxLabel: String,
        fromStatus: BoxStatus,
        toStatus: BoxStatus,
        source: ActivitySource,
        optionalNewName: String? = null,
        actorUid: String,
    )

    fun recordMoveDateChangedActivity(
        moveId: String,
        activityEntryId: String,
        previousMoveDate: String?,
        newMoveDate: String?,
        actorUid: String,
    ) = Unit

    fun repairBoxStatus(
        moveId: String,
        boxId: String,
        repairedStatus: BoxStatus,
        actorUid: String,
    )

    fun markBoxesPrintedBatch(
        moveId: String,
        boxIds: List<String>,
        actorUid: String,
    )

    fun deleteBox(
        moveId: String,
        boxId: String,
    )

    fun recreateBox(
        moveId: String,
        box: Box,
        actorUid: String,
    )

    fun deleteBoxesBatch(
        moveId: String,
        boxIds: List<String>,
    )

    fun recreateBoxesBatch(
        moveId: String,
        boxes: List<Box>,
        actorUid: String,
    )
}
