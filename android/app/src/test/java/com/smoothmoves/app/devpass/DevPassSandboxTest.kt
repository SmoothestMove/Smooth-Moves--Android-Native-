package com.smoothmoves.app.devpass

import androidx.test.core.app.ApplicationProvider
import com.smoothmoves.app.data.session.AppSession
import com.smoothmoves.app.data.session.SessionCoordinator
import com.smoothmoves.app.data.session.SyncStatusMonitor
import com.smoothmoves.app.data.session.VariantEnvironment
import com.smoothmoves.app.data.session.NoOpDevPassGateway
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.testutil.FakeAuthRepository
import com.smoothmoves.app.testutil.FakeBoxRepository
import com.smoothmoves.app.testutil.FakeBudgetRepository
import com.smoothmoves.app.testutil.FakeCacheCleaner
import com.smoothmoves.app.testutil.FakeClock
import com.smoothmoves.app.testutil.FakeFunctionsClient
import com.smoothmoves.app.testutil.FakeMemberRepository
import com.smoothmoves.app.testutil.FakeMoveRepository
import com.smoothmoves.app.testutil.FakeNetworkMonitor
import com.smoothmoves.app.testutil.FakePersonRepository
import com.smoothmoves.app.testutil.FakeSessionStore
import com.smoothmoves.app.testutil.FakeSpaceRepository
import com.smoothmoves.app.testutil.FakeTaskRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DevPassSandboxTest {

    @Test
    fun activateDevPass_bypassesAuthAndEntersDevReviewMoveOnJanuaryFirst() = runTest(UnconfinedTestDispatcher()) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val clock = FakeClock(LocalDate.of(2026, 12, 7))
        val sessionStore = FakeSessionStore()
        val baseNetwork = FakeNetworkMonitor(initialOnline = false)
        val baseEnv = VariantEnvironment(
            networkMonitor = baseNetwork,
            authRepository = FakeAuthRepository(),
            functionsClient = FakeFunctionsClient(),
            moveRepository = FakeMoveRepository(),
            memberRepository = FakeMemberRepository(),
            personRepository = FakePersonRepository(),
            spaceRepository = FakeSpaceRepository(),
            boxRepository = FakeBoxRepository(),
            taskRepository = FakeTaskRepository(),
            budgetRepository = FakeBudgetRepository(),
            cacheCleaner = FakeCacheCleaner(),
            devPassGateway = NoOpDevPassGateway,
        )

        val wrapped = VariantEnvironmentFactory.wrap(
            appContext = context,
            appScope = backgroundScope,
            clock = clock,
            sessionStore = sessionStore,
            base = baseEnv,
        )
        assertTrue(wrapped.devPassGateway.isAvailable)

        val syncMonitor = SyncStatusMonitor(
            networkMonitor = wrapped.networkMonitor,
            sessionStore = sessionStore,
            appScope = backgroundScope,
        )
        val coordinator = SessionCoordinator(
            authRepository = wrapped.authRepository,
            sessionStore = sessionStore,
            moveRepository = wrapped.moveRepository,
            syncStatusMonitor = syncMonitor,
            cacheCleaner = wrapped.cacheCleaner,
            appScope = backgroundScope,
        )

        assertEquals(AppSession.SignedOut, coordinator.session.value)

        wrapped.devPassGateway.activateDevPass()

        val active = coordinator.session.first { it is AppSession.InMove } as AppSession.InMove
        assertEquals("Developer", active.user.displayName)
        assertEquals("Dev@dev.com", active.user.email)
        assertEquals(MoveRole.OWNER, active.role)
        assertEquals("Dev Review", active.activeMove?.name)
        assertEquals("2027-01-01", active.activeMove?.moveDate)

        val spaces = wrapped.spaceRepository.observeSpaces(active.activeMoveId).first()
        val categories = wrapped.budgetRepository.observeCategories(active.activeMoveId).first()
        assertTrue(spaces.isNotEmpty())
        assertTrue(categories.isNotEmpty())

        coordinator.signOutAndClearCache()
        assertEquals(AppSession.SignedOut, coordinator.session.first { it is AppSession.SignedOut })
    }
}
