package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object BrandDefaults {
    const val SHOP_DISPLAY_NAME = "Everyday Book Agency"
    const val LOGO_URL =
        "https://lh3.googleusercontent.com/aida/ALJJyrBx7TgREtVsmPN1mu6qjJXP8o-zayiVCIgKweDJQL5PTsHZkbeFE_Zf6GnUMnhlznBUv6FNDv6VjS6nkyPg2gbOZtSXmJoYQ8htgPhmSaEY6MYua1hukJSSPJkUpHciBI5UdQ_VILnprM7oQQPXvuvbNJwMwUMEZBIc0926lTA3kh7-FirpEU38Pcs9-ou-DCEnesGDU8AEueWVjGcGcNX-vJzWXRYJCXZVZaUHnh_ZxMPJ-xdk80JByeec"
    const val WORDMARK_URL =
        "https://lh3.googleusercontent.com/aida/ALJJyrC2uCk_ymjXNOu8kcX8OQRNUVZHB80rAGGtsx0aSc4tiKMVYWzknQSXWfv5E6PUNVl6ELpkp9T_Bt9PQTvVeFMhKMq9ezngHYmzYA90N4Mbeh2GOPcsIYT3EfoaDFxqBBnYN0Rtvd1tMmZbyShtZ_q6XEQBW9HAd4sU6vRp7kURZvhC2AfgxaYPEzMMAQ39heriLMvRjvNb6OERmyVb0SrqTXAeEmguK9Ss7ga37RoEYW_lYTgwi2NPYOrm"
}

object ProductCategoryKeys {
    const val ALL = "all"
    const val FALLBACK = "general"

    data class DefaultCategorySeed(val docId: String, val key: String, val label: String, val sortOrder: Long)

    val DEFAULT_SEEDS: List<DefaultCategorySeed> = listOf(
        DefaultCategorySeed("cat_notebooks", "notebooks", "Notebooks", 0L),
        DefaultCategorySeed("cat_pens", "pens", "Pens", 1L),
        DefaultCategorySeed("cat_office", "office", "Office", 2L),
        DefaultCategorySeed("cat_art", "art", "Art & Craft", 3L)
    )

    fun normalizeCategoryKey(raw: String): String {
        val cleaned = raw.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").replace(Regex("_+"), "_").trim('_').take(60)
        return if (cleaned.isEmpty() || cleaned == ALL) FALLBACK else cleaned
    }

    fun fallbackDisplayLabel(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return "General"
        DEFAULT_SEEDS.firstOrNull { it.key.equals(trimmed, ignoreCase = true) }?.let { return it.label }
        return trimmed.replace('_', ' ').replace('-', ' ')
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifEmpty { "General" }
    }
}

object ExpenseCategoryKeys {
    const val FALLBACK = "Daily"

    data class DefaultExpenseCategorySeed(val docId: String, val key: String, val label: String, val sortOrder: Long)

    val DEFAULT_SEEDS: List<DefaultExpenseCategorySeed> = listOf(
        DefaultExpenseCategorySeed("exp_cat_daily", "Daily", "Daily", 0L),
        DefaultExpenseCategorySeed("exp_cat_stock", "Stock", "Stock", 1L),
        DefaultExpenseCategorySeed("exp_cat_utilities", "Utilities", "Utilities", 2L),
        DefaultExpenseCategorySeed("exp_cat_rent", "Rent", "Rent", 3L)
    )

    fun fallbackDisplayLabel(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return "General"
        DEFAULT_SEEDS.firstOrNull { it.key.equals(trimmed, ignoreCase = true) }?.let { return it.label }
        return trimmed.replace('_', ' ').replace('-', ' ')
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifEmpty { "General" }
    }
}

enum class ExpenseCategory(val key: String) {
    DAILY("Daily"),
    STOCK("Stock"),
    UTILITIES("Utilities"),
    RENT("Rent");

    companion object {
        fun fromKey(raw: String): ExpenseCategory =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: DAILY
    }
}

enum class PaymentMode(val key: String, val label: String) {
    CASH("cash", "Cash"),
    UPI("upi", "UPI / Bank"),
    SPLIT("split", "Split");

    companion object {
        fun fromKey(raw: String): PaymentMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: CASH
    }
}

enum class ExpensePaymentMode(val key: String, val label: String) {
    CASH("cash", "Cash"),
    UPI("upi", "UPI / Bank"),
    SPLIT("split", "Split");

    companion object {
        fun fromKey(raw: String): ExpensePaymentMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: CASH
    }
}

object StaffMembers {
    val ALL: List<String> = listOf("Arshad", "Hamed", "Amjed", "Ahmed")
    const val DEFAULT_FALLBACK: String = "Arshad"

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed in ALL) trimmed else DEFAULT_FALLBACK
    }
}

