package com.smoothmoves.app

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.data.firestore.FirestoreBoxRepository
import com.smoothmoves.app.data.firestore.FirestoreMoveRepository
import com.smoothmoves.app.data.firestore.FirestoreProvider
import com.smoothmoves.app.data.session.AndroidNetworkMonitor
import com.smoothmoves.app.data.session.AuthError
import com.smoothmoves.app.data.session.FirebaseAuthRepository
import com.smoothmoves.app.data.session.FirebaseFunctionsClient
import com.smoothmoves.app.data.session.PreferencesSessionStore
import com.smoothmoves.app.data.session.SessionCoordinator
import com.smoothmoves.app.data.session.SyncState
import com.smoothmoves.app.data.session.SyncStatusMonitor
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.rules.BoxStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/**
 * Emulator-backed collaboration integration tests (`05_TEST_PLAN.md` section 2.4: E-E2E-01..E-E2E-08).
 * Connects strictly to the local Firebase Emulator Suite (`demo-smoothmoves` on `10.0.2.2`).
 */
class EmulatorCollaborationInstrumentedTest {

    private class ControllableNetworkMonitor(initialOnline: Boolean = true) :
        com.smoothmoves.app.data.session.NetworkMonitor {
        override val isOnline: MutableStateFlow<Boolean> = MutableStateFlow(initialOnline)
    }

    private lateinit var context: Context
    private lateinit var scope: CoroutineScope
    private lateinit var networkMonitor: ControllableNetworkMonitor
    private lateinit var provider: FirestoreProvider
    private lateinit var sessionStore: PreferencesSessionStore
    private lateinit var syncMonitor: SyncStatusMonitor
    private lateinit var authRepo: FirebaseAuthRepository
    private lateinit var functionsClient: FirebaseFunctionsClient
    private lateinit var moveRepo: FirestoreMoveRepository
    private lateinit var boxRepo: FirestoreBoxRepository

    @Before
    fun setUp() {
        assumeTrue("Firebase Auth & Firestore emulators must be reachable on 10.0.2.2", isEmulatorReachable())
        context = InstrumentationRegistry.getInstrumentation().targetContext
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        networkMonitor = ControllableNetworkMonitor(initialOnline = true)
        provider = FirestoreProvider(context, useEmulators = true)
        sessionStore = PreferencesSessionStore(context)
        syncMonitor = SyncStatusMonitor(networkMonitor, sessionStore, scope)
        authRepo = FirebaseAuthRepository(context, networkMonitor, scope, useEmulators = true)
        functionsClient = FirebaseFunctionsClient(context, networkMonitor, useEmulators = true)
        moveRepo = FirestoreMoveRepository(provider, syncMonitor, scope)
        boxRepo = FirestoreBoxRepository(provider, syncMonitor, scope)

        runBlocking {
            authRepo.signOut()
            sessionStore.clearAll()
            provider.terminateAndClearCache()
        }
    }

    @After
    fun tearDown() {
        if (::scope.isInitialized) {
            runBlocking {
                networkMonitor.isOnline.value = true
                runCatching { provider.dbOrNull()?.enableNetwork()?.await() }
                authRepo.signOut()
                sessionStore.clearAll()
                provider.terminateAndClearCache()
            }
            scope.cancel()
        }
    }

