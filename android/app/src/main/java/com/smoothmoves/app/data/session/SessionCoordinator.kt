package com.smoothmoves.app.data.session

import com.smoothmoves.app.data.firestore.CacheCleaner
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRef
import com.smoothmoves.app.domain.model.MoveRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

data class MoveSummaryItem(
    val moveId: String,
    val name: String?,
    val role: MoveRole,
    val moveDate: String?,
)

sealed interface AppSession {
    data object Restoring : AppSession
    data object SignedOut : AppSession
    data class ChoosingMove(
        val user: AuthUser,
        val moves: List<MoveSummaryItem>,
    ) : AppSession

    data class InMove(
        val user: AuthUser,
        val activeMoveId: String,
        val role: MoveRole,
        val activeMove: Move?,
        val moves: List<MoveSummaryItem>,
    ) : AppSession
}

@OptIn(ExperimentalCoroutinesApi::class)
class SessionCoordinator(
    private val authRepository: AuthRepository,
    private val sessionStore: SessionStore,
    private val moveRepository: MoveRepository,
    private val syncStatusMonitor: SyncStatusMonitor,
    private val cacheCleaner: CacheCleaner,
    appScope: CoroutineScope,
) {

    private val signupJoinHoldActive = MutableStateFlow(false)

    val session: StateFlow<AppSession> = combine(
        authRepository.authState,
        signupJoinHoldActive,
    ) { authState, holdForSignupJoin ->
        authState to holdForSignupJoin
    }
        .flatMapLatest { (authState, holdForSignupJoin) ->
            when {
                holdForSignupJoin -> {
                    syncStatusMonitor.setActiveMoveContext(null, null)
                    flowOf(AppSession.SignedOut)
                }
                authState is AuthState.Initializing -> flowOf(AppSession.Restoring)
                authState is AuthState.SignedOut -> {
                    syncStatusMonitor.setActiveMoveContext(null, null)
                    flowOf(AppSession.SignedOut)
                }
                authState is AuthState.SignedIn -> buildSignedInSessionFlow(authState.user)
                else -> flowOf(AppSession.SignedOut)
            }
        }
        .stateIn(
            scope = appScope,
            started = SharingStarted.Eagerly,
            initialValue = AppSession.Restoring,
        )

    fun setSignupJoinHold(active: Boolean) {
        signupJoinHoldActive.value = active
    }

    private fun buildSignedInSessionFlow(user: AuthUser): Flow<AppSession> {
        val activeMoveIdFlow = sessionStore.observeActiveMoveId(user.uid)
        val moveSummariesFlow = moveRepository.observeMoveRefs(user.uid)
            .flatMapLatest { refs -> observeSummariesForRefs(refs) }
            .onStart { emit(emptyList()) }

        return combine(
            activeMoveIdFlow,
            moveSummariesFlow,
        ) { activeMoveId, summaries ->
            activeMoveId to summaries
        }.flatMapLatest { (activeMoveId, summaries) ->
            if (activeMoveId.isNullOrBlank()) {
                syncStatusMonitor.setActiveMoveContext(user.uid, null)
                flowOf(
                    AppSession.ChoosingMove(
                        user = user,
                        moves = summaries,
                    ),
                )
            } else {
                syncStatusMonitor.setActiveMoveContext(user.uid, activeMoveId)
                val refRole = summaries.firstOrNull { it.moveId == activeMoveId }?.role
                moveRepository.observeMove(activeMoveId)
                    .onStart { emit(null) }
                    .map { moveDoc ->
                        val resolvedRole = when {
                            refRole != null && refRole.isStorable -> refRole
                            moveDoc?.ownerUid == user.uid -> MoveRole.OWNER
                            else -> MoveRole.MEMBER
                        }
                        AppSession.InMove(
                            user = user,
                            activeMoveId = activeMoveId,
                            role = resolvedRole,
                            activeMove = moveDoc,
                            moves = summaries,
                        )
                    }
            }
        }.onEach { current ->
            if (current !is AppSession.InMove) {
                cacheCleaner.stopAllListeners()
            }
        }
    }

    private fun observeSummariesForRefs(refs: List<MoveRef>): Flow<List<MoveSummaryItem>> {
        if (refs.isEmpty()) return flowOf(emptyList())
        val perMoveFlows = refs.map { ref ->
            moveRepository.observeMove(ref.moveId)
                .onStart { emit(null) }
                .map { move ->
                    MoveSummaryItem(
                        moveId = ref.moveId,
                        name = move?.name,
                        role = ref.role,
                        moveDate = move?.moveDate,
                    )
                }
        }
        return combine(perMoveFlows) { it.toList() }
    }

    suspend fun selectMove(moveId: String) {
        val currentUser = currentSignedInUser()
        if (currentUser == null) {
            signupJoinHoldActive.value = false
            return
        }
        syncStatusMonitor.clearAccessLost(moveId)
        sessionStore.setActiveMoveId(currentUser.uid, moveId)
        signupJoinHoldActive.value = false
    }

    suspend fun openMoveSwitcher() {
        val currentUser = currentSignedInUser() ?: return
        cacheCleaner.stopAllListeners()
        syncStatusMonitor.setActiveMoveContext(currentUser.uid, null)
        sessionStore.setActiveMoveId(currentUser.uid, null)
    }

    suspend fun handleMoveLeftOrDeleted(moveId: String) {
        val currentUser = currentSignedInUser()
        cacheCleaner.stopAllListeners()
        syncStatusMonitor.clearAccessLost(moveId)
        syncStatusMonitor.setActiveMoveContext(currentUser?.uid, null)
        if (currentUser != null) {
            sessionStore.clearMoveState(currentUser.uid, moveId)
        }
        cacheCleaner.terminateAndClearCache()
    }

    suspend fun acknowledgeAccessLost(moveId: String) {
        handleMoveLeftOrDeleted(moveId)
    }

    suspend fun signOutAndClearCache() = withContext(NonCancellable) {
        signupJoinHoldActive.value = false
        cacheCleaner.stopAllListeners()
        syncStatusMonitor.resetAll()
        authRepository.signOut()
        sessionStore.clearAll()
        cacheCleaner.terminateAndClearCache()
    }

    suspend fun completeAccountDeletionCleanup() {
        signOutAndClearCache()
    }

    private fun currentSignedInUser(): AuthUser? =
        (authRepository.authState.value as? AuthState.SignedIn)?.user
}
