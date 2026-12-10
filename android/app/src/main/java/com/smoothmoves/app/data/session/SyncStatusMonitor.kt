package com.smoothmoves.app.data.session

import com.smoothmoves.app.data.repo.SnapshotMetadataSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SyncState {
    data object InitialLoad : SyncState
    data object Offline : SyncState
    data class Syncing(val pendingCount: Int) : SyncState
    data object UpToDate : SyncState
    data object AccessLost : SyncState
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncStatusMonitor(
    private val networkMonitor: NetworkMonitor,
    private val sessionStore: SessionStore,
    private val appScope: CoroutineScope,
) : SnapshotMetadataSink {

    private data class ActiveContext(
        val uid: String,
        val moveId: String,
    )

    private data class RuntimeFlags(
        val pendingSourcesByMove: Map<String, Set<String>> = emptyMap(),
        val accessLostMoveIds: Set<String> = emptySet(),
    )

    private val activeContext = MutableStateFlow<ActiveContext?>(null)
    private val runtimeFlags = MutableStateFlow(RuntimeFlags())

    private val hasServerSnapshotFlow = activeContext.flatMapLatest { ctx ->
        if (ctx == null) {
            flowOf(false)
        } else {
            sessionStore.observeHasServerSnapshot(ctx.uid, ctx.moveId)
        }
    }

    val syncState: StateFlow<SyncState> = combine(
        activeContext,
        networkMonitor.isOnline,
        hasServerSnapshotFlow,
        runtimeFlags,
    ) { ctx, isOnline, hasServerSnap, flags ->
        if (ctx == null) {
            if (isOnline) SyncState.UpToDate else SyncState.Offline
        } else {
            val moveId = ctx.moveId
            val pendingCount = flags.pendingSourcesByMove[moveId]?.size ?: 0
            when {
                moveId in flags.accessLostMoveIds -> SyncState.AccessLost
                !isOnline -> SyncState.Offline
                !hasServerSnap -> SyncState.InitialLoad
                pendingCount > 0 -> SyncState.Syncing(pendingCount)
                else -> SyncState.UpToDate
            }
        }
    }.stateIn(
        scope = appScope,
        started = SharingStarted.Eagerly,
        initialValue = SyncState.InitialLoad,
    )

    fun setActiveMoveContext(uid: String?, moveId: String?) {
        activeContext.value = if (!uid.isNullOrBlank() && !moveId.isNullOrBlank()) {
            ActiveContext(uid = uid, moveId = moveId)
        } else {
            null
        }
    }

    fun clearAccessLost(moveId: String) {
        runtimeFlags.update { current ->
            current.copy(
                accessLostMoveIds = current.accessLostMoveIds - moveId,
                pendingSourcesByMove = current.pendingSourcesByMove - moveId,
            )
        }
    }

    fun resetAll() {
        activeContext.value = null
        runtimeFlags.value = RuntimeFlags()
    }

    override fun onSnapshotReceived(
        moveId: String,
        sourceKey: String,
        isFromCache: Boolean,
        hasPendingWrites: Boolean,
    ) {
        val uid = activeContext.value?.takeIf { it.moveId == moveId }?.uid
        if (!isFromCache && uid != null) {
            appScope.launch {
                sessionStore.markServerSnapshotReceived(uid, moveId)
            }
        }
        runtimeFlags.update { current ->
            val existingSet = current.pendingSourcesByMove[moveId].orEmpty()
            val updatedSet = if (hasPendingWrites) {
                existingSet + sourceKey
            } else {
                existingSet - sourceKey
            }
            val updatedMap = if (updatedSet.isEmpty()) {
                current.pendingSourcesByMove - moveId
            } else {
                current.pendingSourcesByMove + (moveId to updatedSet)
            }
            current.copy(pendingSourcesByMove = updatedMap)
        }
    }

    override fun onListenerClosed(moveId: String, sourceKey: String) {
        runtimeFlags.update { current ->
            val existingSet = current.pendingSourcesByMove[moveId] ?: return@update current
            val updatedSet = existingSet - sourceKey
            val updatedMap = if (updatedSet.isEmpty()) {
                current.pendingSourcesByMove - moveId
            } else {
                current.pendingSourcesByMove + (moveId to updatedSet)
            }
            current.copy(pendingSourcesByMove = updatedMap)
        }
    }

    override fun onPermissionDenied(moveId: String) {
        runtimeFlags.update { current ->
            current.copy(accessLostMoveIds = current.accessLostMoveIds + moveId)
        }
    }
}
