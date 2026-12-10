package com.smoothmoves.app.feature.budget

import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.smoothmoves.app.R
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.core.Money
import com.smoothmoves.app.core.MoneyParseError
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.rules.BudgetPresetMode
import com.smoothmoves.app.domain.rules.CalculatedCategoryAllocation
import com.smoothmoves.app.domain.rules.MoveDistancePreset
import com.smoothmoves.app.ui.components.FormScaffoldDialog
import com.smoothmoves.app.ui.components.MoneyField
import com.smoothmoves.app.ui.components.MoveDatePickerDialog
import com.smoothmoves.app.ui.components.PaletteColorSelector
import com.smoothmoves.app.ui.components.SpaceColorBadge
import com.smoothmoves.app.ui.theme.SmoothMovesIcons
import com.smoothmoves.app.ui.theme.SmoothMovesSpacing
import com.smoothmoves.app.ui.theme.SmoothMovesTargets
import java.time.LocalDate
import java.util.Locale

enum class CategoryIconOption(
    val storageKey: String,
    @param:DrawableRes val iconRes: Int,
    @param:StringRes val labelRes: Int,
) {
    PACKING("inventory_2", SmoothMovesIcons.Box, R.string.category_icon_packing),
    TRANSPORT("local_shipping", SmoothMovesIcons.Truck, R.string.category_icon_transport),
    SERVICES("work", SmoothMovesIcons.Checklist, R.string.category_icon_services),
    HOME("home", SmoothMovesIcons.Home, R.string.category_icon_home),
    FOOD("restaurant", SmoothMovesIcons.Wallet, R.string.category_icon_food),
    MISC("more_horiz", SmoothMovesIcons.Label, R.string.category_icon_misc),
    ;

    companion object {
        fun fromStorageKey(raw: String?): CategoryIconOption =
            entries.firstOrNull { it.storageKey == raw?.trim() } ?: MISC
    }
}

data class CategoryFormDraft(
    val editingCategoryId: String? = null,
    val name: String = "",
    val plannedAmountInput: String = "",
    val color: ColorKey = ColorKey.ORANGE,
    val iconKey: String = CategoryIconOption.PACKING.storageKey,
    @param:StringRes val nameErrorRes: Int? = null,
    val plannedAmountError: MoneyParseError? = null,
) {
    val isEditMode: Boolean
        get() = editingCategoryId != null

    val canDelete: Boolean
        get() = editingCategoryId != null && editingCategoryId != Ids.CATEGORY_MISCELLANEOUS_ID

    fun validateAndParse(
        locale: Locale,
        currencyCode: String,
    ): Pair<CategoryFormDraft, Long?> {
        val trimmedName = name.trim()
        val nameErr = if (trimmedName.length !in 1..Category.MAX_NAME_LENGTH) {
            R.string.error_category_name_required
        } else {
            null
        }

        val trimmedPlanned = plannedAmountInput.trim()
        val parsedMinor: Long?
        val moneyErr: MoneyParseError?
        if (trimmedPlanned.isEmpty()) {
            parsedMinor = 0L
            moneyErr = null
        } else {
            when (val res = Money.parse(trimmedPlanned, locale = locale, currencyCode = currencyCode, allowZero = true)) {
                is AppResult.Success -> {
                    parsedMinor = res.value
                    moneyErr = null
                }
                is AppResult.Failure -> {
                    parsedMinor = null
                    moneyErr = res.error
                }
            }
        }

        val updated = copy(
            nameErrorRes = nameErr,
            plannedAmountError = moneyErr,
        )
        return updated to if (nameErr == null && moneyErr == null) parsedMinor else null
    }

    fun toBundle(): Bundle = Bundle().apply {
        putString(B_ID, editingCategoryId)
        putString(B_NAME, name)
        putString(B_PLANNED, plannedAmountInput)
        putString(B_COLOR, color.name)
        putString(B_ICON, iconKey)
    }

    companion object {
        private const val B_ID = "cat_id"
        private const val B_NAME = "cat_name"
        private const val B_PLANNED = "cat_planned"
        private const val B_COLOR = "cat_color"
        private const val B_ICON = "cat_icon"

        fun forNewCategory(existingCategories: List<Category>): CategoryFormDraft {
            val usedColors = existingCategories.map { it.color }
            return CategoryFormDraft(
                editingCategoryId = null,
                color = ColorKey.nextPersonColor(usedColors),
                iconKey = CategoryIconOption.PACKING.storageKey,
            )
        }

        fun forExistingCategory(
            category: Category,
            locale: Locale,
            currencyCode: String,
        ): CategoryFormDraft = CategoryFormDraft(
            editingCategoryId = category.id,
            name = category.name,
            plannedAmountInput = if (category.plannedMinor > 0L) {
                Money.formatAmount(category.plannedMinor, locale = locale, currencyCode = currencyCode)
            } else {
                ""
            },
            color = if (category.color.isStorable) category.color else ColorKey.SLATE,
            iconKey = CategoryIconOption.fromStorageKey(category.icon).storageKey,
        )

        fun fromBundle(bundle: Bundle): CategoryFormDraft {
            val parsedColor = ColorKey.fromStorage(bundle.getString(B_COLOR))
            return CategoryFormDraft(
                editingCategoryId = bundle.getString(B_ID),
                name = bundle.getString(B_NAME).orEmpty(),
                plannedAmountInput = bundle.getString(B_PLANNED).orEmpty(),
                color = if (parsedColor.isStorable) parsedColor else ColorKey.SLATE,
                iconKey = CategoryIconOption.fromStorageKey(bundle.getString(B_ICON)).storageKey,
            )
        }
    }
}

