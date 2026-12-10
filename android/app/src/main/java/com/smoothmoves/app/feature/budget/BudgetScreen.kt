package com.smoothmoves.app.feature.budget

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smoothmoves.app.R
import com.smoothmoves.app.core.Money
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.rules.BudgetPresetMode
import com.smoothmoves.app.domain.rules.BudgetThresholdState
import com.smoothmoves.app.domain.rules.CategorySpendSummary
import com.smoothmoves.app.domain.rules.MoveDistancePreset
import com.smoothmoves.app.ui.components.EmptyStateSection
import com.smoothmoves.app.ui.components.PrimaryActionButton
import com.smoothmoves.app.ui.components.SectionCard
import com.smoothmoves.app.ui.components.SpaceColorBadge
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import com.smoothmoves.app.ui.theme.SmoothMovesThemeTokens

@Composable
fun BudgetRoute(
    viewModel: BudgetViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BudgetScreen(
        state = state,
        onDismissSetTotalPrompt = viewModel::dismissSetTotalPromptCard,
        onOpenSetTotalDialog = viewModel::openSetTotalBudgetDialog,
        onDismissSetTotalDialog = viewModel::dismissSetTotalBudgetDialog,
        onTotalBudgetInputChange = viewModel::onTotalBudgetInputChange,
        onBudgetPresetModeChange = viewModel::onBudgetPresetModeChange,
        onMoveDistancePresetChange = viewModel::onMoveDistancePresetChange,
        onSaveTotalBudget = viewModel::saveTotalBudget,
        onClearTotalBudget = viewModel::clearTotalBudget,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onCategoryFilterChange = viewModel::onCategoryFilterChange,
        onClearExpenseFilters = viewModel::clearExpenseFilters,
        onOpenAddCategory = viewModel::openAddCategoryForm,
        onOpenEditCategory = viewModel::openEditCategoryForm,
        onCategoryDraftChange = viewModel::updateCategoryFormDraft,
        onRequestDeleteOpenCategory = viewModel::requestDeleteOpenCategory,
        onDismissCategoryDeleteConfirm = viewModel::dismissPendingCategoryDelete,
        onConfirmDeleteCategoryMovingExpenses = viewModel::confirmDeleteCategoryMovingExpenses,
        onDismissCategoryForm = viewModel::dismissCategoryForm,
        onSaveCategoryForm = viewModel::saveCategoryForm,
        onOpenAddExpense = viewModel::openAddExpenseForm,
        onOpenEditExpense = viewModel::openEditExpenseForm,
        onExpenseDraftChange = viewModel::updateExpenseFormDraft,
        onDeleteOpenExpense = viewModel::deleteOpenExpense,
        onDismissExpenseForm = viewModel::dismissExpenseForm,
        onSaveExpenseForm = viewModel::saveExpenseForm,
        onUndo = viewModel::undoPendingAction,
        onUndoDismissed = viewModel::clearPendingUndo,
        onSaveFeedbackConsumed = viewModel::clearSaveFeedback,
        modifier = modifier,
    )
}

