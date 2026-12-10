package com.smoothmoves.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.smoothmoves.app.AppContainer
import com.smoothmoves.app.BuildConfig
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.data.repo.WriteFailure
import com.smoothmoves.app.data.repo.WriteFailureKind
import com.smoothmoves.app.data.session.AppSession
import com.smoothmoves.app.data.session.SyncState
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.feature.account.AccountRoute
import com.smoothmoves.app.feature.account.AccountViewModel
import com.smoothmoves.app.feature.auth.AuthRoute
import com.smoothmoves.app.feature.auth.AuthViewModel
import com.smoothmoves.app.feature.boxes.BoxDetailRoute
import com.smoothmoves.app.feature.boxes.BoxDetailViewModel
import com.smoothmoves.app.feature.boxes.BoxesRoute
import com.smoothmoves.app.feature.boxes.BoxesViewModel
import com.smoothmoves.app.feature.budget.BudgetRoute
import com.smoothmoves.app.feature.budget.BudgetViewModel
import com.smoothmoves.app.feature.dashboard.DashboardRoute
import com.smoothmoves.app.feature.dashboard.DashboardViewModel
import com.smoothmoves.app.feature.labels.LabelsMode
import com.smoothmoves.app.feature.labels.LabelsRoute
import com.smoothmoves.app.feature.labels.LabelsViewModel
import com.smoothmoves.app.feature.moves.ChooseMoveRoute
import com.smoothmoves.app.feature.moves.ChooseMoveViewModel
import com.smoothmoves.app.feature.moves.MoveSettingsRoute
import com.smoothmoves.app.feature.moves.MoveSettingsViewModel
import com.smoothmoves.app.feature.people.PeopleSpacesRoute
import com.smoothmoves.app.feature.people.PeopleSpacesViewModel
import com.smoothmoves.app.feature.plan.PlanRoute
import com.smoothmoves.app.feature.plan.PlanViewModel
import com.smoothmoves.app.feature.scan.ScanRoute
import com.smoothmoves.app.feature.scan.ScanViewModel
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.EmptyStateSection
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SyncChip
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmoothMovesAppRoot(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val session by container.sessionCoordinator.session.collectAsStateWithLifecycle()
    val syncState by container.syncStatusMonitor.syncState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    var pendingSignupJoinCode by rememberSaveable { mutableStateOf<String?>(null) }

    val devPassCallback: (() -> Unit)? = if (container.devPassGateway.isAvailable) {
        {
            coroutineScope.launch {
                container.devPassGateway.activateDevPass()
            }
        }
    } else {
        null
    }

    when (val activeSession = session) {
        AppSession.Restoring -> {
            val loadingDescription = stringResource(R.string.state_loading)
            Scaffold(
                modifier = modifier,
                containerColor = MaterialTheme.colorScheme.background,
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.semantics {
                            contentDescription = loadingDescription
                        },
                    )
                }
            }
        }

        AppSession.SignedOut -> {
            val authViewModel: AuthViewModel = viewModel(
                key = "auth_root",
                factory = AuthViewModel.factory(
                    authRepository = container.authRepository,
                    functionsClient = container.functionsClient,
                    networkMonitor = container.networkMonitor,
                    onSelectMove = container.sessionCoordinator::selectMove,
                    onPendingJoinCode = { pendingSignupJoinCode = it },
                    onSetSignupJoinHold = container.sessionCoordinator::setSignupJoinHold,
                ),
            )
            Scaffold(
                modifier = modifier,
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                    )
                },
            ) { innerPadding ->
                AuthRoute(
                    viewModel = authViewModel,
                    onDevPass = devPassCallback,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }

        is AppSession.ChoosingMove -> {
            val chooseViewModel: ChooseMoveViewModel = viewModel(
                key = "choose_${activeSession.user.uid}",
                factory = ChooseMoveViewModel.factory(
                    functionsClient = container.functionsClient,
                    networkMonitor = container.networkMonitor,
                    onSelectMove = container.sessionCoordinator::selectMove,
                    onSignOut = container.sessionCoordinator::signOutAndClearCache,
                    creatorInitialsProvider = {
                        activeSession.user.initials ?: Codes.deriveInitials(activeSession.user.displayName.orEmpty())
                    },
                    creatorNameProvider = { activeSession.user.displayName },
                ),
            )
            LaunchedEffect(pendingSignupJoinCode) {
                val pendingCode = pendingSignupJoinCode
                if (!pendingCode.isNullOrBlank()) {
                    pendingSignupJoinCode = null
                    chooseViewModel.applyPendingSignupJoinCode(pendingCode)
                }
            }
            Scaffold(
                modifier = modifier,
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.title_choose_move),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                    )
                },
            ) { innerPadding ->
                ChooseMoveRoute(
                    moves = activeSession.moves,
                    viewModel = chooseViewModel,
                    onDevPass = devPassCallback,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }

        is AppSession.InMove -> {
            val moveId = activeSession.activeMoveId
            val currentUid = activeSession.user.uid
            val activeRole = activeSession.role
            var requestedLabelsMode by rememberSaveable { mutableStateOf(LabelsMode.MAKE_SHEET) }

            SmoothMovesNavHost(
                modifier = modifier,
                role = activeRole,
                moveTitle = activeSession.activeMove?.name,
                syncState = syncState,
                showSyncChip = true,
                hasMultipleMoves = activeSession.moves.size > 1,
                onSwitchMove = {
                    coroutineScope.launch { container.sessionCoordinator.openMoveSwitcher() }
                },
                writeFailures = container.writeFailureFeed.writeFailures,
                homeContent = { navController ->
                    val dashboardVm: DashboardViewModel = viewModel(
                        key = "dashboard_${moveId}_${activeRole.name}",
                        factory = DashboardViewModel.factory(
                            moveId = moveId,
                            currentUid = currentUid,
                            clock = container.clock,
                            moveRepository = container.moveRepository,
                            memberRepository = container.memberRepository,
                            boxRepository = container.boxRepository,
                            personRepository = container.personRepository,
                            spaceRepository = container.spaceRepository,
                            taskRepository = container.taskRepository,
                            budgetRepository = container.budgetRepository,
                            role = activeRole,
                        ),
                    )
                    DashboardRoute(
                        viewModel = dashboardVm,
                        onOpenScan = { navController.navigateToTopLevel(TopLevelDestination.SCAN) },
                        onOpenMakeLabels = {
                            requestedLabelsMode = LabelsMode.MAKE_SHEET
                            navController.navigateSingleTop(AppRoutes.LABELS)
                        },
                        onOpenQuickAddBox = {
                            requestedLabelsMode = LabelsMode.QUICK_ADD
                            navController.navigateSingleTop(AppRoutes.LABELS)
                        },
                        onOpenBox = { boxId -> navController.navigateSingleTop(AppRoutes.boxDetail(boxId)) },
                        onOpenPlan = { navController.navigateToTopLevel(TopLevelDestination.PLAN) },
                        onOpenBudget = { navController.navigateToTopLevel(TopLevelDestination.BUDGET) },
                        onOpenMoveSettings = { navController.navigateSingleTop(AppRoutes.MOVE_SETTINGS) },
                    )
                },
                boxesContent = { navController ->
                    val boxesVm: BoxesViewModel = viewModel(
                        key = "boxes_${moveId}_${activeRole.name}",
                        factory = BoxesViewModel.factory(
                            moveId = moveId,
                            currentUid = currentUid,
                            boxRepository = container.boxRepository,
                            personRepository = container.personRepository,
                            spaceRepository = container.spaceRepository,
                            onOpenBox = { boxId -> navController.navigateSingleTop(AppRoutes.boxDetail(boxId)) },
                            role = activeRole,
                        ),
                    )
                    BoxesRoute(
                        viewModel = boxesVm,
                        onOpenBox = { boxId -> navController.navigateSingleTop(AppRoutes.boxDetail(boxId)) },
                        onOpenLabels = {
                            requestedLabelsMode = LabelsMode.MAKE_SHEET
                            navController.navigateSingleTop(AppRoutes.LABELS)
                        },
                    )
                },
                scanContent = { navController ->
                    val scanVm: ScanViewModel = viewModel(
                        key = "scan_$moveId",
                        factory = ScanViewModel.factory(
                            moveId = moveId,
                            currentUid = currentUid,
                            clock = container.clock,
                            boxRepository = container.boxRepository,
                            onOpenBox = { boxId -> navController.navigateSingleTop(AppRoutes.boxDetail(boxId)) },
                        ),
                    )
                    ScanRoute(
                        viewModel = scanVm,
                        onOpenBoxSetup = { boxId -> navController.navigateSingleTop(AppRoutes.boxDetail(boxId)) },
                    )
                },
                planContent = {
                    val planVm: PlanViewModel = viewModel(
                        key = "plan_${moveId}_${activeRole.name}",
                        factory = PlanViewModel.factory(
                            moveId = moveId,
                            currentUid = currentUid,
                            clock = container.clock,
                            moveRepository = container.moveRepository,
                            taskRepository = container.taskRepository,
                            personRepository = container.personRepository,
                            networkMonitor = container.networkMonitor,
                            role = activeRole,
                            boxRepository = container.boxRepository,
                        ),
                    )
                    PlanRoute(viewModel = planVm)
                },
                budgetContent = {
                    if (!activeRole.isHelper) {
                        val budgetVm: BudgetViewModel = viewModel(
                            key = "budget_$moveId",
                            factory = BudgetViewModel.factory(
                                moveId = moveId,
                                currentUid = currentUid,
                                clock = container.clock,
                                moveRepository = container.moveRepository,
                                budgetRepository = container.budgetRepository,
                                networkMonitor = container.networkMonitor,
                            ),
                        )
                        BudgetRoute(viewModel = budgetVm)
                    }
                },
                boxDetailContent = { boxId, navController ->
                    val detailVm: BoxDetailViewModel = viewModel(
                        key = "box_detail_${moveId}_${boxId}_${activeRole.name}",
                        factory = BoxDetailViewModel.factory(
                            moveId = moveId,
                            boxId = boxId,
                            currentUid = currentUid,
                            boxRepository = container.boxRepository,
                            personRepository = container.personRepository,
                            spaceRepository = container.spaceRepository,
                            memberRepository = container.memberRepository,
                            onBoxDeletedNavigateBack = { navController.navigateUp() },
                            role = activeRole,
                        ),
                    )
                    BoxDetailRoute(viewModel = detailVm)
                },
                labelsContent = { navController ->
                    val labelsVm: LabelsViewModel = viewModel(
                        key = "labels_$moveId",
                        factory = LabelsViewModel.factory(
                            moveId = moveId,
                            currentUid = currentUid,
                            boxRepository = container.boxRepository,
                            personRepository = container.personRepository,
                            spaceRepository = container.spaceRepository,
                            labelPdfExporter = container.labelPdfExporter,
                            memberRepository = container.memberRepository,
                            userInitialsFallback = activeSession.user.initials
                                ?: Codes.deriveInitials(activeSession.user.displayName.orEmpty()),
                            onBoxQuickCreated = { boxId ->
                                navController.popBackStack()
                                navController.navigateSingleTop(AppRoutes.boxDetail(boxId))
                            },
                        ),
                    )
                    LaunchedEffect(requestedLabelsMode) {
                        labelsVm.setMode(requestedLabelsMode)
                    }
                    LabelsRoute(viewModel = labelsVm)
                },
                peopleSpacesContent = {
                    val peopleVm: PeopleSpacesViewModel = viewModel(
                        key = "people_$moveId",
                        factory = PeopleSpacesViewModel.factory(
                            moveId = moveId,
                            currentUid = activeSession.user.uid,
                            personRepository = container.personRepository,
                            spaceRepository = container.spaceRepository,
                            boxRepository = container.boxRepository,
                            taskRepository = container.taskRepository,
                        ),
                    )
                    PeopleSpacesRoute(viewModel = peopleVm)
                },
                moveSettingsContent = {
                    val settingsVm: MoveSettingsViewModel = viewModel(
                        key = "settings_$moveId",
                        factory = MoveSettingsViewModel.factory(
                            moveId = moveId,
                            currentUid = activeSession.user.uid,
                            initialRole = activeSession.role,
                            hasMultipleMoves = activeSession.moves.size > 1,
                            moveRepository = container.moveRepository,
                            memberRepository = container.memberRepository,
                            functionsClient = container.functionsClient,
                            networkMonitor = container.networkMonitor,
                            onSwitchMove = container.sessionCoordinator::openMoveSwitcher,
                            onMoveExited = container.sessionCoordinator::handleMoveLeftOrDeleted,
                            clock = container.clock,
                            taskRepository = container.taskRepository,
                            boxRepository = container.boxRepository,
                        ),
                    )
                    MoveSettingsRoute(viewModel = settingsVm)
                },
                accountContent = {
                    val accountVm: AccountViewModel = viewModel(
                        key = "account_${activeSession.user.uid}",
                        factory = AccountViewModel.factory(
                            authRepository = container.authRepository,
                            functionsClient = container.functionsClient,
                            networkMonitor = container.networkMonitor,
                            onSignOutCleanup = container.sessionCoordinator::signOutAndClearCache,
                            onAccountDeletedCleanup = container.sessionCoordinator::completeAccountDeletionCleanup,
                        ),
                    )
                    AccountRoute(viewModel = accountVm)
                },
            )

            if (syncState == SyncState.AccessLost) {
                AccessLostDialog(
                    onAcknowledge = {
                        coroutineScope.launch {
                            container.sessionCoordinator.acknowledgeAccessLost(moveId)
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun SmoothMovesNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    startDestination: String = AppRoutes.HOME,
    role: MoveRole = MoveRole.MEMBER,
    moveTitle: String? = null,
    syncState: SyncState = SyncState.UpToDate,
    showSyncChip: Boolean = false,
    hasMultipleMoves: Boolean = false,
    onSwitchMove: (() -> Unit)? = null,
    writeFailures: Flow<WriteFailure> = emptyFlow(),
    homeContent: (@Composable (NavHostController) -> Unit)? = null,
    boxesContent: (@Composable (NavHostController) -> Unit)? = null,
    scanContent: (@Composable (NavHostController) -> Unit)? = null,
    planContent: (@Composable () -> Unit)? = null,
    budgetContent: (@Composable () -> Unit)? = null,
    boxDetailContent: (@Composable (String, NavHostController) -> Unit)? = null,
    labelsContent: (@Composable (NavHostController) -> Unit)? = null,
    peopleSpacesContent: (@Composable () -> Unit)? = null,
    moveSettingsContent: (@Composable () -> Unit)? = null,
    accountContent: (@Composable () -> Unit)? = null,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val activeTopLevel = TopLevelDestination.fromRoute(currentRoute)
    val snackbarHostState = remember { SnackbarHostState() }
    val writeFailedPermissionMsg = stringResource(R.string.write_failed_permission)
    val writeFailedRejectedMsg = stringResource(R.string.write_failed_rejected)
    val writeFailedGenericMsg = stringResource(R.string.write_failed_generic)

    LaunchedEffect(
        writeFailures,
        writeFailedPermissionMsg,
        writeFailedRejectedMsg,
        writeFailedGenericMsg,
    ) {
        writeFailures.collect { failure ->
            val msg = when (failure.kind) {
                WriteFailureKind.PERMISSION_DENIED -> writeFailedPermissionMsg
                WriteFailureKind.REJECTED_BY_SERVER -> writeFailedRejectedMsg
                WriteFailureKind.UNKNOWN -> writeFailedGenericMsg
            }
            snackbarHostState.showSnackbar(message = msg)
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            SmoothMovesTopBar(
                currentRoute = currentRoute,
                moveTitle = moveTitle,
                isTopLevel = activeTopLevel != null || currentRoute == AppRoutes.AUTH || currentRoute == AppRoutes.MOVES,
                showInMoveActions = activeTopLevel != null,
                showPeopleSpacesAction = !role.isHelper,
                syncState = syncState,
                showSyncChip = showSyncChip && activeTopLevel != null,
                hasMultipleMoves = hasMultipleMoves,
                onSwitchMove = onSwitchMove,
                onNavigateUp = { navController.navigateUp() },
                onOpenPeopleSpaces = { navController.navigateSingleTop(AppRoutes.PEOPLE) },
                onOpenMoveSettings = { navController.navigateSingleTop(AppRoutes.MOVE_SETTINGS) },
                onOpenAccount = { navController.navigateSingleTop(AppRoutes.ACCOUNT) },
            )
        },
        bottomBar = {
            if (activeTopLevel != null) {
                val visibleDestinations = remember(role) {
                    if (role.isHelper) {
                        TopLevelDestination.entries.filterNot { it == TopLevelDestination.BUDGET }
                    } else {
                        TopLevelDestination.entries
                    }
                }
                SmoothMovesBottomBar(
                    destinations = visibleDestinations,
                    selectedDestination = activeTopLevel,
                    onSelectDestination = { destination ->
                        navController.navigateToTopLevel(destination)
                    },
                )
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(AppRoutes.AUTH) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.title_sign_in,
                        bodyRes = R.string.empty_sign_in_subtitle,
                    )
                }
            }
            composable(AppRoutes.MOVES) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.title_choose_move,
                        bodyRes = R.string.empty_choose_move_subtitle,
                    )
                }
            }
            composable(AppRoutes.HOME) {
                InMoveTabGate(syncState = syncState) {
                    if (homeContent != null) {
                        homeContent(navController)
                    } else {
                        CenteredScreenPane {
                            EmptyStateSection(
                                titleRes = R.string.empty_home_boxes,
                                bodyRes = R.string.empty_home_subtitle,
                                primaryActionRes = R.string.action_make_labels,
                                onPrimaryAction = { navController.navigateSingleTop(AppRoutes.LABELS) },
                            )
                        }
                    }
                }
            }
            composable(AppRoutes.BOXES) {
                InMoveTabGate(syncState = syncState) {
                    if (boxesContent != null) {
                        boxesContent(navController)
                    } else {
                        CenteredScreenPane {
                            EmptyStateSection(
                                titleRes = R.string.empty_boxes_title,
                                bodyRes = R.string.empty_boxes_subtitle,
                                primaryActionRes = R.string.action_make_labels,
                                onPrimaryAction = { navController.navigateSingleTop(AppRoutes.LABELS) },
                            )
                        }
                    }
                }
            }
            composable(AppRoutes.SCAN) {
                if (scanContent != null) {
                    scanContent(navController)
                } else {
                    CenteredScreenPane {
                        EmptyStateSection(
                            titleRes = R.string.empty_scan_title,
                            bodyRes = R.string.empty_scan_subtitle,
                        )
                    }
                }
            }
            composable(AppRoutes.PLAN) {
                InMoveTabGate(syncState = syncState) {
                    if (planContent != null) {
                        planContent()
                    } else {
                        CenteredScreenPane {
                            EmptyStateSection(
                                titleRes = R.string.empty_plan_title,
                                bodyRes = R.string.empty_plan_subtitle,
                            )
                        }
                    }
                }
            }
            composable(AppRoutes.BUDGET) {
                InMoveTabGate(syncState = syncState) {
                    if (budgetContent != null) {
                        budgetContent()
                    } else {
                        CenteredScreenPane {
                            EmptyStateSection(
                                titleRes = R.string.empty_budget_title,
                                bodyRes = R.string.empty_budget_subtitle,
                            )
                        }
                    }
                }
            }
            composable(
                route = AppRoutes.BOX_DETAIL,
                arguments = listOf(navArgument(AppRoutes.BOX_ID_ARG) { type = NavType.StringType }),
            ) { entry ->
                val boxId = entry.arguments?.getString(AppRoutes.BOX_ID_ARG).orEmpty()
                if (boxDetailContent != null && boxId.isNotEmpty()) {
                    boxDetailContent(boxId, navController)
                } else {
                    CenteredScreenPane {
                        EmptyStateSection(
                            titleRes = R.string.title_box_details,
                            bodyRes = R.string.box_details_not_found,
                        )
                    }
                }
            }
            composable(AppRoutes.LABELS) {
                if (labelsContent != null) {
                    labelsContent(navController)
                } else {
                    CenteredScreenPane {
                        EmptyStateSection(
                            titleRes = R.string.title_labels,
                            bodyRes = R.string.empty_labels_subtitle,
                        )
                    }
                }
            }
            composable(AppRoutes.PEOPLE) {
                if (peopleSpacesContent != null) {
                    peopleSpacesContent()
                } else {
                    CenteredScreenPane {
                        EmptyStateSection(
                            titleRes = R.string.title_people_spaces,
                            bodyRes = R.string.empty_people_spaces_subtitle,
                        )
                    }
                }
            }
            composable(AppRoutes.MOVE_SETTINGS) {
                if (moveSettingsContent != null) {
                    moveSettingsContent()
                } else {
                    CenteredScreenPane {
                        EmptyStateSection(
                            titleRes = R.string.title_move_settings,
                            bodyRes = R.string.empty_move_settings_subtitle,
                        )
                    }
                }
            }
            composable(AppRoutes.MOVE_MEMBERS) {
                if (moveSettingsContent != null) {
                    moveSettingsContent()
                } else {
                    CenteredScreenPane {
                        EmptyStateSection(
                            titleRes = R.string.title_move_members,
                            bodyRes = R.string.empty_move_members_subtitle,
                        )
                    }
                }
            }
            composable(AppRoutes.ACCOUNT) {
                if (accountContent != null) {
                    accountContent()
                } else {
                    AccountScaffoldScreen()
                }
            }
        }
    }
}