data class ExpenseFormDraft(
    val editingExpenseId: String? = null,
    val amountInput: String = "",
    val categoryId: String = Ids.CATEGORY_MISCELLANEOUS_ID,
    val date: String = "",
    val merchant: String = "",
    val note: String = "",
    val amountError: MoneyParseError? = null,
    @param:StringRes val categoryErrorRes: Int? = null,
) {
    val isEditMode: Boolean
        get() = editingExpenseId != null

    fun validateAndParse(
        availableCategoryIds: Set<String>,
        locale: Locale,
        currencyCode: String,
    ): Pair<ExpenseFormDraft, Long?> {
        val parsedAmount: Long?
        val moneyErr: MoneyParseError?
        when (val res = Money.parse(amountInput, locale = locale, currencyCode = currencyCode, allowZero = false)) {
            is AppResult.Success -> {
                parsedAmount = res.value
                moneyErr = null
            }
            is AppResult.Failure -> {
                parsedAmount = null
                moneyErr = res.error
            }
        }

        val catErr = if (availableCategoryIds.isNotEmpty() && categoryId !in availableCategoryIds) {
            R.string.error_expense_category_required
        } else {
            null
        }

        val updated = copy(
            amountError = moneyErr,
            categoryErrorRes = catErr,
        )
        return updated to if (moneyErr == null && catErr == null) parsedAmount else null
    }

    fun toBundle(): Bundle = Bundle().apply {
        putString(B_ID, editingExpenseId)
        putString(B_AMOUNT, amountInput)
        putString(B_CAT_ID, categoryId)
        putString(B_DATE, date)
        putString(B_MERCHANT, merchant)
        putString(B_NOTE, note)
    }

    companion object {
        private const val B_ID = "exp_id"
        private const val B_AMOUNT = "exp_amount"
        private const val B_CAT_ID = "exp_cat_id"
        private const val B_DATE = "exp_date"
        private const val B_MERCHANT = "exp_merchant"
        private const val B_NOTE = "exp_note"

        fun forNewExpense(
            defaultCategoryId: String,
            todayIso: String,
        ): ExpenseFormDraft = ExpenseFormDraft(
            editingExpenseId = null,
            categoryId = defaultCategoryId,
            date = todayIso,
        )

        fun forExistingExpense(
            expense: Expense,
            locale: Locale,
            currencyCode: String,
        ): ExpenseFormDraft = ExpenseFormDraft(
            editingExpenseId = expense.id,
            amountInput = Money.formatAmount(expense.amountMinor, locale = locale, currencyCode = currencyCode),
            categoryId = expense.categoryId,
            date = expense.date,
            merchant = expense.merchant,
            note = expense.note,
        )

        fun fromBundle(bundle: Bundle): ExpenseFormDraft = ExpenseFormDraft(
            editingExpenseId = bundle.getString(B_ID),
            amountInput = bundle.getString(B_AMOUNT).orEmpty(),
            categoryId = bundle.getString(B_CAT_ID) ?: Ids.CATEGORY_MISCELLANEOUS_ID,
            date = bundle.getString(B_DATE).orEmpty(),
            merchant = bundle.getString(B_MERCHANT).orEmpty(),
            note = bundle.getString(B_NOTE).orEmpty(),
        )
    }
}

