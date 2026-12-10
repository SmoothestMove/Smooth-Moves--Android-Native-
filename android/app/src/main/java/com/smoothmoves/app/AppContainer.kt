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
import com.smoothmoves.app.data.repo.SnapshotMetadataSink
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.data.repo.WriteFailureFeed
import com.smoothmoves.app.data.session.AndroidNetworkMonitor
import com.smoothmoves.app.data.session.AuthRepository
import com.smoothmoves.app.data.session.DevPassGateway
import com.smoothmoves.app.data.session.FirebaseAuthRepository
import com.smoothmoves.app.data.session.FirebaseFunctionsClient
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.data.session.NoOpDevPassGateway
import com.smoothmoves.app.data.session.PreferencesSessionStore
import com.smoothmoves.app.data.session.SessionCoordinator
import com.smoothmoves.app.data.session.SessionStore
import com.smoothmoves.app.data.session.SyncStatusMonitor
import com.smoothmoves.app.data.session.VariantEnvironment
import com.smoothmoves.app.devpass.VariantEnvironmentFactory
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
    private val baseNetworkMonitor: NetworkMonitor = AndroidNetworkMonitor(appContext, appScope)
    val sessionStore: SessionStore = PreferencesSessionStore(appContext)

    val networkMonitor: NetworkMonitor
    val syncStatusMonitor: SyncStatusMonitor
    val authRepository: AuthRepository
    val functionsClient: FunctionsClient
    val moveRepository: MoveRepository
    val memberRepository: MemberRepository
    val personRepository: PersonRepository
    val spaceRepository: SpaceRepository
    val boxRepository: BoxRepository
    val taskRepository: TaskRepository
    val budgetRepository: BudgetRepository
    val devPassGateway: DevPassGateway

    val labelPdfExporter: LabelPdfExporter = AndroidLabelPdfExporter(
        appContext = appContext,
        defaultDispatcher = defaultDispatcher,
    )

    val sessionCoordinator: SessionCoordinator

    init {
        lateinit var activeSyncMonitor: SyncStatusMonitor
        val forwardingSink = object : SnapshotMetadataSink {
            override fun onSnapshotReceived(
                moveId: String,
                sourceKey: String,
                isFromCache: Boolean,
                hasPendingWrites: Boolean,
            ) {
                activeSyncMonitor.onSnapshotReceived(moveId, sourceKey, isFromCache, hasPendingWrites)
            }

            override fun onListenerClosed(moveId: String, sourceKey: String) {
                activeSyncMonitor.onListenerClosed(moveId, sourceKey)
            }

            override fun onPermissionDenied(moveId: String) {
                activeSyncMonitor.onPermissionDenied(moveId)
            }
        }

        val baseEnv = VariantEnvironment(
            networkMonitor = baseNetworkMonitor,
            authRepository = FirebaseAuthRepository(
                appContext = appContext,
                networkMonitor = baseNetworkMonitor,
                appScope = appScope,
            ),
            functionsClient = FirebaseFunctionsClient(
                appContext = appContext,
                networkMonitor = baseNetworkMonitor,
            ),
            moveRepository = FirestoreMoveRepository(
                provider = firestoreProvider,
                metadataSink = forwardingSink,
                appScope = appScope,
            ),
            memberRepository = FirestoreMemberRepository(
                provider = firestoreProvider,
                metadataSink = forwardingSink,
                appScope = appScope,
            ),
            personRepository = FirestorePersonRepository(
                provider = firestoreProvider,
                metadataSink = forwardingSink,
                appScope = appScope,
            ),
            spaceRepository = FirestoreSpaceRepository(
                provider = firestoreProvider,
                metadataSink = forwardingSink,
                appScope = appScope,
            ),
            boxRepository = FirestoreBoxRepository(
                provider = firestoreProvider,
                metadataSink = forwardingSink,
                appScope = appScope,
            ),
            taskRepository = FirestoreTaskRepository(
                provider = firestoreProvider,
                metadataSink = forwardingSink,
                appScope = appScope,
            ),
            budgetRepository = FirestoreBudgetRepository(
                provider = firestoreProvider,
                metadataSink = forwardingSink,
                appScope = appScope,
            ),
            cacheCleaner = firestoreProvider,
            devPassGateway = NoOpDevPassGateway,
        )

        val env = VariantEnvironmentFactory.wrap(
            appContext = appContext,
            appScope = appScope,
            clock = clock,
            sessionStore = sessionStore,
            base = baseEnv,
        )

        networkMonitor = env.networkMonitor
        activeSyncMonitor = SyncStatusMonitor(
            networkMonitor = networkMonitor,
            sessionStore = sessionStore,
            appScope = appScope,
        )
        syncStatusMonitor = activeSyncMonitor
        authRepository = env.authRepository
        functionsClient = env.functionsClient
        moveRepository = env.moveRepository
        memberRepository = env.memberRepository
        personRepository = env.personRepository
        spaceRepository = env.spaceRepository
        boxRepository = env.boxRepository
        taskRepository = env.taskRepository
        budgetRepository = env.budgetRepository
        devPassGateway = env.devPassGateway

        sessionCoordinator = SessionCoordinator(
            authRepository = authRepository,
            sessionStore = sessionStore,
            moveRepository = moveRepository,
            syncStatusMonitor = syncStatusMonitor,
            cacheCleaner = env.cacheCleaner,
            appScope = appScope,
        )

        firestoreProvider.ensureAppCheckInstalled()
    }

    fun close() {
        firestoreProvider.stopAllListeners()
        appScope.cancel()
    }
}
