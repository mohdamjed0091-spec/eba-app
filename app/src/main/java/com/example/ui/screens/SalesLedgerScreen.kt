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
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storefront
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DailyCashClosing
import com.example.data.Formatters
import com.example.data.PaymentMode
import com.example.data.Product
import com.example.data.SaleRecord
import com.example.data.StaffMembers
import com.example.ui.ShopDashboardData
import com.example.ui.components.DatePickerInputField
import com.example.ui.components.DatePickerNavigatorCard
import com.example.ui.components.DateRangePickerCard
import com.example.ui.components.DayTotalSaleBottomSheet
import com.example.ui.components.EditSaleEntryBottomSheet
import com.example.ui.components.FilterPillChip
import com.example.ui.components.ScreenListPadding
import com.example.ui.components.SegmentedPillTabs
import com.example.ui.components.ShopInputField
import com.example.ui.components.ThreeWaySegmentedTabs
import com.example.ui.components.staffBadgeColors
import com.example.ui.theme.LocalExtendedColors

@Composable
fun SalesLedgerScreen(
    data: ShopDashboardData,
    activeSalesman: String,
    isSubmitting: Boolean,
    onAddManualSale: (
        product: Product?,
        customName: String,
        quantity: Long,
        unitCostExact: Double,
        unitSell: Long,
        saleDate: String,
        performedBy: String,
        deductStock: Boolean,
        paymentMode: PaymentMode,
        cashAmount: Long?,
        upiAmount: Long?,
        onDone: () -> Unit
    ) -> Unit,
    onAddDayTotalSale: (
        saleDate: String,
        cashAmount: Long,
        upiAmount: Long,
        estimatedProfit: Long?,
        label: String,
        performedBy: String,
        onDone: () -> Unit
    ) -> Unit,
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
    onDeleteSale: (sale: SaleRecord, linkedProduct: Product?) -> Unit,
    onSaveCashClosing: (
        closingDate: String,
        openingCash: Long,
        cashTakenHome: Long,
        remainingCounterCash: Long,
        note: String,
        onDone: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Today, 1 = Date, 2 = Range, 3 = All
    var selectedIsoDate by rememberSaveable { mutableStateOf(Formatters.todayIsoDate()) }
    var rangeStartIso by rememberSaveable { mutableStateOf(Formatters.shiftIsoDate(Formatters.todayIsoDate(), -6)) }
    var rangeEndIso by rememberSaveable { mutableStateOf(Formatters.todayIsoDate()) }
    var editingSale by remember { mutableStateOf<SaleRecord?>(null) }
    var deletingSale by remember { mutableStateOf<SaleRecord?>(null) }
    var showClosingSheet by rememberSaveable { mutableStateOf(false) }
    var showAddSaleSheet by rememberSaveable { mutableStateOf(false) }
    var showDayTotalSheet by rememberSaveable { mutableStateOf(false) }

    val activeDateIso = if (selectedTab == 1) selectedIsoDate else data.todayDate
    val isToday = selectedTab == 0
    val isSingleDate = selectedTab == 0 || selectedTab == 1
    val isRange = selectedTab == 2
    val isAllSales = selectedTab == 3

    val rangeSummary = remember(data, rangeStartIso, rangeEndIso, isRange) {
        if (isRange) data.summaryForPeriod(rangeStartIso, rangeEndIso) else null
    }
    val dateSales = data.salesForDate(activeDateIso)
    val totalRevenue = data.revenueForDate(activeDateIso)
    val exactTotalProfit = data.exactProfitForDate(activeDateIso)
    val unitsSold = data.unitsSoldForDate(activeDateIso)
    val avgMarginPct = data.avgMarginPctForDate(activeDateIso)

    val bankSales = data.bankSalesForDate(activeDateIso)
    val cashSales = data.cashSalesForDate(activeDateIso)
    val cashExpenses = data.cashExpensesForDate(activeDateIso)
    val openingCash = data.openingCounterCashForDate(activeDateIso)
    val cashTakenHome = data.cashTakenHomeForDate(activeDateIso)
    val cashInCounter = data.cashInCounterForDate(activeDateIso)
    val existingClosing = data.closingForDate(activeDateIso)

    val productById = remember(data.products) {
        data.products.associateBy { it.id }
    }

    LazyColumn(
        contentPadding = ScreenListPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Today / Date / Range / All Toggle
        item(key = "sales_period_toggle") {
            ThreeWaySegmentedTabs(
                labels = listOf(
                    stringResource(R.string.sales_tab_today),
                    stringResource(R.string.sales_tab_date_short),
                    stringResource(R.string.sales_tab_range),
                    stringResource(R.string.sales_tab_all_short)
                ),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                tags = listOf("sales_tab_today", "sales_tab_pick_date", "sales_tab_range", "sales_tab_all")
            )
        }

        if (selectedTab == 1) {
            item(key = "sales_date_navigator") {
                DatePickerNavigatorCard(
                    selectedIsoDate = selectedIsoDate,
                    onDateSelected = { selectedIsoDate = it },
                    testTagPrefix = "sales"
                )
            }
        }

        if (isRange) {
            item(key = "sales_range_picker") {
                DateRangePickerCard(
                    startIsoDate = rangeStartIso,
                    endIsoDate = rangeEndIso,
                    onRangeChange = { start, end ->
                        rangeStartIso = start
                        rangeEndIso = end
                    },
                    testTagPrefix = "sales"
                )
            }
        }

        if (isSingleDate) {
            // Hero Sales & Profit Summary Card
            item(key = "sales_hero_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sales_hero_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = if (isToday) {
                                        stringResource(R.string.quick_sale_today_profit)
                                    } else {
                                        "${Formatters.formatShortDate(activeDateIso)} profit"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = Formatters.formatInrDecimal(exactTotalProfit),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("sales_hero_profit_value")
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.TrendingUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "$avgMarginPct% avg",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                            thickness = 1.dp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.quick_sale_total_sales),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = Formatters.formatInr(totalRevenue),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("sales_hero_revenue_value")
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isToday) {
                                        stringResource(R.string.quick_sale_items_sold)
                                    } else {
                                        "Items sold"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = "$unitsSold ${if (unitsSold == 1L) "unit" else "units"}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Daily Bank & Cash Sales Card
            item(key = "cash_bank_balances_card") {
                CashBankBalancesCard(
                    isToday = isToday,
                    bankSales = bankSales,
                    cashSales = cashSales
                )
            }

            // Shop Closing & Counter Cash Settlement Card
            item(key = "shop_closing_card") {
                ShopClosingSummaryCard(
                    existingClosing = existingClosing,
                    openingCash = openingCash,
                    cashTakenHome = cashTakenHome,
                    cashInCounter = cashInCounter,
                    onOpenClosingSheet = { showClosingSheet = true }
                )
            }
        } else if (isRange && rangeSummary != null) {
            // Selected Date Range Summary Card
            item(key = "range_sales_summary_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("range_sales_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Formatters.formatRangeLabel(rangeStartIso, rangeEndIso),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = Formatters.formatInr(rangeSummary.grossSales),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("range_sales_revenue_value")
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ) {
                                Text(
                                    text = "Profit ${Formatters.formatInrDecimal(rangeSummary.exactItemMargin)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                            thickness = 1.dp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cash sales",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = Formatters.formatInr(rangeSummary.cashSales),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Bank / UPI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = Formatters.formatInr(rangeSummary.upiSales),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Units sold",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "${rangeSummary.unitsSold} ${if (rangeSummary.unitsSold == 1L) "unit" else "units"}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // All Sales Overview Summary Card
            item(key = "all_sales_summary_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("all_sales_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.sales_all_total_label)} • ${data.lifetimeDateSpanLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = Formatters.formatInr(data.allSalesRevenue),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("all_sales_revenue_value")
                        )
                        Text(
                            text = "Cash ${Formatters.formatInr(data.allSalesCash)} • Bank/UPI ${Formatters.formatInr(data.allSalesUpi)} • Profit ${Formatters.formatInrDecimal(data.allSalesExactProfit)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Quick Action Bar: Add Total Day Sale + Add Individual Item Sale
        item(key = "sales_quick_add_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showDayTotalSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_day_total_sale_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.sales_add_day_total_btn),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showAddSaleSheet = true }
                        .testTag("open_add_manual_sale_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sales_add_item_btn),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Sales Entries Section Header
        val displayedSales = when (selectedTab) {
            0, 1 -> dateSales
            2 -> rangeSummary?.sales ?: emptyList()
            else -> data.allSalesChronological
        }
        item(key = "sales_entries_header") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = when (selectedTab) {
                        0 -> stringResource(R.string.quick_sale_today_entries_title)
                        1 -> stringResource(R.string.sales_entries_on_date, Formatters.formatShortDate(activeDateIso))
                        2 -> stringResource(
                            R.string.sales_entries_in_range,
                            Formatters.formatRangeLabel(rangeStartIso, rangeEndIso)
                        )
                        else -> stringResource(R.string.sales_all_header)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${displayedSales.size} ${if (displayedSales.size == 1) "entry" else "entries"} • ${stringResource(R.string.quick_sale_today_entries_hint)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (displayedSales.isEmpty()) {
            item(key = "empty_date_sales") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            when (selectedTab) {
                                0 -> R.string.quick_sale_no_today_entries
                                1 -> R.string.sales_no_entries_for_date
                                2 -> R.string.sales_no_entries_for_range
                                else -> R.string.sales_all_empty
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(displayedSales, key = { "sales_ledger_entry_${it.id}" }) { sale ->
                SaleLedgerEntryRow(
                    sale = sale,
                    alwaysShowDate = isAllSales || isRange || !isToday,
                    onEdit = { editingSale = sale },
                    onDelete = { deletingSale = sale }
                )
            }
        }
    }

    if (showClosingSheet) {
        ShopClosingBottomSheet(
            dateIso = activeDateIso,
            initialOpeningCash = openingCash,
            cashSales = cashSales,
            cashExpenses = cashExpenses,
            initialTakenHome = existingClosing?.cashTakenHome ?: 0L,
            initialNote = existingClosing?.note ?: "",
            isSubmitting = isSubmitting,
            onDismiss = { showClosingSheet = false },
            onSave = { opening, takenHome, remaining, note ->
                onSaveCashClosing(activeDateIso, opening, takenHome, remaining, note) {
                    showClosingSheet = false
                }
            }
        )
    }

    if (showAddSaleSheet) {
        AddManualSaleBottomSheet(
            products = data.products,
            initialDateIso = activeDateIso,
            todayDateIso = data.todayDate,
            defaultStaff = StaffMembers.normalize(activeSalesman),
            isSubmitting = isSubmitting,
            onDismiss = { showAddSaleSheet = false },
            onSave = { product, customName, qty, unitCostExact, unitSell, saleDate, staff, deductStock, mode, cashAmt, upiAmt ->
                onAddManualSale(
                    product,
                    customName,
                    qty,
                    unitCostExact,
                    unitSell,
                    saleDate,
                    staff,
                    deductStock,
                    mode,
                    cashAmt,
                    upiAmt
                ) {
                    showAddSaleSheet = false
                    if (saleDate != data.todayDate) {
                        selectedIsoDate = saleDate
                        selectedTab = 1
                    }
                }
            }
        )
    }

    if (showDayTotalSheet) {
        DayTotalSaleBottomSheet(
            initialDateIso = activeDateIso,
            defaultStaff = StaffMembers.normalize(activeSalesman),
            isSubmitting = isSubmitting,
            onDismiss = { showDayTotalSheet = false },
            onSave = { saleDate, cashAmt, upiAmt, estProfit, label, staff ->
                onAddDayTotalSale(saleDate, cashAmt, upiAmt, estProfit, label, staff) {
                    showDayTotalSheet = false
                    if (saleDate != data.todayDate && selectedTab != 3 && selectedTab != 2) {
                        selectedIsoDate = saleDate
                        selectedTab = 1
                    }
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
                    if (selectedTab != 3 && selectedTab != 2 && newSaleDate != data.todayDate && newSaleDate != activeDateIso) {
                        selectedIsoDate = newSaleDate
                        selectedTab = 1
                    }
                }
            }
        )
    }

    val saleToDelete = deletingSale
    if (saleToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingSale = null },
            title = { Text(stringResource(R.string.delete_sale_title)) },
            text = {
                Text(
                    if (saleToDelete.isDayTotalSale) {
                        stringResource(
                            R.string.delete_day_total_message,
                            Formatters.formatInr(saleToDelete.totalRevenue),
                            Formatters.formatShortDate(saleToDelete.saleDate)
                        )
                    } else {
                        stringResource(
                            R.string.delete_sale_message,
                            Formatters.formatInr(saleToDelete.totalRevenue),
                            saleToDelete.quantity
                        )
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSale(saleToDelete, productById[saleToDelete.productId])
                        deletingSale = null
                    },
                    modifier = Modifier.testTag("confirm_delete_sale_button")
                ) {
                    Text(
                        text = stringResource(R.string.delete_entry_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSale = null }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }
}

@Composable
private fun CashBankBalancesCard(
    isToday: Boolean,
    bankSales: Long,
    cashSales: Long
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cash_bank_balances_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.sales_cash_bank_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BalanceMetricTile(
                    label = stringResource(
                        if (isToday) R.string.sales_today_bank else R.string.sales_date_bank
                    ),
                    value = Formatters.formatInr(bankSales),
                    subtitle = "UPI received",
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    accentColor = MaterialTheme.colorScheme.primary,
                    testTag = "metric_today_bank",
                    modifier = Modifier.weight(1f)
                )
                BalanceMetricTile(
                    label = stringResource(
                        if (isToday) R.string.sales_today_cash else R.string.sales_date_cash
                    ),
                    value = Formatters.formatInr(cashSales),
                    subtitle = "Cash received",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    accentColor = MaterialTheme.colorScheme.secondary,
                    testTag = "metric_today_cash",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BalanceMetricTile(
    label: String,
    value: String,
    subtitle: String,
    containerColor: Color,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ShopClosingSummaryCard(
    existingClosing: DailyCashClosing?,
    openingCash: Long,
    cashTakenHome: Long,
    cashInCounter: Long,
    onOpenClosingSheet: () -> Unit
) {
    val isClosed = existingClosing != null
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shop_closing_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.sales_closing_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isClosed) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    }
                ) {
                    Text(
                        text = stringResource(
                            if (isClosed) R.string.sales_closing_status_closed
                            else R.string.sales_closing_status_open
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isClosed) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClosingStatItem(
                    label = stringResource(R.string.sales_closing_opening),
                    value = Formatters.formatInr(openingCash),
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                ClosingStatItem(
                    label = stringResource(R.string.sales_closing_taken_home),
                    value = Formatters.formatInr(cashTakenHome),
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                ClosingStatItem(
                    label = stringResource(R.string.sales_closing_left_counter),
                    value = Formatters.formatInr(cashInCounter.coerceAtLeast(0L)),
                    valueColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }

            if (existingClosing != null && existingClosing.note.isNotBlank()) {
                Text(
                    text = "Note: ${existingClosing.note} (${existingClosing.closedBy})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = onOpenClosingSheet,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isClosed) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = if (isClosed) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("open_shop_closing_button")
            ) {
                Text(
                    text = stringResource(
                        if (isClosed) R.string.sales_closing_btn_edit
                        else R.string.sales_closing_btn_close
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ClosingStatItem(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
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
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShopClosingBottomSheet(
    dateIso: String,
    initialOpeningCash: Long,
    cashSales: Long,
    cashExpenses: Long,
    initialTakenHome: Long,
    initialNote: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (openingCash: Long, cashTakenHome: Long, remainingCounterCash: Long, note: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var openingText by remember(dateIso, initialOpeningCash) { mutableStateOf(initialOpeningCash.toString()) }
    var takenHomeText by remember(dateIso, initialTakenHome) {
        mutableStateOf(if (initialTakenHome > 0L) initialTakenHome.toString() else "")
    }
    var noteText by remember(dateIso, initialNote) { mutableStateOf(initialNote) }

    val openingVal = openingText.toLongOrNull() ?: 0L
    val takenHomeVal = takenHomeText.toLongOrNull() ?: 0L
    val grossDrawerCash = openingVal + cashSales
    var deductCashExpenses by remember(dateIso, cashExpenses) {
        mutableStateOf(cashExpenses > 0L && cashExpenses <= (initialOpeningCash + cashSales))
    }
    val appliedExpenses = if (deductCashExpenses) cashExpenses else 0L
    val availableCash = (grossDrawerCash - appliedExpenses).coerceAtLeast(0L)
    val remainingCounter = (availableCash - takenHomeVal).coerceAtLeast(0L)
    val takenExceedsAvailable = takenHomeVal > availableCash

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
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sales_closing_modal_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = Formatters.formatFullDate(dateIso),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .size(34.dp)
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

            Text(
                text = stringResource(R.string.sales_closing_modal_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ShopInputField(
                label = stringResource(R.string.sales_closing_opening_input),
                value = openingText,
                onValueChange = { openingText = it.filter { c -> c.isDigit() } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                testTag = "closing_opening_cash_input"
            )

            // Clean Vertical Receipt Breakdown Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.sales_closing_row_opening),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = Formatters.formatInr(openingVal),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.sales_closing_row_cash_sales),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "+${Formatters.formatInr(cashSales)}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Medium
                            ),
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (cashExpenses > 0L) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${stringResource(R.string.sales_closing_deduct_exp_title)} (${Formatters.formatInr(cashExpenses)})",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.sales_closing_deduct_exp_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = deductCashExpenses,
                                onCheckedChange = { deductCashExpenses = it },
                                modifier = Modifier.testTag("closing_deduct_expenses_switch")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.sales_closing_available_label),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = Formatters.formatInr(availableCash),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            ShopInputField(
                label = stringResource(R.string.sales_closing_home_input),
                value = takenHomeText,
                onValueChange = { takenHomeText = it.filter { c -> c.isDigit() } },
                placeholder = "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                testTag = "closing_taken_home_input"
            )

            // Quick settlement chips
            if (availableCash > 0L) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterPillChip(
                        label = "Take ₹0",
                        selected = takenHomeVal == 0L,
                        onClick = { takenHomeText = "0" },
                        testTag = "closing_chip_zero"
                    )
                    if (availableCash > 2000L) {
                        val leave2k = availableCash - 2000L
                        FilterPillChip(
                            label = "Leave ₹2,000",
                            selected = takenHomeVal == leave2k,
                            onClick = { takenHomeText = leave2k.toString() },
                            testTag = "closing_chip_leave_2k"
                        )
                    }
                    FilterPillChip(
                        label = "Take all",
                        selected = takenHomeVal == availableCash,
                        onClick = { takenHomeText = availableCash.toString() },
                        testTag = "closing_chip_take_all"
                    )
                }
            }

            // Live Remaining in Counter Preview (always clean & non-negative)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (!takenExceedsAvailable) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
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
                            text = stringResource(R.string.sales_closing_remaining_preview),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (!takenExceedsAvailable) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                        if (takenExceedsAvailable) {
                            Text(
                                text = "Taken home exceeds available drawer cash",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Formatters.formatInr(remainingCounter),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (!takenExceedsAvailable) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            ShopInputField(
                label = stringResource(R.string.sales_closing_note_input),
                value = noteText,
                onValueChange = { noteText = it },
                placeholder = stringResource(R.string.sales_closing_note_placeholder),
                testTag = "closing_note_input"
            )

            Button(
                onClick = {
                    onSave(openingVal, takenHomeVal, remainingCounter, noteText)
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_shop_closing_button")
            ) {
                Text(
                    text = stringResource(R.string.sales_closing_save_btn),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun SaleLedgerEntryRow(
    sale: SaleRecord,
    alwaysShowDate: Boolean = false,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val staffName = StaffMembers.normalize(sale.performedBy)
    val (staffBg, staffFg) = staffBadgeColors(staffName)
    val timeLabel = Formatters.formatTimeOnly(sale.createdAt?.toDate())

    val mode = sale.effectivePaymentMode
    val (modeBg, modeFg, modeText) = when (mode) {
        PaymentMode.CASH -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            "Cash"
        )
        PaymentMode.UPI -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "UPI • Bank"
        )
        PaymentMode.SPLIT -> Triple(
            extendedColors.warningContainer,
            extendedColors.onWarningContainer,
            "Split • ${Formatters.formatInr(sale.effectiveCashAmount)} Cash + ${Formatters.formatInr(sale.effectiveUpiAmount)} UPI"
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_sale_entry_${sale.id}")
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (sale.isDayTotalSale) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.day_total_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = sale.productName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (sale.totalProfit != 0L) {
                            Text(
                                text = "Est. Profit ${Formatters.formatSignedInrDecimal(sale.exactTotalProfit)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    } else {
                        Text(
                            text = "${sale.quantity}× ${sale.productName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Rate ${Formatters.formatInr(sale.unitSell)} • Profit ${Formatters.formatSignedInrDecimal(sale.exactTotalProfit)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Surface(shape = CircleShape, color = modeBg) {
                        Text(
                            text = modeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = modeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Formatters.formatInr(sale.totalRevenue),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary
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
                            text = if (!alwaysShowDate && sale.saleDate == Formatters.todayIsoDate()) {
                                timeLabel
                            } else {
                                "${Formatters.formatShortDate(sale.saleDate)} • $timeLabel"
                            },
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
                            .testTag("edit_sale_${sale.id}"),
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
                            .testTag("delete_sale_${sale.id}"),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddManualSaleBottomSheet(
    products: List<Product>,
    initialDateIso: String,
    todayDateIso: String,
    defaultStaff: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        product: Product?,
        customName: String,
        quantity: Long,
        unitCostExact: Double,
        unitSell: Long,
        saleDate: String,
        performedBy: String,
        deductStock: Boolean,
        paymentMode: PaymentMode,
        cashAmount: Long?,
        upiAmount: Long?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedDate by remember(initialDateIso) { mutableStateOf(initialDateIso) }
    var sourceTab by remember { mutableIntStateOf(if (products.isNotEmpty()) 0 else 1) } // 0 = Catalog, 1 = Custom
    var selectedProductId by remember(products) { mutableStateOf(products.firstOrNull()?.id ?: "") }
    var productDropdownExpanded by remember { mutableStateOf(false) }

    val selectedProduct = products.firstOrNull { it.id == selectedProductId } ?: products.firstOrNull()

    var customName by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var unitCostText by remember { mutableStateOf("") }
    var unitSellText by remember(selectedProduct?.id, sourceTab) {
        mutableStateOf(
            if (sourceTab == 0 && selectedProduct != null) selectedProduct.sellPrice.toString() else ""
        )
    }
    var deductStock by remember(initialDateIso) { mutableStateOf(initialDateIso == todayDateIso) }
    var selectedStaff by remember(defaultStaff) { mutableStateOf(defaultStaff) }
    var selectedMode by remember { mutableStateOf(PaymentMode.CASH) }
    var cashText by remember { mutableStateOf("") }
    var upiText by remember { mutableStateOf("") }

    val isCatalogMode = sourceTab == 0 && selectedProduct != null
    val qtyVal = qtyText.toLongOrNull() ?: 0L
    val sellVal = unitSellText.toLongOrNull() ?: 0L
    val costExactVal = if (isCatalogMode) {
        selectedProduct!!.effectiveUnitCost
    } else {
        unitCostText.toDoubleOrNull() ?: 0.0
    }
    val previewRev = qtyVal * sellVal
    val previewProfit = Formatters.roundTo2Decimals(qtyVal * (sellVal.toDouble() - costExactVal))
    val cashVal = cashText.toLongOrNull() ?: 0L
    val upiVal = upiText.toLongOrNull() ?: 0L
    val isSplitValid = selectedMode != PaymentMode.SPLIT ||
        (cashVal > 0L && upiVal > 0L && (cashVal + upiVal) == previewRev)
    val isFormValid = qtyVal >= 1L && sellVal > 0L && isSplitValid &&
        (isCatalogMode || customName.isNotBlank())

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
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.sales_add_modal_title),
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
                label = stringResource(R.string.sales_date_label),
                selectedIsoDate = selectedDate,
                onDateSelected = { picked ->
                    selectedDate = picked
                    deductStock = (picked == todayDateIso)
                },
                testTag = "add_sale_date_picker"
            )

            if (products.isNotEmpty()) {
                SegmentedPillTabs(
                    leftLabel = stringResource(R.string.sales_item_source_catalog),
                    rightLabel = stringResource(R.string.sales_item_source_custom),
                    selectedIndex = sourceTab,
                    onSelect = { idx ->
                        sourceTab = idx
                        if (idx == 0 && selectedProduct != null) {
                            unitSellText = selectedProduct.sellPrice.toString()
                        }
                    },
                    leftTag = "manual_sale_source_catalog",
                    rightTag = "manual_sale_source_custom"
                )
            }

            if (isCatalogMode) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.stock_select_item),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ExposedDropdownMenuBox(
                        expanded = productDropdownExpanded,
                        onExpandedChange = { productDropdownExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedProduct!!.name,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = productDropdownExpanded)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("manual_sale_product_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = productDropdownExpanded,
                            onDismissRequest = { productDropdownExpanded = false }
                        ) {
                            products.forEach { prod ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${prod.name} — ${Formatters.formatInr(prod.sellPrice)} (Cost ${Formatters.formatInrDecimal(prod.effectiveUnitCost)})",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    onClick = {
                                        selectedProductId = prod.id
                                        unitSellText = prod.sellPrice.toString()
                                        productDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShopInputField(
                        label = stringResource(R.string.edit_sale_qty_label),
                        value = qtyText,
                        onValueChange = { raw ->
                            qtyText = raw.filter { it.isDigit() }
                            val newTotal = (qtyText.toLongOrNull() ?: 0L) * sellVal
                            if (selectedMode == PaymentMode.SPLIT) {
                                val half = newTotal / 2L
                                cashText = half.toString()
                                upiText = (newTotal - half).toString()
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "manual_sale_qty_input",
                        modifier = Modifier.weight(1f)
                    )
                    ShopInputField(
                        label = stringResource(R.string.edit_sale_price_label),
                        value = unitSellText,
                        onValueChange = { raw ->
                            unitSellText = raw.filter { it.isDigit() }
                            val newTotal = qtyVal * (unitSellText.toLongOrNull() ?: 0L)
                            if (selectedMode == PaymentMode.SPLIT) {
                                val half = newTotal / 2L
                                cashText = half.toString()
                                upiText = (newTotal - half).toString()
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "manual_sale_price_input",
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sales_deduct_stock_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.sales_deduct_stock_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = deductStock,
                            onCheckedChange = { deductStock = it },
                            modifier = Modifier.testTag("manual_sale_deduct_stock_switch")
                        )
                    }
                }
            } else {
                ShopInputField(
                    label = stringResource(R.string.sales_custom_item_label),
                    value = customName,
                    onValueChange = { customName = it },
                    placeholder = stringResource(R.string.sales_custom_item_placeholder),
                    testTag = "manual_sale_custom_name_input"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShopInputField(
                        label = stringResource(R.string.stock_qty_short),
                        value = qtyText,
                        onValueChange = { raw ->
                            qtyText = raw.filter { it.isDigit() }
                            val newTotal = (qtyText.toLongOrNull() ?: 0L) * sellVal
                            if (selectedMode == PaymentMode.SPLIT) {
                                val half = newTotal / 2L
                                cashText = half.toString()
                                upiText = (newTotal - half).toString()
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "manual_sale_qty_input",
                        modifier = Modifier.weight(0.8f)
                    )
                    ShopInputField(
                        label = stringResource(R.string.sales_unit_cost_label),
                        value = unitCostText,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() || it == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                unitCostText = filtered
                            }
                        },
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        testTag = "manual_sale_cost_input",
                        modifier = Modifier.weight(1f)
                    )
                    ShopInputField(
                        label = stringResource(R.string.stock_sell_short),
                        value = unitSellText,
                        onValueChange = { raw ->
                            unitSellText = raw.filter { it.isDigit() }
                            val newTotal = qtyVal * (unitSellText.toLongOrNull() ?: 0L)
                            if (selectedMode == PaymentMode.SPLIT) {
                                val half = newTotal / 2L
                                cashText = half.toString()
                                upiText = (newTotal - half).toString()
                            }
                        },
                        placeholder = "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "manual_sale_price_input",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Payment Mode Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.payment_mode_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMode.entries.forEach { mode ->
                        FilterPillChip(
                            label = mode.label,
                            selected = selectedMode == mode,
                            onClick = {
                                selectedMode = mode
                                if (mode == PaymentMode.SPLIT) {
                                    val half = previewRev / 2L
                                    cashText = half.toString()
                                    upiText = (previewRev - half).toString()
                                }
                            },
                            testTag = "manual_sale_mode_${mode.key}"
                        )
                    }
                }
            }

            if (selectedMode == PaymentMode.SPLIT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShopInputField(
                        label = stringResource(R.string.payment_cash_amount_label),
                        value = cashText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }
                            cashText = digits
                            val entered = digits.toLongOrNull() ?: 0L
                            if (entered <= previewRev) {
                                upiText = (previewRev - entered).toString()
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "manual_sale_split_cash_input",
                        modifier = Modifier.weight(1f)
                    )
                    ShopInputField(
                        label = stringResource(R.string.payment_upi_amount_label),
                        value = upiText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }
                            upiText = digits
                            val entered = digits.toLongOrNull() ?: 0L
                            if (entered <= previewRev) {
                                cashText = (previewRev - entered).toString()
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "manual_sale_split_upi_input",
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!isSplitValid) {
                    Text(
                        text = stringResource(R.string.payment_split_error, Formatters.formatInr(previewRev)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Counter Staff Selector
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
                            testTag = "manual_sale_staff_${staff.lowercase()}"
                        )
                    }
                }
            }

            // Live Total & Profit Preview
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Total: ${Formatters.formatInr(previewRev)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "Profit ${Formatters.formatSignedInrDecimal(previewProfit)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
                    )
                }
            }

            Button(
                onClick = {
                    if (isFormValid) {
                        val finalCash = when (selectedMode) {
                            PaymentMode.CASH -> previewRev
                            PaymentMode.UPI -> 0L
                            PaymentMode.SPLIT -> cashVal
                        }
                        val finalUpi = when (selectedMode) {
                            PaymentMode.CASH -> 0L
                            PaymentMode.UPI -> previewRev
                            PaymentMode.SPLIT -> upiVal
                        }
                        onSave(
                            if (isCatalogMode) selectedProduct else null,
                            customName.trim(),
                            qtyVal,
                            costExactVal,
                            sellVal,
                            selectedDate,
                            selectedStaff,
                            if (isCatalogMode) deductStock else false,
                            selectedMode,
                            finalCash,
                            finalUpi
                        )
                    }
                },
                enabled = !isSubmitting && isFormValid,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_manual_sale_button")
            ) {
                Text(
                    text = stringResource(R.string.sales_save_entry_btn),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