/**
 * Single shared form composable for both adding and editing a Budget Category (G27, C-FRM-01, F-BDG-5).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorFormDialog(
    draft: CategoryFormDraft,
    currencyCode: String,
    onDraftChange: (CategoryFormDraft) -> Unit,
    onRequestDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val selectedIconOption = CategoryIconOption.fromStorageKey(draft.iconKey)

    FormScaffoldDialog(
        titleRes = if (draft.isEditMode) R.string.action_edit_category else R.string.action_add_category,
        saveLabelRes = R.string.action_save,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        SpaceColorBadge(
            iconRes = selectedIconOption.iconRes,
            colorKey = draft.color,
        )

        OutlinedTextField(
            value = draft.name,
            onValueChange = {
                onDraftChange(
                    draft.copy(
                        name = it.take(Category.MAX_NAME_LENGTH + 5),
                        nameErrorRes = null,
                    ),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.category_field_name)) },
            singleLine = true,
            isError = draft.nameErrorRes != null,
            supportingText = draft.nameErrorRes?.let { err -> { Text(text = stringResource(err)) } },
        )

        MoneyField(
            value = draft.plannedAmountInput,
            onValueChange = {
                onDraftChange(draft.copy(plannedAmountInput = it, plannedAmountError = null))
            },
            label = stringResource(R.string.category_field_planned, currencyCode),
            currencyCode = currencyCode,
            parseError = draft.plannedAmountError,
            imeAction = ImeAction.Done,
        )

        PaletteColorSelector(
            selectedColor = draft.color,
            onSelectColor = { onDraftChange(draft.copy(color = it)) },
        )

        Text(
            text = stringResource(R.string.category_field_icon),
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SmoothMovesSpacing.sm),
        ) {
            CategoryIconOption.entries.forEach { option ->
                FilterChip(
                    selected = selectedIconOption == option,
                    onClick = { onDraftChange(draft.copy(iconKey = option.storageKey)) },
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.floor),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(option.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(SmoothMovesSpacing.standardIconSize),
                        )
                    },
                    label = { Text(text = stringResource(option.labelRes)) },
                )
            }
        }

        if (draft.canDelete && onRequestDelete != null) {
            Button(
                onClick = onRequestDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_delete_category))
            }
        }
    }
}

/**
 * Single shared form composable for both adding and editing an Expense (G27, C-FRM-01, F-BDG-7).
 */
