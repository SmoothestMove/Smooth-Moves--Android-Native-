package com.smoothmoves.app.data.firestore

import android.util.Log
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.smoothmoves.app.BuildConfig
import com.smoothmoves.app.data.repo.SnapshotMetadataSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.shareIn

internal object FirestoreListenerHelpers {
    private const val TAG = "SmoothMovesFirestore"
    private const val STOP_TIMEOUT_MS = 5_000L

    fun <T> observeMoveCollection(
        provider: FirestoreProvider,
        metadataSink: SnapshotMetadataSink?,
        appScope: CoroutineScope,
        moveId: String,
        sourceKey: String,
        queryBuilder: (com.google.firebase.firestore.FirebaseFirestore) -> Query,
        mapper: (DocumentSnapshot) -> T?,
    ): Flow<List<T>> {
        val db = provider.dbOrNull() ?: return emptyFlow()
        return callbackFlow {
            val registration = provider.trackListener(
                queryBuilder(db).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        if (metadataSink != null) {
                            handleListenerError(error, moveId, metadataSink)
                        }
                        trySend(emptyList())
                        close()
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        metadataSink?.onSnapshotReceived(
                            moveId = moveId,
                            sourceKey = sourceKey,
                            isFromCache = snapshot.metadata.isFromCache,
                            hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                        )
                        val mapped = snapshot.documents.mapNotNull { doc ->
                            runCatching { mapper(doc) }
                                .onFailure { logSkippedDocId(doc.id) }
                                .getOrNull()
                        }
                        trySend(mapped)
                    }
                },
            )
            awaitClose {
                registration.remove()
                metadataSink?.onListenerClosed(moveId, sourceKey)
            }
        }.shareIn(
            scope = appScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            replay = 1,
        )
    }

    fun <T> observeMoveDocument(
        provider: FirestoreProvider,
        metadataSink: SnapshotMetadataSink?,
        appScope: CoroutineScope,
        moveId: String,
        sourceKey: String,
        docBuilder: (com.google.firebase.firestore.FirebaseFirestore) -> DocumentReference,
        mapper: (DocumentSnapshot) -> T?,
    ): Flow<T?> {
        val db = provider.dbOrNull() ?: return emptyFlow()
        return callbackFlow {
            val registration = provider.trackListener(
                docBuilder(db).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        if (metadataSink != null) {
                            handleListenerError(error, moveId, metadataSink)
                        }
                        trySend(null)
                        close()
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        metadataSink?.onSnapshotReceived(
                            moveId = moveId,
                            sourceKey = sourceKey,
                            isFromCache = snapshot.metadata.isFromCache,
                            hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                        )
                        val value = if (snapshot.exists()) {
                            runCatching { mapper(snapshot) }
                                .onFailure { logSkippedDocId(snapshot.id) }
                                .getOrNull()
                        } else {
                            null
                        }
                        trySend(value)
                    }
                },
            )
            awaitClose {
                registration.remove()
                metadataSink?.onListenerClosed(moveId, sourceKey)
            }
        }.shareIn(
            scope = appScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            replay = 1,
        )
    }

    fun <T> observeUserCollection(
        provider: FirestoreProvider,
        appScope: CoroutineScope,
        queryBuilder: (com.google.firebase.firestore.FirebaseFirestore) -> Query,
        mapper: (DocumentSnapshot) -> T?,
    ): Flow<List<T>> {
        val db = provider.dbOrNull() ?: return emptyFlow()
        return callbackFlow {
            val registration = provider.trackListener(
                queryBuilder(db).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) {
                        trySend(emptyList())
                        close()
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val mapped = snapshot.documents.mapNotNull { doc ->
                            runCatching { mapper(doc) }
                                .onFailure { logSkippedDocId(doc.id) }
                                .getOrNull()
                        }
                        trySend(mapped)
                    }
                },
            )
            awaitClose { registration.remove() }
        }.shareIn(
            scope = appScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            replay = 1,
        )
    }

    private fun handleListenerError(
        error: FirebaseFirestoreException,
        moveId: String,
        metadataSink: SnapshotMetadataSink,
    ) {
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            metadataSink.onPermissionDenied(moveId)
        }
    }

    private fun logSkippedDocId(docId: String) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Skipped invalid doc id=$docId")
        }
    }
}
