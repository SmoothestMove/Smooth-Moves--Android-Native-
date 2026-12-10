package com.smoothmoves.app.data.firestore

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.data.firestore.FirestoreMappers.provenanceOnCreate
import com.smoothmoves.app.data.firestore.FirestoreMappers.provenanceOnUpdate
import com.smoothmoves.app.data.repo.BoxFieldUpdates
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.NewPreparedBoxSpec
import com.smoothmoves.app.data.repo.SnapshotMetadataSink
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivityKind
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.rules.BoxStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

class FirestoreBoxRepository(
    private val provider: FirestoreProvider,
    private val metadataSink: SnapshotMetadataSink,
    private val appScope: CoroutineScope,
) : BoxRepository {

    override fun observeBoxes(moveId: String): Flow<List<Box>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "boxes",
            queryBuilder = { db ->
                db.collection("moves").document(moveId).collection("boxes")
            },
            mapper = FirestoreMappers::toBox,
        )

    override fun observeRecentActivity(moveId: String, limit: Int): Flow<List<ActivityEntry>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "activity_recent",
            queryBuilder = { db ->
                db.collection("moves").document(moveId)
                    .collection("activity")
                    .orderBy("at", Query.Direction.DESCENDING)
                    .limit(limit.toLong())
            },
            mapper = FirestoreMappers::toActivityEntry,
        )

    override fun observeBoxActivity(moveId: String, boxId: String): Flow<List<ActivityEntry>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "activity_$boxId",
            queryBuilder = { db ->
                db.collection("moves").document(moveId)
                    .collection("activity")
                    .whereEqualTo("boxId", boxId)
                    .orderBy("at", Query.Direction.DESCENDING)
            },
            mapper = FirestoreMappers::toActivityEntry,
        )

    override fun observeBoxContentsPhoto(moveId: String, boxId: String): Flow<String?> =
        FirestoreListenerHelpers.observeMoveDocument(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "box_photo_$boxId",
            docBuilder = { db ->
                db.collection("moves").document(moveId)
                    .collection("boxes").document(boxId)
                    .collection("photos").document(Box.CONTENTS_PHOTO_DOC_ID)
            },
            mapper = { doc -> doc.getString("imageBase64") },
        )

    override fun saveBoxContentsPhoto(
        moveId: String,
        boxId: String,
        imageBase64: String,
        actorUid: String,
    ) {
        if (imageBase64.isBlank()) return
        val db = provider.dbOrNull() ?: return
        val boxRef = db.collection("moves").document(moveId).collection("boxes").document(boxId)
        val photoRef = boxRef.collection("photos").document(Box.CONTENTS_PHOTO_DOC_ID)

        val photoDoc = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("imageBase64", imageBase64)
        }
        val boxFields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("hasContentsPhoto", true)
        }

        val batch = db.batch()
        batch.set(photoRef, photoDoc)
        batch.update(boxRef, boxFields)
        with(provider) {
            batch.commit().reportWriteFailure("saveBoxContentsPhoto")
        }
    }

    override fun deleteBoxContentsPhoto(
        moveId: String,
        boxId: String,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val boxRef = db.collection("moves").document(moveId).collection("boxes").document(boxId)
        val photoRef = boxRef.collection("photos").document(Box.CONTENTS_PHOTO_DOC_ID)

        val boxFields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("hasContentsPhoto", false)
        }

        val batch = db.batch()
        batch.delete(photoRef)
        batch.update(boxRef, boxFields)
        with(provider) {
            batch.commit().reportWriteFailure("deleteBoxContentsPhoto")
        }
    }

    override fun createBox(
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
    ) {
        val db = provider.dbOrNull() ?: return
        val moveRef = db.collection("moves").document(moveId)
        val formattedCode = Codes.formatShortCode(shortCode)
        val trimmedName = name.trim()
        val label = if (trimmedName.isNotEmpty()) "$trimmedName ($formattedCode)" else formattedCode

        val boxData = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("shortCode", shortCode)
            put("name", trimmedName)
            put("items", emptyList<String>())
            put("notes", "")
            put("status", status.toStorage())
            put("personId", personId)
            put("destinationSpaceId", destinationSpaceId)
            put("printedAt", null)
        }
        val activityData = buildActivityMap(
            boxId = boxId,
            boxLabel = label,
            fromStatus = null,
            toStatus = status,
            source = source,
            actorUid = actorUid,
        )

        val batch = db.batch()
        batch.set(moveRef.collection("boxes").document(boxId), boxData)
        batch.set(moveRef.collection("activity").document(activityEntryId), activityData)
        with(provider) {
            batch.commit().reportWriteFailure("createBox")
        }
    }

    override fun createPreparedBoxesBatch(
        moveId: String,
        specs: List<NewPreparedBoxSpec>,
        actorUid: String,
    ) {
        if (specs.isEmpty()) return
        val db = provider.dbOrNull() ?: return
        val moveRef = db.collection("moves").document(moveId)

        specs.chunked(MAX_BOX_CREATES_PER_BATCH).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { spec ->
                val boxData = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
                    put("shortCode", spec.shortCode)
                    put("name", "")
                    put("items", emptyList<String>())
                    put("notes", "")
                    put("status", BoxStatus.PREPARED.toStorage())
                    put("personId", spec.personId)
                    put("destinationSpaceId", spec.destinationSpaceId)
                    put("printedAt", null)
                }
                val activityData = buildActivityMap(
                    boxId = spec.boxId,
                    boxLabel = Codes.formatShortCode(spec.shortCode),
                    fromStatus = null,
                    toStatus = BoxStatus.PREPARED,
                    source = ActivitySource.TAP,
                    actorUid = actorUid,
                )
                batch.set(moveRef.collection("boxes").document(spec.boxId), boxData)
                batch.set(moveRef.collection("activity").document(spec.activityEntryId), activityData)
            }
            with(provider) {
                batch.commit().reportWriteFailure("createPreparedBoxesBatch")
            }
        }
    }

    override fun updateBox(
        moveId: String,
        boxId: String,
        updates: BoxFieldUpdates,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            updates.name?.let { put("name", it.trim()) }
            updates.items?.let { put("items", it) }
            updates.notes?.let { put("notes", it) }
            if (updates.updatePersonId) put("personId", updates.personId)
            if (updates.updateDestinationSpaceId) put("destinationSpaceId", updates.destinationSpaceId)
            updates.stagingLocation?.let { put("stagingLocation", it.trim().take(Box.MAX_LOCATION_LENGTH)) }
            updates.destinationLocation?.let { put("destinationLocation", it.trim().take(Box.MAX_LOCATION_LENGTH)) }
            if (updates.updateBoxIcon) put("boxIconBase64", updates.boxIconBase64)
            updates.hasContentsPhoto?.let { put("hasContentsPhoto", it) }
            updates.shortCodeReplacement?.let { put("shortCode", it) }
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("boxes").document(boxId)
                .update(fields)
                .reportWriteFailure("updateBox")
        }
    }

    override fun changeBoxStatus(
        moveId: String,
        boxId: String,
        activityEntryId: String,
        boxLabel: String,
        fromStatus: BoxStatus,
        toStatus: BoxStatus,
        source: ActivitySource,
        optionalNewName: String?,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val moveRef = db.collection("moves").document(moveId)
        val boxFields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("status", toStatus.toStorage())
            if (!optionalNewName.isNullOrBlank()) {
                put("name", optionalNewName.trim())
            }
        }
        val activityData = buildActivityMap(
            boxId = boxId,
            boxLabel = boxLabel,
            fromStatus = fromStatus.takeIf { it.isStorable },
            toStatus = toStatus,
            source = source,
            actorUid = actorUid,
        )

        val batch = db.batch()
        batch.update(moveRef.collection("boxes").document(boxId), boxFields)
        batch.set(moveRef.collection("activity").document(activityEntryId), activityData)
        with(provider) {
            batch.commit().reportWriteFailure("changeBoxStatus")
        }
    }

    override fun repairBoxStatus(
        moveId: String,
        boxId: String,
        repairedStatus: BoxStatus,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val batch = db.batch()
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("status", repairedStatus.toStorage())
        }
        batch.update(
            db.collection("moves").document(moveId).collection("boxes").document(boxId),
            fields,
        )
        with(provider) {
            batch.commit().reportWriteFailure("repairBoxStatus")
        }
    }

    override fun recordMoveDateChangedActivity(
        moveId: String,
        activityEntryId: String,
        previousMoveDate: String?,
        newMoveDate: String?,
        actorUid: String,
    ) {
        if (previousMoveDate == newMoveDate) return
        val db = provider.dbOrNull() ?: return
        val data = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("kind", ActivityKind.MOVE_DATE_CHANGED.toStorage())
            put("previousMoveDate", previousMoveDate)
            put("newMoveDate", newMoveDate)
            put("at", FieldValue.serverTimestamp())
            put("by", actorUid)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("activity").document(activityEntryId)
                .set(data)
                .reportWriteFailure("recordMoveDateChangedActivity")
        }
    }

    override fun markBoxesPrintedBatch(
        moveId: String,
        boxIds: List<String>,
        actorUid: String,
    ) {
        if (boxIds.isEmpty()) return
        val db = provider.dbOrNull() ?: return
        val boxesCol = db.collection("moves").document(moveId).collection("boxes")
        boxIds.chunked(FIRESTORE_BATCH_LIMIT).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { boxId ->
                val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
                    put("printedAt", FieldValue.serverTimestamp())
                }
                batch.update(boxesCol.document(boxId), fields)
            }
            with(provider) {
                batch.commit().reportWriteFailure("markBoxesPrintedBatch")
            }
        }
    }

    override fun deleteBox(moveId: String, boxId: String) {
        val db = provider.dbOrNull() ?: return
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("boxes").document(boxId)
                .delete()
                .reportWriteFailure("deleteBox")
        }
    }

    override fun recreateBox(moveId: String, box: Box, actorUid: String) {
        val db = provider.dbOrNull() ?: return
        val doc = boxToCreateMap(box, actorUid)
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("boxes").document(box.id)
                .set(doc)
                .reportWriteFailure("recreateBox")
        }
    }

    override fun deleteBoxesBatch(moveId: String, boxIds: List<String>) {
        if (boxIds.isEmpty()) return
        val db = provider.dbOrNull() ?: return
        val boxesCol = db.collection("moves").document(moveId).collection("boxes")
        boxIds.chunked(FIRESTORE_BATCH_LIMIT).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { id -> batch.delete(boxesCol.document(id)) }
            with(provider) {
                batch.commit().reportWriteFailure("deleteBoxesBatch")
            }
        }
    }

    override fun recreateBoxesBatch(moveId: String, boxes: List<Box>, actorUid: String) {
        if (boxes.isEmpty()) return
        val db = provider.dbOrNull() ?: return
        val boxesCol = db.collection("moves").document(moveId).collection("boxes")
        boxes.chunked(FIRESTORE_BATCH_LIMIT).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { box -> batch.set(boxesCol.document(box.id), boxToCreateMap(box, actorUid)) }
            with(provider) {
                batch.commit().reportWriteFailure("recreateBoxesBatch")
            }
        }
    }

    private fun boxToCreateMap(box: Box, actorUid: String): Map<String, Any?> =
        HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("shortCode", box.shortCode)
            put("name", box.name)
            put("items", box.items)
            put("notes", box.notes)
            put(
                "status",
                if (box.status.isStorable) box.status.toStorage() else BoxStatus.PREPARED.toStorage(),
            )
            put("personId", box.personId)
            put("destinationSpaceId", box.destinationSpaceId)
            if (box.stagingLocation.isNotEmpty()) put("stagingLocation", box.stagingLocation)
            if (box.destinationLocation.isNotEmpty()) put("destinationLocation", box.destinationLocation)
            if (!box.boxIconBase64.isNullOrEmpty()) put("boxIconBase64", box.boxIconBase64)
            if (box.hasContentsPhoto) put("hasContentsPhoto", true)
            put("printedAt", box.printedAt?.let { Timestamp(it.epochSecond, it.nano) })
        }

    private fun buildActivityMap(
        boxId: String,
        boxLabel: String,
        fromStatus: BoxStatus?,
        toStatus: BoxStatus,
        source: ActivitySource,
        actorUid: String,
    ): Map<String, Any?> = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
        put("kind", ActivityKind.BOX_STATUS.toStorage())
        put("boxId", boxId)
        put("boxLabel", boxLabel)
        put("fromStatus", fromStatus?.toStorage())
        put("toStatus", toStatus.toStorage())
        put("source", source.toStorage())
        put("at", FieldValue.serverTimestamp())
        put("by", actorUid)
    }

    companion object {
        private const val FIRESTORE_BATCH_LIMIT = 500
        private const val MAX_BOX_CREATES_PER_BATCH = 200 // 200 * 2 = 400 ops <= 500
    }
}
