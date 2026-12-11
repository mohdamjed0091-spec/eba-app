package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiActionType
import com.example.ai.AiProposedAction
import com.example.ai.AiTurnHistory
import com.example.ai.ShopAiBrief
import com.example.ai.ShopAiService
import com.example.data.ActivityLog
import com.example.data.CustomerRequest
import com.example.data.DailyCashClosing
import com.example.data.DemandCategory
import com.example.data.DemandStatus
import com.example.data.ExpenseCategory
import com.example.data.ExpenseCategoryItem
import com.example.data.ExpenseCategoryKeys
import com.example.data.ExpensePaymentMode
import com.example.data.ExpenseRecord
import com.example.data.Formatters
import com.example.data.LocalShopPrefs
import com.example.data.PaymentMode
import com.example.data.Product
import com.example.data.ProductCategoryKeys
import com.example.data.SaleRecord
import com.example.data.ShopCategory
import com.example.data.ShopRepository
import com.example.data.ShopSettings
import com.example.data.StaffMembers
import com.example.data.StockTrip
import com.example.data.StockTripItem
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.math.roundToLong

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiBriefUiState {
    data object Idle : AiBriefUiState
    data object Loading : AiBriefUiState
    data class Success(val brief: ShopAiBrief, val updatedAtLabel: String) : AiBriefUiState
    data class Error(val message: String) : AiBriefUiState
}

