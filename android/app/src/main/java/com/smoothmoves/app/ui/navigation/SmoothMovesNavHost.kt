package com.smoothmoves.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.smoothmoves.app.BuildConfig
import com.smoothmoves.app.R
import com.smoothmoves.app.ui.components.CenteredScreenPane
import com.smoothmoves.app.ui.components.EmptyStateSection
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

@Composable
fun SmoothMovesNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    startDestination: String = AppRoutes.HOME,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val activeTopLevel = TopLevelDestination.fromRoute(currentRoute)
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            SmoothMovesTopBar(
                currentRoute = currentRoute,
                isTopLevel = activeTopLevel != null || currentRoute == AppRoutes.AUTH || currentRoute == AppRoutes.MOVES,
                onNavigateUp = { navController.navigateUp() },
                onOpenPeopleSpaces = { navController.navigateSingleTop(AppRoutes.PEOPLE) },
                onOpenMoveSettings = { navController.navigateSingleTop(AppRoutes.MOVE_SETTINGS) },
                onOpenAccount = { navController.navigateSingleTop(AppRoutes.ACCOUNT) },
                showInMoveActions = activeTopLevel != null,
            )
        },
        bottomBar = {
            if (activeTopLevel != null) {
                SmoothMovesBottomBar(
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
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.empty_home_boxes,
                        bodyRes = R.string.empty_home_subtitle,
                        primaryActionRes = R.string.action_make_labels,
                        onPrimaryAction = { navController.navigateSingleTop(AppRoutes.LABELS) },
                    )
                }
            }
            composable(AppRoutes.BOXES) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.empty_boxes_title,
                        bodyRes = R.string.empty_boxes_subtitle,
                        primaryActionRes = R.string.action_make_labels,
                        onPrimaryAction = { navController.navigateSingleTop(AppRoutes.LABELS) },
                    )
                }
            }
            composable(AppRoutes.SCAN) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.empty_scan_title,
                        bodyRes = R.string.empty_scan_subtitle,
                    )
                }
            }
            composable(AppRoutes.PLAN) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.empty_plan_title,
                        bodyRes = R.string.empty_plan_subtitle,
                    )
                }
            }
            composable(AppRoutes.BUDGET) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.empty_budget_title,
                        bodyRes = R.string.empty_budget_subtitle,
                    )
                }
            }
            composable(
                route = AppRoutes.BOX_DETAIL,
                arguments = listOf(navArgument(AppRoutes.BOX_ID_ARG) { type = NavType.StringType }),
            ) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.title_box_details,
                        bodyRes = R.string.box_details_not_found,
                    )
                }
            }
            composable(AppRoutes.LABELS) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.title_labels,
                        bodyRes = R.string.empty_labels_subtitle,
                    )
                }
            }
            composable(AppRoutes.PEOPLE) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.title_people_spaces,
                        bodyRes = R.string.empty_people_spaces_subtitle,
                    )
                }
            }
            composable(AppRoutes.MOVE_SETTINGS) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.title_move_settings,
                        bodyRes = R.string.empty_move_settings_subtitle,
                    )
                }
            }
            composable(AppRoutes.MOVE_MEMBERS) {
                CenteredScreenPane {
                    EmptyStateSection(
                        titleRes = R.string.title_move_members,
                        bodyRes = R.string.empty_move_members_subtitle,
                    )
                }
            }
            composable(AppRoutes.ACCOUNT) {
                AccountScaffoldScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmoothMovesTopBar(
    currentRoute: String?,
    isTopLevel: Boolean,
    showInMoveActions: Boolean,
    onNavigateUp: () -> Unit,
    onOpenPeopleSpaces: () -> Unit,
    onOpenMoveSettings: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(titleResForRoute(currentRoute)),
                style = MaterialTheme.typography.titleLarge,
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
    selectedDestination: TopLevelDestination,
    onSelectDestination: (TopLevelDestination) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        TopLevelDestination.entries.forEach { destination ->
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
