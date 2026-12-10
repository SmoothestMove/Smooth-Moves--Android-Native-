package com.smoothmoves.app.feature.budget

import android.os.Bundle
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.core.Money
import com.smoothmoves.app.core.MoneyParseError
import com.smoothmoves.app.data.repo.BudgetRepository
import com.smoothmoves.app.data.repo.CategoryUpdates
import com.smoothmoves.app.data.repo.ExpenseUpdates
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.rules.BudgetPresetCalculator
import com.smoothmoves.app.domain.rules.BudgetPresetMode
import com.smoothmoves.app.domain.rules.BudgetState
import com.smoothmoves.app.domain.rules.BudgetSummary
import com.smoothmoves.app.domain.rules.BudgetThresholdState
import com.smoothmoves.app.domain.rules.CalculatedCategoryAllocation
import com.smoothmoves.app.domain.rules.CategorySpendSummary
import com.smoothmoves.app.domain.rules.MoveDistancePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

data class ExpenseDateGroup(
    val dateIso: String,
    val expenses: List<Expense>,
)

data class PendingCategoryDeleteWithExpenses(
    val category: Category,
    val expenseIds: List<String>,
) {
    val expenseCount: Int
        get() = expenseIds.size
}

sealed interface BudgetUndoAction {
    val eventId: String

    data class CategoryDeleted(
        override val eventId: String,
        val deletedCategory: Category,
        val movedExpenseIds: List<String>,
    ) : BudgetUndoAction

    data class ExpenseDeleted(
        override val eventId: String,
        val deletedExpense: Expense,
    ) : BudgetUndoAction
}

data class BudgetUiState(
    val move: Move? = null,
    val today: LocalDate = LocalDate.of(2027, 1, 1),
    val locale: Locale = Locale.US,
    val currencyCode: String = Money.DEFAULT_CURRENCY,
    val isOnline: Boolean = true,
    val showSetTotalPromptCard: Boolean = false,
    val showSetTotalDialog: Boolean = false,
    val totalBudgetInput: String = "",
    val totalBudgetError: MoneyParseError? = null,
    val budgetPresetMode: BudgetPresetMode = BudgetPresetMode.BLANK,
    val moveDistancePreset: MoveDistancePreset = MoveDistancePreset.SHORT_DISTANCE,
    val calculatedPreviewAllocations: List<CalculatedCategoryAllocation> = emptyList(),
    val summary: BudgetSummary = BudgetSummary(
        budgetTotalMinor = null,
        spentMinor = 0L,
        remainingMinor = null,
        plannedTotalMinor = 0L,
        state = BudgetThresholdState.UNSET,
        usedPercent = null,
        overByMinor = 0L,
    ),
    val categories: List<Category> = emptyList(),
    val categoriesById: Map<String, Category> = emptyMap(),
    val categorySummaries: List<CategorySpendSummary> = emptyList(),
    val allExpensesCount: Int = 0,
    val visibleExpensesCount: Int = 0,
    val expenseGroupsByDate: List<ExpenseDateGroup> = emptyList(),
    val searchQuery: String = "",
    val categoryFilterId: String? = null,
    val openCategoryDraft: CategoryFormDraft? = null,
    val pendingCategoryDelete: PendingCategoryDeleteWithExpenses? = null,
    val openExpenseDraft: ExpenseFormDraft? = null,
    val pendingUndo: BudgetUndoAction? = null,
    @param:StringRes val saveFeedbackRes: Int? = null,
) {
    val hasActiveExpenseFilters: Boolean
        get() = searchQuery.isNotBlank() || categoryFilterId != null
}