@Composable
private fun InMoveTabGate(
    syncState: SyncState,
    content: @Composable () -> Unit,
) {
    if (syncState == SyncState.InitialLoad) {
        CenteredScreenPane {
            SectionCard {
                Text(
                    text = stringResource(R.string.sync_downloading),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    } else {
        content()
    }
}

@Composable
private fun AccessLostDialog(
    onAcknowledge: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onAcknowledge,
        title = { Text(text = stringResource(R.string.access_lost_title)) },
        text = { Text(text = stringResource(R.string.access_lost_body)) },
        confirmButton = {
            TextButton(
                onClick = onAcknowledge,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.floor,
                ),
            ) {
                Text(text = stringResource(R.string.action_continue_to_moves))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmoothMovesTopBar(
    currentRoute: String?,
    moveTitle: String?,
    isTopLevel: Boolean,
    showInMoveActions: Boolean,
    showPeopleSpacesAction: Boolean,
    syncState: SyncState,
    showSyncChip: Boolean,
    hasMultipleMoves: Boolean,
    onSwitchMove: (() -> Unit)?,
    onNavigateUp: () -> Unit,
    onOpenPeopleSpaces: () -> Unit,
    onOpenMoveSettings: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val resolvedTitle = if (currentRoute == AppRoutes.HOME && !moveTitle.isNullOrBlank()) {
        moveTitle
    } else {
        stringResource(titleResForRoute(currentRoute))
    }

    TopAppBar(
        title = {
            Text(
                text = resolvedTitle,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (!isTopLevel) {
                IconButton(
                    onClick = onNavigateUp,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SmoothMovesTargets.floor,
                        minHeight = SmoothMovesTargets.floor,
                    ),
                ) {
                    Icon(
                        painter = painterResource(SmoothMovesIcons.ArrowBack),
                        contentDescription = stringResource(R.string.action_navigate_up),
                    )
                }
            }
        },
        actions = {
            if (showInMoveActions) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.targetGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showSyncChip) {
                        SyncChip(syncState = syncState)
                    }
                    if (hasMultipleMoves && onSwitchMove != null) {
                        IconButton(
                            onClick = onSwitchMove,
                            modifier = Modifier.defaultMinSize(
                                minWidth = SmoothMovesTargets.floor,
                                minHeight = SmoothMovesTargets.floor,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(SmoothMovesIcons.Sync),
                                contentDescription = stringResource(R.string.action_switch_move),
                            )
                        }
                    }
                    if (showPeopleSpacesAction) {
                        IconButton(
                            onClick = onOpenPeopleSpaces,
                            modifier = Modifier.defaultMinSize(
                                minWidth = SmoothMovesTargets.floor,
                                minHeight = SmoothMovesTargets.floor,
                            ),
                        ) {
                            Icon(
                                painter = painterResource(SmoothMovesIcons.Person),
                                contentDescription = stringResource(R.string.action_open_people_spaces),
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenMoveSettings,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(SmoothMovesIcons.Settings),
                            contentDescription = stringResource(R.string.action_open_move_settings),
                        )
                    }
                    IconButton(
                        onClick = onOpenAccount,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SmoothMovesTargets.floor,
                            minHeight = SmoothMovesTargets.floor,
                        ),
                    ) {
                        Icon(
                            painter = painterResource(SmoothMovesIcons.Account),
                            contentDescription = stringResource(R.string.action_open_account),
                        )
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
private fun SmoothMovesBottomBar(
    destinations: List<TopLevelDestination>,
    selectedDestination: TopLevelDestination,
    onSelectDestination: (TopLevelDestination) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        destinations.forEach { destination ->
            val isSelected = destination == selectedDestination
            NavigationBarItem(
                selected = isSelected,
                onClick = { onSelectDestination(destination) },
                modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                icon = {
                    Icon(
                        painter = painterResource(destination.iconRes),
                        contentDescription = null,
                    )
                },
                label = {
                    Text(
                        text = stringResource(destination.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
            )
        }
    }
}

@Composable
private fun AccountScaffoldScreen() {
    CenteredScreenPane {
        SectionCard {
            Text(
                text = stringResource(R.string.title_account),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (BuildConfig.BUILD_TYPE != RELEASE_BUILD_TYPE) {
                Text(
                    text = stringResource(
                        R.string.account_version_format,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.BUILD_TYPE,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val RELEASE_BUILD_TYPE = "release"

@StringRes
private fun titleResForRoute(route: String?): Int = when (route) {
    AppRoutes.AUTH -> R.string.title_sign_in
    AppRoutes.MOVES -> R.string.title_choose_move
    AppRoutes.HOME -> R.string.app_name
    AppRoutes.BOXES -> R.string.title_boxes
    AppRoutes.SCAN -> R.string.title_scan
    AppRoutes.PLAN -> R.string.title_plan
    AppRoutes.BUDGET -> R.string.title_budget
    AppRoutes.BOX_DETAIL -> R.string.title_box_details
    AppRoutes.LABELS -> R.string.title_labels
    AppRoutes.PEOPLE -> R.string.title_people_spaces
    AppRoutes.MOVE_SETTINGS -> R.string.title_move_settings
    AppRoutes.MOVE_MEMBERS -> R.string.title_move_members
    AppRoutes.ACCOUNT -> R.string.title_account
    else -> R.string.app_name
}

fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

fun NavHostController.navigateSingleTop(route: String) {
    navigate(route) {
        launchSingleTop = true
    }
}
