package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ExpenseCategoryItem
import com.example.data.ExpenseCategoryKeys
import com.example.data.ExpensePaymentMode
import com.example.data.ExpenseRecord
import com.example.data.Formatters
import com.example.data.StaffMembers
import com.example.ui.ShopDashboardData
import com.example.ui.components.DatePickerInputField
import com.example.ui.components.DatePickerNavigatorCard
import com.example.ui.components.DateRangePickerCard
import com.example.ui.components.ExpenseCategoryManagerBottomSheet
import com.example.ui.components.FilterPillChip
import com.example.ui.components.ManageCategoriesChip
import com.example.ui.components.ScreenListPadding
import com.example.ui.components.ShopInputField
import com.example.ui.components.ThreeWaySegmentedTabs
import com.example.ui.components.staffBadgeColors
import com.example.ui.theme.LocalExtendedColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    data: ShopDashboardData,
    isSubmitting: Boolean,
    onRecordExpense: (
        title: String,
        categoryKey: String,
        amount: Long,
        paymentMode: ExpensePaymentMode,
        cashAmount: Long?,
        upiAmount: Long?,
        expenseDate: String,
        onDone: () -> Unit
    ) -> Unit,
    onEditExpense: (
        expense: ExpenseRecord,
        title: String,
        categoryKey: String,
        amount: Long,
        performedBy: String,
        paymentMode: ExpensePaymentMode,
        cashAmount: Long?,
        upiAmount: Long?,
        expenseDate: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteExpense: (ExpenseRecord) -> Unit,
    onAddExpenseCategory: (label: String, onDone: (createdKey: String) -> Unit) -> Unit,
    onRenameExpenseCategory: (category: ExpenseCategoryItem, newLabel: String, onDone: () -> Unit) -> Unit,
    onDeleteExpenseCategory: (category: ExpenseCategoryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Daily, 1 = Date, 2 = Range, 3 = All
    var selectedIsoDate by rememberSaveable { mutableStateOf(Formatters.todayIsoDate()) }
    var rangeStartIso by rememberSaveable { mutableStateOf(Formatters.shiftIsoDate(Formatters.todayIsoDate(), -6)) }
    var rangeEndIso by rememberSaveable { mutableStateOf(Formatters.todayIsoDate()) }
    var selectedCategoryFilter by rememberSaveable { mutableStateOf("all") }
    var showRecordSheet by rememberSaveable { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }
    var deletingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }
    var showCategoryManager by rememberSaveable { mutableStateOf(false) }
    var pendingCategoryAssign by remember { mutableStateOf<((String) -> Unit)?>(null) }

    // Reset filter to "all" if the currently selected category was deleted
    LaunchedEffect(data.expenseCategories, selectedCategoryFilter) {
        if (selectedCategoryFilter != "all" &&
            data.expenseCategories.none { it.key.equals(selectedCategoryFilter, ignoreCase = true) }
        ) {
            selectedCategoryFilter = "all"
        }
    }

    val periodEntries = when (selectedTab) {
        0 -> data.todayExpenses
        1 -> data.expensesForDate(selectedIsoDate)
        2 -> data.expensesInRange(rangeStartIso, rangeEndIso)
        else -> data.allExpensesChronological
    }
    val displayedEntries = remember(periodEntries, selectedCategoryFilter) {
        if (selectedCategoryFilter == "all") {
            periodEntries
        } else {
            periodEntries.filter { it.category.equals(selectedCategoryFilter, ignoreCase = true) }
        }
    }
    val totalAmount = remember(displayedEntries) { displayedEntries.sumOf { it.amount } }
    val cashExp = remember(displayedEntries) { displayedEntries.sumOf { it.effectiveCashAmount } }
    val upiExp = remember(displayedEntries) { displayedEntries.sumOf { it.effectiveUpiAmount } }

    val periodLabel = when (selectedTab) {
        0 -> stringResource(R.string.exp_today_total_label)
        1 -> "${Formatters.formatFullDate(selectedIsoDate)} expenses"
        2 -> "${Formatters.formatRangeLabel(rangeStartIso, rangeEndIso)} expenses"
        else -> stringResource(R.string.exp_all_total_label)
    }
    val listHeading = when (selectedTab) {
        0 -> stringResource(R.string.exp_today_entries)
        1 -> "Entries on ${Formatters.formatShortDate(selectedIsoDate)}"
        2 -> "Entries • ${Formatters.formatRangeLabel(rangeStartIso, rangeEndIso)}"
        else -> stringResource(R.string.exp_all_ledger)
    }

    LazyColumn(
        contentPadding = ScreenListPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Daily / Date / Range / All Segmented Tabs
        item(key = "expense_period_tabs") {
            ThreeWaySegmentedTabs(
                labels = listOf(
                    stringResource(R.string.exp_tab_daily),
                    stringResource(R.string.exp_tab_date_short),
                    stringResource(R.string.exp_tab_range),
                    stringResource(R.string.exp_tab_all)
                ),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                tags = listOf(
                    "expenses_daily_tab",
                    "expenses_pick_date_tab",
                    "expenses_range_tab",
                    "expenses_monthly_tab"
                )
            )
        }

        if (selectedTab == 1) {
            item(key = "expense_date_navigator") {
                DatePickerNavigatorCard(
                    selectedIsoDate = selectedIsoDate,
                    onDateSelected = { selectedIsoDate = it },
                    testTagPrefix = "expenses"
                )
            }
        }

        if (selectedTab == 2) {
            item(key = "expense_range_picker") {
                DateRangePickerCard(
                    startIsoDate = rangeStartIso,
                    endIsoDate = rangeEndIso,
                    onRangeChange = { start, end ->
                        rangeStartIso = start
                        rangeEndIso = end
                    },
                    testTagPrefix = "expenses"
                )
            }
        }

        // Expense Total Hero Card
        item(key = "expense_total_card") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedCategoryFilter == "all") {
                                    periodLabel
                                } else {
                                    "$periodLabel • ${data.expenseCategoryLabel(selectedCategoryFilter)}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = Formatters.formatInr(totalAmount),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("expense_total_value")
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = { showRecordSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("open_record_expense_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.exp_record_btn),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Cash: ${Formatters.formatInr(cashExp)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Bank/UPI: ${Formatters.formatInr(upiExp)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Category Filter + Manage Strip
        item(key = "expense_category_filters") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "exp_cat_all") {
                    FilterPillChip(
                        label = stringResource(R.string.categories_all_items),
                        selected = selectedCategoryFilter == "all",
                        onClick = { selectedCategoryFilter = "all" },
                        testTag = "expense_filter_all"
                    )
                }
                items(data.expenseCategories, key = { it.id }) { cat ->
                    FilterPillChip(
                        label = cat.label,
                        selected = selectedCategoryFilter.equals(cat.key, ignoreCase = true),
                        onClick = { selectedCategoryFilter = cat.key },
                        testTag = "expense_filter_${cat.key.lowercase()}"
                    )
                }
                item(key = "exp_cat_manage") {
                    ManageCategoriesChip(
                        onClick = {
                            pendingCategoryAssign = null
                            showCategoryManager = true
                        },
                        testTag = "manage_expense_categories_chip"
                    )
                }
            }
        }

        // Section Header
        item(key = "expense_list_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = listHeading,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${displayedEntries.size} ${if (displayedEntries.size == 1) "entry" else "entries"}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Expense Rows
        if (displayedEntries.isEmpty()) {
            item(key = "empty_expenses_card") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.rep_date_no_expenses),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(displayedEntries, key = { it.id }) { expense ->
                ExpenseRowCard(
                    expense = expense,
                    categoryLabel = data.expenseCategoryLabel(expense.category),
                    onEdit = { editingExpense = expense },
                    onDelete = { deletingExpense = expense }
                )
            }
        }
    }

    if (showRecordSheet) {
        val defaultDate = if (selectedTab == 1) selectedIsoDate else data.todayDate
        RecordExpenseBottomSheet(
            initialIsoDate = defaultDate,
            expenseCategories = data.expenseCategories,
            defaultCategoryKey = if (selectedCategoryFilter != "all") {
                selectedCategoryFilter
            } else {
                data.defaultExpenseCategoryKey
            },
            categoryLabelFor = data::expenseCategoryLabel,
            isSubmitting = isSubmitting,
            onOpenCategoryManager = { onCreated ->
                pendingCategoryAssign = onCreated
                showCategoryManager = true
            },
            onDismiss = { showRecordSheet = false },
            onSave = { title, categoryKey, amount, paymentMode, cashAmount, upiAmount, pickedDate ->
                onRecordExpense(
                    title,
                    categoryKey,
                    amount,
                    paymentMode,
                    cashAmount,
                    upiAmount,
                    pickedDate
                ) {
                    if (pickedDate != data.todayDate) {
                        selectedIsoDate = pickedDate
                        selectedTab = 1
                    }
                    showRecordSheet = false
                }
            }
        )
    }

    val expToEdit = editingExpense
    if (expToEdit != null) {
        EditExpenseBottomSheet(
            expense = expToEdit,
            expenseCategories = data.expenseCategories,
            categoryLabelFor = data::expenseCategoryLabel,
            isSubmitting = isSubmitting,
            onOpenCategoryManager = { onCreated ->
                pendingCategoryAssign = onCreated
                showCategoryManager = true
            },
            onDismiss = { editingExpense = null },
            onSave = { title, categoryKey, amount, staff, paymentMode, cashAmount, upiAmount, pickedDate ->
                onEditExpense(
                    expToEdit,
                    title,
                    categoryKey,
                    amount,
                    staff,
                    paymentMode,
                    cashAmount,
                    upiAmount,
                    pickedDate
                ) {
                    editingExpense = null
                }
            }
        )
    }

    if (showCategoryManager) {
        ExpenseCategoryManagerBottomSheet(
            categories = data.expenseCategories,
            expenses = data.expenses,
            isSubmitting = isSubmitting,
            onAddCategory = onAddExpenseCategory,
            onRenameCategory = onRenameExpenseCategory,
            onDeleteCategory = onDeleteExpenseCategory,
            onDismiss = {
                showCategoryManager = false
                pendingCategoryAssign = null
            },
            onCategoryCreated = { createdKey ->
                pendingCategoryAssign?.invoke(createdKey)
            }
        )
    }

    val expToDelete = deletingExpense
    if (expToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingExpense = null },
            title = { Text(stringResource(R.string.delete_expense_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_expense_message,
                        expToDelete.title,
                        Formatters.formatInr(expToDelete.amount)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteExpense(expToDelete)
                        deletingExpense = null
                    },
                    modifier = Modifier.testTag("confirm_delete_expense_button")
                ) {
                    Text(
                        text = stringResource(R.string.delete_entry_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingExpense = null }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }
}

@Composable
private fun ExpenseRowCard(
    expense: ExpenseRecord,
    categoryLabel: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val staffName = StaffMembers.normalize(expense.performedBy)
    val (staffBg, staffFg) = staffBadgeColors(staffName)
    val dateLabel = if (expense.expenseDate.isNotBlank()) {
        val shortDate = Formatters.formatShortDate(expense.expenseDate)
        if (expense.expenseDate == Formatters.todayIsoDate() &&
            expense.timeLabel.isNotBlank() &&
            !expense.timeLabel.equals(shortDate, ignoreCase = true)
        ) {
            "$shortDate • ${expense.timeLabel}"
        } else {
            shortDate
        }
    } else {
        expense.createdAt?.toDate()?.let { Formatters.formatDateTime(it) } ?: expense.timeLabel
    }

    val mode = expense.effectivePaymentMode
    val (modeBg, modeFg, modeLabel) = when (mode) {
        ExpensePaymentMode.CASH -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            "Cash"
        )
        ExpensePaymentMode.UPI -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "UPI • Bank"
        )
        ExpensePaymentMode.SPLIT -> Triple(
            extendedColors.warningContainer,
            extendedColors.onWarningContainer,
            "Split • ${Formatters.formatInr(expense.effectiveCashAmount)} Cash + ${Formatters.formatInr(expense.effectiveUpiAmount)} UPI"
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expense_row_${expense.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = expense.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = modeBg
                        ) {
                            Text(
                                text = modeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = modeFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (mode != ExpensePaymentMode.SPLIT) {
                            Text(
                                text = categoryLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (mode == ExpensePaymentMode.SPLIT) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = categoryLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "-${Formatters.formatInr(expense.amount)}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.error
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(shape = CircleShape, color = staffBg) {
                        Text(
                            text = staffName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = staffFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable(onClick = onEdit)
                            .testTag("edit_expense_${expense.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.cd_edit_entry),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                            .clickable(onClick = onDelete)
                            .testTag("delete_expense_${expense.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_entry),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpensePaymentModeSelector(
    selectedMode: ExpensePaymentMode,
    totalAmount: Long,
    cashSplitText: String,
    upiSplitText: String,
    onModeSelect: (ExpensePaymentMode) -> Unit,
    onCashSplitChange: (String) -> Unit,
    onUpiSplitChange: (String) -> Unit,
    isSplitValid: Boolean,
    tagPrefix: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.exp_payment_mode_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        ThreeWaySegmentedTabs(
            labels = listOf(
                stringResource(R.string.payment_mode_cash),
                stringResource(R.string.payment_mode_upi),
                stringResource(R.string.exp_paid_split)
            ),
            selectedIndex = when (selectedMode) {
                ExpensePaymentMode.CASH -> 0
                ExpensePaymentMode.UPI -> 1
                ExpensePaymentMode.SPLIT -> 2
            },
            onSelect = { idx ->
                val nextMode = when (idx) {
                    0 -> ExpensePaymentMode.CASH
                    1 -> ExpensePaymentMode.UPI
                    else -> ExpensePaymentMode.SPLIT
                }
                onModeSelect(nextMode)
            },
            tags = listOf(
                "${tagPrefix}_mode_cash",
                "${tagPrefix}_mode_upi",
                "${tagPrefix}_mode_split"
            )
        )

        if (selectedMode == ExpensePaymentMode.SPLIT) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShopInputField(
                    label = stringResource(R.string.exp_cash_paid_label),
                    value = cashSplitText,
                    onValueChange = onCashSplitChange,
                    placeholder = if (totalAmount > 1L) (totalAmount / 2L).toString() else "500",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "${tagPrefix}_split_cash_input",
                    modifier = Modifier.weight(1f)
                )
                ShopInputField(
                    label = stringResource(R.string.exp_upi_paid_label),
                    value = upiSplitText,
                    onValueChange = onUpiSplitChange,
                    placeholder = if (totalAmount > 1L) (totalAmount - totalAmount / 2L).toString() else "500",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "${tagPrefix}_split_upi_input",
                    modifier = Modifier.weight(1f)
                )
            }
            if (totalAmount > 0L && !isSplitValid) {
                Text(
                    text = stringResource(
                        R.string.payment_split_error,
                        Formatters.formatInr(totalAmount)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("${tagPrefix}_split_error_text")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseCategoryDropdownField(
    selectedCategoryKey: String,
    categoryDisplayLabel: String,
    categories: List<ExpenseCategoryItem>,
    onSelectCategory: (String) -> Unit,
    onEditCategoriesClick: () -> Unit,
    selectorTestTag: String,
    editTestTag: String,
    modifier: Modifier = Modifier
) {
    var catMenuExpanded by remember { mutableStateOf(false) }
    val options = remember(categories) {
        if (categories.isNotEmpty()) {
            categories
        } else {
            ExpenseCategoryKeys.DEFAULT_SEEDS.map { seed ->
                ExpenseCategoryItem(
                    id = seed.docId,
                    key = seed.key,
                    label = seed.label,
                    sortOrder = seed.sortOrder
                )
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.exp_category_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onEditCategoriesClick)
                    .testTag(editTestTag)
            ) {
                Text(
                    text = stringResource(R.string.exp_categories_manage_short),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        ExposedDropdownMenuBox(
            expanded = catMenuExpanded,
            onExpandedChange = { catMenuExpanded = it }
        ) {
            OutlinedTextField(
                value = categoryDisplayLabel,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = catMenuExpanded)
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                    .testTag(selectorTestTag)
            )
            ExposedDropdownMenu(
                expanded = catMenuExpanded,
                onDismissRequest = { catMenuExpanded = false }
            ) {
                options.forEach { cat ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (cat.key.equals(selectedCategoryKey, ignoreCase = true)) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                }
                            )
                        },
                        onClick = {
                            onSelectCategory(cat.key)
                            catMenuExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditExpenseBottomSheet(
    expense: ExpenseRecord,
    expenseCategories: List<ExpenseCategoryItem>,
    categoryLabelFor: (String) -> String,
    isSubmitting: Boolean,
    onOpenCategoryManager: (onCreated: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        categoryKey: String,
        amount: Long,
        performedBy: String,
        paymentMode: ExpensePaymentMode,
        cashAmount: Long?,
        upiAmount: Long?,
        expenseDate: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(expense.id) { mutableStateOf(expense.title) }
    var amountText by remember(expense.id) { mutableStateOf(expense.amount.toString()) }
    var selectedCategoryKey by remember(expense.id) { mutableStateOf(expense.category) }
    var selectedStaff by remember(expense.id) { mutableStateOf(StaffMembers.normalize(expense.performedBy)) }
    var selectedPaymentMode by remember(expense.id) { mutableStateOf(expense.effectivePaymentMode) }
    var cashSplitText by remember(expense.id) {
        mutableStateOf(
            if (expense.effectivePaymentMode == ExpensePaymentMode.SPLIT) {
                expense.effectiveCashAmount.toString()
            } else {
                (expense.amount / 2L).takeIf { it > 0L }?.toString() ?: ""
            }
        )
    }
    var upiSplitText by remember(expense.id) {
        mutableStateOf(
            if (expense.effectivePaymentMode == ExpensePaymentMode.SPLIT) {
                expense.effectiveUpiAmount.toString()
            } else {
                (expense.amount - expense.amount / 2L).takeIf { it > 0L }?.toString() ?: ""
            }
        )
    }
    var selectedDate by remember(expense.id) {
        mutableStateOf(expense.expenseDate.ifBlank { Formatters.todayIsoDate() })
    }

    val amountVal = amountText.toLongOrNull() ?: 0L
    val cashVal = cashSplitText.toLongOrNull() ?: 0L
    val upiVal = upiSplitText.toLongOrNull() ?: 0L
    val isSplitValid = selectedPaymentMode != ExpensePaymentMode.SPLIT ||
        (cashVal > 0L && upiVal > 0L && (cashVal + upiVal) == amountVal)
    val canSave = !isSubmitting && title.isNotBlank() && amountVal > 0L && isSplitValid

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.edit_expense_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            DatePickerInputField(
                label = stringResource(R.string.exp_date_label),
                selectedIsoDate = selectedDate,
                onDateSelected = { selectedDate = it },
                testTag = "edit_expense_date_picker"
            )

            ShopInputField(
                label = stringResource(R.string.exp_title_label),
                value = title,
                onValueChange = { title = it },
                testTag = "edit_expense_title_input"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShopInputField(
                    label = stringResource(R.string.exp_amount_label),
                    value = amountText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        amountText = digits
                        if (selectedPaymentMode == ExpensePaymentMode.SPLIT) {
                            val total = digits.toLongOrNull() ?: 0L
                            if (total > 1L) {
                                val half = total / 2L
                                cashSplitText = half.toString()
                                upiSplitText = (total - half).toString()
                            } else {
                                cashSplitText = ""
                                upiSplitText = ""
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "edit_expense_amount_input",
                    modifier = Modifier.weight(1f)
                )
                ExpenseCategoryDropdownField(
                    selectedCategoryKey = selectedCategoryKey,
                    categoryDisplayLabel = categoryLabelFor(selectedCategoryKey),
                    categories = expenseCategories,
                    onSelectCategory = { selectedCategoryKey = it },
                    onEditCategoriesClick = {
                        onOpenCategoryManager { createdKey ->
                            selectedCategoryKey = createdKey
                        }
                    },
                    selectorTestTag = "edit_expense_category_selector",
                    editTestTag = "edit_expense_manage_categories_btn",
                    modifier = Modifier.weight(1f)
                )
            }

            ExpensePaymentModeSelector(
                selectedMode = selectedPaymentMode,
                totalAmount = amountVal,
                cashSplitText = cashSplitText,
                upiSplitText = upiSplitText,
                onModeSelect = { nextMode ->
                    selectedPaymentMode = nextMode
                    if (nextMode == ExpensePaymentMode.SPLIT) {
                        val currentSum = (cashSplitText.toLongOrNull() ?: 0L) + (upiSplitText.toLongOrNull() ?: 0L)
                        if (amountVal > 1L && (currentSum != amountVal || cashVal <= 0L || upiVal <= 0L)) {
                            val half = amountVal / 2L
                            cashSplitText = half.toString()
                            upiSplitText = (amountVal - half).toString()
                        }
                    }
                },
                onCashSplitChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    cashSplitText = digits
                    val c = digits.toLongOrNull()
                    if (c != null && amountVal > 0L && c <= amountVal) {
                        upiSplitText = (amountVal - c).toString()
                    }
                },
                onUpiSplitChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    upiSplitText = digits
                    val u = digits.toLongOrNull()
                    if (u != null && amountVal > 0L && u <= amountVal) {
                        cashSplitText = (amountVal - u).toString()
                    }
                },
                isSplitValid = isSplitValid,
                tagPrefix = "edit_expense"
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.edit_staff_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(StaffMembers.ALL, key = { it }) { staff ->
                        FilterPillChip(
                            label = staff,
                            selected = selectedStaff == staff,
                            onClick = { selectedStaff = staff },
                            testTag = "edit_expense_staff_${staff.lowercase()}"
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (canSave) {
                        val finalCash = when (selectedPaymentMode) {
                            ExpensePaymentMode.CASH -> amountVal
                            ExpensePaymentMode.UPI -> 0L
                            ExpensePaymentMode.SPLIT -> cashVal
                        }
                        val finalUpi = when (selectedPaymentMode) {
                            ExpensePaymentMode.CASH -> 0L
                            ExpensePaymentMode.UPI -> amountVal
                            ExpensePaymentMode.SPLIT -> upiVal
                        }
                        onSave(
                            title,
                            selectedCategoryKey,
                            amountVal,
                            selectedStaff,
                            selectedPaymentMode,
                            finalCash,
                            finalUpi,
                            selectedDate
                        )
                    }
                },
                enabled = canSave,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_edit_expense_button")
            ) {
                Text(
                    text = stringResource(R.string.edit_save_changes),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordExpenseBottomSheet(
    initialIsoDate: String,
    expenseCategories: List<ExpenseCategoryItem>,
    defaultCategoryKey: String,
    categoryLabelFor: (String) -> String,
    isSubmitting: Boolean,
    onOpenCategoryManager: (onCreated: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        categoryKey: String,
        amount: Long,
        paymentMode: ExpensePaymentMode,
        cashAmount: Long?,
        upiAmount: Long?,
        expenseDate: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var selectedCategoryKey by rememberSaveable { mutableStateOf(defaultCategoryKey) }
    var selectedModeKey by rememberSaveable { mutableStateOf(ExpensePaymentMode.CASH.key) }
    var cashSplitText by rememberSaveable { mutableStateOf("") }
    var upiSplitText by rememberSaveable { mutableStateOf("") }
    var selectedDate by remember(initialIsoDate) { mutableStateOf(initialIsoDate) }

    // Keep selected category valid if user deletes it while the sheet is open
    LaunchedEffect(expenseCategories) {
        if (expenseCategories.isNotEmpty() &&
            expenseCategories.none { it.key.equals(selectedCategoryKey, ignoreCase = true) }
        ) {
            selectedCategoryKey = expenseCategories.first().key
        }
    }

    val selectedMode = ExpensePaymentMode.fromKey(selectedModeKey)
    val amountVal = amountText.toLongOrNull() ?: 0L
    val cashVal = cashSplitText.toLongOrNull() ?: 0L
    val upiVal = upiSplitText.toLongOrNull() ?: 0L
    val isSplitValid = selectedMode != ExpensePaymentMode.SPLIT ||
        (cashVal > 0L && upiVal > 0L && (cashVal + upiVal) == amountVal)
    val canSave = !isSubmitting && title.isNotBlank() && amountVal > 0L && isSplitValid

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.exp_modal_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                        .testTag("close_expense_modal")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            DatePickerInputField(
                label = stringResource(R.string.exp_date_label),
                selectedIsoDate = selectedDate,
                onDateSelected = { selectedDate = it },
                testTag = "expense_date_picker"
            )

            ShopInputField(
                label = stringResource(R.string.exp_title_label),
                value = title,
                onValueChange = { title = it },
                placeholder = stringResource(R.string.exp_title_placeholder),
                testTag = "expense_title_input"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShopInputField(
                    label = stringResource(R.string.exp_amount_label),
                    value = amountText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }
                        amountText = digits
                        if (selectedMode == ExpensePaymentMode.SPLIT) {
                            val total = digits.toLongOrNull() ?: 0L
                            if (total > 1L) {
                                val half = total / 2L
                                cashSplitText = half.toString()
                                upiSplitText = (total - half).toString()
                            } else {
                                cashSplitText = ""
                                upiSplitText = ""
                            }
                        }
                    },
                    placeholder = "1000",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "expense_amount_input",
                    modifier = Modifier.weight(1f)
                )

                ExpenseCategoryDropdownField(
                    selectedCategoryKey = selectedCategoryKey,
                    categoryDisplayLabel = categoryLabelFor(selectedCategoryKey),
                    categories = expenseCategories,
                    onSelectCategory = { selectedCategoryKey = it },
                    onEditCategoriesClick = {
                        onOpenCategoryManager { createdKey ->
                            selectedCategoryKey = createdKey
                        }
                    },
                    selectorTestTag = "expense_category_selector",
                    editTestTag = "expense_manage_categories_btn",
                    modifier = Modifier.weight(1f)
                )
            }

            ExpensePaymentModeSelector(
                selectedMode = selectedMode,
                totalAmount = amountVal,
                cashSplitText = cashSplitText,
                upiSplitText = upiSplitText,
                onModeSelect = { nextMode ->
                    selectedModeKey = nextMode.key
                    if (nextMode == ExpensePaymentMode.SPLIT && amountVal > 1L) {
                        val half = amountVal / 2L
                        cashSplitText = half.toString()
                        upiSplitText = (amountVal - half).toString()
                    }
                },
                onCashSplitChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    cashSplitText = digits
                    val c = digits.toLongOrNull()
                    if (c != null && amountVal > 0L && c <= amountVal) {
                        upiSplitText = (amountVal - c).toString()
                    }
                },
                onUpiSplitChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    upiSplitText = digits
                    val u = digits.toLongOrNull()
                    if (u != null && amountVal > 0L && u <= amountVal) {
                        cashSplitText = (amountVal - u).toString()
                    }
                },
                isSplitValid = isSplitValid,
                tagPrefix = "expense"
            )

            Button(
                onClick = {
                    if (canSave) {
                        val finalCash = when (selectedMode) {
                            ExpensePaymentMode.CASH -> amountVal
                            ExpensePaymentMode.UPI -> 0L
                            ExpensePaymentMode.SPLIT -> cashVal
                        }
                        val finalUpi = when (selectedMode) {
                            ExpensePaymentMode.CASH -> 0L
                            ExpensePaymentMode.UPI -> amountVal
                            ExpensePaymentMode.SPLIT -> upiVal
                        }
                        onSave(
                            title,
                            selectedCategoryKey,
                            amountVal,
                            selectedMode,
                            finalCash,
                            finalUpi,
                            selectedDate
                        )
                    }
                },
                enabled = canSave,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_expense_submit_button")
            ) {
                Text(
                    text = stringResource(R.string.exp_save_btn),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