    @Test
    fun E_E2E_01_03_05_createMoveReadBoxAcrossMembersRotateCodeAndSignOutCacheIsolation() = runBlocking {
        val runTag = UUID.randomUUID().toString().take(8)
        val emailA = "usera_$runTag@example.com"
        val emailB = "userb_$runTag@example.com"
        val emailC = "userc_$runTag@example.com"

        // User A creates move and creates a box (E-E2E-01)
        val createA = authRepo.createAccountWithEmail("User A", emailA, "Password123!")
        assertTrue("User A sign up failed: $createA", createA is AppResult.Success)
        val aUid = (createA as AppResult.Success).value.uid
        val createdMove = functionsClient.createMove("Move $runTag", "2027-03-15")
        assertTrue("createMove failed: $createdMove", createdMove is AppResult.Success)
        val payload = (createdMove as AppResult.Success).value

        val boxId = Ids.newId()
        val shortCode = Codes.newShortCode(emptySet())
        boxRepo.createBox(
            moveId = payload.moveId,
            boxId = boxId,
            activityEntryId = Ids.newId(),
            shortCode = shortCode,
            name = "Kitchen Plates",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            source = ActivitySource.TAP,
            actorUid = aUid,
        )
        provider.dbOrNull()?.waitForPendingWrites()?.await()

        // Owner rotates join code (E-E2E-03) -> old code must fail, new code must succeed
        val rotated = functionsClient.rotateJoinCode(payload.moveId)
        assertTrue("rotateJoinCode failed: $rotated", rotated is AppResult.Success)
        val newJoinCode = (rotated as AppResult.Success).value
        assertNotEquals(payload.joinCode, newJoinCode)

        // Sign out A and clear cache (E-E2E-05)
        authRepo.signOut()
        sessionStore.clearAll()
        provider.terminateAndClearCache()

        // User B signs up; before joining, B sees zero moves from A's cleared cache
        val createB = authRepo.createAccountWithEmail("User B", emailB, "Password123!")
        assertTrue(createB is AppResult.Success)
        val bUid = (createB as AppResult.Success).value.uid
        assertTrue(moveRepo.observeMoveRefs(bUid).first().isEmpty())

        val oldJoinAttempt = functionsClient.joinMove(Codes.normalise(payload.joinCode, 10)!!)
        assertTrue("Old rotated code must fail", oldJoinAttempt.isFailure)

        val validJoin = functionsClient.joinMove(Codes.normalise(newJoinCode, 10)!!)
        assertTrue("Valid rotated code must succeed: $validJoin", validJoin is AppResult.Success)
        assertEquals(payload.moveId, validJoin.getOrNull())

        // User B reads User A's box
        val bBoxes = withTimeout(10_000) {
            boxRepo.observeBoxes(payload.moveId).first { list -> list.any { it.id == boxId } }
        }
        assertEquals("Kitchen Plates", bBoxes.first { it.id == boxId }.name)

        // User C (non-member) signs up and is denied access to A's move
        authRepo.signOut()
        provider.terminateAndClearCache()
        val createC = authRepo.createAccountWithEmail("User C", emailC, "Password123!")
        assertTrue(createC is AppResult.Success)
        val nonMemberRead = moveRepo.observeMove(payload.moveId).first()
        assertNull(nonMemberRead)
    }

    @Test
    fun E_E2E_02_06_07_offlineWriteSingleActivityEntryPersistenceAcrossRestartAndOfflineGate() = runBlocking {
        val runTag = UUID.randomUUID().toString().take(8)
        val emailA = "offlinea_$runTag@example.com"

        // E-E2E-07: Fresh sign-in attempt with no network returns OFFLINE ("Connect to...")
        networkMonitor.isOnline.value = false
        val offlineSignIn = authRepo.signInWithEmail(emailA, "Password123!")
        assertTrue(
            "Offline sign-in must fail cleanly with OFFLINE",
            offlineSignIn is AppResult.Failure && offlineSignIn.error == AuthError.OFFLINE,
        )

        // Go online, create account + move, cache move locally
        networkMonitor.isOnline.value = true
        val createA = authRepo.createAccountWithEmail("Offline A", emailA, "Password123!")
        val aUid = (createA as AppResult.Success).value.uid
        val movePayload = (functionsClient.createMove("Offline Move $runTag", "2027-03-15") as AppResult.Success).value
        sessionStore.setActiveMoveId(aUid, movePayload.moveId)
        withTimeout(10_000) {
            moveRepo.observeMove(movePayload.moveId).first { it != null }
        }

        // Go offline -> joined move opens from persistent cache, and offline box creation + status change queues
        val db = provider.dbOrNull()!!
        db.disableNetwork().await()
        networkMonitor.isOnline.value = false

        val cachedMove = moveRepo.observeMove(movePayload.moveId).first()
        assertEquals("Offline Move $runTag", cachedMove?.name)

        val boxId = Ids.newId()
        val createEntryId = Ids.newId()
        val advanceEntryId = Ids.newId()
        boxRepo.createBox(
            moveId = movePayload.moveId,
            boxId = boxId,
            activityEntryId = createEntryId,
            shortCode = Codes.newShortCode(emptySet()),
            name = "Garage Tools",
            status = BoxStatus.PACKED,
            personId = null,
            destinationSpaceId = null,
            source = ActivitySource.TAP,
            actorUid = aUid,
        )
        boxRepo.changeBoxStatus(
            moveId = movePayload.moveId,
            boxId = boxId,
            activityEntryId = advanceEntryId,
            boxLabel = "Garage Tools",
            fromStatus = BoxStatus.PACKED,
            toStatus = BoxStatus.LOADED,
            source = ActivitySource.TAP,
            actorUid = aUid,
        )

        // E-E2E-06: Simulate process restart without clearing SQLite persistence, then reconnect
        provider.stopAllListeners()
        db.terminate().await()

        val relaunchedProvider = FirestoreProvider(context, useEmulators = true)
        val relaunchedBoxRepo = FirestoreBoxRepository(relaunchedProvider, syncMonitor, scope)
        networkMonitor.isOnline.value = true
        val relaunchedDb = relaunchedProvider.dbOrNull()!!
        relaunchedDb.enableNetwork().await()
        relaunchedDb.waitForPendingWrites().await()

        // E-E2E-02: Verify exactly 1 entry per change (create + advance = 2 entries, zero duplicates)
        val entries = withTimeout(10_000) {
            relaunchedBoxRepo.observeBoxActivity(movePayload.moveId, boxId).first { it.size >= 2 }
        }
        assertEquals(2, entries.size)
        assertEquals(setOf(createEntryId, advanceEntryId), entries.map { it.id }.toSet())
        provider = relaunchedProvider
    }

