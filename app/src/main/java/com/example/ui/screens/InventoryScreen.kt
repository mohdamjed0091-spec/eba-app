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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Schedule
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Formatters
import com.example.data.Product
import com.example.data.ProductCategoryKeys
import com.example.data.ShopCategory
import com.example.ui.ShopDashboardData
import com.example.ui.components.CategoryManagerBottomSheet
import com.example.ui.components.FilterPillChip
import com.example.ui.components.ManageCategoriesChip
import com.example.ui.components.ScreenListPadding
import com.example.ui.components.SegmentedPillTabs
import com.example.ui.components.ShopInputField
import com.example.ui.components.ShopSearchField
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.MonoSmallStyle
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class InventoryFilter(val key: String, val labelRes: Int) {
    ALL("all", R.string.inv_filter_all),
    LOW("low", R.string.inv_filter_low),
    HIGH_MARGIN("high_margin", R.string.inv_filter_high_margin)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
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
    onAddCategory: (label: String, onDone: (createdKey: String) -> Unit) -> Unit,
    onRenameCategory: (category: ShopCategory, newLabel: String, onDone: () -> Unit) -> Unit,
    onDeleteCategory: (category: ShopCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalExtendedColors.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilterKey by rememberSaveable { mutableStateOf(InventoryFilter.ALL.key) }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var showCategoryManager by rememberSaveable { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var deletingProduct by remember { mutableStateOf<Product?>(null) }

    val filteredItems by remember(data.products, searchQuery, activeFilterKey) {
        derivedStateOf {
            data.products.filter { item ->
                val matchesQuery = searchQuery.isBlank() ||
                    item.name.contains(searchQuery.trim(), ignoreCase = true) ||
                    item.sku.contains(searchQuery.trim(), ignoreCase = true)
                if (!matchesQuery) return@filter false
                when (activeFilterKey) {
                    InventoryFilter.LOW.key -> item.stock <= 5L
                    InventoryFilter.HIGH_MARGIN.key -> item.marginPercent >= 30
                    else -> true
                }
            }
        }
    }

    LazyColumn(
        contentPadding = ScreenListPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // 3-Column Stock & Margin Overview Strip
        item(key = "inventory_stats_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatOverviewCard(
                    label = stringResource(R.string.inv_total_skus),
                    value = data.products.size.toString(),
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                StatOverviewCard(
                    label = stringResource(R.string.inv_low_stock),
                    value = data.lowStockCount.toString(),
                    valueColor = extendedColors.warning,
                    modifier = Modifier.weight(1f)
                )
                StatOverviewCard(
                    label = stringResource(R.string.inv_avg_margin),
                    value = "${data.avgCatalogMarginPct}%",
                    valueColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Catalog Header + Add CTA + Search + Filters
        item(key = "inventory_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.inv_product_catalog),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { showAddSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("open_add_product_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.inv_add_product),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                ShopSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = stringResource(R.string.inv_search_hint),
                    testTag = "inventory_search_input"
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(InventoryFilter.entries, key = { it.key }) { filter ->
                        FilterPillChip(
                            label = stringResource(filter.labelRes),
                            selected = activeFilterKey == filter.key,
                            onClick = { activeFilterKey = filter.key },
                            testTag = "inv_filter_${filter.key}"
                        )
                    }
                    item(key = "inv_manage_categories") {
                        ManageCategoriesChip(
                            onClick = { showCategoryManager = true },
                            testTag = "inventory_manage_categories_chip"
                        )
                    }
                }
            }
        }

        // Inventory Product Cards
        items(filteredItems, key = { it.id }) { item ->
            InventoryProductCard(
                product = item,
                categoryLabel = data.categoryLabel(item.category),
                onRestock = {
                    val delta = if (item.hasPackPricing) item.unitsPerPack else 10L
                    onQuickRestock(item, delta)
                },
                onEdit = { editingProduct = item },
                onDelete = { deletingProduct = item }
            )
        }
    }

    if (showAddSheet) {
        ProductEditorBottomSheet(
            existing = null,
            categories = data.categories,
            products = data.products,
            defaultCategoryKey = data.defaultCategoryKey,
            isSubmitting = isSubmitting,
            onAddCategory = onAddCategory,
            onRenameCategory = onRenameCategory,
            onDeleteCategory = onDeleteCategory,
            onDismiss = { showAddSheet = false },
            onSave = { name, categoryKey, cost, sell, stock, isPack, unitsPerPack, packCost ->
                onAddProduct(name, categoryKey, cost, sell, stock, data.products.size, isPack, unitsPerPack, packCost) {
                    showAddSheet = false
                }
            }
        )
    }

    val prodToEdit = editingProduct
    if (prodToEdit != null) {
        ProductEditorBottomSheet(
            existing = prodToEdit,
            categories = data.categories,
            products = data.products,
            defaultCategoryKey = data.defaultCategoryKey,
            isSubmitting = isSubmitting,
            onAddCategory = onAddCategory,
            onRenameCategory = onRenameCategory,
            onDeleteCategory = onDeleteCategory,
            onDismiss = { editingProduct = null },
            onSave = { name, categoryKey, cost, sell, stock, isPack, unitsPerPack, packCost ->
                onEditProduct(prodToEdit, name, categoryKey, cost, sell, stock, isPack, unitsPerPack, packCost) {
                    editingProduct = null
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
            onDismiss = { showCategoryManager = false }
        )
    }

    val prodToDelete = deletingProduct
    if (prodToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingProduct = null },
            title = { Text(stringResource(R.string.delete_product_title)) },
            text = { Text(stringResource(R.string.delete_product_message, prodToDelete.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProduct(prodToDelete)
                        deletingProduct = null
                    },
                    modifier = Modifier.testTag("confirm_delete_product_button")
                ) {
                    Text(
                        text = stringResource(R.string.delete_entry_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingProduct = null }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }
}

@Composable
private fun StatOverviewCard(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                style = MaterialTheme.typography.headlineMedium.copy(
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

@Composable
private fun InventoryProductCard(
    product: Product,
    categoryLabel: String,
    onRestock: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val isLow = product.stock <= 5L
    val updatedLabel = Formatters.formatDateTime(product.updatedAt?.toDate() ?: product.createdAt?.toDate())

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inventory_card_${product.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${product.sku} • $categoryLabel",
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (product.hasPackPricing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        ) {
                            Text(
                                text = "Box ${Formatters.formatInr(product.packCostPrice)} / ${product.unitsPerPack} pcs",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text(
                        text = "${Formatters.formatSignedInrDecimal(product.exactMarginPerUnit)} (${product.marginPercent}%)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (product.hasPackPricing) stringResource(R.string.inv_cost_per_pc) else stringResource(R.string.inv_cost),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatInrDecimal(product.effectiveUnitCost),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (product.hasPackPricing) stringResource(R.string.inv_selling_per_pc) else stringResource(R.string.inv_selling),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatInr(product.sellPrice),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isLow) extendedColors.warningContainer else MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = if (isLow) extendedColors.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Text(
                            text = "${product.stock} left",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onRestock)
                            .testTag("restock_10_${product.id}")
                    ) {
                        Text(
                            text = if (product.hasPackPricing) "+1 Box" else "+10",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Updated $updatedLabel",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                            .testTag("edit_product_${product.id}"),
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
                            .testTag("delete_product_${product.id}"),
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
private fun ProductEditorBottomSheet(
    existing: Product?,
    categories: List<ShopCategory>,
    products: List<Product>,
    defaultCategoryKey: String,
    isSubmitting: Boolean,
    onAddCategory: (label: String, onDone: (createdKey: String) -> Unit) -> Unit,
    onRenameCategory: (category: ShopCategory, newLabel: String, onDone: () -> Unit) -> Unit,
    onDeleteCategory: (category: ShopCategory) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        categoryKey: String,
        cost: Long,
        sell: Long,
        stock: Long,
        isPack: Boolean,
        unitsPerPack: Long,
        packCostPrice: Long
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = existing != null
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var pricingModeIndex by remember(existing?.id) {
        mutableStateOf(if (existing?.hasPackPricing == true) 1 else 0) // 0 = Single Piece, 1 = Box / Pack
    }
    var costText by remember(existing?.id) { mutableStateOf(existing?.costPrice?.toString() ?: "") }
    var packCostText by remember(existing?.id) {
        mutableStateOf(if (existing?.hasPackPricing == true) existing.packCostPrice.toString() else "")
    }
    var unitsPerPackText by remember(existing?.id) {
        mutableStateOf(if (existing?.hasPackPricing == true) existing.unitsPerPack.toString() else "40")
    }
    var openingBoxesText by remember(existing?.id) { mutableStateOf("1") }
    var sellText by remember(existing?.id) { mutableStateOf(existing?.sellPrice?.toString() ?: "") }
    var stockText by remember(existing?.id) { mutableStateOf(existing?.stock?.toString() ?: "20") }
    var categoryKey by remember(existing?.id) {
        mutableStateOf(existing?.category ?: defaultCategoryKey)
    }
    var showCategoryManager by remember { mutableStateOf(false) }

    val isPackMode = pricingModeIndex == 1
    val packCostVal = packCostText.toLongOrNull() ?: 0L
    val unitsPerPackVal = unitsPerPackText.toLongOrNull() ?: 0L
    val openingBoxesVal = openingBoxesText.toLongOrNull() ?: 1L
    val singleCostVal = costText.toLongOrNull() ?: 0L
    val sellVal = sellText.toLongOrNull() ?: 0L

    val computedUnitCostExact = if (isPackMode) {
        if (packCostVal > 0L && unitsPerPackVal > 1L) {
            Formatters.roundTo2Decimals(packCostVal.toDouble() / unitsPerPackVal.toDouble())
        } else 0.0
    } else {
        singleCostVal.toDouble()
    }
    val exactMargin = Formatters.roundTo2Decimals(sellVal.toDouble() - computedUnitCostExact)
    val marginPct = if (sellVal > 0L && computedUnitCostExact > 0.0) {
        ((exactMargin / sellVal.toDouble()) * 100.0).roundToInt()
    } else 0

    val resolvedStock = if (!isEdit && isPackMode) {
        (openingBoxesVal.coerceAtLeast(0L) * unitsPerPackVal.coerceAtLeast(1L))
    } else {
        stockText.toLongOrNull() ?: 0L
    }

    val isFormValid = name.isNotBlank() && sellVal > 0L && if (isPackMode) {
        packCostVal > 0L && unitsPerPackVal >= 2L
    } else {
        singleCostVal > 0L
    }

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
                    text = stringResource(if (isEdit) R.string.edit_product_title else R.string.inv_modal_title),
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
                        .testTag("close_add_product_modal")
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

            ShopInputField(
                label = stringResource(R.string.inv_product_name),
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.inv_product_name_placeholder),
                testTag = "add_product_name_input"
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.inv_category_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(categories, key = { it.id }) { cat ->
                        FilterPillChip(
                            label = cat.label,
                            selected = categoryKey == cat.key,
                            onClick = { categoryKey = cat.key },
                            testTag = "add_prod_cat_${cat.key}"
                        )
                    }
                    item(key = "add_prod_manage_cats") {
                        ManageCategoriesChip(
                            onClick = { showCategoryManager = true },
                            label = stringResource(R.string.categories_add_new_chip),
                            testTag = "add_prod_manage_categories_chip"
                        )
                    }
                }
            }

            // Pricing Mode Toggle: Single Piece vs Box / Pack
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.pack_pricing_mode_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SegmentedPillTabs(
                    leftLabel = stringResource(R.string.pack_mode_single),
                    rightLabel = stringResource(R.string.pack_mode_box),
                    selectedIndex = pricingModeIndex,
                    onSelect = { pricingModeIndex = it },
                    leftTag = "product_pricing_single_tab",
                    rightTag = "product_pricing_box_tab"
                )
            }

            if (isPackMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShopInputField(
                        label = stringResource(R.string.pack_cost_label),
                        value = packCostText,
                        onValueChange = { packCostText = it.filter { c -> c.isDigit() } },
                        placeholder = "450",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "add_product_pack_cost_input",
                        modifier = Modifier.weight(1f)
                    )
                    ShopInputField(
                        label = stringResource(R.string.pack_units_inside_label),
                        value = unitsPerPackText,
                        onValueChange = { unitsPerPackText = it.filter { c -> c.isDigit() } },
                        placeholder = "40",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "add_product_units_per_pack_input",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShopInputField(
                        label = stringResource(R.string.pack_sell_per_piece_label),
                        value = sellText,
                        onValueChange = { sellText = it.filter { c -> c.isDigit() } },
                        placeholder = "15",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "add_product_sell_input",
                        modifier = Modifier.weight(1f)
                    )
                    if (!isEdit) {
                        ShopInputField(
                            label = stringResource(R.string.pack_opening_boxes_label),
                            value = openingBoxesText,
                            onValueChange = { openingBoxesText = it.filter { c -> c.isDigit() } },
                            placeholder = "1",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            testTag = "add_product_opening_boxes_input",
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        ShopInputField(
                            label = stringResource(R.string.edit_stock_pieces_label),
                            value = stockText,
                            onValueChange = { stockText = it.filter { c -> c.isDigit() } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            testTag = "add_product_stock_input",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShopInputField(
                        label = stringResource(R.string.inv_cost_price),
                        value = costText,
                        onValueChange = { costText = it.filter { c -> c.isDigit() } },
                        placeholder = "35",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "add_product_cost_input",
                        modifier = Modifier.weight(1f)
                    )
                    ShopInputField(
                        label = stringResource(R.string.inv_selling_price),
                        value = sellText,
                        onValueChange = { sellText = it.filter { c -> c.isDigit() } },
                        placeholder = "50",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        testTag = "add_product_sell_input",
                        modifier = Modifier.weight(1f)
                    )
                }

                ShopInputField(
                    label = stringResource(if (isEdit) R.string.edit_stock_label else R.string.inv_opening_stock),
                    value = stockText,
                    onValueChange = { stockText = it.filter { c -> c.isDigit() } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "add_product_stock_input"
                )
            }

            // Live Auto-Calculated Per-Piece Cost & Profit Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_margin_preview_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isPackMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.pack_auto_cost_label),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "${Formatters.formatInrDecimal(computedUnitCostExact)} / pc",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.inv_calculated_margin),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = "${Formatters.formatSignedInrDecimal(exactMargin)} ($marginPct%)",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    if (isPackMode && !isEdit && unitsPerPackVal >= 2L) {
                        Text(
                            text = stringResource(
                                R.string.pack_opening_stock_helper,
                                openingBoxesVal,
                                unitsPerPackVal,
                                resolvedStock
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (isFormValid) {
                        val resolvedKey = categoryKey.ifBlank {
                            categories.firstOrNull()?.key ?: ProductCategoryKeys.FALLBACK
                        }
                        onSave(
                            name,
                            resolvedKey,
                            computedUnitCostExact.roundToLong().coerceAtLeast(0L),
                            sellVal,
                            resolvedStock,
                            isPackMode,
                            if (isPackMode) unitsPerPackVal else 1L,
                            if (isPackMode) packCostVal else 0L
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
                    .testTag("save_product_submit_button")
            ) {
                Text(
                    text = stringResource(if (isEdit) R.string.edit_save_changes else R.string.inv_save_product),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    if (showCategoryManager) {
        CategoryManagerBottomSheet(
            categories = categories,
            products = products,
            isSubmitting = isSubmitting,
            onAddCategory = onAddCategory,
            onRenameCategory = onRenameCategory,
            onDeleteCategory = onDeleteCategory,
            onDismiss = { showCategoryManager = false },
            onCategoryCreated = { createdKey -> categoryKey = createdKey }
        )
    }
}