@Composable
fun BudgetScreen(
    state: BudgetUiState,
    onDismissSetTotalPrompt: () -> Unit,
    onOpenSetTotalDialog: () -> Unit,
    onDismissSetTotalDialog: () -> Unit,
    onTotalBudgetInputChange: (String) -> Unit,
    onSaveTotalBudget: () -> Unit,
    onClearTotalBudget: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    onClearExpenseFilters: () -> Unit,
    onOpenAddCategory: () -> Unit,
    onOpenEditCategory: (Category) -> Unit,
    onCategoryDraftChange: (CategoryFormDraft) -> Unit,
    onRequestDeleteOpenCategory: () -> Unit,
    onDismissCategoryDeleteConfirm: () -> Unit,
    onConfirmDeleteCategoryMovingExpenses: () -> Unit,
    onDismissCategoryForm: () -> Unit,
    onSaveCategoryForm: () -> Unit,
    onOpenAddExpense: () -> Unit,
    onOpenEditExpense: (Expense) -> Unit,
    onExpenseDraftChange: (ExpenseFormDraft) -> Unit,
    onDeleteOpenExpense: () -> Unit,
    onDismissExpenseForm: () -> Unit,
    onSaveExpenseForm: () -> Unit,
    onUndo: () -> Unit,
    onUndoDismissed: () -> Unit,
    onSaveFeedbackConsumed: () -> Unit = {},
    onBudgetPresetModeChange: (BudgetPresetMode) -> Unit = {},
    onMoveDistancePresetChange: (MoveDistancePreset) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)

    val undoMessage = when (val pending = state.pendingUndo) {
        is BudgetUndoAction.CategoryDeleted -> stringResource(
            R.string.snackbar_category_deleted,
            pending.deletedCategory.name,
        )
        is BudgetUndoAction.ExpenseDeleted -> {
            val formattedAmount = Money.formatCurrency(
                pending.deletedExpense.amountMinor,
                locale = state.locale,
                currencyCode = state.currencyCode,
            )
            stringResource(R.string.snackbar_expense_deleted, formattedAmount)
        }
        null -> null
    }
    val saveFeedbackText = state.saveFeedbackRes?.let { stringResource(it) }

    LaunchedEffect(state.pendingUndo?.eventId) {
        if (state.pendingUndo != null && undoMessage != null) {
            val res = snackbarHostState.showSnackbar(
                message = undoMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (res == SnackbarResult.ActionPerformed) onUndo() else onUndoDismissed()
        }
    }

    LaunchedEffect(state.saveFeedbackRes) {
        if (state.saveFeedbackRes != null && saveFeedbackText != null && state.pendingUndo == null) {
            snackbarHostState.showSnackbar(
                message = saveFeedbackText,
                duration = SnackbarDuration.Short,
            )
            onSaveFeedbackConsumed()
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
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = SmoothMovesSpacing.maxContentWidth)
                    .fillMaxSize()
                    .padding(horizontal = SmoothMovesSpacing.screenGutter),
                verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
                contentPadding = PaddingValues(vertical = SmoothMovesSpacing.md),
            ) {
                if (state.showSetTotalPromptCard) {
                    item(key = "set_total_prompt_card") {
                        DismissibleSetTotalBudgetCard(
                            onSetTotal = onOpenSetTotalDialog,
                            onDismissPrompt = onDismissSetTotalPrompt,
                        )
                    }
                }

                item(key = "budget_summary_card") {
                    BudgetSummarySectionCard(
                        state = state,
                        onOpenSetTotalDialog = onOpenSetTotalDialog,
                        onOpenAddExpense = onOpenAddExpense,
                    )
                }

                item(key = "categories_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SmoothMovesSpacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.budget_categories_heading),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        OutlinedButton(
                            onClick = onOpenAddCategory,
                            modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                        ) {
                            Text(text = stringResource(R.string.action_add_category))
                        }
                    }
                }

                items(
                    items = state.categorySummaries,
                    key = { "cat_${it.category.id}" },
                ) { catSummary ->
                    CategorySummaryRowCard(
                        item = catSummary,
                        locale = state.locale,
                        currencyCode = state.currencyCode,
                        onClick = { onOpenEditCategory(catSummary.category) },
                    )
                }

                item(key = "expenses_header_and_filters") {
                    ExpensesFilterHeaderSection(
                        state = state,
                        onSearchQueryChange = onSearchQueryChange,
                        onCategoryFilterChange = onCategoryFilterChange,
                    )
                }

                when {
                    state.allExpensesCount == 0 -> {
                        item(key = "expenses_empty") {
                            EmptyStateSection(
                                titleRes = R.string.expenses_empty_title,
                                bodyRes = R.string.expenses_empty_body,
                                primaryActionRes = R.string.action_add_expense,
                                onPrimaryAction = onOpenAddExpense,
                            )
                        }
                    }
                    state.visibleExpensesCount == 0 && state.hasActiveExpenseFilters -> {
                        item(key = "expenses_no_matches") {
                            SectionCard {
                                Text(
                                    text = stringResource(R.string.expenses_no_matching_title),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = stringResource(R.string.expenses_no_matching_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = onClearExpenseFilters,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = SmoothMovesTargets.tier2),
                                ) {
                                    Text(text = stringResource(R.string.action_clear_filters))
                                }
                            }
                        }
                    }
                    else -> {
                        state.expenseGroupsByDate.forEach { group ->
                            item(key = "exp_date_${group.dateIso}") {
                                Text(
                                    text = group.dateIso,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = SmoothMovesSpacing.xs),
                                )
                            }
                            items(
                                items = group.expenses,
                                key = { "exp_${it.id}" },
                            ) { expense ->
                                ExpenseRowCard(
                                    expense = expense,
                                    category = state.categoriesById[expense.categoryId],
                                    locale = state.locale,
                                    currencyCode = state.currencyCode,
                                    onClick = { onOpenEditExpense(expense) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showSetTotalDialog) {
        SetBudgetTotalDialog(
            amountInput = state.totalBudgetInput,
            currencyCode = state.currencyCode,
            hasExistingTotal = (state.move?.budgetTotalMinor ?: 0L) > 0L,
            parseError = state.totalBudgetError,
            onAmountInputChange = onTotalBudgetInputChange,
            onClearTotal = onClearTotalBudget,
            onDismiss = onDismissSetTotalDialog,
            onSave = onSaveTotalBudget,
            locale = state.locale,
            presetMode = state.budgetPresetMode,
            distancePreset = state.moveDistancePreset,
            calculatedPreview = state.calculatedPreviewAllocations,
            onPresetModeChange = onBudgetPresetModeChange,
            onDistancePresetChange = onMoveDistancePresetChange,
        )
    }

    state.openCategoryDraft?.let { draft ->
        CategoryEditorFormDialog(
            draft = draft,
            currencyCode = state.currencyCode,
            onDraftChange = onCategoryDraftChange,
            onRequestDelete = if (draft.canDelete) onRequestDeleteOpenCategory else null,
            onDismiss = onDismissCategoryForm,
            onSave = onSaveCategoryForm,
        )
    }

    state.pendingCategoryDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = onDismissCategoryDeleteConfirm,
            title = {
                Text(
                    text = stringResource(
                        R.string.confirm_move_expenses_delete_title,
                        pending.category.name,
                    ),
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.confirm_move_expenses_delete_body,
                        pending.expenseCount,
                        pending.category.name,
                    ),
                )
            },
            dismissButton = {
                TextButton(onClick = onDismissCategoryDeleteConfirm) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDeleteCategoryMovingExpenses,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(
                        text = stringResource(
                            R.string.action_move_expenses_and_delete,
                            pending.expenseCount,
                        ),
                    )
                }
            },
        )
    }

    state.openExpenseDraft?.let { draft ->
        ExpenseEditorFormDialog(
            draft = draft,
            categories = state.categories,
            currencyCode = state.currencyCode,
            today = state.today,
            onDraftChange = onExpenseDraftChange,
            onDeleteExpense = if (draft.isEditMode) onDeleteOpenExpense else null,
            onDismiss = onDismissExpenseForm,
            onSave = onSaveExpenseForm,
        )
    }
}

