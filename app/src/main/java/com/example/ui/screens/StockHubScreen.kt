package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Product
import com.example.data.ShopCategory
import com.example.data.StockTrip
import com.example.data.StockTripItem
import com.example.ui.ShopDashboardData
import com.example.ui.components.SegmentedPillTabs

@Composable
fun StockHubScreen(
    data: ShopDashboardData,
    isSubmitting: Boolean,
    onQuickRestock: (product: Product, delta: Long) -> Unit,
    onAddProduct: (
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        openingStock: Long,
        existingCount: Int,
        isPack: Boolean,
        unitsPerPack: Long,
        packCostPrice: Long,
        onDone: () -> Unit
    ) -> Unit,
    onEditProduct: (
        product: Product,
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        stock: Long,
        isPack: Boolean,
        unitsPerPack: Long,
        packCostPrice: Long,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteProduct: (Product) -> Unit,
    onUpdateTripHeader: (tripDate: String, supplierNote: String, extraExpense: Long) -> Unit,
    onAddExistingStock: (product: Product, quantity: Long, unitRate: Long, isPackEntry: Boolean) -> Unit,
    onAddNewSkuToTrip: (
        name: String,
        categoryKey: String,
        costPrice: Long,
        sellPrice: Long,
        quantity: Long,
        existingCount: Int,
        isPack: Boolean,
        unitsPerPack: Long,
        packCostPrice: Long,
        onDone: () -> Unit
    ) -> Unit,
    onEditTripItem: (
        item: StockTripItem,
        productName: String,
        newQty: Long,
        newRate: Long,
        performedBy: String,
        matchedProduct: Product?,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteTripItem: (item: StockTripItem, matchedProduct: Product?) -> Unit,
    onArchiveActiveTrip: (activeTrip: StockTrip, activeItems: List<StockTripItem>) -> Unit,
    onAddPastTrip: (
        tripDate: String,
        supplierNote: String,
        stockCost: Long,
        extraExpense: Long,
        summaryNote: String,
        onDone: () -> Unit
    ) -> Unit,
    onEditPastTrip: (
        trip: StockTrip,
        tripDate: String,
        supplierNote: String,
        stockCost: Long,
        extraExpense: Long,
        summaryNote: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeletePastTrip: (trip: StockTrip) -> Unit,
    onAddCategory: (label: String, onDone: (createdKey: String) -> Unit) -> Unit,
    onRenameCategory: (category: ShopCategory, newLabel: String, onDone: () -> Unit) -> Unit,
    onDeleteCategory: (category: ShopCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Catalog, 1 = Stock In

    Column(modifier = modifier.fillMaxSize()) {
        SegmentedPillTabs(
            leftLabel = stringResource(R.string.stock_tab_catalog),
            rightLabel = stringResource(R.string.stock_tab_purchase),
            selectedIndex = selectedSubTab,
            onSelect = { selectedSubTab = it },
            leftTag = "stock_subtab_catalog",
            rightTag = "stock_subtab_purchase",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp)
        )

        if (selectedSubTab == 0) {
            InventoryScreen(
                data = data,
                isSubmitting = isSubmitting,
                onQuickRestock = onQuickRestock,
                onAddProduct = onAddProduct,
                onEditProduct = onEditProduct,
                onDeleteProduct = onDeleteProduct,
                onAddCategory = onAddCategory,
                onRenameCategory = onRenameCategory,
                onDeleteCategory = onDeleteCategory,
                modifier = Modifier.weight(1f)
            )
        } else {
            StockPurchaseScreen(
                data = data,
                isSubmitting = isSubmitting,
                onUpdateTripHeader = onUpdateTripHeader,
                onAddExistingStock = onAddExistingStock,
                onAddNewSku = onAddNewSkuToTrip,
                onEditTripItem = onEditTripItem,
                onDeleteTripItem = onDeleteTripItem,
                onArchiveActiveTrip = onArchiveActiveTrip,
                onAddPastTrip = onAddPastTrip,
                onEditPastTrip = onEditPastTrip,
                onDeletePastTrip = onDeletePastTrip,
                onAddCategory = onAddCategory,
                onRenameCategory = onRenameCategory,
                onDeleteCategory = onDeleteCategory,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
