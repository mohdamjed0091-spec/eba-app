package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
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
import com.example.data.Formatters
import com.example.data.Product
import com.example.data.ProductCategoryKeys
import com.example.data.ShopCategory
import com.example.data.StaffMembers
import com.example.data.StockTrip
import com.example.data.StockTripItem
import com.example.ui.ShopDashboardData
import com.example.ui.components.CategoryManagerBottomSheet
import com.example.ui.components.DatePickerInputField
import com.example.ui.components.FilterPillChip
import com.example.ui.components.ManageCategoriesChip
import com.example.ui.components.ScreenListPadding
import com.example.ui.components.SegmentedPillTabs
import com.example.ui.components.ShopInputField
import com.example.ui.components.staffBadgeColors
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockPurchaseScreen(
    data: ShopDashboardData,
    isSubmitting: Boolean,
    onUpdateTripHeader: (tripDate: String, supplierNote: String, extraExpense: Long) -> Unit,
    onAddExistingStock: (product: Product, quantity: Long, unitRate: Long, isPackEntry: Boolean) -> Unit,
    onAddNewSku: (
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
    var tripDate by remember(data.activeTrip.tripDate) { mutableStateOf(data.activeTrip.tripDate) }
    var supplierNote by remember(data.activeTrip.supplierNote) { mutableStateOf(data.activeTrip.supplierNote) }
    var extraExpenseText by remember(data.activeTrip.extraExpense) {
        mutableStateOf(data.activeTrip.extraExpense.toString())
    }

    var entryMode by rememberSaveable { mutableIntStateOf(0) } // 0 = Restock existing, 1 = Add new SKU
    var editingTripItem by remember { mutableStateOf<StockTripItem?>(null) }
    var deletingTripItem by remember { mutableStateOf<StockTripItem?>(null) }
    var showAddPastTripSheet by rememberSaveable { mutableStateOf(false) }
    var editingPastTrip by remember { mutableStateOf<StockTrip?>(null) }
    var deletingPastTrip by remember { mutableStateOf<StockTrip?>(null) }
    var showCategoryManager by rememberSaveable { mutableStateOf(false) }

    // Existing SKU form state
    var selectedProductId by rememberSaveable { mutableStateOf(data.products.firstOrNull()?.id ?: "") }
    val selectedProduct = remember(data.products, selectedProductId) {
        data.products.firstOrNull { it.id == selectedProductId } ?: data.products.firstOrNull()
    }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var existingPackModeIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = By Boxes (when pack), 1 = By Pieces
    var existingQtyText by rememberSaveable { mutableStateOf("20") }
    var existingRateText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(selectedProduct?.id) {
        if (selectedProduct != null) {
            selectedProductId = selectedProduct.id
            if (selectedProduct.hasPackPricing) {
                existingPackModeIndex = 0
                existingQtyText = "1"
                existingRateText = selectedProduct.packCostPrice.toString()
            } else {
                existingPackModeIndex = 1
                existingQtyText = "20"
                existingRateText = selectedProduct.costPrice.toString()
            }
        }
    }

    // New SKU form state
    var newSkuName by rememberSaveable { mutableStateOf("") }
    var newSkuPricingMode by rememberSaveable { mutableIntStateOf(0) } // 0 = Single Piece, 1 = Box / Pack
    var newSkuCost by rememberSaveable { mutableStateOf("") }
    var newSkuPackCost by rememberSaveable { mutableStateOf("") }
    var newSkuUnitsPerPack by rememberSaveable { mutableStateOf("40") }
    var newSkuSell by rememberSaveable { mutableStateOf("") }
    var newSkuQty by rememberSaveable { mutableStateOf("15") }
    var newSkuBoxesQty by rememberSaveable { mutableStateOf("1") }
    var newSkuCategoryKey by rememberSaveable { mutableStateOf(data.defaultCategoryKey) }

    LaunchedEffect(data.categories) {
        if (data.categories.isNotEmpty() && data.categories.none { it.key == newSkuCategoryKey }) {
            newSkuCategoryKey = data.categories.first().key
        }
    }

    val liveExtra = extraExpenseText.toLongOrNull() ?: 0L
    val liveTripTotal = data.tripStockCost + liveExtra

    val findProductByName: (String) -> Product? = remember(data.products) {
        { name ->
            val cleaned = name.trim().substringBefore(" (Box").trim()
            data.products.firstOrNull { it.name.equals(cleaned, ignoreCase = true) }
        }
    }

    LazyColumn(
        contentPadding = ScreenListPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Current Market Trip Summary Hero Card
        item(key = "trip_summary_hero") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("market_trip_summary_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.stock_trip_total_expense),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = Formatters.formatInr(liveTripTotal),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("trip_total_expense_value")
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Text(
                                text = "+${data.tripTotalUnits} units",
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
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                        thickness = 1.dp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.stock_cost_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = Formatters.formatInr(data.tripStockCost),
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
                                text = stringResource(R.string.stock_transport_extra),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = Formatters.formatInr(liveExtra),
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
                                text = stringResource(R.string.stock_new_skus),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "${data.tripNewSkuCount} added",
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

                    if (data.activeTripItems.isNotEmpty() || liveExtra > 0L) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            contentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isSubmitting) {
                                    onArchiveActiveTrip(
                                        data.activeTrip.copy(
                                            tripDate = tripDate,
                                            supplierNote = supplierNote,
                                            extraExpense = liveExtra
                                        ),
                                        data.activeTripItems
                                    )
                                }
                                .testTag("archive_active_trip_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Inventory2,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.stock_save_trip_to_history),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Log Market Purchase Form Card
        item(key = "log_market_trip_form") {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.stock_log_market_trip),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.stock_step_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    DatePickerInputField(
                        label = stringResource(R.string.stock_purchase_date),
                        selectedIsoDate = tripDate,
                        onDateSelected = { pickedDate ->
                            tripDate = pickedDate
                            onUpdateTripHeader(pickedDate, supplierNote, liveExtra)
                        },
                        testTag = "trip_date_input",
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ShopInputField(
                            label = stringResource(R.string.stock_supplier_note),
                            value = supplierNote,
                            onValueChange = { updated ->
                                supplierNote = updated
                                if (updated.isNotBlank()) {
                                    onUpdateTripHeader(tripDate, updated, liveExtra)
                                }
                            },
                            testTag = "trip_supplier_input",
                            modifier = Modifier.weight(1.4f)
                        )
                        ShopInputField(
                            label = stringResource(R.string.stock_travel_extra),
                            value = extraExpenseText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }
                                extraExpenseText = digits
                                onUpdateTripHeader(tripDate, supplierNote, digits.toLongOrNull() ?: 0L)
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            testTag = "trip_extra_input",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SegmentedPillTabs(
                        leftLabel = stringResource(R.string.stock_mode_existing),
                        rightLabel = stringResource(R.string.stock_mode_new),
                        selectedIndex = entryMode,
                        onSelect = { entryMode = it },
                        leftTag = "stock_mode_existing_tab",
                        rightTag = "stock_mode_new_tab"
                    )

                    if (entryMode == 0) {
                        val isSelectedPack = selectedProduct?.hasPackPricing == true
                        val useBoxMode = isSelectedPack && existingPackModeIndex == 0
                        val enteredQty = existingQtyText.toLongOrNull() ?: 0L
                        val enteredRate = existingRateText.toLongOrNull() ?: 0L

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.stock_select_item),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                ExposedDropdownMenuBox(
                                    expanded = dropdownExpanded,
                                    onExpandedChange = { dropdownExpanded = it }
                                ) {
                                    OutlinedTextField(
                                        value = selectedProduct?.let { prod ->
                                            if (prod.hasPackPricing) {
                                                "${prod.name} — Box ${Formatters.formatInr(prod.packCostPrice)} (${prod.unitsPerPack} pcs)"
                                            } else {
                                                "${prod.name} — Cost ${Formatters.formatInrDecimal(prod.effectiveUnitCost)}"
                                            }
                                        } ?: "",
                                        onValueChange = {},
                                        readOnly = true,
                                        singleLine = true,
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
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
                                            .testTag("existing_product_selector")
                                    )
                                    ExposedDropdownMenu(
                                        expanded = dropdownExpanded,
                                        onDismissRequest = { dropdownExpanded = false }
                                    ) {
                                        data.products.forEach { prod ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = if (prod.hasPackPricing) {
                                                            "${prod.name} — Box ${Formatters.formatInr(prod.packCostPrice)}/${prod.unitsPerPack} pcs"
                                                        } else {
                                                            "${prod.name} — Cost ${Formatters.formatInrDecimal(prod.effectiveUnitCost)}"
                                                        },
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                },
                                                onClick = {
                                                    selectedProductId = prod.id
                                                    if (prod.hasPackPricing) {
                                                        existingPackModeIndex = 0
                                                        existingQtyText = "1"
                                                        existingRateText = prod.packCostPrice.toString()
                                                    } else {
                                                        existingPackModeIndex = 1
                                                        existingQtyText = "20"
                                                        existingRateText = prod.costPrice.toString()
                                                    }
                                                    dropdownExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (isSelectedPack && selectedProduct != null) {
                                SegmentedPillTabs(
                                    leftLabel = "By Boxes (×${selectedProduct.unitsPerPack})",
                                    rightLabel = stringResource(R.string.stock_by_pieces_tab),
                                    selectedIndex = existingPackModeIndex,
                                    onSelect = { idx ->
                                        existingPackModeIndex = idx
                                        if (idx == 0) {
                                            existingQtyText = "1"
                                            existingRateText = selectedProduct.packCostPrice.toString()
                                        } else {
                                            existingQtyText = selectedProduct.unitsPerPack.toString()
                                            existingRateText = selectedProduct.costPrice.coerceAtLeast(1L).toString()
                                        }
                                    },
                                    leftTag = "restock_mode_boxes_tab",
                                    rightTag = "restock_mode_pieces_tab"
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ShopInputField(
                                    label = if (useBoxMode) stringResource(R.string.stock_boxes_brought) else stringResource(R.string.stock_qty_brought),
                                    value = existingQtyText,
                                    onValueChange = { existingQtyText = it.filter { c -> c.isDigit() } },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    testTag = "existing_qty_input",
                                    modifier = Modifier.weight(1f)
                                )
                                ShopInputField(
                                    label = if (useBoxMode) stringResource(R.string.stock_rate_per_box) else stringResource(R.string.stock_rate_unit),
                                    value = existingRateText,
                                    onValueChange = { existingRateText = it.filter { c -> c.isDigit() } },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    testTag = "existing_rate_input",
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (useBoxMode && selectedProduct != null && enteredQty > 0L && enteredRate > 0L) {
                                val piecesAdded = enteredQty * selectedProduct.unitsPerPack
                                val perPiece = Formatters.roundTo2Decimals(enteredRate.toDouble() / selectedProduct.unitsPerPack.toDouble())
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "+$piecesAdded pcs • New cost ${Formatters.formatInrDecimal(perPiece)}/pc • Total ${Formatters.formatInr(enteredQty * enteredRate)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val prod = selectedProduct ?: return@Button
                                    val qty = existingQtyText.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
                                    val fallbackRate = if (useBoxMode) prod.packCostPrice else prod.costPrice.coerceAtLeast(1L)
                                    val rate = existingRateText.toLongOrNull()?.coerceAtLeast(1L) ?: fallbackRate
                                    onAddExistingStock(prod, qty, rate, useBoxMode)
                                },
                                enabled = !isSubmitting && selectedProduct != null,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("add_existing_stock_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.stock_add_to_trip),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    } else {
                        val isNewSkuPack = newSkuPricingMode == 1
                        val packCostVal = newSkuPackCost.toLongOrNull() ?: 0L
                        val unitsPerPackVal = newSkuUnitsPerPack.toLongOrNull() ?: 0L
                        val boxesQtyVal = newSkuBoxesQty.toLongOrNull() ?: 1L
                        val singleCostVal = newSkuCost.toLongOrNull() ?: 0L
                        val sellVal = newSkuSell.toLongOrNull() ?: 0L
                        val exactUnitCost = if (isNewSkuPack) {
                            if (packCostVal > 0L && unitsPerPackVal >= 2L) {
                                Formatters.roundTo2Decimals(packCostVal.toDouble() / unitsPerPackVal.toDouble())
                            } else 0.0
                        } else singleCostVal.toDouble()
                        val exactMargin = Formatters.roundTo2Decimals(sellVal.toDouble() - exactUnitCost)
                        val marginPct = if (sellVal > 0L && exactUnitCost > 0.0) {
                            ((exactMargin / sellVal.toDouble()) * 100.0).roundToInt()
                        } else 0
                        val canSubmitNewSku = newSkuName.isNotBlank() && sellVal > 0L && if (isNewSkuPack) {
                            packCostVal > 0L && unitsPerPackVal >= 2L && boxesQtyVal >= 1L
                        } else {
                            singleCostVal > 0L && (newSkuQty.toLongOrNull() ?: 0L) >= 1L
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ShopInputField(
                                label = stringResource(R.string.stock_new_sku_name),
                                value = newSkuName,
                                onValueChange = { newSkuName = it },
                                placeholder = stringResource(R.string.stock_new_sku_placeholder),
                                testTag = "new_sku_name_input"
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(data.categories, key = { it.id }) { cat ->
                                    FilterPillChip(
                                        label = cat.label,
                                        selected = newSkuCategoryKey == cat.key,
                                        onClick = { newSkuCategoryKey = cat.key },
                                        testTag = "new_sku_cat_${cat.key}"
                                    )
                                }
                                item(key = "new_sku_manage_cats") {
                                    ManageCategoriesChip(
                                        onClick = { showCategoryManager = true },
                                        label = stringResource(R.string.categories_add_new_chip),
                                        testTag = "new_sku_manage_categories_chip"
                                    )
                                }
                            }

                            SegmentedPillTabs(
                                leftLabel = stringResource(R.string.pack_mode_single),
                                rightLabel = stringResource(R.string.pack_mode_box),
                                selectedIndex = newSkuPricingMode,
                                onSelect = { newSkuPricingMode = it },
                                leftTag = "trip_new_sku_single_tab",
                                rightTag = "trip_new_sku_box_tab"
                            )

                            if (isNewSkuPack) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ShopInputField(
                                        label = stringResource(R.string.pack_cost_label),
                                        value = newSkuPackCost,
                                        onValueChange = { newSkuPackCost = it.filter { c -> c.isDigit() } },
                                        placeholder = "450",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        testTag = "new_sku_pack_cost_input",
                                        modifier = Modifier.weight(1f)
                                    )
                                    ShopInputField(
                                        label = stringResource(R.string.pack_units_inside_label),
                                        value = newSkuUnitsPerPack,
                                        onValueChange = { newSkuUnitsPerPack = it.filter { c -> c.isDigit() } },
                                        placeholder = "40",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        testTag = "new_sku_units_per_pack_input",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ShopInputField(
                                        label = stringResource(R.string.pack_sell_per_piece_label),
                                        value = newSkuSell,
                                        onValueChange = { newSkuSell = it.filter { c -> c.isDigit() } },
                                        placeholder = "15",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        testTag = "new_sku_sell_input",
                                        modifier = Modifier.weight(1f)
                                    )
                                    ShopInputField(
                                        label = stringResource(R.string.stock_boxes_brought),
                                        value = newSkuBoxesQty,
                                        onValueChange = { newSkuBoxesQty = it.filter { c -> c.isDigit() } },
                                        placeholder = "1",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        testTag = "new_sku_boxes_qty_input",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (exactUnitCost > 0.0) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Cost ${Formatters.formatInrDecimal(exactUnitCost)}/pc • Profit ${Formatters.formatSignedInrDecimal(exactMargin)} ($marginPct%) • +${boxesQtyVal * unitsPerPackVal} pcs",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ShopInputField(
                                        label = stringResource(R.string.stock_cost_short),
                                        value = newSkuCost,
                                        onValueChange = { newSkuCost = it.filter { c -> c.isDigit() } },
                                        placeholder = "85",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        testTag = "new_sku_cost_input",
                                        modifier = Modifier.weight(1f)
                                    )
                                    ShopInputField(
                                        label = stringResource(R.string.stock_sell_short),
                                        value = newSkuSell,
                                        onValueChange = { newSkuSell = it.filter { c -> c.isDigit() } },
                                        placeholder = "125",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        testTag = "new_sku_sell_input",
                                        modifier = Modifier.weight(1f)
                                    )
                                    ShopInputField(
                                        label = stringResource(R.string.stock_qty_short),
                                        value = newSkuQty,
                                        onValueChange = { newSkuQty = it.filter { c -> c.isDigit() } },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        testTag = "new_sku_qty_input",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (!canSubmitNewSku) return@Button
                                    val resolvedCatKey = newSkuCategoryKey.ifBlank {
                                        data.categories.firstOrNull()?.key ?: ProductCategoryKeys.FALLBACK
                                    }
                                    val tripQty = if (isNewSkuPack) boxesQtyVal else (newSkuQty.toLongOrNull() ?: 1L)
                                    onAddNewSku(
                                        newSkuName,
                                        resolvedCatKey,
                                        exactUnitCost.roundToLong().coerceAtLeast(1L),
                                        sellVal,
                                        tripQty,
                                        data.products.size,
                                        isNewSkuPack,
                                        if (isNewSkuPack) unitsPerPackVal else 1L,
                                        if (isNewSkuPack) packCostVal else 0L
                                    ) {
                                        newSkuName = ""
                                        newSkuCost = ""
                                        newSkuPackCost = ""
                                        newSkuSell = ""
                                        newSkuQty = "15"
                                        newSkuBoxesQty = "1"
                                    }
                                },
                                enabled = !isSubmitting && canSubmitNewSku,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("create_new_sku_trip_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.stock_create_new_sku),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }

        // Items Brought in This Trip Header
        item(key = "trip_items_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Stock added (${Formatters.formatShortDate(data.activeTrip.tripDate)})",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${data.activeTripItems.size} ${if (data.activeTripItems.size == 1) "item" else "items"}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(data.activeTripItems, key = { it.id }) { tripItem ->
            TripItemRowCard(
                item = tripItem,
                onEdit = { editingTripItem = tripItem },
                onDelete = { deletingTripItem = tripItem }
            )
        }

        // Previous Market Trips (Always visible with + Add Past Trip + Edit/Delete)
        item(key = "previous_trips_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.stock_previous_trips),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Button(
                    onClick = { showAddPastTripSheet = true },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("add_past_trip_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.stock_add_past_trip),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        if (data.previousTrips.isEmpty()) {
            item(key = "previous_trips_empty") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.stock_previous_trips_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(data.previousTrips, key = { it.id }) { pastTrip ->
                PastTripRowCard(
                    trip = pastTrip,
                    onEdit = { editingPastTrip = pastTrip },
                    onDelete = { deletingPastTrip = pastTrip }
                )
            }
        }
    }

    val itemToEdit = editingTripItem
    if (itemToEdit != null) {
        EditTripItemBottomSheet(
            item = itemToEdit,
            isSubmitting = isSubmitting,
            onDismiss = { editingTripItem = null },
            onSave = { name, qty, rate, staff ->
                onEditTripItem(
                    itemToEdit,
                    name,
                    qty,
                    rate,
                    staff,
                    findProductByName(itemToEdit.productName)
                ) {
                    editingTripItem = null
                }
            }
        )
    }

    val itemToDelete = deletingTripItem
    if (itemToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingTripItem = null },
            title = { Text(stringResource(R.string.delete_trip_item_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_trip_item_message,
                        itemToDelete.quantity,
                        itemToDelete.productName
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTripItem(itemToDelete, findProductByName(itemToDelete.productName))
                        deletingTripItem = null
                    },
                    modifier = Modifier.testTag("confirm_delete_trip_item_button")
                ) {
                    Text(
                        text = stringResource(R.string.delete_entry_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTripItem = null }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }

    if (showAddPastTripSheet) {
        PastTripEditorBottomSheet(
            existing = null,
            isSubmitting = isSubmitting,
            onDismiss = { showAddPastTripSheet = false },
            onSave = { pickedDate, supplier, stockCost, extra, note ->
                onAddPastTrip(pickedDate, supplier, stockCost, extra, note) {
                    showAddPastTripSheet = false
                }
            }
        )
    }

    val pastTripToEdit = editingPastTrip
    if (pastTripToEdit != null) {
        PastTripEditorBottomSheet(
            existing = pastTripToEdit,
            isSubmitting = isSubmitting,
            onDismiss = { editingPastTrip = null },
            onSave = { pickedDate, supplier, stockCost, extra, note ->
                onEditPastTrip(pastTripToEdit, pickedDate, supplier, stockCost, extra, note) {
                    editingPastTrip = null
                }
            }
        )
    }

    val pastTripToDelete = deletingPastTrip
    if (pastTripToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingPastTrip = null },
            title = { Text(stringResource(R.string.delete_past_trip_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_past_trip_message,
                        Formatters.formatShortDate(pastTripToDelete.tripDate),
                        pastTripToDelete.supplierNote
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePastTrip(pastTripToDelete)
                        deletingPastTrip = null
                    },
                    modifier = Modifier.testTag("confirm_delete_past_trip_button")
                ) {
                    Text(
                        text = stringResource(R.string.delete_entry_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPastTrip = null }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }

    if (showCategoryManager) {
        CategoryManagerBottomSheet(
            categories = data.categories,
            products = data.products,
            isSubmitting = isSubmitting,
            onAddCategory = onAddCategory,
            onRenameCategory = onRenameCategory,
            onDeleteCategory = onDeleteCategory,
            onDismiss = { showCategoryManager = false },
            onCategoryCreated = { createdKey -> newSkuCategoryKey = createdKey }
        )
    }
}

@Composable
private fun TripItemRowCard(
    item: StockTripItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val staffName = StaffMembers.normalize(item.performedBy)
    val (staffBg, staffFg) = staffBadgeColors(staffName)
    val timeLabel = Formatters.formatDateTime(item.createdAt?.toDate())

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trip_item_row_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (item.newSkuFlag) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = if (item.newSkuFlag) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    ) {
                        Text(
                            text = if (item.newSkuFlag) {
                                stringResource(R.string.stock_badge_new_sku)
                            } else {
                                "+${item.quantity} stock"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = item.productName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${item.quantity} units × ${Formatters.formatInr(item.unitRate)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = Formatters.formatInr(item.lineTotal),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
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
                            text = timeLabel,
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
                            .testTag("edit_trip_item_${item.id}"),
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
                            .testTag("delete_trip_item_${item.id}"),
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
private fun EditTripItemBottomSheet(
    item: StockTripItem,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (productName: String, qty: Long, rate: Long, staff: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(item.id) { mutableStateOf(item.productName) }
    var qtyText by remember(item.id) { mutableStateOf(item.quantity.toString()) }
    var rateText by remember(item.id) { mutableStateOf(item.unitRate.toString()) }
    var selectedStaff by remember(item.id) { mutableStateOf(StaffMembers.normalize(item.performedBy)) }

    val qtyVal = qtyText.toLongOrNull() ?: 0L
    val rateVal = rateText.toLongOrNull() ?: 0L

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
                    text = stringResource(R.string.edit_trip_item_title),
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
                label = stringResource(R.string.inv_product_name),
                value = name,
                onValueChange = { name = it },
                testTag = "edit_trip_item_name_input"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShopInputField(
                    label = stringResource(R.string.stock_qty_brought),
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { c -> c.isDigit() } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "edit_trip_item_qty_input",
                    modifier = Modifier.weight(1f)
                )
                ShopInputField(
                    label = stringResource(R.string.stock_rate_unit),
                    value = rateText,
                    onValueChange = { rateText = it.filter { c -> c.isDigit() } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "edit_trip_item_rate_input",
                    modifier = Modifier.weight(1f)
                )
            }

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
                            testTag = "edit_trip_staff_${staff.lowercase()}"
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (name.isNotBlank() && qtyVal >= 1L && rateVal >= 1L) {
                        onSave(name, qtyVal, rateVal, selectedStaff)
                    }
                },
                enabled = !isSubmitting && name.isNotBlank() && qtyVal >= 1L && rateVal >= 1L,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_edit_trip_item_button")
            ) {
                Text(
                    text = stringResource(R.string.edit_save_changes),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PastTripRowCard(
    trip: StockTrip,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("past_trip_row_${trip.id}")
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${Formatters.formatShortDate(trip.tripDate)} • ${trip.supplierNote}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (trip.summaryNote.isNotBlank()) {
                        Text(
                            text = trip.summaryNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (trip.extraExpense > 0L) {
                        Text(
                            text = "Travel/Extra ${Formatters.formatInr(trip.extraExpense)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Formatters.formatInr(trip.summaryTotal),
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
                Text(
                    text = Formatters.formatFullDate(trip.tripDate),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                            .testTag("edit_past_trip_${trip.id}"),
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
                            .testTag("delete_past_trip_${trip.id}"),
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
private fun PastTripEditorBottomSheet(
    existing: StockTrip?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        tripDate: String,
        supplierNote: String,
        stockCost: Long,
        extraExpense: Long,
        summaryNote: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = existing != null
    val initialStockCost = existing?.let { (it.summaryTotal - it.extraExpense).coerceAtLeast(0L) } ?: 0L

    var tripDate by remember(existing?.id) {
        mutableStateOf(existing?.tripDate?.ifBlank { Formatters.yesterdayIsoDate() } ?: Formatters.yesterdayIsoDate())
    }
    var supplier by remember(existing?.id) { mutableStateOf(existing?.supplierNote ?: "") }
    var stockCostText by remember(existing?.id) {
        mutableStateOf(if (initialStockCost > 0L) initialStockCost.toString() else "")
    }
    var extraText by remember(existing?.id) {
        mutableStateOf(existing?.extraExpense?.takeIf { it > 0L }?.toString() ?: "0")
    }
    var summaryNote by remember(existing?.id) { mutableStateOf(existing?.summaryNote ?: "") }

    val stockVal = stockCostText.toLongOrNull() ?: 0L
    val extraVal = extraText.toLongOrNull() ?: 0L
    val totalVal = stockVal + extraVal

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
                    text = stringResource(if (isEdit) R.string.edit_past_trip_title else R.string.add_past_trip_title),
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
                        .testTag("close_past_trip_modal")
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
                label = stringResource(R.string.stock_purchase_date),
                selectedIsoDate = tripDate,
                onDateSelected = { tripDate = it },
                testTag = "past_trip_date_picker"
            )

            ShopInputField(
                label = stringResource(R.string.stock_supplier_note),
                value = supplier,
                onValueChange = { supplier = it },
                placeholder = stringResource(R.string.past_trip_supplier_placeholder),
                testTag = "past_trip_supplier_input"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShopInputField(
                    label = stringResource(R.string.past_trip_stock_spend_label),
                    value = stockCostText,
                    onValueChange = { stockCostText = it.filter { c -> c.isDigit() } },
                    placeholder = "4500",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "past_trip_stock_cost_input",
                    modifier = Modifier.weight(1f)
                )
                ShopInputField(
                    label = stringResource(R.string.stock_travel_extra),
                    value = extraText,
                    onValueChange = { extraText = it.filter { c -> c.isDigit() } },
                    placeholder = "200",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "past_trip_extra_input",
                    modifier = Modifier.weight(1f)
                )
            }

            ShopInputField(
                label = stringResource(R.string.past_trip_summary_label),
                value = summaryNote,
                onValueChange = { summaryNote = it },
                placeholder = stringResource(R.string.past_trip_summary_placeholder),
                testTag = "past_trip_summary_input"
            )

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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.stock_trip_total_expense),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = Formatters.formatInr(totalVal),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Button(
                onClick = {
                    if (supplier.isNotBlank() && totalVal > 0L) {
                        onSave(tripDate, supplier, stockVal, extraVal, summaryNote)
                    }
                },
                enabled = !isSubmitting && supplier.isNotBlank() && totalVal > 0L,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_past_trip_button")
            ) {
                Text(
                    text = stringResource(if (isEdit) R.string.edit_save_changes else R.string.save_past_trip_action),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