enum class AiProposalStatus {
    NONE,
    PENDING,
    APPLYING,
    APPLIED,
    CANCELLED,
    FAILED
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timeLabel: String = Formatters.currentTimeLabel(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val retryQuestion: String? = null,
    val proposedActions: List<AiProposedAction> = emptyList(),
    val proposalStatus: AiProposalStatus = AiProposalStatus.NONE,
    val proposalResultNote: String = ""
)

data class PeriodItemRank(
    val name: String,
    val units: Long,
    val revenue: Long,
    val exactProfit: Double
)

data class PeriodFinancialSummary(
    val sales: List<SaleRecord>,
    val expenses: List<ExpenseRecord>,
    val grossSales: Long,
    val cashSales: Long,
    val upiSales: Long,
    val exactItemMargin: Double,
    val itemMargin: Long,
    val totalExpenses: Long,
    val cashExpenses: Long,
    val upiExpenses: Long,
    val exactNetProfit: Double,
    val netProfit: Long,
    val unitsSold: Long,
    val netCashFlow: Long,
    val netBankFlow: Long,
    val marginPercent: Int,
    val expenseByCategory: List<Pair<String, Long>>,
    val topItems: List<PeriodItemRank>
)

data class SaleToastData(
    val text: String,
    val profitBadge: String
)

data class StaffSalesSummary(
    val staffName: String,
    val revenue: Long,
    val profit: Long,
    val units: Long,
    val entriesCount: Int
)

data class DailyStaffBucket(
    val isoDate: String,
    val dayLabel: String,
    val totalRevenue: Long,
    val totalProfit: Long,
    val revenueByStaff: Map<String, Long>,
    val profitByStaff: Map<String, Long>
)

data class ProductSmartRank(
    val productId: String,
    val rank: Int, // 1 = top seller, 0 = no sales yet
    val todayUnits: Long,
    val recent7dUnits: Long,
    val totalUnitsSold: Long,
    val checkoutCount: Int,
    val smartScore: Double
)

data class ShopDashboardData(
    val settings: ShopSettings,
    val products: List<Product>,
    val sales: List<SaleRecord>,
    val expenses: List<ExpenseRecord>,
    val activeTrip: StockTrip,
    val activeTripItems: List<StockTripItem>,
    val previousTrips: List<StockTrip>,
    val activityLogs: List<ActivityLog>,
    val customerRequests: List<CustomerRequest> = emptyList(),
    val cashClosings: List<DailyCashClosing> = emptyList(),
    val categories: List<ShopCategory> = emptyList(),
    val expenseCategories: List<ExpenseCategoryItem> = emptyList()
) {
    fun categoryLabel(key: String): String {
        categories.firstOrNull { it.key.equals(key, ignoreCase = true) }?.let { return it.label }
        return ProductCategoryKeys.fallbackDisplayLabel(key)
    }

    val defaultCategoryKey: String
        get() = categories.firstOrNull()?.key ?: ProductCategoryKeys.FALLBACK

    fun expenseCategoryLabel(key: String): String {
        expenseCategories.firstOrNull { it.key.equals(key, ignoreCase = true) }?.let { return it.label }
        return ExpenseCategoryKeys.fallbackDisplayLabel(key)
    }

    val defaultExpenseCategoryKey: String
        get() = expenseCategories.firstOrNull()?.key ?: ExpenseCategoryKeys.FALLBACK

    val todayDate: String get() = Formatters.todayIsoDate()
    val currentMonthPrefix: String get() = Formatters.currentMonthPrefix()

    val todaySalesRecords: List<SaleRecord> get() = sales.filter { it.saleDate == todayDate }
    val monthSalesRecords: List<SaleRecord> get() = sales.filter { it.saleDate.startsWith(currentMonthPrefix) }

    val exactTodayProfit: Double get() = Formatters.roundTo2Decimals(todaySalesRecords.sumOf { it.exactTotalProfit })
    val todayProfit: Long get() = exactTodayProfit.roundToLong()
    val todayRevenue: Long get() = todaySalesRecords.sumOf { it.totalRevenue }
    val todayUnitsSold: Long get() = todaySalesRecords.sumOf { it.quantity }
    val todayAvgMarginPct: Int
        get() = if (todayRevenue > 0L) {
            ((exactTodayProfit / todayRevenue.toDouble()) * 100.0).roundToInt()
        } else 0

    val exactMonthProfitMargin: Double get() = Formatters.roundTo2Decimals(monthSalesRecords.sumOf { it.exactTotalProfit })
    val monthProfitMargin: Long get() = exactMonthProfitMargin.roundToLong()
    val monthRevenue: Long get() = monthSalesRecords.sumOf { it.totalRevenue }

    val todayExpenses: List<ExpenseRecord> get() = expenses.filter { it.expenseDate == todayDate }
    val monthExpenses: List<ExpenseRecord> get() = expenses.filter { it.expenseDate.startsWith(currentMonthPrefix) }

    val todayExpenseTotal: Long get() = todayExpenses.sumOf { it.amount }
    val monthExpenseTotal: Long get() = monthExpenses.sumOf { it.amount }

    val todayNetProfit: Long get() = todayProfit - todayExpenseTotal
    val monthNetProfit: Long get() = monthProfitMargin - monthExpenseTotal

    fun salesForDate(isoDate: String): List<SaleRecord> = sales.filter { it.saleDate == isoDate }

    fun salesInRange(startIso: String, endIso: String): List<SaleRecord> {
        val (s, e) = if (startIso <= endIso) startIso to endIso else endIso to startIso
        return allSalesChronological.filter { it.saleDate in s..e }
    }

    fun expensesInRange(startIso: String, endIso: String): List<ExpenseRecord> {
        val (s, e) = if (startIso <= endIso) startIso to endIso else endIso to startIso
        return allExpensesChronological.filter { it.expenseDate in s..e }
    }

    val allSalesChronological: List<SaleRecord>
        get() = sales.sortedWith(
            compareByDescending<SaleRecord> { it.saleDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
        )

    val allExpensesChronological: List<ExpenseRecord>
        get() = expenses.sortedWith(
            compareByDescending<ExpenseRecord> { it.expenseDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
        )

    val allSalesRevenue: Long get() = sales.sumOf { it.totalRevenue }
    val allSalesCash: Long get() = sales.sumOf { it.effectiveCashAmount }
    val allSalesUpi: Long get() = sales.sumOf { it.effectiveUpiAmount }
    val allSalesExactProfit: Double get() = Formatters.roundTo2Decimals(sales.sumOf { it.exactTotalProfit })

    val lifetimeDateSpanLabel: String
        get() {
            val allDates = buildList {
                sales.forEach { if (it.saleDate.isNotBlank()) add(it.saleDate) }
                expenses.forEach { if (it.expenseDate.isNotBlank()) add(it.expenseDate) }
            }
            if (allDates.isEmpty()) return "All time • No entries yet"
            val earliest = allDates.min()
            val latest = allDates.max()
            return "All time • ${Formatters.formatRangeLabel(earliest, latest)}"
        }

    fun summaryForPeriod(startIso: String? = null, endIso: String? = null): PeriodFinancialSummary {
        val periodSales = if (startIso != null && endIso != null) {
            salesInRange(startIso, endIso)
        } else {
            allSalesChronological
        }
        val periodExpenses = if (startIso != null && endIso != null) {
            expensesInRange(startIso, endIso)
        } else {
            allExpensesChronological
        }
        val gross = periodSales.sumOf { it.totalRevenue }
        val cashIn = periodSales.sumOf { it.effectiveCashAmount }
        val upiIn = periodSales.sumOf { it.effectiveUpiAmount }
        val exactMargin = Formatters.roundTo2Decimals(periodSales.sumOf { it.exactTotalProfit })
        val marginRounded = exactMargin.roundToLong()
        val expTotal = periodExpenses.sumOf { it.amount }
        val expCash = periodExpenses.sumOf { it.effectiveCashAmount }
        val expUpi = periodExpenses.sumOf { it.effectiveUpiAmount }
        val exactNet = Formatters.roundTo2Decimals(exactMargin - expTotal.toDouble())
        val netRounded = exactNet.roundToLong()
        val units = periodSales.sumOf { it.quantity }
        val marginPct = if (gross > 0L) {
            ((exactMargin / gross.toDouble()) * 100.0).roundToInt()
        } else 0
        val expByCat = periodExpenses
            .groupBy { expenseCategoryLabel(it.category) }
            .map { (catLabel, list) -> catLabel to list.sumOf { it.amount } }
            .sortedByDescending { it.second }
        val topPeriodItems = periodSales
            .filterNot { it.isDayTotalSale }
            .groupBy { it.productName.ifBlank { "Item" } }
            .map { (itemName, list) ->
                PeriodItemRank(
                    name = itemName,
                    units = list.sumOf { it.quantity },
                    revenue = list.sumOf { it.totalRevenue },
                    exactProfit = Formatters.roundTo2Decimals(list.sumOf { it.exactTotalProfit })
                )
            }
            .sortedByDescending { it.revenue }
            .take(6)

        return PeriodFinancialSummary(
            sales = periodSales,
            expenses = periodExpenses,
            grossSales = gross,
            cashSales = cashIn,
            upiSales = upiIn,
            exactItemMargin = exactMargin,
            itemMargin = marginRounded,
            totalExpenses = expTotal,
            cashExpenses = expCash,
            upiExpenses = expUpi,
            exactNetProfit = exactNet,
            netProfit = netRounded,
            unitsSold = units,
            netCashFlow = cashIn - expCash,
            netBankFlow = upiIn - expUpi,
            marginPercent = marginPct,
            expenseByCategory = expByCat,
            topItems = topPeriodItems
        )
    }

    fun expensesForDate(isoDate: String): List<ExpenseRecord> = expenses.filter { it.expenseDate == isoDate }
    fun revenueForDate(isoDate: String): Long = salesForDate(isoDate).sumOf { it.totalRevenue }
    fun exactProfitForDate(isoDate: String): Double =
        Formatters.roundTo2Decimals(salesForDate(isoDate).sumOf { it.exactTotalProfit })
    fun profitForDate(isoDate: String): Long = exactProfitForDate(isoDate).roundToLong()
    fun unitsSoldForDate(isoDate: String): Long = salesForDate(isoDate).sumOf { it.quantity }
    fun avgMarginPctForDate(isoDate: String): Int {
        val rev = revenueForDate(isoDate)
        return if (rev > 0L) ((exactProfitForDate(isoDate) / rev.toDouble()) * 100.0).roundToInt() else 0
    }
    fun expenseTotalForDate(isoDate: String): Long = expensesForDate(isoDate).sumOf { it.amount }
    fun netProfitForDate(isoDate: String): Long = profitForDate(isoDate) - expenseTotalForDate(isoDate)

    // --- Daily Cash vs Bank (UPI) & Shop Counter Settlement ---
    fun cashSalesForDate(isoDate: String): Long = salesForDate(isoDate).sumOf { it.effectiveCashAmount }
    fun bankSalesForDate(isoDate: String): Long = salesForDate(isoDate).sumOf { it.effectiveUpiAmount }
    fun cashExpensesForDate(isoDate: String): Long =
        expensesForDate(isoDate).sumOf { it.effectiveCashAmount }
    fun bankExpensesForDate(isoDate: String): Long =
        expensesForDate(isoDate).sumOf { it.effectiveUpiAmount }

    fun closingForDate(isoDate: String): DailyCashClosing? =
        cashClosings.firstOrNull { it.closingDate == isoDate }

    fun suggestedOpeningCashForDate(isoDate: String): Long =
        cashClosings
            .filter { it.closingDate < isoDate }
            .maxByOrNull { it.closingDate }
            ?.remainingCounterCash
            ?.coerceAtLeast(0L)
            ?: 0L

    fun openingCounterCashForDate(isoDate: String): Long =
        closingForDate(isoDate)?.openingCash ?: suggestedOpeningCashForDate(isoDate)

    fun cashTakenHomeForDate(isoDate: String): Long =
        closingForDate(isoDate)?.cashTakenHome ?: 0L

    fun availableCounterCashForDate(isoDate: String): Long {
        val grossCash = openingCounterCashForDate(isoDate) + cashSalesForDate(isoDate)
        val cashExp = cashExpensesForDate(isoDate)
        val deductibleExp = if (cashExp <= grossCash) cashExp else 0L
        return (grossCash - deductibleExp).coerceAtLeast(0L)
    }

    fun cashInCounterForDate(isoDate: String): Long {
        val saved = closingForDate(isoDate)
        if (saved != null) {
            return saved.remainingCounterCash.coerceAtLeast(0L)
        }
        return (availableCounterCashForDate(isoDate) - cashTakenHomeForDate(isoDate)).coerceAtLeast(0L)
    }

    fun cashInBankUpToDate(isoDate: String): Long {
        val totalUpiIn = sales.filter { it.saleDate <= isoDate }.sumOf { it.effectiveUpiAmount }
        val totalUpiOut = expenses
            .filter { it.expenseDate <= isoDate }
            .sumOf { it.effectiveUpiAmount }
        return totalUpiIn - totalUpiOut
    }

    val todayCashSales: Long get() = cashSalesForDate(todayDate)
    val todayBankSales: Long get() = bankSalesForDate(todayDate)
    val todayCashExpenses: Long get() = cashExpensesForDate(todayDate)
    val todayBankExpenses: Long get() = bankExpensesForDate(todayDate)
    val todayCashInCounter: Long get() = cashInCounterForDate(todayDate)
    val todayCashInBank: Long get() = cashInBankUpToDate(todayDate)

    val lowStockCount: Int get() = products.count { it.stock <= 5L }
    val avgCatalogMarginPct: Int
        get() = if (products.isEmpty()) 0 else {
            (products.sumOf { it.marginPercent.toDouble() } / products.size).roundToInt()
        }

    val topMarginEarners: List<Product>
        get() = products.filter { it.soldMonthCount > 0L }.sortedByDescending { it.monthProfitEarned }.take(3)

    val topSellingByUnits: List<Product>
        get() = products.filter { it.soldMonthCount > 0L }.sortedByDescending { it.soldMonthCount }.take(6)

    val topSellingByProfit: List<Product>
        get() = products.filter { it.soldMonthCount > 0L }.sortedByDescending { it.monthProfitEarned }.take(6)

    val topCustomerRequests: List<CustomerRequest>
        get() = customerRequests.sortedByDescending { it.askCount }

    /**
     * Learns dynamically from live sales history (today's momentum, last 7 days demand,
     * checkout frequency, and cumulative units sold) so the fastest-selling in-stock items
     * automatically stay pinned at the top of Quick Sale.
     */
    val smartRankByProductId: Map<String, ProductSmartRank>
        get() {
            val today = todayDate
            val recent7dSet = weeklyDates7d.toSet()
            val salesByProd = sales.groupBy { it.productId }

            val rawStats = products.map { product ->
                val prodSales = salesByProd[product.id].orEmpty()
                val todayUnits = prodSales.filter { it.saleDate == today }.sumOf { it.quantity }
                val recent7dUnits = prodSales.filter { it.saleDate in recent7dSet }.sumOf { it.quantity }
                val recordedUnits = prodSales.sumOf { it.quantity }
                val totalUnits = maxOf(recordedUnits, product.soldMonthCount)
                val checkouts = prodSales.size
                val score = (todayUnits * 3.0) +
                    (recent7dUnits * 5.0) +
                    (checkouts * 4.0) +
                    (totalUnits * 1.5)
                ProductSmartRank(
                    productId = product.id,
                    rank = 0,
                    todayUnits = todayUnits,
                    recent7dUnits = recent7dUnits,
                    totalUnitsSold = totalUnits,
                    checkoutCount = checkouts,
                    smartScore = score
                )
            }

            val rankedPositive = rawStats
                .filter { it.totalUnitsSold > 0L }
                .sortedWith(
                    compareByDescending<ProductSmartRank> { it.smartScore }
                        .thenByDescending { it.todayUnits }
                        .thenByDescending { it.totalUnitsSold }
                )

            val rankNumberById = rankedPositive
                .mapIndexed { idx, stat -> stat.productId to (idx + 1) }
                .toMap()

            return rawStats.associate { stat ->
                stat.productId to stat.copy(rank = rankNumberById[stat.productId] ?: 0)
            }
        }

    val hasSalesHistory: Boolean
        get() = smartRankByProductId.values.any { it.totalUnitsSold > 0L }

    val smartRankedProducts: List<Product>
        get() {
            val rankMap = smartRankByProductId
            return products.sortedWith(
                compareByDescending<Product> { it.stock > 0L }
                    .thenByDescending { rankMap[it.id]?.smartScore ?: 0.0 }
                    .thenByDescending { rankMap[it.id]?.todayUnits ?: 0L }
                    .thenByDescending { rankMap[it.id]?.totalUnitsSold ?: 0L }
                    .thenBy { it.name.lowercase() }
            )
        }

    val tripStockCost: Long get() = activeTripItems.sumOf { it.lineTotal }
    val tripTotalUnits: Long get() = activeTripItems.sumOf { it.quantity }
    val tripNewSkuCount: Int get() = activeTripItems.count { it.newSkuFlag }
    val tripTotalExpense: Long get() = tripStockCost + activeTrip.extraExpense

    fun salesByStaffForDates(dateSet: Set<String>): List<StaffSalesSummary> {
        val scoped = sales.filter { it.saleDate in dateSet }
        return StaffMembers.ALL.map { member ->
            val mine = scoped.filter { StaffMembers.normalize(it.performedBy) == member }
            StaffSalesSummary(
                staffName = member,
                revenue = mine.sumOf { it.totalRevenue },
                profit = mine.sumOf { it.totalProfit },
                units = mine.sumOf { it.quantity },
                entriesCount = mine.size
            )
        }
    }

    val todaySalesByStaff: List<StaffSalesSummary>
        get() = salesByStaffForDates(setOf(todayDate))

    val weeklyDates7d: List<String>
        get() = Formatters.lastNDaysIsoDates(7)

    val weeklySalesByStaff: List<StaffSalesSummary>
        get() = salesByStaffForDates(weeklyDates7d.toSet())

    val weeklyDailyBuckets: List<DailyStaffBucket>
        get() = weeklyDates7d.map { iso ->
            val daySales = sales.filter { it.saleDate == iso }
            val revByStaff = StaffMembers.ALL.associateWith { staff ->
                daySales.filter { StaffMembers.normalize(it.performedBy) == staff }.sumOf { it.totalRevenue }
            }
            val profitByStaff = StaffMembers.ALL.associateWith { staff ->
                daySales.filter { StaffMembers.normalize(it.performedBy) == staff }.sumOf { it.totalProfit }
            }
            DailyStaffBucket(
                isoDate = iso,
                dayLabel = if (iso == todayDate) "Today" else Formatters.shortWeekdayLabel(iso),
                totalRevenue = daySales.sumOf { it.totalRevenue },
                totalProfit = daySales.sumOf { it.totalProfit },
                revenueByStaff = revByStaff,
                profitByStaff = profitByStaff
            )
        }

    fun buildAiContextSummary(): String = buildString {
        val lifetime = summaryForPeriod()
        val weekPair = Formatters.weekRangeEndingOn(todayDate)
        val weekSummary = summaryForPeriod(weekPair.first, weekPair.second)

        appendLine("Shop: ${settings.displayName}")
        appendLine("Today ($todayDate): Gross Sales ${Formatters.formatInr(todayRevenue)} (Cash ${Formatters.formatInr(todayCashSales)}, UPI/Bank ${Formatters.formatInr(todayBankSales)}), Item Margin ${Formatters.formatInrDecimal(exactTodayProfit)}, Expenses ${Formatters.formatInr(todayExpenseTotal)} (Cash ${Formatters.formatInr(todayCashExpenses)}, UPI ${Formatters.formatInr(todayBankExpenses)}), Net Profit ${Formatters.formatInr(todayNetProfit)}, Units Sold $todayUnitsSold")
        appendLine("Counter & Bank Balances Today: Cash in Counter ${Formatters.formatInr(todayCashInCounter)} (Opening ${Formatters.formatInr(openingCounterCashForDate(todayDate))}, Taken Home ${Formatters.formatInr(cashTakenHomeForDate(todayDate))}) | Cash in Bank ${Formatters.formatInr(todayCashInBank)}")
        appendLine("Last 7 Days (${weekPair.first} to ${weekPair.second}): Gross Sales ${Formatters.formatInr(weekSummary.grossSales)} (Cash ${Formatters.formatInr(weekSummary.cashSales)}, UPI ${Formatters.formatInr(weekSummary.upiSales)}), Margin ${Formatters.formatInrDecimal(weekSummary.exactItemMargin)}, Expenses ${Formatters.formatInr(weekSummary.totalExpenses)}, Net Profit ${Formatters.formatInr(weekSummary.netProfit)}")
        appendLine("This Month (${Formatters.currentMonthName()}): Gross Sales ${Formatters.formatInr(monthRevenue)}, Item Margin ${Formatters.formatInr(monthProfitMargin)}, Expenses ${Formatters.formatInr(monthExpenseTotal)}, Net Profit ${Formatters.formatInr(monthNetProfit)}")
        appendLine("LIFETIME ($lifetimeDateSpanLabel): Gross Sales ${Formatters.formatInr(lifetime.grossSales)} (Cash ${Formatters.formatInr(lifetime.cashSales)}, UPI ${Formatters.formatInr(lifetime.upiSales)}), Item Margin ${Formatters.formatInrDecimal(lifetime.exactItemMargin)}, Total Expenses ${Formatters.formatInr(lifetime.totalExpenses)} (Cash ${Formatters.formatInr(lifetime.cashExpenses)}, UPI ${Formatters.formatInr(lifetime.upiExpenses)}), Lifetime Net Profit ${Formatters.formatInr(lifetime.netProfit)}, Units Sold ${lifetime.unitsSold}, Total Sale Entries ${lifetime.sales.size}, Total Expense Entries ${lifetime.expenses.size}")

        if (lifetime.expenseByCategory.isNotEmpty()) {
            appendLine("Lifetime Expenses by Category: " + lifetime.expenseByCategory.joinToString("; ") { (cat, amt) ->
                "$cat ${Formatters.formatInr(amt)}"
            })
        }

        val activeDates = buildSet {
            sales.forEach { if (it.saleDate.isNotBlank()) add(it.saleDate) }
            expenses.forEach { if (it.expenseDate.isNotBlank()) add(it.expenseDate) }
            add(todayDate)
        }.sortedDescending().take(45)

        appendLine("Date-by-Date Daily Ledger (Date | Sales | Cash | UPI | Margin | Expenses | Net):")
        activeDates.forEach { iso ->
            val rev = revenueForDate(iso)
            val cIn = cashSalesForDate(iso)
            val uIn = bankSalesForDate(iso)
            val margin = profitForDate(iso)
            val exp = expenseTotalForDate(iso)
            val net = margin - exp
            appendLine("  $iso | Sales ${Formatters.formatInr(rev)} (Cash ${Formatters.formatInr(cIn)}, UPI ${Formatters.formatInr(uIn)}) | Margin ${Formatters.formatInr(margin)} | Exp ${Formatters.formatInr(exp)} | Net ${Formatters.formatInr(net)}")
        }

        appendLine("Catalog SKUs (${products.size} total) [id | name | category | cost | sell | stock | soldMonth]:")
        if (products.isEmpty()) {
            appendLine("  None added yet")
        } else {
            products.take(40).forEach { p ->
                appendLine("  ${p.id} | ${p.name} | ${p.category} | cost=${p.costPrice} | sell=${p.sellPrice} | stock=${p.stock} | soldMonth=${p.soldMonthCount}")
            }
        }

        val lowStock = products.filter { it.stock <= 8L }.sortedBy { it.stock }
        appendLine("Low Stock Items (<=8 left): " + if (lowStock.isEmpty()) "None" else lowStock.joinToString("; ") {
            "${it.name} (${it.stock} left, sold ${it.soldMonthCount}/mo)"
        })

        appendLine("Recent Sales [id | date | qty×product | unitSell | revenue | mode]:")
        if (allSalesChronological.isEmpty()) {
            appendLine("  None recorded yet")
        } else {
            allSalesChronological.take(25).forEach { s ->
                appendLine("  ${s.id} | ${s.saleDate} | ${s.quantity}× ${s.productName} | unitSell=${s.unitSell} | rev=${s.totalRevenue} | mode=${s.effectivePaymentMode.key}")
            }
        }

        appendLine("Recent Expenses [id | date | title | category | amount | mode]:")
        if (allExpensesChronological.isEmpty()) {
            appendLine("  None recorded yet")
        } else {
            allExpensesChronological.take(25).forEach { e ->
                appendLine("  ${e.id} | ${e.expenseDate} | ${e.title} | ${expenseCategoryLabel(e.category)} | amount=${e.amount} | mode=${e.effectivePaymentMode.key}")
            }
        }

        appendLine("Customer Demand Requests [id | item | asks | status | note]:")
        if (customerRequests.isEmpty()) {
            appendLine("  None logged yet")
        } else {
            topCustomerRequests.take(15).forEach { r ->
                appendLine("  ${r.id} | ${r.itemName} | ${r.askCount} asks | ${r.status} | ${r.note}")
            }
        }
    }
}

data class TransientUiState(
    val saleQuantities: Map<String, Long> = emptyMap(),
    val saleToast: SaleToastData? = null,
    val actionError: String? = null,
    val settingsSavedBadge: Boolean = false,
    val isSubmitting: Boolean = false
)

class ShopViewModel(
    private val repository: ShopRepository,
    private val localPrefs: LocalShopPrefs,
    private val currentUserId: String,
    private val aiService: ShopAiService = ShopAiService()
) : ViewModel() {

    private val _transient = MutableStateFlow(TransientUiState())
    val transient: StateFlow<TransientUiState> = _transient.asStateFlow()

    val activeSalesman: StateFlow<String> = localPrefs.activeSalesman
    val dismissedUpdateKey: StateFlow<String> = localPrefs.dismissedUpdateKey

    private val _aiBriefState = MutableStateFlow<AiBriefUiState>(AiBriefUiState.Idle)
    val aiBriefState: StateFlow<AiBriefUiState> = _aiBriefState.asStateFlow()

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _isAiStreaming = MutableStateFlow(false)
    val isAiStreaming: StateFlow<Boolean> = _isAiStreaming.asStateFlow()

    private val _aiChatError = MutableStateFlow<String?>(null)
    val aiChatError: StateFlow<String?> = _aiChatError.asStateFlow()

    private var toastJob: Job? = null
    private var savedBadgeJob: Job? = null
    private var aiBriefJob: Job? = null
    private var aiChatJob: Job? = null

    init {
        viewModelScope.launch {
            val seedResult = repository.ensureInitialSeed(currentUserId)
            seedResult.onFailure { err ->
                _transient.update {
                    it.copy(actionError = err.localizedMessage ?: "Unable to initialize shop ledger")
                }
            }
        }
    }

    private fun currentActor(): String {
        val selected = localPrefs.activeSalesman.value
        return StaffMembers.normalize(selected)
    }

    fun selectSalesman(name: String) {
        localPrefs.setActiveSalesman(name)
        showSaleToast("Counter staff set to $name", "This phone")
    }

    private val coreLedgerFlow = combine(
        repository.observeSettings(currentUserId).onEach { settings ->
            localPrefs.cacheBranding(settings)
        },
        repository.observeProducts(currentUserId),
        repository.observeSales(currentUserId),
        repository.observeExpenses(currentUserId),
        repository.observeStockTrips(currentUserId)
    ) { settings, products, sales, expenses, trips ->
        CoreLedgerSnapshot(settings, products, sales, expenses, trips)
    }

    private val secondaryLedgerFlow = combine(
        repository.observeTripItems(currentUserId, ACTIVE_TRIP_ID),
        repository.observeActivityLogs(currentUserId),
        repository.observeCustomerRequests(currentUserId),
        repository.observeCashClosings(currentUserId),
        repository.observeCategories(currentUserId)
    ) { activeItems, activityLogs, customerRequests, cashClosings, categories ->
        SecondaryLedgerSnapshot(activeItems, activityLogs, customerRequests, cashClosings, categories)
    }

    private val combinedDataFlow = combine(
        coreLedgerFlow,
        secondaryLedgerFlow,
        repository.observeExpenseCategories(currentUserId)
    ) { core, secondary, expenseCategories ->
        val activeTrip = core.trips.firstOrNull { it.id == ACTIVE_TRIP_ID }
            ?: core.trips.firstOrNull { it.status == "active" }
            ?: StockTrip(
                id = ACTIVE_TRIP_ID,
                userId = currentUserId,
                tripDate = Formatters.todayIsoDate(),
                supplierNote = "Market Trip",
                extraExpense = 0L,
                status = "active"
            )
        val previousTrips = core.trips.filter { it.id != activeTrip.id }

        ShopDashboardData(
            settings = core.settings,
            products = core.products,
            sales = core.sales,
            expenses = core.expenses,
            activeTrip = activeTrip,
            activeTripItems = secondary.activeItems,
            previousTrips = previousTrips,
            activityLogs = secondary.activityLogs,
            customerRequests = secondary.customerRequests,
            cashClosings = secondary.cashClosings,
            categories = secondary.categories,
            expenseCategories = expenseCategories
        )
    }

    val dashboardState: StateFlow<UiState<ShopDashboardData>> = combinedDataFlow
        .map<ShopDashboardData, UiState<ShopDashboardData>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing shop data", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync shop data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private data class CoreLedgerSnapshot(
        val settings: ShopSettings,
        val products: List<Product>,
        val sales: List<SaleRecord>,
        val expenses: List<ExpenseRecord>,
        val trips: List<StockTrip>
    )

    private data class SecondaryLedgerSnapshot(
        val activeItems: List<StockTripItem>,
        val activityLogs: List<ActivityLog>,
        val customerRequests: List<CustomerRequest>,
        val cashClosings: List<DailyCashClosing>,
        val categories: List<ShopCategory>
    )

    // --- Quick Sale & Sale Edit/Delete ---

    fun incrementSaleQty(product: Product) {
        if (product.stock <= 0L) return
        _transient.update { state ->
            val current = state.saleQuantities[product.id] ?: 1L
            val next = (current + 1L).coerceAtMost(product.stock)
            state.copy(saleQuantities = state.saleQuantities + (product.id to next))
        }
    }

    fun decrementSaleQty(product: Product) {
        if (product.stock <= 0L) return
        _transient.update { state ->
            val current = state.saleQuantities[product.id] ?: 1L
            val next = (current - 1L).coerceAtLeast(1L)
            state.copy(saleQuantities = state.saleQuantities + (product.id to next))
        }
    }

    fun markProductSold(
        product: Product,
        paymentMode: PaymentMode = PaymentMode.CASH,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        onDone: () -> Unit = {}
    ) {
        if (product.stock <= 0L) return
        val qty = (_transient.value.saleQuantities[product.id] ?: 1L).coerceIn(1L, product.stock)
        val actor = currentActor()
        val modeTag = when (paymentMode) {
            PaymentMode.CASH -> "Cash"
            PaymentMode.UPI -> "UPI"
            PaymentMode.SPLIT -> "Split"
        }
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.recordSale(
                userId = currentUserId,
                product = product,
                quantity = qty,
                actorName = actor,
                paymentMode = paymentMode,
                cashAmount = cashAmount,
                upiAmount = upiAmount
            )
            result.onSuccess { profitAdded ->
                _transient.update { state ->
                    state.copy(
                        isSubmitting = false,
                        saleQuantities = state.saleQuantities + (product.id to 1L)
                    )
                }
                onDone()
                showSaleToast(
                    "$actor sold ${qty}× ${product.name} ($modeTag)",
                    "${Formatters.formatSignedInrDecimal(profitAdded)} profit"
                )
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not record sale"
                    )
                }
            }
        }
    }

    fun recordManualSale(
        product: Product?,
        customName: String,
        quantity: Long,
        unitCostExact: Double,
        unitSell: Long,
        saleDate: String,
        performedBy: String,
        deductStock: Boolean,
        paymentMode: PaymentMode = PaymentMode.CASH,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        val label = product?.name ?: customName.trim()
        if (label.isEmpty()) return
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = if (product != null) {
                repository.recordSale(
                    userId = currentUserId,
                    product = product,
                    quantity = quantity,
                    actorName = actor,
                    paymentMode = paymentMode,
                    cashAmount = cashAmount,
                    upiAmount = upiAmount,
                    saleDate = saleDate,
                    deductStock = deductStock,
                    overrideUnitSell = unitSell,
                    performedBy = performedBy
                )
            } else {
                repository.recordCustomSale(
                    userId = currentUserId,
                    productName = label,
                    quantity = quantity,
                    unitCostExact = unitCostExact,
                    unitSell = unitSell,
                    saleDate = saleDate,
                    performedBy = performedBy,
                    actorName = actor,
                    paymentMode = paymentMode,
                    cashAmount = cashAmount,
                    upiAmount = upiAmount
                )
            }
            result.onSuccess { profitAdded ->
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast(
                    "Added sale (${Formatters.formatShortDate(saleDate)})",
                    "${Formatters.formatSignedInrDecimal(profitAdded)} profit"
                )
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not add sale"
                    )
                }
            }
        }
    }

    fun recordDayTotalSale(
        saleDate: String,
        cashAmount: Long,
        upiAmount: Long,
        estimatedProfit: Long?,
        label: String,
        performedBy: String,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        val total = cashAmount.coerceAtLeast(0L) + upiAmount.coerceAtLeast(0L)
        if (total <= 0L) return
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.recordDayTotalSale(
                userId = currentUserId,
                saleDate = saleDate,
                cashAmount = cashAmount,
                upiAmount = upiAmount,
                estimatedProfit = estimatedProfit,
                label = label,
                performedBy = performedBy,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast(
                    "Day Total (${Formatters.formatShortDate(saleDate)})",
                    "+${Formatters.formatInr(total)}"
                )
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not save day total sale"
                    )
                }
            }
        }
    }

    fun updateSaleEntry(
        sale: SaleRecord,
        newQty: Long,
        newUnitSell: Long,
        newPerformedBy: String,
        linkedProduct: Product?,
        paymentMode: PaymentMode = sale.effectivePaymentMode,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        newSaleDate: String = sale.saleDate,
        newProductName: String? = null,
        newUnitCostExact: Double? = null,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.updateSale(
                userId = currentUserId,
                sale = sale,
                newQuantity = newQty,
                newUnitSell = newUnitSell,
                newPerformedBy = newPerformedBy,
                linkedProduct = linkedProduct,
                actorName = actor,
                paymentMode = paymentMode,
                cashAmount = cashAmount,
                upiAmount = upiAmount,
                newSaleDate = newSaleDate,
                newProductName = newProductName,
                newUnitCostExact = newUnitCostExact
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor updated sale (${Formatters.formatShortDate(newSaleDate)})", "Saved")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not update sale"
                    )
                }
            }
        }
    }

    fun deleteSaleEntry(sale: SaleRecord, linkedProduct: Product?) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.deleteSale(currentUserId, sale, linkedProduct, actor)
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("$actor removed sale", "Stock restored")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not delete sale"
                    )
                }
            }
        }
    }

    // --- Inventory CRUD ---

    fun quickRestock(product: Product, delta: Long = 10L) {
        val actor = currentActor()
        viewModelScope.launch {
            val result = repository.quickRestock(currentUserId, product, delta, actor)
            result.onSuccess {
                showSaleToast("$actor restocked ${product.name}", "+$delta pcs")
            }.onFailure { err ->
                _transient.update {
                    it.copy(actionError = err.localizedMessage ?: "Could not update stock")
                }
            }
        }
    }

    fun addProduct(
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        openingStock: Long,
        existingCount: Int,
        isPack: Boolean = false,
        unitsPerPack: Long = 1L,
        packCostPrice: Long = 0L,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.addProduct(
                userId = currentUserId,
                name = name,
                categoryKey = categoryKey,
                costPrice = costPrice,
                sellPrice = sellPrice,
                openingStock = openingStock,
                existingCount = existingCount,
                actorName = actor,
                isPack = isPack,
                unitsPerPack = unitsPerPack,
                packCostPrice = packCostPrice
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor added $name", "+$openingStock pcs")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not save product"
                    )
                }
            }
        }
    }

    fun updateProduct(
        product: Product,
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        stock: Long,
        isPack: Boolean = product.isPack,
        unitsPerPack: Long = product.unitsPerPack,
        packCostPrice: Long = product.packCostPrice,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.updateProduct(
                userId = currentUserId,
                product = product,
                name = name,
                categoryKey = categoryKey,
                costPrice = costPrice,
                sellPrice = sellPrice,
                stock = stock,
                actorName = actor,
                isPack = isPack,
                unitsPerPack = unitsPerPack,
                packCostPrice = packCostPrice
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor updated $name", "Saved")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not update product"
                    )
                }
            }
        }
    }

    // --- Custom Product Categories CRUD ---

    fun addCategory(
        label: String,
        onDone: (createdKey: String) -> Unit = {}
    ) {
        val clean = label.trim()
        if (clean.isEmpty()) return
        val actor = currentActor()
        val currentCats = (dashboardState.value as? UiState.Success)?.data?.categories.orEmpty()
        val duplicate = currentCats.firstOrNull { it.label.equals(clean, ignoreCase = true) }
        if (duplicate != null) {
            _transient.update { it.copy(actionError = "Category \"$clean\" already exists") }
            return
        }
        val nextSortOrder = (currentCats.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
        val existingKeys = currentCats.map { it.key.lowercase() }.toSet()

        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.addCategory(
                userId = currentUserId,
                label = clean,
                existingKeys = existingKeys,
                nextSortOrder = nextSortOrder,
                actorName = actor
            )
            result.onSuccess { createdKey ->
                _transient.update { it.copy(isSubmitting = false) }
                onDone(createdKey)
                showSaleToast("$actor added category", clean)
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not add category"
                    )
                }
            }
        }
    }

    fun renameCategory(
        category: ShopCategory,
        newLabel: String,
        onDone: () -> Unit = {}
    ) {
        val clean = newLabel.trim()
        if (clean.isEmpty()) return
        if (clean == category.label) {
            onDone()
            return
        }
        val actor = currentActor()
        val currentCats = (dashboardState.value as? UiState.Success)?.data?.categories.orEmpty()
        val duplicate = currentCats.firstOrNull {
            it.id != category.id && it.label.equals(clean, ignoreCase = true)
        }
        if (duplicate != null) {
            _transient.update { it.copy(actionError = "Category \"$clean\" already exists") }
            return
        }

        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.renameCategory(
                userId = currentUserId,
                category = category,
                newLabel = clean,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("Category renamed", clean)
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not rename category"
                    )
                }
            }
        }
    }

    fun deleteCategory(category: ShopCategory) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.deleteCategory(
                userId = currentUserId,
                category = category,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("Removed category", category.label)
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not delete category"
                    )
                }
            }
        }
    }

    fun deleteProduct(product: Product) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.deleteProduct(currentUserId, product, actor)
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("$actor deleted ${product.name}", "Removed")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not delete product"
                    )
                }
            }
        }
    }

    // --- Expenses CRUD ---

    fun recordExpense(
        title: String,
        categoryKey: String,
        amount: Long,
        paymentMode: ExpensePaymentMode = ExpensePaymentMode.CASH,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        expenseDate: String = Formatters.todayIsoDate(),
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.recordExpense(
                userId = currentUserId,
                title = title,
                categoryKey = categoryKey,
                amount = amount,
                actorName = actor,
                paymentMode = paymentMode,
                cashAmount = cashAmount,
                upiAmount = upiAmount,
                expenseDate = expenseDate
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor logged ${paymentMode.label} expense", "-${Formatters.formatInr(amount)}")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not save expense"
                    )
                }
            }
        }
    }

    fun updateExpense(
        expense: ExpenseRecord,
        title: String,
        categoryKey: String,
        amount: Long,
        performedBy: String,
        paymentMode: ExpensePaymentMode = expense.effectivePaymentMode,
        cashAmount: Long? = null,
        upiAmount: Long? = null,
        expenseDate: String = expense.expenseDate,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.updateExpense(
                userId = currentUserId,
                expense = expense,
                title = title,
                categoryKey = categoryKey,
                amount = amount,
                performedBy = performedBy,
                actorName = actor,
                paymentMode = paymentMode,
                cashAmount = cashAmount,
                upiAmount = upiAmount,
                expenseDate = expenseDate
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor edited expense", Formatters.formatInr(amount))
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not update expense"
                    )
                }
            }
        }
    }

    // --- Custom Expense Categories CRUD ---

    fun addExpenseCategory(
        label: String,
        onDone: (createdKey: String) -> Unit = {}
    ) {
        val clean = label.trim()
        if (clean.isEmpty()) return
        val actor = currentActor()
        val currentCats = (dashboardState.value as? UiState.Success)?.data?.expenseCategories.orEmpty()
        val duplicate = currentCats.firstOrNull { it.label.equals(clean, ignoreCase = true) }
        if (duplicate != null) {
            _transient.update { it.copy(actionError = "Expense category \"$clean\" already exists") }
            return
        }
        val nextSortOrder = (currentCats.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
        val existingKeys = currentCats.map { it.key.lowercase() }.toSet()

        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.addExpenseCategory(
                userId = currentUserId,
                label = clean,
                existingKeys = existingKeys,
                nextSortOrder = nextSortOrder,
                actorName = actor
            )
            result.onSuccess { createdKey ->
                _transient.update { it.copy(isSubmitting = false) }
                onDone(createdKey)
                showSaleToast("$actor added expense category", clean)
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not add expense category"
                    )
                }
            }
        }
    }

    fun renameExpenseCategory(
        category: ExpenseCategoryItem,
        newLabel: String,
        onDone: () -> Unit = {}
    ) {
        val clean = newLabel.trim()
        if (clean.isEmpty()) return
        if (clean == category.label) {
            onDone()
            return
        }
        val actor = currentActor()
        val currentCats = (dashboardState.value as? UiState.Success)?.data?.expenseCategories.orEmpty()
        val duplicate = currentCats.firstOrNull {
            it.id != category.id && it.label.equals(clean, ignoreCase = true)
        }
        if (duplicate != null) {
            _transient.update { it.copy(actionError = "Expense category \"$clean\" already exists") }
            return
        }

        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.renameExpenseCategory(
                userId = currentUserId,
                category = category,
                newLabel = clean,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("Expense category renamed", clean)
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not rename expense category"
                    )
                }
            }
        }
    }

    fun deleteExpenseCategory(category: ExpenseCategoryItem) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.deleteExpenseCategory(
                userId = currentUserId,
                category = category,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("Removed expense category", category.label)
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not delete expense category"
                    )
                }
            }
        }
    }

    // --- Daily Shop Counter Cash Closing ---

    fun saveDailyCashClosing(
        closingDate: String,
        openingCash: Long,
        cashTakenHome: Long,
        remainingCounterCash: Long,
        note: String,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        val alreadyExists = (dashboardState.value as? UiState.Success)?.data?.closingForDate(closingDate) != null
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.saveDailyCashClosing(
                userId = currentUserId,
                closingDate = closingDate,
                openingCash = openingCash,
                cashTakenHome = cashTakenHome,
                remainingCounterCash = remainingCounterCash,
                note = note,
                actorName = actor,
                alreadyExists = alreadyExists
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast(
                    "$actor saved shop closing",
                    "Counter ${Formatters.formatInr(remainingCounterCash)}"
                )
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not save shop cash closing"
                    )
                }
            }
        }
    }

    fun deleteExpense(expense: ExpenseRecord) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.deleteExpense(currentUserId, expense, actor)
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("$actor deleted expense", "Removed")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not delete expense"
                    )
                }
            }
        }
    }

    // --- Stock Purchase Trips & Items CRUD ---

    fun updateActiveTripHeader(tripDate: String, supplierNote: String, extraExpense: Long) {
        val actor = currentActor()
        viewModelScope.launch {
            val result = repository.updateTripHeader(
                userId = currentUserId,
                tripId = ACTIVE_TRIP_ID,
                tripDate = tripDate,
                supplierNote = supplierNote,
                extraExpense = extraExpense,
                actorName = actor
            )
            result.onFailure { err ->
                _transient.update {
                    it.copy(actionError = err.localizedMessage ?: "Could not update trip details")
                }
            }
        }
    }

    fun addExistingStockToTrip(
        product: Product,
        quantity: Long,
        unitRate: Long,
        isPackEntry: Boolean = false
    ) {
        val actor = currentActor()
        val piecesAdded = if (isPackEntry && product.hasPackPricing) {
            quantity * product.unitsPerPack
        } else {
            quantity
        }
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.addExistingStockToTrip(
                userId = currentUserId,
                tripId = ACTIVE_TRIP_ID,
                product = product,
                quantity = quantity,
                unitRate = unitRate,
                actorName = actor,
                isPackEntry = isPackEntry
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("$actor stocked ${product.name}", "+$piecesAdded pcs")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not add restock entry"
                    )
                }
            }
        }
    }

    fun addNewSkuToTrip(
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        quantity: Long,
        existingCount: Int,
        isPack: Boolean = false,
        unitsPerPack: Long = 1L,
        packCostPrice: Long = 0L,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        val openingPieces = if (isPack && unitsPerPack > 1L) quantity * unitsPerPack else quantity
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.addNewSkuToTrip(
                userId = currentUserId,
                tripId = ACTIVE_TRIP_ID,
                name = name,
                categoryKey = categoryKey,
                costPrice = costPrice,
                sellPrice = sellPrice,
                quantity = quantity,
                existingCount = existingCount,
                actorName = actor,
                isPack = isPack,
                unitsPerPack = unitsPerPack,
                packCostPrice = packCostPrice
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor created SKU: $name", "+$openingPieces pcs")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not create new SKU"
                    )
                }
            }
        }
    }

    fun addPastStockTrip(
        tripDate: String,
        supplierNote: String,
        stockCost: Long,
        extraExpense: Long,
        summaryNote: String,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.addPastStockTrip(
                userId = currentUserId,
                tripDate = tripDate,
                supplierNote = supplierNote,
                stockCost = stockCost,
                extraExpense = extraExpense,
                summaryNote = summaryNote,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor added past trip", Formatters.formatShortDate(tripDate))
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not add past market trip"
                    )
                }
            }
        }
    }

    fun updatePastStockTrip(
        trip: StockTrip,
        tripDate: String,
        supplierNote: String,
        stockCost: Long,
        extraExpense: Long,
        summaryNote: String,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.updatePastStockTrip(
                userId = currentUserId,
                trip = trip,
                tripDate = tripDate,
                supplierNote = supplierNote,
                stockCost = stockCost,
                extraExpense = extraExpense,
                summaryNote = summaryNote,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor edited market trip", Formatters.formatShortDate(tripDate))
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not update market trip"
                    )
                }
            }
        }
    }

    fun deleteStockTrip(trip: StockTrip) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.deleteStockTrip(
                userId = currentUserId,
                trip = trip,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("$actor deleted market trip", "Removed")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not delete market trip"
                    )
                }
            }
        }
    }

    fun archiveActiveTrip(activeTrip: StockTrip, activeItems: List<StockTripItem>) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.archiveActiveTripAndReset(
                userId = currentUserId,
                activeTrip = activeTrip,
                activeItems = activeItems,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("Trip saved to history", Formatters.formatShortDate(activeTrip.tripDate))
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not archive active trip"
                    )
                }
            }
        }
    }

    fun updateTripItem(
        item: StockTripItem,
        productName: String,
        newQty: Long,
        newRate: Long,
        performedBy: String,
        matchedProduct: Product?,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.updateTripItem(
                userId = currentUserId,
                tripId = ACTIVE_TRIP_ID,
                item = item,
                productName = productName,
                newQty = newQty,
                newRate = newRate,
                performedBy = performedBy,
                matchedProduct = matchedProduct,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor edited stock item", "Saved")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not update stock item"
                    )
                }
            }
        }
    }

    fun deleteTripItem(item: StockTripItem, matchedProduct: Product?) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.deleteTripItem(
                userId = currentUserId,
                tripId = ACTIVE_TRIP_ID,
                item = item,
                matchedProduct = matchedProduct,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("$actor deleted stock item", "Removed")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not delete stock item"
                    )
                }
            }
        }
    }

    // --- Customer Demand Requests CRUD ---

    fun addCustomerRequest(
        itemName: String,
        category: DemandCategory,
        askCount: Long,
        note: String,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.addCustomerRequest(
                userId = currentUserId,
                itemName = itemName,
                category = category,
                askCount = askCount,
                note = note,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor logged request", "$askCount asks")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not save customer request"
                    )
                }
            }
        }
    }

    fun incrementCustomerRequest(request: CustomerRequest) {
        val actor = currentActor()
        viewModelScope.launch {
            val result = repository.incrementCustomerRequest(currentUserId, request, actor)
            result.onSuccess {
                showSaleToast("+1 ask for ${request.itemName}", "${request.askCount + 1} asks")
            }.onFailure { err ->
                _transient.update {
                    it.copy(actionError = err.localizedMessage ?: "Could not increment demand")
                }
            }
        }
    }

    fun updateCustomerRequest(
        request: CustomerRequest,
        itemName: String,
        category: DemandCategory,
        askCount: Long,
        note: String,
        status: DemandStatus,
        onDone: () -> Unit
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.updateCustomerRequest(
                userId = currentUserId,
                request = request,
                itemName = itemName,
                category = category,
                askCount = askCount,
                note = note,
                status = status,
                actorName = actor
            )
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                onDone()
                showSaleToast("$actor updated demand", status.label)
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not update request"
                    )
                }
            }
        }
    }

    fun deleteCustomerRequest(request: CustomerRequest) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.deleteCustomerRequest(currentUserId, request, actor)
            result.onSuccess {
                _transient.update { it.copy(isSubmitting = false) }
                showSaleToast("$actor deleted request", "Removed")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not delete request"
                    )
                }
            }
        }
    }

    // --- Shop Settings ---

    fun saveShopSettings(
        displayName: String,
        logoShape: String,
        logoZoom: Double,
        logoPanX: Double,
        logoPanY: Double,
        logoBase64: String
    ) {
        val actor = currentActor()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.saveShopSettings(
                userId = currentUserId,
                displayName = displayName,
                logoShape = logoShape,
                logoZoom = logoZoom,
                logoPanX = logoPanX,
                logoPanY = logoPanY,
                logoBase64 = logoBase64,
                actorName = actor
            )
            result.onSuccess {
                localPrefs.cacheBranding(
                    ShopSettings(
                        userId = currentUserId,
                        displayName = displayName,
                        logoShape = logoShape,
                        logoZoom = logoZoom,
                        logoPanX = logoPanX,
                        logoPanY = logoPanY,
                        logoBase64 = logoBase64,
                        seeded = true
                    )
                )
                _transient.update { it.copy(isSubmitting = false, settingsSavedBadge = true) }
                savedBadgeJob?.cancel()
                savedBadgeJob = viewModelScope.launch {
                    delay(2200L)
                    _transient.update { it.copy(settingsSavedBadge = false) }
                }
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not save shop settings"
                    )
                }
            }
        }
    }

    fun dismissUpdateBanner(fingerprint: String) {
        localPrefs.dismissUpdateBanner(fingerprint)
    }

    fun saveAppUpdateConfig(
        latestVersionCode: Long,
        latestVersionName: String,
        updateDownloadUrl: String,
        updateNotes: String
    ) {
        val actor = currentActor()
        val isClearing = updateDownloadUrl.trim().isEmpty()
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.saveAppUpdateConfig(
                userId = currentUserId,
                latestVersionCode = latestVersionCode,
                latestVersionName = latestVersionName,
                updateDownloadUrl = updateDownloadUrl,
                updateNotes = updateNotes,
                actorName = actor
            )
            result.onSuccess {
                localPrefs.clearDismissedUpdateBanner()
                _transient.update { it.copy(isSubmitting = false, settingsSavedBadge = true) }
                savedBadgeJob?.cancel()
                savedBadgeJob = viewModelScope.launch {
                    delay(2200L)
                    _transient.update { it.copy(settingsSavedBadge = false) }
                }
                showSaleToast(
                    text = if (isClearing) "Update banner cleared" else "Update banner live on all phones",
                    badge = if (isClearing) "Hidden" else latestVersionName.trim().ifBlank { "Live" }
                )
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not save app update link"
                    )
                }
            }
        }
    }

    fun resetAllShopData(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _transient.update { it.copy(isSubmitting = true, actionError = null) }
            val result = repository.resetAllLedgerEntries(currentUserId)
            result.onSuccess {
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        saleQuantities = emptyMap()
                    )
                }
                onDone()
                showSaleToast("All entries cleared to ₹0", "Fresh start")
            }.onFailure { err ->
                _transient.update {
                    it.copy(
                        isSubmitting = false,
                        actionError = err.localizedMessage ?: "Could not reset shop data"
                    )
                }
            }
        }
    }

    // --- Firebase AI Logic Advisor ---

    fun refreshAiBrief(data: ShopDashboardData) {
        aiBriefJob?.cancel()
        aiBriefJob = viewModelScope.launch {
            _aiBriefState.value = AiBriefUiState.Loading
            try {
                val contextSummary = data.buildAiContextSummary()
                val brief = aiService.generateShopBrief(contextSummary)
                _aiBriefState.value = AiBriefUiState.Success(
                    brief = brief,
                    updatedAtLabel = Formatters.currentTimeLabel()
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI brief timed out", e)
                _aiBriefState.value = AiBriefUiState.Error(
                    "AI analysis timed out. Tap Retry to try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI brief failed", e)
                _aiBriefState.value = AiBriefUiState.Error(
                    ShopAiService.formatFriendlyError(e)
                )
            }
        }
    }

    fun askShopAi(question: String, data: ShopDashboardData) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isAiStreaming.value) return

        aiChatJob?.cancel()
        val priorHistory = _aiMessages.value
            .filter { !it.isStreaming && !it.isError && it.text.isNotBlank() }
            .takeLast(6)
            .map { AiTurnHistory(isUser = it.isUser, text = it.text) }

        val userMsg = AiChatMessage(isUser = true, text = trimmed)
        val assistantId = UUID.randomUUID().toString()
        val placeholderMsg = AiChatMessage(
            id = assistantId,
            isUser = false,
            text = "",
            isStreaming = true
        )
        _aiMessages.update { it + userMsg + placeholderMsg }
        _isAiStreaming.value = true
        _aiChatError.value = null

        aiChatJob = viewModelScope.launch {
            try {
                val contextSummary = data.buildAiContextSummary()
                val response = aiService.askAssistant(
                    question = trimmed,
                    shopContextSummary = contextSummary,
                    recentHistory = priorHistory,
                    onPartialText = { partial ->
                        if (partial.isNotBlank()) {
                            _aiMessages.update { list ->
                                list.map { msg ->
                                    if (msg.id == assistantId) {
                                        msg.copy(text = partial, isStreaming = true)
                                    } else msg
                                }
                            }
                        }
                    }
                )
                val status = if (response.proposedActions.isNotEmpty()) {
                    AiProposalStatus.PENDING
                } else {
                    AiProposalStatus.NONE
                }
                _aiMessages.update { list ->
                    list.map { msg ->
                        if (msg.id == assistantId) {
                            msg.copy(
                                text = response.replyText,
                                isStreaming = false,
                                isError = false,
                                proposedActions = response.proposedActions,
                                proposalStatus = status
                            )
                        } else msg
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                val errText = "AI response timed out. Please tap Retry."
                _aiMessages.update { list ->
                    list.map { msg ->
                        if (msg.id == assistantId) {
                            msg.copy(
                                text = errText,
                                isStreaming = false,
                                isError = true,
                                retryQuestion = trimmed
                            )
                        } else msg
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                val errText = ShopAiService.formatFriendlyError(e)
                _aiMessages.update { list ->
                    list.map { msg ->
                        if (msg.id == assistantId) {
                            msg.copy(
                                text = errText,
                                isStreaming = false,
                                isError = true,
                                retryQuestion = trimmed
                            )
                        } else msg
                    }
                }
            } finally {
                _isAiStreaming.value = false
            }
        }
    }

    fun clearAiChat() {
        aiChatJob?.cancel()
        _isAiStreaming.value = false
        _aiChatError.value = null
        _aiMessages.value = emptyList()
    }

    fun cancelAiActions(messageId: String) {
        _aiMessages.update { list ->
            list.map { msg ->
                if (msg.id == messageId && msg.proposalStatus == AiProposalStatus.PENDING) {
                    msg.copy(
                        proposalStatus = AiProposalStatus.CANCELLED,
                        proposalResultNote = "Cancelled — no changes were made."
                    )
                } else msg
            }
        }
    }

    fun confirmAiActions(messageId: String, data: ShopDashboardData) {
        val targetMsg = _aiMessages.value.firstOrNull { it.id == messageId } ?: return
        if (targetMsg.proposalStatus != AiProposalStatus.PENDING || targetMsg.proposedActions.isEmpty()) return

        val actor = currentActor()
        _aiMessages.update { list ->
            list.map { msg ->
                if (msg.id == messageId) msg.copy(proposalStatus = AiProposalStatus.APPLYING) else msg
            }
        }

        viewModelScope.launch {
            var appliedCount = 0
            val errors = mutableListOf<String>()
            var currentProductsCount = data.products.size

            for (action in targetMsg.proposedActions) {
                val res = executeSingleAiAction(
                    action = action,
                    data = data,
                    existingProductCount = currentProductsCount,
                    actor = actor
                )
                res.onSuccess {
                    appliedCount++
                    if (action.actionType == AiActionType.ADD_PRODUCT) {
                        currentProductsCount++
                    }
                }.onFailure { err ->
                    errors.add(err.localizedMessage ?: "Failed: ${action.summaryTitle}")
                }
            }

            val finalStatus = if (errors.isEmpty()) {
                AiProposalStatus.APPLIED
            } else if (appliedCount > 0) {
                AiProposalStatus.APPLIED
            } else {
                AiProposalStatus.FAILED
            }

            val note = when {
                errors.isEmpty() -> "Applied $appliedCount ${if (appliedCount == 1) "change" else "changes"} successfully."
                appliedCount > 0 -> "Applied $appliedCount, failed ${errors.size}: ${errors.first()}"
                else -> errors.first()
            }

            _aiMessages.update { list ->
                list.map { msg ->
                    if (msg.id == messageId) {
                        msg.copy(
                            proposalStatus = finalStatus,
                            proposalResultNote = note
                        )
                    } else msg
                }
            }

            if (appliedCount > 0) {
                showSaleToast(
                    "$actor applied $appliedCount AI ${if (appliedCount == 1) "change" else "changes"}",
                    "Saved"
                )
            } else if (errors.isNotEmpty()) {
                _transient.update { it.copy(actionError = errors.first()) }
            }
        }
    }

    private suspend fun executeSingleAiAction(
        action: AiProposedAction,
        data: ShopDashboardData,
        existingProductCount: Int,
        actor: String
    ): Result<Unit> {
        fun findProduct(): Product? {
            if (action.targetId.isNotBlank()) {
                data.products.firstOrNull { it.id == action.targetId }?.let { return it }
            }
            val needle = action.name.trim()
            if (needle.isNotEmpty()) {
                data.products.firstOrNull { it.name.equals(needle, ignoreCase = true) }?.let { return it }
                data.products.firstOrNull { it.name.contains(needle, ignoreCase = true) }?.let { return it }
            }
            return null
        }

        fun findSale(): SaleRecord? {
            if (action.targetId.isNotBlank()) {
                data.sales.firstOrNull { it.id == action.targetId }?.let { return it }
            }
            val needle = action.name.trim()
            if (needle.isNotEmpty()) {
                data.sales.firstOrNull { it.productName.equals(needle, ignoreCase = true) }?.let { return it }
                data.sales.firstOrNull { it.productName.contains(needle, ignoreCase = true) }?.let { return it }
            }
            return null
        }

        fun findExpense(): ExpenseRecord? {
            if (action.targetId.isNotBlank()) {
                data.expenses.firstOrNull { it.id == action.targetId }?.let { return it }
            }
            val needle = action.name.trim()
            if (needle.isNotEmpty()) {
                data.expenses.firstOrNull { it.title.equals(needle, ignoreCase = true) }?.let { return it }
                data.expenses.firstOrNull { it.title.contains(needle, ignoreCase = true) }?.let { return it }
            }
            return null
        }

        fun findRequest(): CustomerRequest? {
            if (action.targetId.isNotBlank()) {
                data.customerRequests.firstOrNull { it.id == action.targetId }?.let { return it }
            }
            val needle = action.name.trim()
            if (needle.isNotEmpty()) {
                data.customerRequests.firstOrNull { it.itemName.equals(needle, ignoreCase = true) }?.let { return it }
                data.customerRequests.firstOrNull { it.itemName.contains(needle, ignoreCase = true) }?.let { return it }
            }
            return null
        }

        fun resolveProductCategoryKey(raw: String, fallback: String = data.defaultCategoryKey): String {
            val k = raw.trim().lowercase()
            if (k.isEmpty()) return fallback
            data.categories.firstOrNull {
                it.key.equals(k, ignoreCase = true) ||
                    it.label.equals(k, ignoreCase = true) ||
                    it.label.lowercase().contains(k) ||
                    k.contains(it.label.lowercase())
            }?.let { return it.key }
            return ProductCategoryKeys.normalizeCategoryKey(k)
        }

        fun resolveExpenseCategoryKey(raw: String, fallback: String = data.defaultExpenseCategoryKey): String {
            val k = raw.trim().lowercase()
            if (k.isEmpty()) return fallback
            data.expenseCategories.firstOrNull {
                it.key.equals(k, ignoreCase = true) ||
                    it.label.equals(k, ignoreCase = true) ||
                    it.label.lowercase().contains(k) ||
                    k.contains(it.label.lowercase())
            }?.let { return it.key }
            return when {
                k.contains("stock") || k.contains("trans") || k.contains("auto") || k.contains("travel") || k.contains("courier") -> ExpenseCategory.STOCK.key
                k.contains("util") || k.contains("bill") || k.contains("electric") || k.contains("wifi") || k.contains("internet") -> ExpenseCategory.UTILITIES.key
                k.contains("rent") -> ExpenseCategory.RENT.key
                k.contains("daily") || k.contains("tea") || k.contains("snack") -> ExpenseCategory.DAILY.key
                else -> raw.trim().take(60)
            }
        }

        fun resolveDemandCategory(raw: String): DemandCategory {
            val k = raw.trim().lowercase()
            return when {
                k.contains("note") || k.contains("register") -> DemandCategory.NOTEBOOKS
                k.contains("pen") || k.contains("pencil") -> DemandCategory.PENS
                k.contains("office") || k.contains("file") -> DemandCategory.OFFICE
                k.contains("art") || k.contains("craft") -> DemandCategory.ART
                k.contains("book") || k.contains("guide") || k.contains("ncert") || k.contains("exam") -> DemandCategory.BOOKS
                else -> DemandCategory.entries.firstOrNull {
                    it.key.equals(k, true) || it.label.equals(k, true)
                } ?: DemandCategory.OTHER
            }
        }

        return when (action.actionType) {
            AiActionType.ADD_PRODUCT -> {
                val cleanName = action.name.trim()
                if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Product name missing"))
                val sell = action.sellPrice.coerceAtLeast(1L)
                val cost = if (action.costPrice > 0L) action.costPrice else (sell * 7 / 10).coerceAtLeast(1L)
                val stock = action.quantity.coerceAtLeast(0L)
                repository.addProduct(
                    userId = currentUserId,
                    name = cleanName,
                    categoryKey = resolveProductCategoryKey(action.category),
                    costPrice = cost,
                    sellPrice = sell,
                    openingStock = stock,
                    existingCount = existingProductCount,
                    actorName = actor
                )
            }

            AiActionType.UPDATE_PRODUCT -> {
                val product = findProduct()
                    ?: return Result.failure(IllegalArgumentException("Product not found: ${action.name.ifBlank { action.targetId }}"))
                val nextName = action.name.ifBlank { product.name }
                val nextCat = if (action.category.isNotBlank()) {
                    resolveProductCategoryKey(action.category, product.category)
                } else product.category
                val nextCost = if (action.costPrice > 0L) action.costPrice else product.costPrice
                val nextSell = if (action.sellPrice > 0L) action.sellPrice else product.sellPrice
                val nextStock = if (action.quantity > 0L) action.quantity else product.stock
                repository.updateProduct(
                    userId = currentUserId,
                    product = product,
                    name = nextName,
                    categoryKey = nextCat,
                    costPrice = nextCost,
                    sellPrice = nextSell,
                    stock = nextStock,
                    actorName = actor
                )
            }

            AiActionType.RESTOCK_PRODUCT -> {
                val product = findProduct()
                    ?: return Result.failure(IllegalArgumentException("Product not found: ${action.name.ifBlank { action.targetId }}"))
                val delta = action.quantity.coerceAtLeast(1L)
                repository.quickRestock(currentUserId, product, delta, actor)
            }

            AiActionType.DELETE_PRODUCT -> {
                val product = findProduct()
                    ?: return Result.failure(IllegalArgumentException("Product not found: ${action.name.ifBlank { action.targetId }}"))
                repository.deleteProduct(currentUserId, product, actor)
            }

            AiActionType.RECORD_SALE -> {
                val product = findProduct()
                    ?: return Result.failure(IllegalArgumentException("Product not found in catalog: ${action.name.ifBlank { action.targetId }}"))
                if (product.stock <= 0L) {
                    return Result.failure(IllegalArgumentException("${product.name} is out of stock"))
                }
                val qty = action.quantity.coerceAtLeast(1L)
                repository.recordSale(currentUserId, product, qty, actor).map { Unit }
            }

            AiActionType.UPDATE_SALE -> {
                val sale = findSale()
                    ?: return Result.failure(IllegalArgumentException("Sale entry not found: ${action.targetId.ifBlank { action.name }}"))
                val linked = data.products.firstOrNull { it.id == sale.productId }
                val nextQty = if (action.quantity > 0L) action.quantity else sale.quantity
                val nextSell = if (action.sellPrice > 0L) action.sellPrice else sale.unitSell
                repository.updateSale(
                    userId = currentUserId,
                    sale = sale,
                    newQuantity = nextQty,
                    newUnitSell = nextSell,
                    newPerformedBy = sale.performedBy.ifBlank { actor },
                    linkedProduct = linked,
                    actorName = actor
                )
            }

            AiActionType.DELETE_SALE -> {
                val sale = findSale()
                    ?: return Result.failure(IllegalArgumentException("Sale entry not found: ${action.targetId.ifBlank { action.name }}"))
                val linked = data.products.firstOrNull { it.id == sale.productId }
                repository.deleteSale(currentUserId, sale, linked, actor)
            }

            AiActionType.ADD_EXPENSE -> {
                val title = action.name.trim()
                if (title.isEmpty()) return Result.failure(IllegalArgumentException("Expense title missing"))
                val amt = action.amount.coerceAtLeast(1L)
                repository.recordExpense(
                    userId = currentUserId,
                    title = title,
                    categoryKey = resolveExpenseCategoryKey(action.category),
                    amount = amt,
                    actorName = actor
                )
            }

            AiActionType.UPDATE_EXPENSE -> {
                val expense = findExpense()
                    ?: return Result.failure(IllegalArgumentException("Expense not found: ${action.name.ifBlank { action.targetId }}"))
                val nextTitle = action.name.ifBlank { expense.title }
                val nextCat = if (action.category.isNotBlank()) {
                    resolveExpenseCategoryKey(action.category, expense.category)
                } else expense.category
                val nextAmt = if (action.amount > 0L) action.amount else expense.amount
                repository.updateExpense(
                    userId = currentUserId,
                    expense = expense,
                    title = nextTitle,
                    categoryKey = nextCat,
                    amount = nextAmt,
                    performedBy = expense.performedBy.ifBlank { actor },
                    actorName = actor
                )
            }

            AiActionType.DELETE_EXPENSE -> {
                val expense = findExpense()
                    ?: return Result.failure(IllegalArgumentException("Expense not found: ${action.name.ifBlank { action.targetId }}"))
                repository.deleteExpense(currentUserId, expense, actor)
            }

            AiActionType.ADD_CUSTOMER_REQUEST -> {
                val itemName = action.name.trim()
                if (itemName.isEmpty()) return Result.failure(IllegalArgumentException("Requested item name missing"))
                val asks = action.quantity.coerceAtLeast(1L)
                repository.addCustomerRequest(
                    userId = currentUserId,
                    itemName = itemName,
                    category = resolveDemandCategory(action.category),
                    askCount = asks,
                    note = action.note,
                    actorName = actor
                )
            }

            AiActionType.DELETE_CUSTOMER_REQUEST -> {
                val req = findRequest()
                    ?: return Result.failure(IllegalArgumentException("Customer request not found: ${action.name.ifBlank { action.targetId }}"))
                repository.deleteCustomerRequest(currentUserId, req, actor)
            }

            else -> Result.failure(IllegalArgumentException("Unsupported AI action: ${action.actionType}"))
        }
    }

    fun clearAiChatError() {
        _aiChatError.value = null
    }

    fun reportActionError(message: String) {
        _transient.update { it.copy(actionError = message) }
    }

    fun dismissError() {
        _transient.update { it.copy(actionError = null) }
    }

    private fun showSaleToast(text: String, badge: String) {
        toastJob?.cancel()
        _transient.update { it.copy(saleToast = SaleToastData(text, badge)) }
        toastJob = viewModelScope.launch {
            delay(2400L)
            _transient.update { it.copy(saleToast = null) }
        }
    }

    companion object {
        const val ACTIVE_TRIP_ID = "trip_current"
        private const val TAG = "ShopViewModel"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
