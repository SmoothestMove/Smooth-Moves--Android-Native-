package com.smoothmoves.app.data.session

import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.domain.model.JoinCodeInfo
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRef
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.feature.account.AccountViewModel
import com.smoothmoves.app.feature.auth.AuthMode
import com.smoothmoves.app.feature.auth.AuthViewModel
import com.smoothmoves.app.feature.moves.ChooseMoveViewModel
import com.smoothmoves.app.feature.moves.MoveSettingsViewModel
import com.smoothmoves.app.testutil.FakeAuthRepository
import com.smoothmoves.app.testutil.FakeCacheCleaner
import com.smoothmoves.app.testutil.FakeFunctionsClient
import com.smoothmoves.app.testutil.FakeMemberRepository
import com.smoothmoves.app.testutil.FakeMoveRepository
import com.smoothmoves.app.testutil.FakeNetworkMonitor
import com.smoothmoves.app.testutil.FakeSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SessionAndSyncViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val sampleProvenance = Provenance(
        createdAt = Instant.parse("2027-01-01T00:00:00Z"),
        createdBy = "uid-a",
        updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
        updatedBy = "uid-a",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun V_SES_01_coldStartRestoresActiveMoveOfflineNeverUsesDefaultMoveAndSignOutClearsCache() = runTest(testDispatcher) {
        val userA = AuthUser("uid-a", "a@example.com", "Alex", usesPasswordProvider = true)
        val network = FakeNetworkMonitor(initialOnline = false)
        val sessionStore = FakeSessionStore(initialActiveMoves = mapOf("uid-a" to "move-restored-123"))
        val cacheCleaner = FakeCacheCleaner()
        val authRepo = FakeAuthRepository(AuthState.SignedIn(userA))
        val moveRepo = FakeMoveRepository().apply {
            moveRefsByUid.value = mapOf(
                "uid-a" to listOf(MoveRef("move-restored-123", MoveRole.OWNER, Instant.EPOCH)),
            )
            movesById.value = mapOf(
                "move-restored-123" to Move(
                    id = "move-restored-123",
                    name = "Spring Move",
                    ownerUid = "uid-a",
                    moveDate = "2027-03-15",
                    currency = "USD",
                    budgetTotalMinor = null,
                    memberCount = 1,
                    templateVersion = 1,
                    schemaVersion = 3,
                    provenance = sampleProvenance,
                ),
            )
        }
        val syncMonitor = SyncStatusMonitor(network, sessionStore, backgroundScope)
        val coordinator = SessionCoordinator(
            authRepository = authRepo,
            sessionStore = sessionStore,
            moveRepository = moveRepo,
            syncStatusMonitor = syncMonitor,
            cacheCleaner = cacheCleaner,
            appScope = backgroundScope,
        )

        // Cold start offline restores activeMoveId directly from SessionStore (G1)
        val restored = coordinator.session.value
        assertTrue("Expected InMove on offline cold start, got $restored", restored is AppSession.InMove)
        val inMove = restored as AppSession.InMove
        assertEquals("move-restored-123", inMove.activeMoveId)
        assertEquals(MoveRole.OWNER, inMove.role)
        assertEquals("Spring Move", inMove.activeMove?.name)

        // Sign out stops listeners, clears SessionStore, and clears Firestore cache (G3)
        coordinator.signOutAndClearCache()
        assertEquals(AppSession.SignedOut, coordinator.session.value)
        assertEquals(1, cacheCleaner.terminateAndClearCount)
        assertTrue(cacheCleaner.stopAllListenersCount >= 1)

        // Second user signs in on the same phone -> ChoosingMove with zero residual move id (G1, G3)
        val userB = AuthUser("uid-b", "b@example.com", "Blair", usesPasswordProvider = true)
        authRepo.authState.value = AuthState.SignedIn(userB)
        val userBSession = coordinator.session.value
        assertTrue("Expected ChoosingMove with no default move id, got $userBSession", userBSession is AppSession.ChoosingMove)
        assertTrue((userBSession as AppSession.ChoosingMove).moves.isEmpty())
    }

    @Test
    fun V_SYN_01_syncStateTransitionsInitialLoadToUpToDateOfflineSyncingAndAccessLost() = runTest(testDispatcher) {
        val network = FakeNetworkMonitor(initialOnline = true)
        val sessionStore = FakeSessionStore()
        val monitor = SyncStatusMonitor(network, sessionStore, backgroundScope)

        monitor.setActiveMoveContext(uid = "uid-a", moveId = "move-1")

        // Before first server snapshot arrives -> InitialLoad ("Downloading your move…")
        assertEquals(SyncState.InitialLoad, monitor.syncState.value)

        // Server snapshot arrives -> UpToDate
        monitor.onSnapshotReceived(
            moveId = "move-1",
            sourceKey = "boxes",
            isFromCache = false,
            hasPendingWrites = false,
        )
        assertEquals(SyncState.UpToDate, monitor.syncState.value)

        // Network drops -> Offline
        network.isOnline.value = false
        assertEquals(SyncState.Offline, monitor.syncState.value)

        // Local writes happen while offline, then network returns -> Syncing(pendingCount)
        monitor.onSnapshotReceived(
            moveId = "move-1",
            sourceKey = "boxes",
            isFromCache = true,
            hasPendingWrites = true,
        )
        monitor.onSnapshotReceived(
            moveId = "move-1",
            sourceKey = "tasks",
            isFromCache = true,
            hasPendingWrites = true,
        )
        network.isOnline.value = true
        assertEquals(SyncState.Syncing(pendingCount = 2), monitor.syncState.value)

        // Pending writes finish uploading -> UpToDate
        monitor.onSnapshotReceived("move-1", "boxes", isFromCache = false, hasPendingWrites = false)
        monitor.onSnapshotReceived("move-1", "tasks", isFromCache = false, hasPendingWrites = false)
        assertEquals(SyncState.UpToDate, monitor.syncState.value)

        // Server reports PERMISSION_DENIED -> AccessLost (G18)
        monitor.onPermissionDenied("move-1")
        assertEquals(SyncState.AccessLost, monitor.syncState.value)
    }

    @Test
    fun V_CON_01_f2ViewModelsConstructAndOperateWithFakesAndNoFirebase() = runTest(testDispatcher) {
        val network = FakeNetworkMonitor(initialOnline = true)
        val authRepo = FakeAuthRepository()
        val functions = FakeFunctionsClient()

        // 1. AuthViewModel: wrong password re-enables submit button and shows error; forgot password shows neutral msg
        val authVm = AuthViewModel(authRepo, functions, network)
        authVm.onEmailChange("mover@example.com")
        authVm.onPasswordChange("wrongpass123")
        authRepo.nextSignInResult = AppResult.Failure(AuthError.WRONG_CREDENTIALS)
        authVm.submitEmailForm()
        assertFalse("Submit button must re-enable after failure", authVm.uiState.value.isSubmitting)
        assertEquals(R.string.error_auth_wrong_credentials, authVm.uiState.value.bannerMessageRes)

        authVm.openForgotPasswordDialog()
        authVm.submitPasswordReset()
        assertFalse(authVm.uiState.value.isSubmitting)
        assertEquals(R.string.auth_reset_neutral_message, authVm.uiState.value.bannerMessageRes)
        assertTrue(authVm.uiState.value.isBannerNeutralInfo)

        authVm.setMode(AuthMode.CREATE_ACCOUNT)
        authVm.onDisplayNameChange("")
        authVm.submitEmailForm()
        assertEquals(R.string.error_name_required, authVm.uiState.value.nameErrorRes)

        // 2. ChooseMoveViewModel: live join code formatting + O/I/L tolerance + generic bad-code error
        var selectedMove: String? = null
        val chooseVm = ChooseMoveViewModel(
            functionsClient = functions,
            networkMonitor = network,
            onSelectMove = { selectedMove = it },
            onSignOut = {},
        )
        chooseVm.onJoinCodeChange("ab12o-il0xz")
        assertEquals("AB120-110XZ", chooseVm.uiState.value.joinCodeInput)
        chooseVm.submitJoinMove()
        assertEquals("AB120110XZ", functions.lastJoinedNormalisedCode)
        assertEquals("move-joined", selectedMove)

        functions.joinMoveResult = AppResult.Failure(FunctionError.INVALID_OR_EXPIRED_CODE)
        chooseVm.onJoinCodeChange("K7M2Q-D4X9B")
        chooseVm.submitJoinMove()
        assertEquals(R.string.error_join_code_invalid, chooseVm.uiState.value.joinCodeErrorRes)

        // 3. MoveSettingsViewModel: rotate code & typed move-name delete confirmation
        val moveRepo = FakeMoveRepository().apply {
            movesById.value = mapOf(
                "m1" to Move("m1", "Lake House Move", "uid-owner", null, "USD", null, 2, 1, 3, sampleProvenance),
            )
            joinCodesByMoveId.value = mapOf(
                "m1" to JoinCodeInfo("K7M2QD4X9B", Instant.parse("2027-04-01T00:00:00Z"), Instant.EPOCH),
            )
        }
        val memberRepo = FakeMemberRepository().apply {
            membersByMoveId.value = mapOf(
                "m1" to listOf(Member("uid-owner", MoveRole.OWNER, "Alex", Instant.EPOCH, null)),
            )
        }
        var exitedMove: String? = null
        val settingsVm = MoveSettingsViewModel(
            moveId = "m1",
            currentUid = "uid-owner",
            initialRole = MoveRole.OWNER,
            hasMultipleMoves = false,
            moveRepository = moveRepo,
            memberRepository = memberRepo,
            functionsClient = functions,
            networkMonitor = network,
            onSwitchMove = {},
            onMoveExited = { exitedMove = it },
        )
        assertEquals("K7M2Q-D4X9B", settingsVm.uiState.value.formattedJoinCode)
        settingsVm.requestRotateJoinCode()
        settingsVm.confirmRotateJoinCode()
        assertEquals("9BC3T-V8Z2M", settingsVm.uiState.value.formattedJoinCode)

        settingsVm.openDeleteMoveDialog()
        settingsVm.onDeleteConfirmationInputChange("Wrong Name")
        assertFalse(settingsVm.uiState.value.canConfirmDeleteMove)
        settingsVm.onDeleteConfirmationInputChange("Lake House Move")
        assertTrue(settingsVm.uiState.value.canConfirmDeleteMove)
        settingsVm.confirmDeleteMove()
        assertEquals("m1", exitedMove)

        // 4. AccountViewModel: offline delete account explains network needed instead of failing silently
        network.isOnline.value = false
        var deletedCleanupCalled = false
        val accountVm = AccountViewModel(
            authRepository = authRepo,
            functionsClient = functions,
            networkMonitor = network,
            onSignOutCleanup = {},
            onAccountDeletedCleanup = { deletedCleanupCalled = true },
        )
        accountVm.openDeleteAccountDialog()
        assertFalse(accountVm.uiState.value.showDeleteDialog)
        assertEquals(R.string.error_network_required, accountVm.uiState.value.messageRes)

        network.isOnline.value = true
        authRepo.authState.value = AuthState.SignedIn(
            AuthUser("uid-owner", "owner@example.com", "Alex", usesPasswordProvider = true),
        )
        accountVm.openDeleteAccountDialog()
        assertTrue(accountVm.uiState.value.showDeleteDialog)
        accountVm.onReauthPasswordChange("secret1234")
        accountVm.confirmDeleteAccount()
        assertTrue(deletedCleanupCalled)
        assertNull(accountVm.uiState.value.messageRes)
    }
}
