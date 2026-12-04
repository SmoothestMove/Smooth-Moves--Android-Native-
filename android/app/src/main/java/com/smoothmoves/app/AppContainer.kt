package com.smoothmoves.app

import android.content.Context
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.core.SystemClock
import com.smoothmoves.app.data.firestore.FirestoreBoxRepository
import com.smoothmoves.app.data.firestore.FirestoreBudgetRepository
import com.smoothmoves.app.data.firestore.FirestoreMemberRepository
import com.smoothmoves.app.data.firestore.FirestoreMoveRepository
import com.smoothmoves.app.data.firestore.FirestorePersonRepository
import com.smoothmoves.app.data.firestore.FirestoreProvider
import com.smoothmoves.app.data.firestore.FirestoreSpaceRepository
import com.smoothmoves.app.data.firestore.FirestoreTaskRepository
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.BudgetRepository
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.data.repo.WriteFailureFeed
import com.smoothmoves.app.data.session.AndroidNetworkMonitor
import com.smoothmoves.app.data.session.AuthRepository
import com.smoothmoves.app.data.session.FirebaseAuthRepository
import com.smoothmoves.app.data.session.FirebaseFunctionsClient
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.data.session.PreferencesSessionStore
import com.smoothmoves.app.data.session.SessionCoordinator
import com.smoothmoves.app.data.session.SessionStore
import com.smoothmoves.app.data.session.SyncStatusMonitor
import com.smoothmoves.app.feature.labels.AndroidLabelPdfExporter
import com.smoothmoves.app.feature.labels.LabelPdfExporter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class AppContainer(
    appContext: Context,
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    val clock: Clock = SystemClock,
) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + defaultDispatcher)

    private val firestoreProvider = FirestoreProvider(appContext = appContext)

    val writeFailureFeed: WriteFailureFeed = firestoreProvider
    val networkMonitor: NetworkMonitor = AndroidNetworkMonitor(appContext, appScope)
    val sessionStore: SessionStore = PreferencesSessionStore(appContext)
    val syncStatusMonitor: SyncStatusMonitor = SyncStatusMonitor(
        networkMonitor = networkMonitor,
        sessionStore = sessionStore,
        appScope = appScope,
    )

    val authRepository: AuthRepository = FirebaseAuthRepository(
        appContext = appContext,
        networkMonitor = networkMonitor,
        appScope = appScope,
    )
    val functionsClient: FunctionsClient = FirebaseFunctionsClient(
        appContext = appContext,
        networkMonitor = networkMonitor,
    )

    val moveRepository: MoveRepository = FirestoreMoveRepository(
        provider = firestoreProvider,
        metadataSink = syncStatusMonitor,
        appScope = appScope,
    )
    val memberRepository: MemberRepository = FirestoreMemberRepository(
        provider = firestoreProvider,
        metadataSink = syncStatusMonitor,
        appScope = appScope,
    )
    val personRepository: PersonRepository = FirestorePersonRepository(
        provider = firestoreProvider,
        metadataSink = syncStatusMonitor,
        appScope = appScope,
    )
    val spaceRepository: SpaceRepository = FirestoreSpaceRepository(
        provider = firestoreProvider,
        metadataSink = syncStatusMonitor,
        appScope = appScope,
    )
    val boxRepository: BoxRepository = FirestoreBoxRepository(
        provider = firestoreProvider,
        metadataSink = syncStatusMonitor,
        appScope = appScope,
    )
    val taskRepository: TaskRepository = FirestoreTaskRepository(
        provider = firestoreProvider,
        metadataSink = syncStatusMonitor,
        appScope = appScope,
    )
    val budgetRepository: BudgetRepository = FirestoreBudgetRepository(
        provider = firestoreProvider,
        metadataSink = syncStatusMonitor,
        appScope = appScope,
    )

    val labelPdfExporter: LabelPdfExporter = AndroidLabelPdfExporter(
        appContext = appContext,
        defaultDispatcher = defaultDispatcher,
    )

    val sessionCoordinator: SessionCoordinator = SessionCoordinator(
        authRepository = authRepository,
        sessionStore = sessionStore,
        moveRepository = moveRepository,
        syncStatusMonitor = syncStatusMonitor,
        cacheCleaner = firestoreProvider,
        appScope = appScope,
    )

    fun close() {
        firestoreProvider.stopAllListeners()
        appScope.cancel()
    }
}
