package com.smoothmoves.app.data.firestore

import com.google.firebase.firestore.Query
import com.smoothmoves.app.data.firestore.FirestoreMappers.provenanceOnUpdate
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.repo.SnapshotMetadataSink
import com.smoothmoves.app.domain.model.JoinCodeInfo
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRef
import com.smoothmoves.app.domain.model.RosterMember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

class FirestoreMoveRepository(
    private val provider: FirestoreProvider,
    private val metadataSink: SnapshotMetadataSink,
    private val appScope: CoroutineScope,
) : MoveRepository {

    override fun observeMoveRefs(uid: String): Flow<List<MoveRef>> =
        FirestoreListenerHelpers.observeUserCollection(
            provider = provider,
            appScope = appScope,
            queryBuilder = { db ->
                db.collection("users").document(uid)
                    .collection("moveRefs")
                    .orderBy("joinedAt", Query.Direction.DESCENDING)
            },
            mapper = FirestoreMappers::toMoveRef,
        )

    override fun observeMove(moveId: String): Flow<Move?> =
        FirestoreListenerHelpers.observeMoveDocument(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "move_doc",
            docBuilder = { db -> db.collection("moves").document(moveId) },
            mapper = FirestoreMappers::toMove,
        )

    override fun observeJoinCode(moveId: String): Flow<JoinCodeInfo?> =
        FirestoreListenerHelpers.observeMoveDocument(
            provider = provider,
            metadataSink = null, // Non-owners are denied private/join; must not trigger global AccessLost
            appScope = appScope,
            moveId = moveId,
            sourceKey = "private_join",
            docBuilder = { db ->
                db.collection("moves").document(moveId)
                    .collection("private").document("join")
            },
            mapper = FirestoreMappers::toJoinCodeInfo,
        )

    override fun updateMoveName(
        moveId: String,
        name: String,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("name", name.trim())
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .update(fields)
                .reportWriteFailure("updateMoveName")
        }
    }

    override fun updateMoveDate(
        moveId: String,
        moveDate: String?,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("moveDate", moveDate)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .update(fields)
                .reportWriteFailure("updateMoveDate")
        }
    }

    override fun updateBudgetTotal(
        moveId: String,
        budgetTotalMinor: Long?,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("budgetTotalMinor", budgetTotalMinor)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .update(fields)
                .reportWriteFailure("updateBudgetTotal")
        }
    }
}

class FirestoreMemberRepository(
    private val provider: FirestoreProvider,
    private val metadataSink: SnapshotMetadataSink,
    private val appScope: CoroutineScope,
) : MemberRepository {

    override fun observeMembers(moveId: String): Flow<List<Member>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "members",
            queryBuilder = { db ->
                db.collection("moves").document(moveId)
                    .collection("members")
                    .orderBy("joinedAt", Query.Direction.ASCENDING)
            },
            mapper = FirestoreMappers::toMember,
        )

    override fun observeRoster(moveId: String): Flow<List<RosterMember>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = null, // Helpers are denied roster read; do not trigger global AccessLost
            appScope = appScope,
            moveId = moveId,
            sourceKey = "roster",
            queryBuilder = { db ->
                db.collection("moves").document(moveId)
                    .collection("roster")
            },
            mapper = FirestoreMappers::toRosterMember,
        )
}