@Composable
private fun DismissibleSetTotalBudgetCard(
    onSetTotal: () -> Unit,
    onDismissPrompt: () -> Unit,
) {
    SectionCard {
        Text(
            text = stringResource(R.string.budget_set_total_card_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.budget_set_total_card_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            Button(
                onClick = onSetTotal,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_set_total_budget))
            }
            TextButton(
                onClick = onDismissPrompt,
                modifier = Modifier.defaultMinSize(
                    minWidth = SmoothMovesTargets.floor,
                    minHeight = SmoothMovesTargets.tier2,
                ),
            ) {
                Text(text = stringResource(R.string.action_dismiss_budget_prompt))
            }
        }
    }
}

@Composable
private fun BudgetSummarySectionCard(
    state: BudgetUiState,
    onOpenSetTotalDialog: () -> Unit,
    onOpenAddExpense: () -> Unit,
) {
    val extended = SmoothMovesThemeTokens.extendedColors
    val summary = state.summary
    val budgetTotalMinor = summary.budgetTotalMinor?.takeIf { it > 0L }
    val hasTotal = budgetTotalMinor != null

    val totalText = if (budgetTotalMinor != null) {
        stringResource(
            R.string.budget_total_value_format,
            Money.formatCurrency(budgetTotalMinor, locale = state.locale, currencyCode = state.currencyCode),
        )
    } else {
        stringResource(R.string.budget_total_unset_value)
    }
    val spentFormatted = Money.formatCurrency(summary.spentMinor, locale = state.locale, currencyCode = state.currencyCode)
    val plannedFormatted = Money.formatCurrency(summary.plannedTotalMinor, locale = state.locale, currencyCode = state.currencyCode)

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.budget_summary_heading),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onOpenSetTotalDialog,
                modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
            ) {
                val actionRes = if (hasTotal) {
                    R.string.action_change_total_budget
                } else {
                    R.string.action_set_total_budget
                }
                Text(text = stringResource(actionRes))
            }
        }

        Text(
            text = stringResource(R.string.budget_spent_value_format, spentFormatted),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = totalText,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        summary.remainingMinor?.let { rem ->
            val remFormatted = Money.formatCurrency(rem, locale = state.locale, currencyCode = state.currencyCode)
            Text(
                text = stringResource(R.string.budget_remaining_value_format, remFormatted),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val plannedInfo = if (budgetTotalMinor != null) {
            val totalFormatted = Money.formatCurrency(
                budgetTotalMinor,
                locale = state.locale,
                currencyCode = state.currencyCode,
            )
            stringResource(R.string.budget_planned_info_with_total_format, plannedFormatted, totalFormatted)
        } else {
            stringResource(R.string.budget_planned_info_no_total_format, plannedFormatted)
        }
        Text(
            text = plannedInfo,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        when (summary.state) {
            BudgetThresholdState.WARNING -> {
                BudgetThresholdBanner(
                    iconRes = SmoothMovesIcons.Warning,
                    text = stringResource(
                        R.string.budget_banner_warning_format,
                        summary.usedPercent ?: 80,
                    ),
                    containerColor = extended.warningContainer,
                    contentColor = extended.onWarningContainer,
                )
            }
            BudgetThresholdState.OVER -> {
                val overFormatted = Money.formatCurrency(
                    summary.overByMinor,
                    locale = state.locale,
                    currencyCode = state.currencyCode,
                )
                BudgetThresholdBanner(
                    iconRes = SmoothMovesIcons.Error,
                    text = stringResource(R.string.budget_banner_over_format, overFormatted),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            BudgetThresholdState.UNSET, BudgetThresholdState.OK -> Unit
        }

        PrimaryActionButton(
            labelRes = R.string.action_add_expense,
            onClick = onOpenAddExpense,
        )
    }
}

@Composable
private fun BudgetThresholdBanner(
    iconRes: Int,
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SmoothMovesSpacing.md)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun CategorySummaryRowCard(
    item: CategorySpendSummary,
    locale: java.util.Locale,
    currencyCode: String,
    onClick: () -> Unit,
) {
    val iconOption = CategoryIconOption.fromStorageKey(item.category.icon)
    val spentText = Money.formatCurrency(item.spentMinor, locale = locale, currencyCode = currencyCode)
    val hasPlan = item.category.plannedMinor > 0L
    val plannedText = if (hasPlan) {
        Money.formatCurrency(item.category.plannedMinor, locale = locale, currencyCode = currencyCode)
    } else {
        null
    }
    val subtitleText = if (plannedText != null) {
        stringResource(R.string.category_spent_of_planned_format, spentText, plannedText)
    } else {
        stringResource(R.string.category_spent_no_plan_format, spentText)
    }
    val spokenDescription = if (plannedText != null) {
        stringResource(
            R.string.category_a11y_spent_planned_format,
            item.category.name,
            spentText,
            plannedText,
            item.usedPercent ?: 0,
        )
    } else {
        stringResource(
            R.string.category_a11y_spent_only_format,
            item.category.name,
            spentText,
        )
    }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SmoothMovesTargets.tier2)
            .semantics(mergeDescendants = true) {
                contentDescription = spokenDescription
            },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(SmoothMovesSpacing.borderWidth, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SmoothMovesSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpaceColorBadge(
                    iconRes = iconOption.iconRes,
                    colorKey = item.category.color,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.category.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (hasPlan) {
                val clampedPct = (item.usedPercent ?: 0).coerceIn(0, 100)
                val barColor = when (item.state) {
                    BudgetThresholdState.OVER -> MaterialTheme.colorScheme.error
                    BudgetThresholdState.WARNING -> SmoothMovesThemeTokens.extendedColors.warning
                    else -> MaterialTheme.colorScheme.primary
                }
                LinearProgressIndicator(
                    progress = { clampedPct / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SmoothMovesTargets.progressBarHeight),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ExpensesFilterHeaderSection(
    state: BudgetUiState,
    onSearchQueryChange: (String) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = SmoothMovesSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
    ) {
        Text(
            text = stringResource(R.string.budget_expenses_heading),
            style = MaterialTheme.typography.titleLarge,
        )

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.expenses_search_label)) },
            singleLine = true,
        )

        if (state.categories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            ) {
                FilterChip(
                    selected = state.categoryFilterId == null,
                    onClick = { onCategoryFilterChange(null) },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    label = { Text(text = stringResource(R.string.expenses_filter_all_categories)) },
                )
                state.categories.forEach { cat ->
                    FilterChip(
                        selected = state.categoryFilterId == cat.id,
                        onClick = {
                            onCategoryFilterChange(if (state.categoryFilterId == cat.id) null else cat.id)
                        },
                        modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                        label = { Text(text = cat.name) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpenseRowCard(
    expense: Expense,
    category: Category?,
    locale: java.util.Locale,
    currencyCode: String,
    onClick: () -> Unit,
) {
    val amountFormatted = Money.formatCurrency(
        expense.amountMinor,
        locale = locale,
        currencyCode = currencyCode,
    )
    val title = expense.merchant.takeIf { it.isNotBlank() }
        ?: category?.name
        ?: stringResource(R.string.expense_unnamed_merchant)
    val iconOption = CategoryIconOption.fromStorageKey(category?.icon)

    Surface(
        onClick = onClick,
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
                .padding(SmoothMovesSpacing.cardPadding),
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (category != null) {
                SpaceColorBadge(
                    iconRes = iconOption.iconRes,
                    colorKey = category.color,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
                category?.let { cat ->
                    Text(
                        text = cat.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (expense.note.isNotBlank()) {
                    Text(
                        text = expense.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = amountFormatted,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}
