package com.smoothmoves.app.feature.people

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.ui.components.PersonColorAvatar
import com.smoothmoves.app.ui.components.PrimaryActionButton
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SpaceColorBadge
import com.smoothmoves.app.ui.components.personDisplayName
import com.smoothmoves.app.ui.components.spaceDisplayName
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets

@Composable
fun PeopleSpacesRoute(
    viewModel: PeopleSpacesViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PeopleSpacesScreen(
        state = state,
        onSelectTab = viewModel::selectTab,
        onToggleShowArchived = viewModel::setShowArchived,
        onOpenAddPerson = viewModel::openAddPerson,
        onOpenEditPerson = viewModel::openEditPerson,
        onArchivePerson = viewModel::archivePerson,
        onRestorePerson = viewModel::restorePerson,
        onUpdatePersonDraft = viewModel::updatePersonDraft,
        onDismissPersonForm = viewModel::dismissPersonForm,
        onSavePersonForm = viewModel::savePersonForm,
        onOpenAddSpace = viewModel::openAddSpace,
        onOpenEditSpace = viewModel::openEditSpace,
        onArchiveSpace = viewModel::archiveSpace,
        onRestoreSpace = viewModel::restoreSpace,
        onUpdateSpaceDraft = viewModel::updateSpaceDraft,
        onDismissSpaceForm = viewModel::dismissSpaceForm,
        onSaveSpaceForm = viewModel::saveSpaceForm,
        onUndoArchive = viewModel::undoPendingArchive,
        onArchiveSnackbarDismissed = viewModel::clearPendingArchiveUndo,
        modifier = modifier,
    )
}

@Composable
fun PeopleSpacesScreen(
    state: PeopleSpacesUiState,
    onSelectTab: (PeopleSpacesTab) -> Unit,
    onToggleShowArchived: (Boolean) -> Unit,
    onOpenAddPerson: () -> Unit,
    onOpenEditPerson: (Person) -> Unit,
    onArchivePerson: (Person) -> Unit,
    onRestorePerson: (String) -> Unit,
    onUpdatePersonDraft: (PersonFormDraft) -> Unit,
    onDismissPersonForm: () -> Unit,
    onSavePersonForm: () -> Unit,
    onOpenAddSpace: () -> Unit,
    onOpenEditSpace: (Space) -> Unit,
    onArchiveSpace: (Space) -> Unit,
    onRestoreSpace: (String) -> Unit,
    onUpdateSpaceDraft: (SpaceFormDraft) -> Unit,
    onDismissSpaceForm: () -> Unit,
    onSaveSpaceForm: () -> Unit,
    onUndoArchive: () -> Unit,
    onArchiveSnackbarDismissed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)
    val pendingUndo = state.pendingArchiveUndo
    val archivedMessage = when (pendingUndo) {
        is ArchiveUndoEvent.PersonArchived -> stringResource(R.string.snackbar_person_archived, pendingUndo.displayName)
        is ArchiveUndoEvent.SpaceArchived -> stringResource(R.string.snackbar_space_archived, pendingUndo.displayName)
        null -> null
    }

    LaunchedEffect(pendingUndo?.eventId) {
        if (pendingUndo != null && archivedMessage != null) {
            val result = snackbarHostState.showSnackbar(
                message = archivedMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long, // 10 seconds (>= 8 s, G22)
            )
            if (result == SnackbarResult.ActionPerformed) {
                onUndoArchive()
            } else {
                onArchiveSnackbarDismissed()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = SmoothMovesSpacing.maxContentWidth)
                    .fillMaxSize()
                    .padding(
                        horizontal = SmoothMovesSpacing.screenGutter,
                        vertical = SmoothMovesSpacing.md,
                    ),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
            ) {
                PeopleSpacesHeaderControls(
                    selectedTab = state.selectedTab,
                    showArchived = state.showArchived,
                    onSelectTab = onSelectTab,
                    onToggleShowArchived = onToggleShowArchived,
                )

                Box(modifier = Modifier.weight(1f)) {
                    when (state.selectedTab) {
                        PeopleSpacesTab.PEOPLE -> PeopleListContent(
                            rows = state.visiblePeople,
                            onEdit = onOpenEditPerson,
                            onArchive = onArchivePerson,
                            onRestore = onRestorePerson,
                        )
                        PeopleSpacesTab.SPACES -> SpacesListContent(
                            rows = state.visibleSpaces,
                            onEdit = onOpenEditSpace,
                            onArchive = onArchiveSpace,
                            onRestore = onRestoreSpace,
                        )
                    }
                }

                PrimaryActionButton(
                    labelRes = if (state.selectedTab == PeopleSpacesTab.PEOPLE) {
                        R.string.action_add_person
                    } else {
                        R.string.action_add_space
                    },
                    onClick = {
                        if (state.selectedTab == PeopleSpacesTab.PEOPLE) {
                            onOpenAddPerson()
                        } else {
                            onOpenAddSpace()
                        }
                    },
                )
            }
        }
    }

    state.personDraft?.let { draft ->
        PersonEditorFormDialog(
            draft = draft,
            hasDuplicateNameWarning = state.hasDuplicatePersonNameWarning,
            onDraftChange = onUpdatePersonDraft,
            onDismiss = onDismissPersonForm,
            onSave = onSavePersonForm,
        )
    }

    state.spaceDraft?.let { draft ->
        SpaceEditorFormDialog(
            draft = draft,
            hasDuplicateNameWarning = state.hasDuplicateSpaceNameWarning,
            takenSpaceIcons = state.takenSpaceIcons,
            onDraftChange = onUpdateSpaceDraft,
            onDismiss = onDismissSpaceForm,
            onSave = onSaveSpaceForm,
        )
    }
}

