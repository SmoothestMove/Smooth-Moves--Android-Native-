package com.smoothmoves.app

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.data.firestore.FirestoreMoveRepository
import com.smoothmoves.app.data.firestore.FirestoreProvider
import com.smoothmoves.app.data.session.AndroidNetworkMonitor
import com.smoothmoves.app.data.session.FirebaseAuthRepository
import com.smoothmoves.app.data.session.FirebaseFunctionsClient
import com.smoothmoves.app.data.session.PreferencesSessionStore
import com.smoothmoves.app.data.session.SyncStatusMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/**
 * Emulator-backed collaboration integration tests (`05_TEST_PLAN.md` section 2.4).
 * Connects strictly to the local Firebase Emulator Suite (`demo-smoothmoves` on `10.0.2.2`).
 */
class EmulatorCollaborationInstrumentedTest {

    private lateinit var context: Context
    private lateinit var scope: CoroutineScope
    private lateinit var provider: FirestoreProvider
    private lateinit var sessionStore: PreferencesSessionStore
    private lateinit var authRepo: FirebaseAuthRepository
    private lateinit var functionsClient: FirebaseFunctionsClient
    private lateinit var moveRepo: FirestoreMoveRepository

    @Before
    fun setUp() {
        assumeTrue("Firebase Auth & Firestore emulators must be reachable on 10.0.2.2", isEmulatorReachable())
        context = InstrumentationRegistry.getInstrumentation().targetContext
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val networkMonitor = AndroidNetworkMonitor(context, scope)
        provider = FirestoreProvider(context, useEmulators = true)
        sessionStore = PreferencesSessionStore(context)
        val syncMonitor = SyncStatusMonitor(networkMonitor, sessionStore, scope)
        authRepo = FirebaseAuthRepository(context, networkMonitor, scope, useEmulators = true)
        functionsClient = FirebaseFunctionsClient(context, networkMonitor, useEmulators = true)
        moveRepo = FirestoreMoveRepository(provider, syncMonitor, scope)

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
                authRepo.signOut()
                sessionStore.clearAll()
                provider.terminateAndClearCache()
            }
            scope.cancel()
        }
    }

    @Test
    fun E_E2E_01_and_03_and_05_createJoinRotateAndSignOutCacheIsolation() = runBlocking {
        val runTag = UUID.randomUUID().toString().take(8)
        val emailA = "usera_$runTag@example.com"
        val emailB = "userb_$runTag@example.com"
        val emailC = "userc_$runTag@example.com"

        // User A signs up and creates a move
        val createA = authRepo.createAccountWithEmail("User A", emailA, "Password123!")
        assertTrue("User A sign up failed: $createA", createA is AppResult.Success)
        val createdMove = functionsClient.createMove("Move $runTag", "2027-03-15")
        assertTrue("createMove failed: $createdMove", createdMove is AppResult.Success)
        val payload = (createdMove as AppResult.Success).value

        // Owner rotates join code (E-E2E-03) -> old code must fail, new code must succeed
        val rotated = functionsClient.rotateJoinCode(payload.moveId)
        assertTrue("rotateJoinCode failed: $rotated", rotated is AppResult.Success)
        val newJoinCode = (rotated as AppResult.Success).value
        assertNotEquals(payload.joinCode, newJoinCode)

        // Sign out A and clear cache (E-E2E-05)
        authRepo.signOut()
        sessionStore.clearAll()
        provider.terminateAndClearCache()

        // User B signs up; before joining, B has zero moves (none of A's cached data visible)
        val createB = authRepo.createAccountWithEmail("User B", emailB, "Password123!")
        assertTrue(createB is AppResult.Success)
        val bUid = (createB as AppResult.Success).value.uid
        assertTrue(moveRepo.observeMoveRefs(bUid).first().isEmpty())

        // Old code fails; new code succeeds
        val oldJoinAttempt = functionsClient.joinMove(Codes.normalise(payload.joinCode, 10)!!)
        assertTrue("Old rotated code must fail", oldJoinAttempt.isFailure)

        val validJoin = functionsClient.joinMove(Codes.normalise(newJoinCode, 10)!!)
        assertTrue("Valid rotated code must succeed: $validJoin", validJoin is AppResult.Success)
        assertEquals(payload.moveId, validJoin.getOrNull())

        // User C (non-member) signs up and cannot read A's move
        authRepo.signOut()
        provider.terminateAndClearCache()
        val createC = authRepo.createAccountWithEmail("User C", emailC, "Password123!")
        assertTrue(createC is AppResult.Success)
        val nonMemberRead = moveRepo.observeMove(payload.moveId).first()
        assertEquals(null, nonMemberRead)

        // Delete C's account (E-E2E-08)
        val deleteC = functionsClient.deleteAccount()
        assertTrue("deleteAccount failed: $deleteC", deleteC is AppResult.Success)
        assertEquals(null, FirebaseAuth.getInstance().currentUser)
        FirebaseFirestore.getInstance()
        FirebaseFunctions.getInstance()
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
