package com.smoothmoves.app.testutil

import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.data.firestore.CacheCleaner
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.session.AuthError
import com.smoothmoves.app.data.session.AuthRepository
import com.smoothmoves.app.data.session.AuthState
import com.smoothmoves.app.data.session.AuthUser
import com.smoothmoves.app.data.session.CreatedMovePayload
import com.smoothmoves.app.data.session.FunctionError
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.InspectedJoinCode
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.data.session.RosterManageAction
import com.smoothmoves.app.data.session.RosterSlotSpec
import com.smoothmoves.app.data.session.SessionStore
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.JoinCodeInfo
import com.smoothmoves.app.domain.model.JoinCodeType
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRef
import com.smoothmoves.app.domain.model.RosterMember
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeNetworkMonitor(initialOnline: Boolean = true) : NetworkMonitor {
    override val isOnline = MutableStateFlow(initialOnline)
}

class FakeCacheCleaner : CacheCleaner {
    var stopAllListenersCount: Int = 0
        private set
    var terminateAndClearCount: Int = 0
        private set

    override fun stopAllListeners() {
        stopAllListenersCount++
    }

    override suspend fun terminateAndClearCache() {
        stopAllListeners()
        terminateAndClearCount++
    }
}

class FakeSessionStore(
    initialActiveMoves: Map<String, String> = emptyMap(),
    initialSnapshots: Set<Pair<String, String>> = emptySet(),
) : SessionStore {
    private val activeMoves = MutableStateFlow(initialActiveMoves)
    private val snapshots = MutableStateFlow(initialSnapshots)

    override fun observeActiveMoveId(uid: String): Flow<String?> =
        activeMoves.map { it[uid] }.distinctUntilChanged()

    override suspend fun setActiveMoveId(uid: String, moveId: String?) {
        activeMoves.update { current ->
            if (moveId.isNullOrBlank()) current - uid else current + (uid to moveId)
        }
    }

    override fun observeHasServerSnapshot(uid: String, moveId: String): Flow<Boolean> =
        snapshots.map { (uid to moveId) in it }.distinctUntilChanged()

    override suspend fun markServerSnapshotReceived(uid: String, moveId: String) {
        snapshots.update { it + (uid to moveId) }
    }

    override suspend fun clearMoveState(uid: String, moveId: String) {
        activeMoves.update { current ->
            if (current[uid] == moveId) current - uid else current
        }
        snapshots.update { it - (uid to moveId) }
    }

    override suspend fun clearForUser(uid: String) {
        activeMoves.update { it - uid }
        snapshots.update { set -> set.filterNot { it.first == uid }.toSet() }
    }

    override suspend fun clearAll() {
        activeMoves.value = emptyMap()
        snapshots.value = emptySet()
    }
}

class FakeAuthRepository(
    initialState: AuthState = AuthState.SignedOut,
) : AuthRepository {
    override val authState = MutableStateFlow(initialState)
    var nextSignInResult: AppResult<AuthUser, AuthError> = AppResult.Failure(AuthError.WRONG_CREDENTIALS)
    var nextCreateResult: AppResult<AuthUser, AuthError>? = null
    var nextResetResult: AppResult<Unit, AuthError> = AppResult.Success(Unit)
    var nextReauthResult: AppResult<Unit, AuthError> = AppResult.Success(Unit)

    override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser, AuthError> {
        val res = nextSignInResult
        if (res is AppResult.Success) {
            authState.value = AuthState.SignedIn(res.value)
        }
        return res
    }

    override suspend fun createAccountWithEmail(
        displayName: String,
        email: String,
        password: String,
    ): AppResult<AuthUser, AuthError> {
        val res = nextCreateResult ?: AppResult.Success(
            AuthUser(
                uid = "uid-created",
                email = email,
                displayName = displayName,
                usesPasswordProvider = true,
            ),
        )
        if (res is AppResult.Success) {
            authState.value = AuthState.SignedIn(res.value)
        }
        return res
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): AppResult<AuthUser, AuthError> =
        nextSignInResult.also {
            if (it is AppResult.Success) authState.value = AuthState.SignedIn(it.value)
        }

    override suspend fun sendPasswordReset(email: String): AppResult<Unit, AuthError> = nextResetResult

    override suspend fun reauthenticateWithPassword(password: String): AppResult<Unit, AuthError> = nextReauthResult

    override suspend fun reauthenticateWithGoogleIdToken(idToken: String): AppResult<Unit, AuthError> = nextReauthResult

    override fun signOut() {
        authState.value = AuthState.SignedOut
    }
}

class FakeFunctionsClient : FunctionsClient {
    var createMoveResult: AppResult<CreatedMovePayload, FunctionError> =
        AppResult.Success(
            CreatedMovePayload(
                moveId = "move-new",
                joinCode = "K7M2QD4X9B",
                memberCode = "M8N3RP5Y2C",
                helperCode = "K7M2QD4X9B",
            ),
        )
    var inspectJoinCodeResult: AppResult<InspectedJoinCode, FunctionError>? = null
    var joinMoveResult: AppResult<String, FunctionError> = AppResult.Success("move-joined")
    var rotateCodeResult: AppResult<String, FunctionError> = AppResult.Success("9BC3TV8Z2M")
    var manageRosterResult: AppResult<Unit, FunctionError> = AppResult.Success(Unit)
    var removeMemberResult: AppResult<Unit, FunctionError> = AppResult.Success(Unit)
    var leaveMoveResult: AppResult<Unit, FunctionError> = AppResult.Success(Unit)
    var deleteMoveResult: AppResult<Unit, FunctionError> = AppResult.Success(Unit)
    var updateNameResult: AppResult<Unit, FunctionError> = AppResult.Success(Unit)
    var deleteAccountResult: AppResult<Unit, FunctionError> = AppResult.Success(Unit)