@Composable
private fun PeopleSpacesHeaderControls(
    selectedTab: PeopleSpacesTab,
    showArchived: Boolean,
    onSelectTab: (PeopleSpacesTab) -> Unit,
    onToggleShowArchived: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            PeopleSpacesTab.entries.forEachIndexed { index, tab ->
                val labelRes = if (tab == PeopleSpacesTab.PEOPLE) {
                    R.string.people_tab_people
                } else {
                    R.string.people_tab_spaces
                }
                SegmentedButton(
                    selected = selectedTab == tab,
                    onClick = { onSelectTab(tab) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = PeopleSpacesTab.entries.size),
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                    label = { Text(text = stringResource(labelRes)) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            FilterChip(
                selected = showArchived,
                onClick = { onToggleShowArchived(!showArchived) },
                modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                label = { Text(text = stringResource(R.string.people_show_archived)) },
            )
        }
    }
}

@Composable
private fun PeopleListContent(
    rows: List<PersonRowItem>,
    onEdit: (Person) -> Unit,
    onArchive: (Person) -> Unit,
    onRestore: (String) -> Unit,
) {
    if (rows.isEmpty()) {
        SectionCard {
            Text(
                text = stringResource(R.string.people_empty_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.people_empty_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        val memberRows = remember(rows) { rows.filter { it.person.isMemberRole } }
        val helperRows = remember(rows) { rows.filterNot { it.person.isMemberRole } }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            contentPadding = PaddingValues(vertical = SmoothMovesSpacing.xs),
        ) {
            if (memberRows.isNotEmpty()) {
                item(key = "section_members") {
                    Text(
                        text = stringResource(R.string.people_section_members),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(
                    items = memberRows,
                    key = { it.person.id },
                ) { item ->
                    PersonRowCard(
                        item = item,
                        onEdit = { onEdit(item.person) },
                        onArchive = { onArchive(item.person) },
                        onRestore = { onRestore(item.person.id) },
                    )
                }
            }
            if (helperRows.isNotEmpty()) {
                item(key = "section_helpers") {
                    Text(
                        text = stringResource(R.string.people_section_helpers),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(
                    items = helperRows,
                    key = { it.person.id },
                ) { item ->
                    PersonRowCard(
                        item = item,
                        onEdit = { onEdit(item.person) },
                        onArchive = { onArchive(item.person) },
                        onRestore = { onRestore(item.person.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SpacesListContent(
    rows: List<SpaceRowItem>,
    onEdit: (Space) -> Unit,
    onArchive: (Space) -> Unit,
    onRestore: (String) -> Unit,
) {
    if (rows.isEmpty()) {
        SectionCard {
            Text(
                text = stringResource(R.string.spaces_empty_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.spaces_empty_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            contentPadding = PaddingValues(vertical = SmoothMovesSpacing.xs),
        ) {
            items(
                items = rows,
                key = { it.space.id },
            ) { item ->
                SpaceRowCard(
                    item = item,
                    onEdit = { onEdit(item.space) },
                    onArchive = { onArchive(item.space) },
                    onRestore = { onRestore(item.space.id) },
                )
            }
        }
    }
}

@Composable
private fun PersonRowCard(
    item: PersonRowItem,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val baseName = personDisplayName(item.person)
    val fullTitle = if (item.isLinkedToCurrentUser) {
        stringResource(R.string.person_me_badge, baseName)
    } else {
        baseName
    }
    val countsSubtitle = stringResource(
        R.string.person_counts_format,
        item.assignedBoxCount,
        item.assignedTaskCount,
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = SmoothMovesSpacing.cardPadding,
                    vertical = SmoothMovesSpacing.listRowVerticalPadding,
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PersonColorAvatar(
                    initials = item.person.initials,
                    colorKey = item.person.color,
                )
                Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs)) {
                    Text(
                        text = fullTitle,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = countsSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            RowOverflowMenu(
                targetName = item.person.name,
                isArchived = item.person.isArchived,
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                onEdit = onEdit,
                onArchive = onArchive,
                onRestore = onRestore,
            )
        }
    }
}

@Composable
private fun SpaceRowCard(
    item: SpaceRowItem,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val title = spaceDisplayName(item.space)
    val kindLabel = stringResource(spaceKindLabelRes(item.space.kind))
    val subtitle = stringResource(
        R.string.space_counts_format,
        kindLabel,
        item.assignedBoxCount,
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = SmoothMovesSpacing.cardPadding,
                    vertical = SmoothMovesSpacing.listRowVerticalPadding,
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpaceColorBadge(
                    iconRes = SmoothMovesIcons.forSpaceIcon(item.space.icon),
                    colorKey = item.space.color,
                )
                Column(verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            RowOverflowMenu(
                targetName = item.space.name,
                isArchived = item.space.isArchived,
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                onEdit = onEdit,
                onArchive = onArchive,
                onRestore = onRestore,
            )
        }
    }
}

@Composable
private fun RowOverflowMenu(
    targetName: String,
    isArchived: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
) {
    Box {
        IconButton(
            onClick = { onExpandedChange(true) },
            modifier = Modifier.defaultMinSize(
                minWidth = SmoothMovesTargets.floor,
                minHeight = SmoothMovesTargets.floor,
            ),
        ) {
            Icon(
                painter = painterResource(SmoothMovesIcons.MoreVert),
                contentDescription = stringResource(R.string.action_more_options_for, targetName),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
        ) {
            DropdownMenuItem(
                text = { Text(text = stringResource(R.string.action_edit)) },
                onClick = {
                    onExpandedChange(false)
                    onEdit()
                },
            )
            if (isArchived) {
                DropdownMenuItem(
                    text = { Text(text = stringResource(R.string.action_restore)) },
                    onClick = {
                        onExpandedChange(false)
                        onRestore()
                    },
                )
            } else {
                DropdownMenuItem(
                    text = { Text(text = stringResource(R.string.action_archive)) },
                    onClick = {
                        onExpandedChange(false)
                        onArchive()
                    },
                )
            }
        }
    }
}
