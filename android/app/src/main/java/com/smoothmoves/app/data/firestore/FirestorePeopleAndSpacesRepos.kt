package com.smoothmoves.app.data.firestore

import com.google.firebase.firestore.FieldValue
import com.smoothmoves.app.data.firestore.FirestoreMappers.provenanceOnCreate
import com.smoothmoves.app.data.firestore.FirestoreMappers.provenanceOnUpdate
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.PersonUpdates
import com.smoothmoves.app.data.repo.SnapshotMetadataSink
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.data.repo.SpaceUpdates
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PersonRoleKind
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceIcon
import com.smoothmoves.app.domain.model.SpaceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

class FirestorePersonRepository(
    private val provider: FirestoreProvider,
    private val metadataSink: SnapshotMetadataSink,
    private val appScope: CoroutineScope,
) : PersonRepository {

    override fun observePeople(moveId: String): Flow<List<Person>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "people",
            queryBuilder = { db ->
                db.collection("moves").document(moveId).collection("people")
            },
            mapper = FirestoreMappers::toPerson,
        )

    override fun createPerson(
        moveId: String,
        personId: String,
        name: String,
        initials: String,
        color: ColorKey,
        linkedUid: String?,
        actorUid: String,
        roleKind: PersonRoleKind,
    ) {
        val db = provider.dbOrNull() ?: return
        val storableRole = if (roleKind.isStorable) roleKind else PersonRoleKind.HELPER
        val doc = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("name", name.trim())
            put("initials", initials.trim())
            put("color", color.toStorage())
            put("roleKind", storableRole.toStorage())
            put("linkedUid", linkedUid)
            put("archivedAt", null)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("people").document(personId)
                .set(doc)
                .reportWriteFailure("createPerson")
        }
    }

    override fun updatePerson(
        moveId: String,
        personId: String,
        updates: PersonUpdates,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            updates.name?.let { put("name", it.trim()) }
            updates.initials?.let { put("initials", it.trim()) }
            updates.color?.let { put("color", it.toStorage()) }
            updates.roleKind?.takeIf { it.isStorable }?.let { put("roleKind", it.toStorage()) }
            if (updates.updateLinkedUid) {
                put("linkedUid", updates.linkedUid)
            }
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("people").document(personId)
                .update(fields)
                .reportWriteFailure("updatePerson")
        }
    }

    override fun archivePerson(
        moveId: String,
        personId: String,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("archivedAt", FieldValue.serverTimestamp())
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("people").document(personId)
                .update(fields)
                .reportWriteFailure("archivePerson")
        }
    }

    override fun restorePerson(
        moveId: String,
        personId: String,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("archivedAt", null)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("people").document(personId)
                .update(fields)
                .reportWriteFailure("restorePerson")
        }
    }
}

class FirestoreSpaceRepository(
    private val provider: FirestoreProvider,
    private val metadataSink: SnapshotMetadataSink,
    private val appScope: CoroutineScope,
) : SpaceRepository {

    override fun observeSpaces(moveId: String): Flow<List<Space>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "spaces",
            queryBuilder = { db ->
                db.collection("moves").document(moveId).collection("spaces")
            },
            mapper = FirestoreMappers::toSpace,
        )

    override fun createSpace(
        moveId: String,
        spaceId: String,
        name: String,
        kind: SpaceKind,
        color: ColorKey,
        actorUid: String,
        icon: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val validIcon = SpaceIcon.fromStorage(icon).storageKey
        val doc = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("name", name.trim())
            put("kind", kind.toStorage())
            put("color", color.toStorage())
            put("icon", validIcon)
            put("archivedAt", null)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("spaces").document(spaceId)
                .set(doc)
                .reportWriteFailure("createSpace")
        }
    }

    override fun updateSpace(
        moveId: String,
        spaceId: String,
        updates: SpaceUpdates,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            updates.name?.let { put("name", it.trim()) }
            updates.kind?.let { put("kind", it.toStorage()) }
            updates.color?.let { put("color", it.toStorage()) }
            updates.icon?.let { put("icon", SpaceIcon.fromStorage(it).storageKey) }
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("spaces").document(spaceId)
                .update(fields)
                .reportWriteFailure("updateSpace")
        }
    }

    override fun archiveSpace(
        moveId: String,
        spaceId: String,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("archivedAt", FieldValue.serverTimestamp())
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("spaces").document(spaceId)
                .update(fields)
                .reportWriteFailure("archiveSpace")
        }
    }

    override fun restoreSpace(
        moveId: String,
        spaceId: String,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("archivedAt", null)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("spaces").document(spaceId)
                .update(fields)
                .reportWriteFailure("restoreSpace")
        }
    }
}