object ActivityActionType {
    const val SALE = "sale"
    const val SALE_EDIT = "sale_edit"
    const val SALE_DELETE = "sale_delete"
    const val PRODUCT_ADD = "product_add"
    const val PRODUCT_EDIT = "product_edit"
    const val PRODUCT_DELETE = "product_delete"
    const val RESTOCK = "restock"
    const val STOCK_IN = "stock_in"
    const val STOCK_EDIT = "stock_edit"
    const val STOCK_DELETE = "stock_delete"
    const val TRIP_ADD = "trip_add"
    const val TRIP_EDIT = "trip_edit"
    const val TRIP_DELETE = "trip_delete"
    const val EXPENSE = "expense"
    const val EXPENSE_EDIT = "expense_edit"
    const val EXPENSE_DELETE = "expense_delete"
    const val SETTINGS_EDIT = "settings_edit"
    const val DEMAND_ADD = "demand_add"
    const val DEMAND_EDIT = "demand_edit"
    const val DEMAND_DELETE = "demand_delete"
    const val CASH_CLOSING = "cash_closing"
    const val CATEGORY_ADD = "category_add"
    const val CATEGORY_EDIT = "category_edit"
    const val CATEGORY_DELETE = "category_delete"
}

enum class DemandCategory(val key: String, val label: String) {
    NOTEBOOKS("notebooks", "Notebooks"),
    PENS("pens", "Pens"),
    OFFICE("office", "Office"),
    ART("art", "Art & Craft"),
    BOOKS("books", "Books"),
    OTHER("other", "Other");

    companion object {
        fun fromKey(raw: String): DemandCategory =
            entries.firstOrNull { it.key == raw } ?: OTHER
    }
}

enum class DemandStatus(val key: String, val label: String) {
    NEEDED("needed", "Needed"),
    ORDERED("ordered", "Ordered"),
    STOCKED("stocked", "Stocked");

    companion object {
        fun fromKey(raw: String): DemandStatus =
            entries.firstOrNull { it.key == raw } ?: NEEDED
    }
}