class BudgetViewModel(
    private val moveId: String,
    private val currentUid: String,
    private val clock: Clock,
    private val moveRepository: MoveRepository,
    private val budgetRepository: BudgetRepository,
    private val networkMonitor: NetworkMonitor,
    private val localeProvider: () -> Locale = { Locale.getDefault() },
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private data class LocalBudgetState(
        val isSetTotalPromptDismissed: Boolean,
        val showSetTotalDialog: Boolean = false,
        val totalBudgetInput: String = "",
        val totalBudgetError: MoneyParseError? = null,
        val budgetPresetMode: BudgetPresetMode = BudgetPresetMode.BLANK,
        val moveDistancePreset: MoveDistancePreset = MoveDistancePreset.SHORT_DISTANCE,
        val searchQuery: String,
        val categoryFilterId: String?,
        val lastUsedCategoryId: String?,
        val openCategoryDraft: CategoryFormDraft?,
        val pendingCategoryDelete: PendingCategoryDeleteWithExpenses? = null,
        val openExpenseDraft: ExpenseFormDraft?,
        val pendingUndo: BudgetUndoAction? = null,
        val saveFeedbackRes: Int? = null,
    )

    private val localState = MutableStateFlow(
        LocalBudgetState(
            isSetTotalPromptDismissed = savedStateHandle[KEY_PROMPT_DISMISSED] ?: false,
            searchQuery = savedStateHandle[KEY_SEARCH] ?: "",
            categoryFilterId = savedStateHandle[KEY_CATEGORY_FILTER],
            lastUsedCategoryId = savedStateHandle[KEY_LAST_CATEGORY],
            openCategoryDraft = savedStateHandle.get<Bundle>(KEY_CAT_FORM_BUNDLE)
                ?.let(CategoryFormDraft::fromBundle),
            openExpenseDraft = savedStateHandle.get<Bundle>(KEY_EXP_FORM_BUNDLE)
                ?.let(ExpenseFormDraft::fromBundle),
        ),
    )

    private val latestCategories = MutableStateFlow<List<Category>>(emptyList())
    private val latestExpenses = MutableStateFlow<List<Expense>>(emptyList())

    val uiState: StateFlow<BudgetUiState> = combine(
        moveRepository.observeMove(moveId),
        budgetRepository.observeCategories(moveId),
        budgetRepository.observeExpenses(moveId),
        networkMonitor.isOnline,
        localState,
    ) { move, rawCategories, rawExpenses, online, local ->
        val sortedCategories = sortCategories(rawCategories)
        latestCategories.value = sortedCategories
        latestExpenses.value = rawExpenses

        val currency = move?.currency ?: Money.DEFAULT_CURRENCY
        val locale = localeProvider()
        val summary = BudgetState.summarize(
            budgetTotalMinor = move?.budgetTotalMinor,
            categories = sortedCategories,
            expenses = rawExpenses,
        )
        val catSummaries = BudgetState.summarizeByCategory(
            categories = sortedCategories,
            expenses = rawExpenses,
        )

        val queryLower = local.searchQuery.trim().lowercase()
        val filteredExpenses = rawExpenses.filter { exp ->
            val matchesQuery = queryLower.isEmpty() ||
                exp.merchant.lowercase().contains(queryLower) ||
                exp.note.lowercase().contains(queryLower)
            val matchesCategory = local.categoryFilterId == null || exp.categoryId == local.categoryFilterId
            matchesQuery && matchesCategory
        }

        val sortedExpenses = filteredExpenses.sortedWith(
            compareByDescending<Expense> { it.date }
                .thenByDescending { it.provenance.createdAt ?: Instant.EPOCH }
                .thenBy { it.id },
        )
        val groupedByDate = sortedExpenses
            .groupBy { it.date }
            .map { (dateIso, items) -> ExpenseDateGroup(dateIso = dateIso, expenses = items) }

        val hasTotalBudget = move?.budgetTotalMinor != null && move.budgetTotalMinor > 0L
        val parsedPreviewTotal = when (
            val parsed = Money.parse(
                local.totalBudgetInput,
                locale = locale,
                currencyCode = currency,
                allowZero = false,
            )
        ) {
            is AppResult.Success -> parsed.value
            is AppResult.Failure -> 0L
        }
        val previewAllocations = if (local.budgetPresetMode == BudgetPresetMode.CALCULATED) {
            BudgetPresetCalculator.calculateAllocations(
                budgetTotalMinor = parsedPreviewTotal,
                presetMode = BudgetPresetMode.CALCULATED,
                distancePreset = local.moveDistancePreset,
            )
        } else {
            emptyList()
        }

        BudgetUiState(
            move = move,
            today = clock.today(),
            locale = locale,
            currencyCode = currency,
            isOnline = online,
            showSetTotalPromptCard = !hasTotalBudget && !local.isSetTotalPromptDismissed,
            showSetTotalDialog = local.showSetTotalDialog,
            totalBudgetInput = local.totalBudgetInput,
            totalBudgetError = local.totalBudgetError,
            budgetPresetMode = local.budgetPresetMode,
            moveDistancePreset = local.moveDistancePreset,
            calculatedPreviewAllocations = previewAllocations,
            summary = summary,
            categories = sortedCategories,
            categoriesById = sortedCategories.associateBy { it.id },
            categorySummaries = catSummaries,
            allExpensesCount = rawExpenses.size,
            visibleExpensesCount = filteredExpenses.size,
            expenseGroupsByDate = groupedByDate,
            searchQuery = local.searchQuery,
            categoryFilterId = local.categoryFilterId,
            openCategoryDraft = local.openCategoryDraft,
            pendingCategoryDelete = local.pendingCategoryDelete,
            openExpenseDraft = local.openExpenseDraft,
            pendingUndo = local.pendingUndo,
            saveFeedbackRes = local.saveFeedbackRes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BudgetUiState(today = clock.today(), locale = localeProvider()),
    )

    fun dismissSetTotalPromptCard() {
        savedStateHandle[KEY_PROMPT_DISMISSED] = true
        localState.update { it.copy(isSetTotalPromptDismissed = true) }
    }

    fun openSetTotalBudgetDialog() {
        val currentTotal = uiState.value.move?.budgetTotalMinor
        val formatted = if (currentTotal != null && currentTotal > 0L) {
            Money.formatAmount(currentTotal, locale = localeProvider(), currencyCode = uiState.value.currencyCode)
        } else {
            ""
        }
        localState.update {
            it.copy(
                showSetTotalDialog = true,
                totalBudgetInput = formatted,
                totalBudgetError = null,
            )
        }
    }

    fun dismissSetTotalBudgetDialog() {
        localState.update { it.copy(showSetTotalDialog = false, totalBudgetError = null) }
    }

    fun onTotalBudgetInputChange(value: String) {
        localState.update { it.copy(totalBudgetInput = value, totalBudgetError = null) }
    }

    fun onBudgetPresetModeChange(mode: BudgetPresetMode) {
        localState.update { it.copy(budgetPresetMode = mode) }
    }

    fun onMoveDistancePresetChange(distance: MoveDistancePreset) {
        localState.update { it.copy(moveDistancePreset = distance) }
    }

    fun saveTotalBudget() {
        val currentLocal = localState.value
        val raw = currentLocal.totalBudgetInput
        val currency = uiState.value.currencyCode
        val hadExistingTotal = (uiState.value.move?.budgetTotalMinor ?: 0L) > 0L
        when (val res = Money.parse(raw, locale = localeProvider(), currencyCode = currency, allowZero = false)) {
            is AppResult.Success -> {
                val totalMinor = res.value
                moveRepository.updateBudgetTotal(
                    moveId = moveId,
                    budgetTotalMinor = totalMinor,
                    actorUid = currentUid,
                )
                val existingCatIds = latestCategories.value.map { it.id }.toSet()
                if (currentLocal.budgetPresetMode == BudgetPresetMode.CALCULATED) {
                    val allocations = BudgetPresetCalculator.calculateAllocations(
                        budgetTotalMinor = totalMinor,
                        presetMode = BudgetPresetMode.CALCULATED,
                        distancePreset = currentLocal.moveDistancePreset,
                    )
                    budgetRepository.applyBudgetPresetBatch(
                        moveId = moveId,
                        budgetTotalMinor = totalMinor,
                        allocations = allocations,
                        existingCategoryIds = existingCatIds,
                        actorUid = currentUid,
                    )
                } else if (!hadExistingTotal) {
                    val blankAllocations = BudgetPresetCalculator.calculateAllocations(
                        budgetTotalMinor = totalMinor,
                        presetMode = BudgetPresetMode.BLANK,
                        distancePreset = currentLocal.moveDistancePreset,
                    )
                    budgetRepository.applyBudgetPresetBatch(
                        moveId = moveId,
                        budgetTotalMinor = totalMinor,
                        allocations = blankAllocations,
                        existingCategoryIds = existingCatIds,
                        actorUid = currentUid,
                    )
                }
                val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
                localState.update {
                    it.copy(
                        showSetTotalDialog = false,
                        totalBudgetError = null,
                        saveFeedbackRes = feedback,
                    )
                }
            }
            is AppResult.Failure -> {
                localState.update { it.copy(totalBudgetError = res.error) }
            }
        }
    }

    fun clearTotalBudget() {
        moveRepository.updateBudgetTotal(
            moveId = moveId,
            budgetTotalMinor = null,
            actorUid = currentUid,
        )
        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        localState.update {
            it.copy(
                showSetTotalDialog = false,
                totalBudgetInput = "",
                totalBudgetError = null,
                saveFeedbackRes = feedback,
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        savedStateHandle[KEY_SEARCH] = query
        localState.update { it.copy(searchQuery = query) }
    }

    fun onCategoryFilterChange(categoryId: String?) {
        savedStateHandle[KEY_CATEGORY_FILTER] = categoryId
        localState.update { it.copy(categoryFilterId = categoryId) }
    }

    fun clearExpenseFilters() {
        onSearchQueryChange("")
        onCategoryFilterChange(null)
    }

    fun openAddCategoryForm() {
        persistCategoryDraft(CategoryFormDraft.forNewCategory(latestCategories.value))
    }

    fun openEditCategoryForm(category: Category) {
        persistCategoryDraft(
            CategoryFormDraft.forExistingCategory(
                category = category,
                locale = localeProvider(),
                currencyCode = uiState.value.currencyCode,
            ),
        )
    }

    fun updateCategoryFormDraft(draft: CategoryFormDraft) {
        persistCategoryDraft(draft)
    }

    fun dismissCategoryForm() {
        persistCategoryDraft(null)
    }

    private fun persistCategoryDraft(draft: CategoryFormDraft?) {
        savedStateHandle[KEY_CAT_FORM_BUNDLE] = draft?.toBundle()
        localState.update { it.copy(openCategoryDraft = draft) }
    }

    fun saveCategoryForm() {
        val currentDraft = localState.value.openCategoryDraft ?: return
        val (validated, parsedPlannedMinor) = currentDraft.validateAndParse(
            locale = localeProvider(),
            currencyCode = uiState.value.currencyCode,
        )
        if (parsedPlannedMinor == null) {
            persistCategoryDraft(validated)
            return
        }

        val trimmedName = validated.name.trim()
        val editingId = validated.editingCategoryId
        if (editingId == null) {
            budgetRepository.createCategory(
                moveId = moveId,
                categoryId = Ids.newId(),
                name = trimmedName,
                plannedMinor = parsedPlannedMinor,
                color = validated.color,
                icon = validated.iconKey,
                actorUid = currentUid,
            )
        } else {
            budgetRepository.updateCategory(
                moveId = moveId,
                categoryId = editingId,
                updates = CategoryUpdates(
                    name = trimmedName,
                    plannedMinor = parsedPlannedMinor,
                    color = validated.color,
                    icon = validated.iconKey,
                ),
                actorUid = currentUid,
            )
        }

        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        savedStateHandle[KEY_CAT_FORM_BUNDLE] = null
        localState.update { it.copy(openCategoryDraft = null, saveFeedbackRes = feedback) }
    }

    fun requestDeleteOpenCategory() {
        val editingId = localState.value.openCategoryDraft?.editingCategoryId ?: return
        if (editingId == Ids.CATEGORY_MISCELLANEOUS_ID) return
        val category = latestCategories.value.firstOrNull { it.id == editingId } ?: return
        val referencingIds = latestExpenses.value.filter { it.categoryId == editingId }.map { it.id }

        if (referencingIds.isEmpty()) {
            budgetRepository.deleteCategory(moveId = moveId, categoryId = editingId)
            savedStateHandle[KEY_CAT_FORM_BUNDLE] = null
            if (localState.value.categoryFilterId == editingId) {
                savedStateHandle[KEY_CATEGORY_FILTER] = null
            }
            localState.update {
                it.copy(
                    openCategoryDraft = null,
                    categoryFilterId = if (it.categoryFilterId == editingId) null else it.categoryFilterId,
                    pendingUndo = BudgetUndoAction.CategoryDeleted(
                        eventId = Ids.newId(),
                        deletedCategory = category,
                        movedExpenseIds = emptyList(),
                    ),
                )
            }
        } else {
            localState.update {
                it.copy(
                    pendingCategoryDelete = PendingCategoryDeleteWithExpenses(
                        category = category,
                        expenseIds = referencingIds,
                    ),
                )
            }
        }
    }

    fun dismissPendingCategoryDelete() {
        localState.update { it.copy(pendingCategoryDelete = null) }
    }

    fun confirmDeleteCategoryMovingExpenses() {
        val pending = localState.value.pendingCategoryDelete ?: return
        val catId = pending.category.id
        budgetRepository.deleteCategoryMovingExpensesToMiscBatch(
            moveId = moveId,
            categoryId = catId,
            expenseIds = pending.expenseIds,
            actorUid = currentUid,
        )
        savedStateHandle[KEY_CAT_FORM_BUNDLE] = null
        if (localState.value.categoryFilterId == catId) {
            savedStateHandle[KEY_CATEGORY_FILTER] = null
        }
        localState.update {
            it.copy(
                openCategoryDraft = null,
                pendingCategoryDelete = null,
                categoryFilterId = if (it.categoryFilterId == catId) null else it.categoryFilterId,
                pendingUndo = BudgetUndoAction.CategoryDeleted(
                    eventId = Ids.newId(),
                    deletedCategory = pending.category,
                    movedExpenseIds = pending.expenseIds,
                ),
            )
        }
    }

    fun openAddExpenseForm() {
        val cats = latestCategories.value
        val lastUsed = localState.value.lastUsedCategoryId
        val defaultCatId = when {
            lastUsed != null && cats.any { it.id == lastUsed } -> lastUsed
            cats.isNotEmpty() -> cats.first().id
            else -> Ids.CATEGORY_MISCELLANEOUS_ID
        }
        persistExpenseDraft(
            ExpenseFormDraft.forNewExpense(
                defaultCategoryId = defaultCatId,
                todayIso = DateMath.formatDate(clock.today()),
            ),
        )
    }

    fun openEditExpenseForm(expense: Expense) {
        persistExpenseDraft(
            ExpenseFormDraft.forExistingExpense(
                expense = expense,
                locale = localeProvider(),
                currencyCode = uiState.value.currencyCode,
            ),
        )
    }

    fun updateExpenseFormDraft(draft: ExpenseFormDraft) {
        persistExpenseDraft(draft)
    }

    fun dismissExpenseForm() {
        persistExpenseDraft(null)
    }

    private fun persistExpenseDraft(draft: ExpenseFormDraft?) {
        savedStateHandle[KEY_EXP_FORM_BUNDLE] = draft?.toBundle()
        localState.update { it.copy(openExpenseDraft = draft) }
    }

    fun saveExpenseForm() {
        val currentDraft = localState.value.openExpenseDraft ?: return
        val availableIds = latestCategories.value.map { it.id }.toSet()
        val (validated, parsedAmountMinor) = currentDraft.validateAndParse(
            availableCategoryIds = availableIds,
            locale = localeProvider(),
            currencyCode = uiState.value.currencyCode,
        )
        if (parsedAmountMinor == null) {
            persistExpenseDraft(validated)
            return
        }

        val editingId = validated.editingExpenseId
        val trimmedMerchant = validated.merchant.trim()
        val trimmedNote = validated.note.trim()
        val effectiveDate = validated.date.takeIf { DateMath.isValidIsoDate(it) }
            ?: DateMath.formatDate(clock.today())

        if (editingId == null) {
            budgetRepository.createExpense(
                moveId = moveId,
                expenseId = Ids.newId(),
                categoryId = validated.categoryId,
                amountMinor = parsedAmountMinor,
                date = effectiveDate,
                merchant = trimmedMerchant,
                note = trimmedNote,
                actorUid = currentUid,
            )
        } else {
            budgetRepository.updateExpense(
                moveId = moveId,
                expenseId = editingId,
                updates = ExpenseUpdates(
                    categoryId = validated.categoryId,
                    amountMinor = parsedAmountMinor,
                    date = effectiveDate,
                    merchant = trimmedMerchant,
                    note = trimmedNote,
                ),
                actorUid = currentUid,
            )
        }

        savedStateHandle[KEY_LAST_CATEGORY] = validated.categoryId
        savedStateHandle[KEY_EXP_FORM_BUNDLE] = null
        val feedback = if (networkMonitor.isOnline.value) R.string.saved_online else R.string.saved_offline
        localState.update {
            it.copy(
                lastUsedCategoryId = validated.categoryId,
                openExpenseDraft = null,
                saveFeedbackRes = feedback,
            )
        }
    }

    fun deleteOpenExpense() {
        val editingId = localState.value.openExpenseDraft?.editingExpenseId ?: return
        val existing = latestExpenses.value.firstOrNull { it.id == editingId } ?: return
        deleteExpense(existing)
    }

    fun deleteExpense(expense: Expense) {
        budgetRepository.deleteExpense(moveId = moveId, expenseId = expense.id)
        if (localState.value.openExpenseDraft?.editingExpenseId == expense.id) {
            savedStateHandle[KEY_EXP_FORM_BUNDLE] = null
        }
        localState.update {
            it.copy(
                openExpenseDraft = if (it.openExpenseDraft?.editingExpenseId == expense.id) null else it.openExpenseDraft,
                pendingUndo = BudgetUndoAction.ExpenseDeleted(
                    eventId = Ids.newId(),
                    deletedExpense = expense,
                ),
            )
        }
    }

    fun undoPendingAction() {
        when (val undo = localState.value.pendingUndo) {
            is BudgetUndoAction.CategoryDeleted -> {
                budgetRepository.recreateCategoryAndRestoreExpensesBatch(
                    moveId = moveId,
                    category = undo.deletedCategory,
                    expenseIdsToReassign = undo.movedExpenseIds,
                    actorUid = currentUid,
                )
            }
            is BudgetUndoAction.ExpenseDeleted -> {
                budgetRepository.recreateExpense(
                    moveId = moveId,
                    expense = undo.deletedExpense,
                    actorUid = currentUid,
                )
            }
            null -> Unit
        }
        localState.update { it.copy(pendingUndo = null) }
    }

    fun clearPendingUndo() {
        localState.update { it.copy(pendingUndo = null) }
    }

    fun clearSaveFeedback() {
        localState.update { it.copy(saveFeedbackRes = null) }
    }

    companion object {
        private const val KEY_PROMPT_DISMISSED = "budget_prompt_dismissed"
        private const val KEY_SEARCH = "budget_search"
        private const val KEY_CATEGORY_FILTER = "budget_cat_filter"
        private const val KEY_LAST_CATEGORY = "budget_last_cat"
        private const val KEY_CAT_FORM_BUNDLE = "budget_cat_form_bundle"
        private const val KEY_EXP_FORM_BUNDLE = "budget_exp_form_bundle"

        private val SYSTEM_KEY_ORDER = listOf(
            "packing_supplies",
            "transportation",
            "professional_services",
            "new_home_essentials",
            "food_refreshments",
            "miscellaneous",
        ).withIndex().associate { it.value to it.index }

        internal fun sortCategories(categories: List<Category>): List<Category> =
            categories.sortedWith(
                compareBy<Category>(
                    { cat -> cat.systemKey?.let { SYSTEM_KEY_ORDER[it] } ?: Int.MAX_VALUE },
                    { it.name.lowercase() },
                    { it.id },
                ),
            )

        fun factory(
            moveId: String,
            currentUid: String,
            clock: Clock,
            moveRepository: MoveRepository,
            budgetRepository: BudgetRepository,
            networkMonitor: NetworkMonitor,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                return BudgetViewModel(
                    moveId = moveId,
                    currentUid = currentUid,
                    clock = clock,
                    moveRepository = moveRepository,
                    budgetRepository = budgetRepository,
                    networkMonitor = networkMonitor,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