    @Test
    fun E_E2E_04_08_removeMemberTriggersAccessLostAndDeleteAccountInEachRole() = runBlocking {
        val runTag = UUID.randomUUID().toString().take(8)

        // 1. Sole owner account deletion (E-E2E-08 role 1)
        authRepo.createAccountWithEmail("Sole Owner", "sole_$runTag@example.com", "Password123!")
        functionsClient.createMove("Sole Move $runTag", null)
        val delSole = functionsClient.deleteAccount()
        assertTrue("Sole owner deleteAccount failed: $delSole", delSole is AppResult.Success)
        provider.terminateAndClearCache()

        // 2. Owner with members + Member removal access-lost flow (E-E2E-04) + Owner & Member deletion (E-E2E-08 roles 2 & 3)
        val ownerRes = authRepo.createAccountWithEmail("Owner", "owner_$runTag@example.com", "Password123!")
        assertTrue(ownerRes is AppResult.Success)
        val sharedMove = (functionsClient.createMove("Shared $runTag", null) as AppResult.Success).value
        authRepo.signOut()
        provider.terminateAndClearCache()

        // Member1 and Member2 join
        val m1Res = authRepo.createAccountWithEmail("Member1", "m1_$runTag@example.com", "Password123!")
        val m1Uid = (m1Res as AppResult.Success).value.uid
        functionsClient.joinMove(Codes.normalise(sharedMove.joinCode, 10)!!)
        authRepo.signOut()
        provider.terminateAndClearCache()

        val m2Res = authRepo.createAccountWithEmail("Member2", "m2_$runTag@example.com", "Password123!")
        assertTrue(m2Res is AppResult.Success)
        functionsClient.joinMove(Codes.normalise(sharedMove.joinCode, 10)!!)
        // Member2 deletes own account in member role (E-E2E-08 role 3)
        val delMember = functionsClient.deleteAccount()
        assertTrue("Member deleteAccount failed: $delMember", delMember is AppResult.Success)
        provider.terminateAndClearCache()

        // Owner signs back in, removes Member1 (E-E2E-04), then deletes own account transferring ownership if any remained
        authRepo.signInWithEmail("owner_$runTag@example.com", "Password123!")
        val removed = functionsClient.removeMember(sharedMove.moveId, m1Uid)
        assertTrue("removeMember failed: $removed", removed is AppResult.Success)
        authRepo.signOut()
        provider.terminateAndClearCache()

        // Member1 signs in on their device with activeMoveId still pointing at sharedMove -> permission denied -> AccessLost -> acknowledge clears cache
        authRepo.signInWithEmail("m1_$runTag@example.com", "Password123!")
        sessionStore.setActiveMoveId(m1Uid, sharedMove.moveId)
        val coordinator = SessionCoordinator(
            authRepository = authRepo,
            sessionStore = sessionStore,
            moveRepository = moveRepo,
            syncStatusMonitor = syncMonitor,
            cacheCleaner = provider,
            appScope = scope,
        )
        withTimeout(10_000) {
            syncMonitor.syncState.first { it == SyncState.AccessLost }
        }
        coordinator.acknowledgeAccessLost(sharedMove.moveId)
        assertNull(sessionStore.observeActiveMoveId(m1Uid).first())

        // Re-join a second member to verify owner-with-others account deletion (E-E2E-08 role 2)
        authRepo.signOut()
        provider.terminateAndClearCache()
        authRepo.signInWithEmail("owner_$runTag@example.com", "Password123!")
        val newCode = (functionsClient.rotateJoinCode(sharedMove.moveId) as AppResult.Success).value
        authRepo.signOut()
        provider.terminateAndClearCache()

        authRepo.signInWithEmail("m1_$runTag@example.com", "Password123!")
        functionsClient.joinMove(Codes.normalise(newCode, 10)!!)
        authRepo.signOut()
        provider.terminateAndClearCache()

        authRepo.signInWithEmail("owner_$runTag@example.com", "Password123!")
        val delOwnerWithOthers = functionsClient.deleteAccount()
        assertTrue("Owner-with-others deleteAccount failed: $delOwnerWithOthers", delOwnerWithOthers is AppResult.Success)
        assertNull(FirebaseAuth.getInstance().currentUser)
        FirebaseFirestore.getInstance()
    }

    private fun isEmulatorReachable(): Boolean =
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("10.0.2.2", 9099), 1_000)
                true
            }
        } catch (_: Throwable) {
            false
        }
}