@Composable
fun ExpenseEditorFormDialog(
    draft: ExpenseFormDraft,
    categories: List<Category>,
    currencyCode: String,
    today: LocalDate,
    onDraftChange: (ExpenseFormDraft) -> Unit,
    onDeleteExpense: (() -> Unit)?,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val selectedCategory = categories.firstOrNull { it.id == draft.categoryId }

    FormScaffoldDialog(
        titleRes = if (draft.isEditMode) R.string.action_edit_expense else R.string.action_add_expense,
        saveLabelRes = R.string.action_save,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        MoneyField(
            value = draft.amountInput,
            onValueChange = { onDraftChange(draft.copy(amountInput = it, amountError = null)) },
            label = stringResource(R.string.expense_field_amount, currencyCode),
            currencyCode = currencyCode,
            parseError = draft.amountError,
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { showCategoryMenu = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                val categoryLabel = selectedCategory?.name ?: stringResource(R.string.expense_field_category)
                Text(text = categoryLabel)
            }
            DropdownMenu(
                expanded = showCategoryMenu,
                onDismissRequest = { showCategoryMenu = false },
            ) {
                categories.forEach { cat ->
                    DropdownMenuItem(
                        text = { Text(text = cat.name) },
                        onClick = {
                            showCategoryMenu = false
                            onDraftChange(draft.copy(categoryId = cat.id, categoryErrorRes = null))
                        },
                    )
                }
            }
        }
        draft.categoryErrorRes?.let { errRes ->
            Text(
                text = stringResource(errRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        OutlinedButton(
            onClick = { showDatePicker = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
        ) {
            Text(text = stringResource(R.string.expense_field_date, draft.date))
        }

        OutlinedTextField(
            value = draft.merchant,
            onValueChange = { onDraftChange(draft.copy(merchant = it.take(Expense.MAX_MERCHANT_LENGTH))) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SmoothMovesTargets.tier2),
            label = { Text(text = stringResource(R.string.expense_field_merchant)) },
            singleLine = true,
        )

        OutlinedTextField(
            value = draft.note,
            onValueChange = { onDraftChange(draft.copy(note = it.take(Expense.MAX_NOTE_LENGTH))) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(text = stringResource(R.string.expense_field_note)) },
        )

        if (draft.isEditMode && onDeleteExpense != null) {
            Button(
                onClick = onDeleteExpense,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_delete_expense))
            }
        }
    }

    if (showDatePicker) {
        MoveDatePickerDialog(
            currentIsoDate = draft.date,
            today = today,
            allowClear = false,
            showPastDateWarning = false,
            onDateSelected = { pickedIso ->
                if (pickedIso != null) {
                    onDraftChange(draft.copy(date = pickedIso))
                }
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

@Composable
fun SetBudgetTotalDialog(
    amountInput: String,
    currencyCode: String,
    hasExistingTotal: Boolean,
    parseError: MoneyParseError?,
    onAmountInputChange: (String) -> Unit,
    onClearTotal: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    locale: Locale = Locale.getDefault(),
    presetMode: BudgetPresetMode = BudgetPresetMode.BLANK,
    distancePreset: MoveDistancePreset = MoveDistancePreset.SHORT_DISTANCE,
    calculatedPreview: List<CalculatedCategoryAllocation> = emptyList(),
    onPresetModeChange: (BudgetPresetMode) -> Unit = {},
    onDistancePresetChange: (MoveDistancePreset) -> Unit = {},
) {
    FormScaffoldDialog(
        titleRes = R.string.budget_set_total_card_title,
        saveLabelRes = R.string.action_save,
        onDismiss = onDismiss,
        onSave = onSave,
    ) {
        MoneyField(
            value = amountInput,
            onValueChange = onAmountInputChange,
            label = stringResource(R.string.budget_total_field_label, currencyCode),
            currencyCode = currencyCode,
            parseError = parseError,
            imeAction = ImeAction.Done,
        )

        Text(
            text = stringResource(R.string.budget_preset_heading),
            style = MaterialTheme.typography.titleMedium,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            BudgetPresetMode.entries.forEachIndexed { index, mode ->
                val labelRes = if (mode == BudgetPresetMode.BLANK) {
                    R.string.budget_preset_blank
                } else {
                    R.string.budget_preset_calculated
                }
                SegmentedButton(
                    selected = presetMode == mode,
                    onClick = { onPresetModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = BudgetPresetMode.entries.size),
                    modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                    label = { Text(text = stringResource(labelRes)) },
                )
            }
        }
        Text(
            text = stringResource(
                if (presetMode == BudgetPresetMode.BLANK) {
                    R.string.budget_preset_blank_helper
                } else {
                    R.string.budget_preset_calculated_helper
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (presetMode == BudgetPresetMode.CALCULATED) {
            Text(
                text = stringResource(R.string.budget_distance_heading),
                style = MaterialTheme.typography.titleMedium,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                MoveDistancePreset.entries.forEachIndexed { index, dist ->
                    val labelRes = if (dist == MoveDistancePreset.SHORT_DISTANCE) {
                        R.string.budget_distance_short
                    } else {
                        R.string.budget_distance_long
                    }
                    SegmentedButton(
                        selected = distancePreset == dist,
                        onClick = { onDistancePresetChange(dist) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = MoveDistancePreset.entries.size,
                        ),
                        modifier = Modifier.heightIn(min = SmoothMovesTargets.tier2),
                        label = { Text(text = stringResource(labelRes)) },
                    )
                }
            }

            if (calculatedPreview.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.budget_calculated_preview_heading),
                    style = MaterialTheme.typography.titleSmall,
                )
                calculatedPreview.forEach { alloc ->
                    val formattedShare = Money.formatCurrency(
                        alloc.plannedMinor,
                        locale = locale,
                        currencyCode = currencyCode,
                    )
                    Text(
                        text = stringResource(
                            R.string.budget_calculated_row_format,
                            alloc.spec.defaultName,
                            alloc.minPercent,
                            alloc.maxPercent,
                            formattedShare,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (hasExistingTotal) {
            OutlinedButton(
                onClick = onClearTotal,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SmoothMovesTargets.tier2),
            ) {
                Text(text = stringResource(R.string.action_clear_total_budget))
            }
        }
    }
}