    var lastCreatedRoster: List<RosterSlotSpec> = emptyList()
        private set
    var lastCreatedInitials: String? = null
        private set
    var lastJoinedNormalisedCode: String? = null
        private set
    var lastJoinedRosterId: String? = null
        private set
    var lastJoinAsNewMember: Boolean = false
        private set
    var lastJoinedMemberName: String? = null
        private set
    var lastJoinedMemberInitials: String? = null
        private set
    var lastRotatedCodeType: JoinCodeType? = null
        private set
    var lastUpdatedName: String? = null
        private set
    var lastUpdatedInitials: String? = null
        private set
    var deletedMoveIds: MutableList<String> = mutableListOf()

    override suspend fun createMove(
        name: String,
        moveDate: String?,
        creatorInitials: String?,
        roster: List<RosterSlotSpec>,
    ): AppResult<CreatedMovePayload, FunctionError> {
        lastCreatedInitials = creatorInitials
        lastCreatedRoster = roster
        return createMoveResult
    }

    override suspend fun inspectJoinCode(normalisedCode: String): AppResult<InspectedJoinCode, FunctionError> {
        val explicit = inspectJoinCodeResult
        if (explicit != null) return explicit
        return when (val joinRes = joinMoveResult) {
            is AppResult.Success -> AppResult.Success(
                InspectedJoinCode(
                    moveId = joinRes.value,
                    moveName = "Joined Move",
                    codeType = JoinCodeType.HELPER,
                    alreadyJoinedRole = null,
                    unclaimedRoster = emptyList(),
                ),
            )
            is AppResult.Failure -> AppResult.Failure(joinRes.error)
        }
    }

    override suspend fun joinMove(
        normalisedCode: String,
        rosterId: String?,
        joinAsNewMember: Boolean,
        memberName: String?,
        memberInitials: String?,
    ): AppResult<String, FunctionError> {
        lastJoinedNormalisedCode = normalisedCode
        lastJoinedRosterId = rosterId
        lastJoinAsNewMember = joinAsNewMember
        lastJoinedMemberName = memberName
        lastJoinedMemberInitials = memberInitials
        return joinMoveResult
    }

    override suspend fun rotateJoinCode(
        moveId: String,
        codeType: JoinCodeType,
    ): AppResult<String, FunctionError> {
        lastRotatedCodeType = codeType
        return rotateCodeResult
    }

    override suspend fun manageRosterSlot(
        moveId: String,
        action: RosterManageAction,
        rosterId: String?,
        name: String?,
        initials: String?,
        color: ColorKey?,
    ): AppResult<Unit, FunctionError> = manageRosterResult

    override suspend fun removeMember(moveId: String, memberUid: String): AppResult<Unit, FunctionError> =
        removeMemberResult

    override suspend fun leaveMove(moveId: String): AppResult<Unit, FunctionError> = leaveMoveResult

    override suspend fun deleteMove(moveId: String): AppResult<Unit, FunctionError> {
        if (deleteMoveResult is AppResult.Success) {
            deletedMoveIds += moveId
        }
        return deleteMoveResult
    }

    override suspend fun updateDisplayName(
        name: String,
        initials: String?,
    ): AppResult<Unit, FunctionError> {
        lastUpdatedName = name
        lastUpdatedInitials = initials
        return updateNameResult
    }

    override suspend fun deleteAccount(): AppResult<Unit, FunctionError> = deleteAccountResult
}

class FakeMoveRepository : MoveRepository {
    val moveRefsByUid = MutableStateFlow<Map<String, List<MoveRef>>>(emptyMap())
    val movesById = MutableStateFlow<Map<String, Move>>(emptyMap())
    val joinCodesByMoveId = MutableStateFlow<Map<String, JoinCodeInfo>>(emptyMap())

    override fun observeMoveRefs(uid: String): Flow<List<MoveRef>> =
        moveRefsByUid.map { it[uid].orEmpty() }

    override fun observeMove(moveId: String): Flow<Move?> =
        movesById.map { it[moveId] }

    override fun observeJoinCode(moveId: String): Flow<JoinCodeInfo?> =
        joinCodesByMoveId.map { it[moveId] }

    override fun updateMoveName(moveId: String, name: String, actorUid: String) {
        movesById.update { map ->
            val current = map[moveId] ?: return@update map
            map + (moveId to current.copy(name = name))
        }
    }

    override fun updateMoveDate(moveId: String, moveDate: String?, actorUid: String) {
        movesById.update { map ->
            val current = map[moveId] ?: return@update map
            map + (moveId to current.copy(moveDate = moveDate))
        }
    }

    override fun updateBudgetTotal(moveId: String, budgetTotalMinor: Long?, actorUid: String) {
        movesById.update { map ->
            val current = map[moveId] ?: return@update map
            map + (moveId to current.copy(budgetTotalMinor = budgetTotalMinor))
        }
    }
}

class FakeMemberRepository : MemberRepository {
    val membersByMoveId = MutableStateFlow<Map<String, List<Member>>>(emptyMap())
    val rosterByMoveId = MutableStateFlow<Map<String, List<RosterMember>>>(emptyMap())

    override fun observeMembers(moveId: String): Flow<List<Member>> =
        membersByMoveId.map { it[moveId].orEmpty() }

    override fun observeRoster(moveId: String): Flow<List<RosterMember>> =
        rosterByMoveId.map { it[moveId].orEmpty() }
}
