package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CustomerRequest
import com.example.data.DemandCategory
import com.example.data.DemandStatus
import com.example.data.Formatters
import com.example.data.PaymentMode
import com.example.data.Product
import com.example.data.SaleRecord
import com.example.ui.ShopDashboardData
import com.example.ui.components.CustomerDemandChartCard
import com.example.ui.components.DatePickerNavigatorCard
import com.example.ui.components.DateRangePickerCard
import com.example.ui.components.EditSaleEntryBottomSheet
import com.example.ui.components.FilterPillChip
import com.example.ui.components.MonthNavigatorCard
import com.example.ui.components.PeriodCashBankFlowCard
import com.example.ui.components.PeriodExpenseCategoriesCard
import com.example.ui.components.PeriodLedgerCard
import com.example.ui.components.PeriodTopItemsCard
import com.example.ui.components.ScreenListPadding
import com.example.ui.components.ShopInputField
import com.example.ui.components.ThreeWaySegmentedTabs
import com.example.ui.components.TopSellingItemsChartCard
import com.example.ui.components.WeekNavigatorCard
import com.example.ui.theme.LocalExtendedColors
import kotlin.math.roundToInt

@Composable
fun ProfitReportsScreen(
    data: ShopDashboardData,
    isSubmitting: Boolean,
    onOpenAiAdvisor: () -> Unit,
    onAddCustomerRequest: (
        itemName: String,
        category: DemandCategory,
        askCount: Long,
        note: String,
        onDone: () -> Unit
    ) -> Unit,
    onQuickIncrementDemand: (CustomerRequest) -> Unit,
    onEditCustomerRequest: (
        request: CustomerRequest,
        itemName: String,
        category: DemandCategory,
        askCount: Long,
        note: String,
        status: DemandStatus,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteCustomerRequest: (CustomerRequest) -> Unit,
    onEditSale: (
        sale: SaleRecord,
        newQty: Long,
        newUnitSell: Long,
        newPerformedBy: String,
        linkedProduct: Product?,
        paymentMode: PaymentMode,
        cashAmount: Long?,
        upiAmount: Long?,
        newSaleDate: String,
        newProductName: String?,
        newUnitCostExact: Double?,
        onDone: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalExtendedColors.current
    // 0 = Day, 1 = Week, 2 = Month, 3 = Range, 4 = Lifetime
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedDayIso by rememberSaveable { mutableStateOf(Formatters.todayIsoDate()) }
    var selectedWeekEndIso by rememberSaveable { mutableStateOf(Formatters.todayIsoDate()) }
    var selectedYearMonth by rememberSaveable { mutableStateOf(Formatters.currentMonthPrefix()) }
    var rangeStartIso by rememberSaveable { mutableStateOf(Formatters.shiftIsoDate(Formatters.todayIsoDate(), -6)) }
    var rangeEndIso by rememberSaveable { mutableStateOf(Formatters.todayIsoDate()) }

    var showAddDemandSheet by rememberSaveable { mutableStateOf(false) }
    var editingDemand by remember { mutableStateOf<CustomerRequest?>(null) }
    var deletingDemand by remember { mutableStateOf<CustomerRequest?>(null) }
    var editingSale by remember { mutableStateOf<SaleRecord?>(null) }
    val productById = remember(data.products) { data.products.associateBy { it.id } }

    // Resolve active start/end ISO dates and human-readable period label
    val (activeStartIso, activeEndIso, periodLabel) = when (selectedTab) {
        0 -> Triple(
            selectedDayIso,
            selectedDayIso,
            if (selectedDayIso == data.todayDate) {
                stringResource(R.string.rep_tab_today)
            } else {
                Formatters.formatFullDate(selectedDayIso)
            }
        )
        1 -> {
            val (wStart, wEnd) = Formatters.weekRangeEndingOn(selectedWeekEndIso)
            Triple(wStart, wEnd, Formatters.formatRangeLabel(wStart, wEnd))
        }
        2 -> {
            val (mStart, mEnd) = Formatters.monthRangeIso(selectedYearMonth)
            Triple(mStart, mEnd, Formatters.formatFullMonthYear(selectedYearMonth))
        }
        3 -> Triple(
            rangeStartIso,
            rangeEndIso,
            Formatters.formatRangeLabel(rangeStartIso, rangeEndIso)
        )
        else -> Triple(null, null, data.lifetimeDateSpanLabel)
    }

    val summary = remember(data, activeStartIso, activeEndIso) {
        data.summaryForPeriod(activeStartIso, activeEndIso)
    }

    val netProfit = summary.netProfit
    val itemMargin = summary.itemMargin
    val expensesTotal = summary.totalExpenses
    val profitPct = if (itemMargin > 0L) {
        ((netProfit.coerceAtLeast(0L).toDouble() / itemMargin.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    } else 0
    val expensePct = (100 - profitPct).coerceIn(0, 100)

    val animatedProfitFraction by animateFloatAsState(
        targetValue = (profitPct / 100f).coerceIn(0.02f, 0.98f),
        animationSpec = spring(stiffness = 280f),
        label = "profit_bar_ratio"
    )

    val badgeLabel = when {
        netProfit < 0L -> stringResource(R.string.rep_loss)
        profitPct >= 40 -> stringResource(R.string.rep_healthy)
        else -> stringResource(R.string.rep_tight)
    }
    val badgeBg = when {
        netProfit < 0L -> MaterialTheme.colorScheme.errorContainer
        profitPct >= 40 -> MaterialTheme.colorScheme.secondaryContainer
        else -> extendedColors.warningContainer
    }
    val badgeFg = when {
        netProfit < 0L -> MaterialTheme.colorScheme.onErrorContainer
        profitPct >= 40 -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> extendedColors.onWarningContainer
    }

    LazyColumn(
        contentPadding = ScreenListPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // AI Shop Advisor Quick Banner
        item(key = "ai_advisor_banner") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenAiAdvisor)
                    .testTag("reports_open_ai_advisor_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.ai_reports_banner_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.ai_reports_banner_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = stringResource(R.string.ai_reports_banner_cta),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // 5-Way Period Selector: Day | Week | Month | Range | Lifetime
        item(key = "report_period_tabs") {
            ThreeWaySegmentedTabs(
                labels = listOf(
                    stringResource(R.string.rep_tab_day),
                    stringResource(R.string.rep_tab_week),
                    stringResource(R.string.rep_tab_month_short),
                    stringResource(R.string.rep_tab_range),
                    stringResource(R.string.rep_tab_lifetime)
                ),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                tags = listOf(
                    "reports_day_tab",
                    "reports_week_tab",
                    "reports_month_tab",
                    "reports_range_tab",
                    "reports_lifetime_tab"
                )
            )
        }

        // Contextual Period Navigator
        when (selectedTab) {
            0 -> item(key = "report_day_navigator") {
                DatePickerNavigatorCard(
                    selectedIsoDate = selectedDayIso,
                    onDateSelected = { selectedDayIso = it },
                    testTagPrefix = "reports"
                )
            }
            1 -> item(key = "report_week_navigator") {
                WeekNavigatorCard(
                    weekEndIso = selectedWeekEndIso,
                    onWeekEndSelected = { selectedWeekEndIso = it },
                    testTagPrefix = "reports"
                )
            }
            2 -> item(key = "report_month_navigator") {
                MonthNavigatorCard(
                    selectedYearMonth = selectedYearMonth,
                    onYearMonthSelected = { selectedYearMonth = it },
                    testTagPrefix = "reports"
                )
            }
            3 -> item(key = "report_range_picker") {
                DateRangePickerCard(
                    startIsoDate = rangeStartIso,
                    endIsoDate = rangeEndIso,
                    onRangeChange = { start, end ->
                        rangeStartIso = start
                        rangeEndIso = end
                    },
                    testTagPrefix = "reports"
                )
            }
            4 -> item(key = "report_lifetime_banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_lifetime_span_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AllInclusive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.rep_lifetime_banner_title),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = data.lifetimeDateSpanLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Executive Net Profit Hero Card
        item(key = "net_profit_hero") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("net_profit_hero_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${stringResource(R.string.rep_net_profit_label)} • $periodLabel",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = Formatters.formatInrDecimal(summary.exactNetProfit),
                                style = MaterialTheme.typography.displayLarge,
                                color = if (summary.exactNetProfit >= 0.0) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("report_net_profit_value")
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeBg,
                            contentColor = badgeFg
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportKpiTile(
                            label = stringResource(R.string.rep_gross_sales),
                            value = Formatters.formatInr(summary.grossSales),
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        ReportKpiTile(
                            label = stringResource(R.string.rep_item_margin),
                            value = Formatters.formatSignedInr(summary.itemMargin),
                            valueColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        ReportKpiTile(
                            label = stringResource(R.string.rep_expenses),
                            value = "-${Formatters.formatInr(summary.totalExpenses)}",
                            valueColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        thickness = 1.dp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${summary.unitsSold} units • ${summary.marginPercent}% avg margin",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${summary.sales.size} sales • ${summary.expenses.size} exp",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Cash & Bank / UPI Flow Card (for ALL 5 periods)
        item(key = "report_cash_bank_flow") {
            PeriodCashBankFlowCard(
                summary = summary,
                periodLabel = periodLabel
            )
        }

        // Complete Period Sales & Expenses Ledger (for ALL 5 periods: Day, Week, Month, Range, Lifetime)
        item(key = "period_ledger_card") {
            PeriodLedgerCard(
                periodLabel = periodLabel,
                showDateInRows = selectedTab != 0,
                sales = summary.sales,
                expenses = summary.expenses,
                expenseCategoryLabel = data::expenseCategoryLabel,
                onEditSale = { editingSale = it }
            )
        }

        // Margin vs Expenses Ratio Bar Card
        item(key = "margin_expense_ratio") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.rep_margin_vs_expenses),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(animatedProfitFraction)
                                .background(MaterialTheme.colorScheme.secondary)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight((1f - animatedProfitFraction).coerceAtLeast(0.02f))
                                .background(MaterialTheme.colorScheme.error)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary)
                            )
                            Text(
                                text = "Net profit ($profitPct%)",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                            Text(
                                text = "Expenses ($expensePct%)",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Expense Breakdown by Category in Active Period
        item(key = "period_expense_categories") {
            PeriodExpenseCategoriesCard(
                summary = summary,
                categoryLabel = data::expenseCategoryLabel
            )
        }

        // Top Selling Items in Selected Period
        if (summary.topItems.isNotEmpty()) {
            item(key = "period_top_items") {
                PeriodTopItemsCard(
                    summary = summary,
                    periodLabel = periodLabel
                )
            }
        }

        // All-Time Top Selling Products Chart
        item(key = "reports_top_selling_chart") {
            TopSellingItemsChartCard(products = data.products)
        }

        // What Customers Are Asking (Customer Demand Chart + CRUD Tracker)
        item(key = "reports_customer_demand_chart") {
            CustomerDemandChartCard(
                requests = data.customerRequests,
                onQuickIncrement = onQuickIncrementDemand,
                onAddClick = { showAddDemandSheet = true },
                onEditClick = { editingDemand = it },
                onDeleteClick = { deletingDemand = it }
            )
        }

        // Top Margin Earners Heading
        item(key = "top_earners_header") {
            Text(
                text = stringResource(R.string.rep_top_margin_earners),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        items(data.topMarginEarners, key = { it.id }) { product ->
            TopMarginEarnerRow(product = product)
        }
    }

    if (showAddDemandSheet) {
        CustomerRequestEditorSheet(
            existing = null,
            isSubmitting = isSubmitting,
            onDismiss = { showAddDemandSheet = false },
            onSave = { name, category, asks, note, _ ->
                onAddCustomerRequest(name, category, asks, note) {
                    showAddDemandSheet = false
                }
            }
        )
    }

    val reqToEdit = editingDemand
    if (reqToEdit != null) {
        CustomerRequestEditorSheet(
            existing = reqToEdit,
            isSubmitting = isSubmitting,
            onDismiss = { editingDemand = null },
            onSave = { name, category, asks, note, status ->
                onEditCustomerRequest(reqToEdit, name, category, asks, note, status) {
                    editingDemand = null
                }
            }
        )
    }

    val saleToEdit = editingSale
    if (saleToEdit != null) {
        EditSaleEntryBottomSheet(
            sale = saleToEdit,
            isSubmitting = isSubmitting,
            onDismiss = { editingSale = null },
            onSave = { qty, sellPrice, staff, mode, cashAmt, upiAmt, newSaleDate, newName, newCostExact ->
                onEditSale(
                    saleToEdit,
                    qty,
                    sellPrice,
                    staff,
                    productById[saleToEdit.productId],
                    mode,
                    cashAmt,
                    upiAmt,
                    newSaleDate,
                    newName,
                    newCostExact
                ) {
                    editingSale = null
                }
            }
        )
    }

    val reqToDelete = deletingDemand
    if (reqToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingDemand = null },
            title = { Text(stringResource(R.string.demand_delete_title)) },
            text = { Text("Remove \"${reqToDelete.itemName}\" (${reqToDelete.askCount} customer asks)?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCustomerRequest(reqToDelete)
                        deletingDemand = null
                    },
                    modifier = Modifier.testTag("confirm_delete_demand_button")
                ) {
                    Text(
                        text = stringResource(R.string.delete_entry_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDemand = null }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }
}

@Composable
private fun ReportKpiTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                ),
                color = valueColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerRequestEditorSheet(
    existing: CustomerRequest?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        itemName: String,
        category: DemandCategory,
        askCount: Long,
        note: String,
        status: DemandStatus
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = existing != null
    var itemName by remember(existing?.id) { mutableStateOf(existing?.itemName ?: "") }
    var categoryKey by remember(existing?.id) { mutableStateOf(existing?.category ?: DemandCategory.BOOKS.key) }
    var askCountText by remember(existing?.id) { mutableStateOf(existing?.askCount?.toString() ?: "1") }
    var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
    var statusKey by remember(existing?.id) { mutableStateOf(existing?.status ?: DemandStatus.NEEDED.key) }

    val askVal = askCountText.toLongOrNull() ?: 0L

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    text = stringResource(
                        if (isEdit) R.string.demand_modal_edit_title else R.string.demand_modal_add_title
                    ),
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

            ShopInputField(
                label = stringResource(R.string.demand_item_label),
                value = itemName,
                onValueChange = { itemName = it },
                placeholder = stringResource(R.string.demand_item_placeholder),
                testTag = "demand_item_name_input"
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.inv_category_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DemandCategory.entries, key = { it.key }) { cat ->
                        FilterPillChip(
                            label = cat.label,
                            selected = categoryKey == cat.key,
                            onClick = { categoryKey = cat.key },
                            testTag = "demand_cat_${cat.key}"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShopInputField(
                    label = stringResource(R.string.demand_asks_label),
                    value = askCountText,
                    onValueChange = { askCountText = it.filter { c -> c.isDigit() } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "demand_asks_input",
                    modifier = Modifier.weight(0.42f)
                )
                ShopInputField(
                    label = stringResource(R.string.demand_note_label),
                    value = note,
                    onValueChange = { note = it },
                    placeholder = stringResource(R.string.demand_note_placeholder),
                    testTag = "demand_note_input",
                    modifier = Modifier.weight(0.58f)
                )
            }

            if (isEdit) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.demand_status_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(DemandStatus.entries, key = { it.key }) { status ->
                            FilterPillChip(
                                label = status.label,
                                selected = statusKey == status.key,
                                onClick = { statusKey = status.key },
                                testTag = "demand_status_${status.key}"
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (itemName.isNotBlank() && askVal >= 1L) {
                        onSave(
                            itemName,
                            DemandCategory.fromKey(categoryKey),
                            askVal,
                            note,
                            DemandStatus.fromKey(statusKey)
                        )
                    }
                },
                enabled = !isSubmitting && itemName.isNotBlank() && askVal >= 1L,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_demand_submit_button")
            ) {
                Text(
                    text = stringResource(if (isEdit) R.string.edit_save_changes else R.string.demand_save_btn),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun TopMarginEarnerRow(product: Product) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${product.soldMonthCount} sold • ${product.marginPercent}% margin",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = Formatters.formatSignedInr(product.monthProfitEarned),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