@Keep
@IgnoreExtraProperties
data class ShopSettings(
    @DocumentId val id: String = "shop",
    val userId: String = "",
    val displayName: String = BrandDefaults.SHOP_DISPLAY_NAME,
    val logoUrl: String = BrandDefaults.LOGO_URL,
    val wordmarkUrl: String = BrandDefaults.WORDMARK_URL,
    val logoShape: String = "circle",
    val logoZoom: Double = 1.0,
    val logoPanX: Double = 0.0,
    val logoPanY: Double = 0.0,
    val logoBase64: String = "",
    val seeded: Boolean = false,
    val categoriesSeeded: Boolean = false,
    val expenseCategoriesSeeded: Boolean = false,
    val latestVersionCode: Long = 0L,
    val latestVersionName: String = "",
    val updateDownloadUrl: String = "",
    val updateNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val cleanUpdateUrl: String
        get() = updateDownloadUrl.trim()

    val hasValidUpdateLink: Boolean
        get() = cleanUpdateUrl.startsWith("https://") && cleanUpdateUrl.length > 8

    val updateFingerprint: String
        get() = "${latestVersionCode}|${latestVersionName.trim()}|$cleanUpdateUrl"

    fun hasAvailableUpdate(installedVersionCode: Int, installedVersionName: String): Boolean {
        if (!hasValidUpdateLink) return false
        val targetName = latestVersionName.trim()
        val currentName = installedVersionName.trim()
        return when {
            latestVersionCode > installedVersionCode.toLong() -> true
            latestVersionCode == installedVersionCode.toLong() &&
                targetName.isNotEmpty() &&
                !targetName.equals(currentName, ignoreCase = true) -> true
            latestVersionCode <= 0L && targetName.isNotEmpty() ->
                !targetName.equals(currentName, ignoreCase = true)
            latestVersionCode <= 0L -> true
            else -> false
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ShopCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val key: String = "",
    val label: String = "",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExpenseCategoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val key: String = "",
    val label: String = "",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sku: String = "",
    val name: String = "",
    val category: String = "notebooks",
    val costPrice: Long = 0L,
    val sellPrice: Long = 0L,
    val stock: Long = 0L,
    val soldMonthCount: Long = 0L,
    val isPack: Boolean = false,
    val unitsPerPack: Long = 1L,
    val packCostPrice: Long = 0L,
    val unitCostExact: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectiveUnitCost: Double
        get() = when {
            unitCostExact > 0.0 -> Formatters.roundTo2Decimals(unitCostExact)
            isPack && unitsPerPack > 1L && packCostPrice > 0L ->
                Formatters.roundTo2Decimals(packCostPrice.toDouble() / unitsPerPack.toDouble())
            else -> costPrice.toDouble()
        }

    val exactMarginPerUnit: Double
        get() = Formatters.roundTo2Decimals(sellPrice.toDouble() - effectiveUnitCost)

    val marginPerUnit: Long get() = exactMarginPerUnit.roundToLong()

    val marginPercent: Int
        get() = if (sellPrice > 0L) {
            ((exactMarginPerUnit / sellPrice.toDouble()) * 100.0).roundToInt()
        } else 0

    val monthProfitEarned: Long get() = (soldMonthCount.toDouble() * exactMarginPerUnit).roundToLong()

    val hasPackPricing: Boolean
        get() = isPack && unitsPerPack > 1L && packCostPrice > 0L
}

object SpecialSaleIds {
    const val CUSTOM_SALE = "custom_sale"
    const val DAY_TOTAL_SALE = "day_total_sale"
}

@Keep
@IgnoreExtraProperties
data class SaleRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productId: String = "",
    val productName: String = "",
    val quantity: Long = 1L,
    val unitCost: Long = 0L,
    val unitSell: Long = 0L,
    val totalRevenue: Long = 0L,
    val totalProfit: Long = 0L,
    val saleDate: String = "",
    val performedBy: String = "",
    val paymentMode: String = PaymentMode.CASH.key,
    val cashAmount: Long = -1L,
    val upiAmount: Long = -1L,
    val unitCostExact: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isDayTotalSale: Boolean
        get() = productId == SpecialSaleIds.DAY_TOTAL_SALE

    val effectiveUnitCost: Double
        get() = if (unitCostExact > 0.0) Formatters.roundTo2Decimals(unitCostExact) else unitCost.toDouble()

    val exactTotalProfit: Double
        get() = if (unitCostExact > 0.0) {
            Formatters.roundTo2Decimals(totalRevenue.toDouble() - (effectiveUnitCost * quantity.toDouble()))
        } else {
            totalProfit.toDouble()
        }

    val effectivePaymentMode: PaymentMode get() = PaymentMode.fromKey(paymentMode)
    val effectiveCashAmount: Long
        get() = when {
            cashAmount >= 0L -> cashAmount
            effectivePaymentMode == PaymentMode.UPI -> 0L
            else -> totalRevenue
        }
    val effectiveUpiAmount: Long
        get() = when {
            upiAmount >= 0L -> upiAmount
            effectivePaymentMode == PaymentMode.UPI -> totalRevenue
            else -> 0L
        }
}

@Keep
@IgnoreExtraProperties
data class ExpenseRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = ExpenseCategory.DAILY.key,
    val amount: Long = 0L,
    val timeLabel: String = "",
    val expenseDate: String = "",
    val performedBy: String = "",
    val paymentMode: String = ExpensePaymentMode.CASH.key,
    val cashAmount: Long = -1L,
    val upiAmount: Long = -1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectivePaymentMode: ExpensePaymentMode get() = ExpensePaymentMode.fromKey(paymentMode)
    val effectiveCashAmount: Long
        get() = when {
            cashAmount >= 0L -> cashAmount
            effectivePaymentMode == ExpensePaymentMode.UPI -> 0L
            else -> amount
        }
    val effectiveUpiAmount: Long
        get() = when {
            upiAmount >= 0L -> upiAmount
            effectivePaymentMode == ExpensePaymentMode.UPI -> amount
            else -> 0L
        }
}

@Keep
@IgnoreExtraProperties
data class StockTrip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tripDate: String = "",
    val supplierNote: String = "",
    val extraExpense: Long = 0L,
    val status: String = "active",
    val summaryNote: String = "",
    val summaryTotal: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockTripItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productName: String = "",
    val quantity: Long = 1L,
    val unitRate: Long = 1L,
    val newSkuFlag: Boolean = false,
    val performedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val lineTotal: Long get() = quantity * unitRate
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorName: String = "",
    val actionType: String = ActivityActionType.SALE,
    val title: String = "",
    val details: String = "",
    val amountDisplay: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomerRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemName: String = "",
    val category: String = DemandCategory.BOOKS.key,
    val askCount: Long = 1L,
    val note: String = "",
    val status: String = DemandStatus.NEEDED.key,
    val performedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyCashClosing(
    @DocumentId val id: String = "",
    val userId: String = "",
    val closingDate: String = "",
    val openingCash: Long = 0L,
    val cashTakenHome: Long = 0L,
    val remainingCounterCash: Long = 0L,
    val note: String = "",
    val closedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
