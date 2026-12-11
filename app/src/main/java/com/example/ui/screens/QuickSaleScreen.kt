package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Formatters
import com.example.data.PaymentMode
import com.example.data.Product
import com.example.data.ProductCategoryKeys
import com.example.data.ShopCategory
import com.example.ui.ProductSmartRank
import com.example.ui.ShopDashboardData
import com.example.ui.components.CategoryManagerBottomSheet
import com.example.ui.components.FilterPillChip
import com.example.ui.components.ManageCategoriesChip
import com.example.ui.components.ScreenListPadding
import com.example.ui.components.ShopInputField
import com.example.ui.components.ShopSearchField
import com.example.ui.theme.LocalExtendedColors

@Composable
fun QuickSaleScreen(
    data: ShopDashboardData,
    saleQuantities: Map<String, Long>,
    isSubmitting: Boolean,
    onIncrementQty: (Product) -> Unit,
    onDecrementQty: (Product) -> Unit,
    onConfirmSale: (
        product: Product,
        paymentMode: PaymentMode,
        cashAmount: Long?,
        upiAmount: Long?,
        onDone: () -> Unit
    ) -> Unit,
    onAddCategory: (label: String, onDone: (createdKey: String) -> Unit) -> Unit,
    onRenameCategory: (category: ShopCategory, newLabel: String, onDone: () -> Unit) -> Unit,
    onDeleteCategory: (category: ShopCategory) -> Unit,
    onAddFirstSku: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategoryKey by rememberSaveable { mutableStateOf(ProductCategoryKeys.ALL) }
    var useSmartOrder by rememberSaveable { mutableStateOf(true) }
    var pendingCheckoutProduct by remember { mutableStateOf<Product?>(null) }
    var showCategoryManager by rememberSaveable { mutableStateOf(false) }

    val effectiveSelectedCategoryKey = remember(selectedCategoryKey, data.categories) {
        if (selectedCategoryKey == ProductCategoryKeys.ALL) {
            ProductCategoryKeys.ALL
        } else if (data.categories.any { it.key == selectedCategoryKey }) {
            selectedCategoryKey
        } else {
            ProductCategoryKeys.ALL
        }
    }

    val smartRankMap = remember(data.products, data.sales) {
        data.smartRankByProductId
    }

    val filteredProducts by remember(
        data.products,
        data.sales,
        searchQuery,
        effectiveSelectedCategoryKey,
        useSmartOrder
    ) {
        derivedStateOf {
            val orderedSource = if (useSmartOrder) {
                data.smartRankedProducts
            } else {
                data.products.sortedWith(
                    compareByDescending<Product> { it.stock > 0L }
                        .thenBy { it.name.lowercase() }
                )
            }
            orderedSource.filter { product ->
                val matchesCat = effectiveSelectedCategoryKey == ProductCategoryKeys.ALL ||
                    product.category == effectiveSelectedCategoryKey
                val matchesQuery = searchQuery.isBlank() ||
                    product.name.contains(searchQuery.trim(), ignoreCase = true) ||
                    product.sku.contains(searchQuery.trim(), ignoreCase = true)
                matchesCat && matchesQuery
            }
        }
    }

    LazyColumn(
        contentPadding = ScreenListPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // Search & Category Filter Chips (First on screen for instant counter checkout)
        item(key = "search_and_chips") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ShopSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = stringResource(R.string.quick_sale_search_hint),
                    testTag = "quick_sale_search_input"
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = ProductCategoryKeys.ALL) {
                        FilterPillChip(
                            label = stringResource(R.string.categories_all_items),
                            selected = effectiveSelectedCategoryKey == ProductCategoryKeys.ALL,
                            onClick = { selectedCategoryKey = ProductCategoryKeys.ALL },
                            testTag = "category_chip_all"
                        )
                    }
                    items(data.categories, key = { it.id }) { cat ->
                        FilterPillChip(
                            label = cat.label,
                            selected = effectiveSelectedCategoryKey == cat.key,
                            onClick = { selectedCategoryKey = cat.key },
                            testTag = "category_chip_${cat.key}"
                        )
                    }
                    item(key = "manage_categories_action") {
                        ManageCategoriesChip(
                            onClick = { showCategoryManager = true },
                            testTag = "quick_sale_manage_categories_chip"
                        )
                    }
                }
            }
        }

        // Section Heading with Smart Order Indicator & Toggle
        item(key = "section_header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.quick_sale_section_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (useSmartOrder) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (useSmartOrder) {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { useSmartOrder = !useSmartOrder }
                                .testTag("quick_sale_sort_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (useSmartOrder) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        if (useSmartOrder) R.string.quick_sale_sort_smart
                                        else R.string.quick_sale_sort_az
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (useSmartOrder) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        Text(
                            text = "${filteredProducts.size} ${if (filteredProducts.size == 1) "item" else "items"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (useSmartOrder && data.products.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            if (data.hasSalesHistory) R.string.quick_sale_smart_active_hint
                            else R.string.quick_sale_smart_learning_hint
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (data.products.isEmpty()) {
            item(key = "empty_catalog_cta") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_catalog_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Inventory2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.quick_sale_empty_catalog_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.quick_sale_empty_catalog_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = onAddFirstSku,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("quick_sale_add_first_sku_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.quick_sale_add_first_sku),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        } else if (filteredProducts.isEmpty()) {
            item(key = "empty_products") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.quick_sale_empty_filter),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        } else {
            items(filteredProducts, key = { it.id }) { product ->
                val qty = if (product.stock <= 0L) 0L else {
                    (saleQuantities[product.id] ?: 1L).coerceIn(1L, product.stock)
                }
                QuickSaleProductCard(
                    product = product,
                    selectedQty = qty,
                    smartRank = if (useSmartOrder) smartRankMap[product.id] else null,
                    onDecrement = { onDecrementQty(product) },
                    onIncrement = { onIncrementQty(product) },
                    onSold = { pendingCheckoutProduct = product }
                )
            }
        }
    }

    // Compact Cash / UPI / Split Payment Popup on Sold tap
    val checkoutProduct = pendingCheckoutProduct
    if (checkoutProduct != null) {
        val qty = if (checkoutProduct.stock <= 0L) 1L else {
            (saleQuantities[checkoutProduct.id] ?: 1L).coerceIn(1L, checkoutProduct.stock)
        }
        CheckoutPaymentBottomSheet(
            product = checkoutProduct,
            quantity = qty,
            isSubmitting = isSubmitting,
            onDismiss = { pendingCheckoutProduct = null },
            onConfirm = { mode, cashAmt, upiAmt ->
                onConfirmSale(checkoutProduct, mode, cashAmt, upiAmt) {
                    pendingCheckoutProduct = null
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckoutPaymentBottomSheet(
    product: Product,
    quantity: Long,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (paymentMode: PaymentMode, cashAmount: Long?, upiAmount: Long?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalAmount = product.sellPrice * quantity
    var selectedMode by remember(product.id, quantity) { mutableStateOf(PaymentMode.CASH) }
    var cashText by remember(product.id, quantity) {
        mutableStateOf((totalAmount / 2L).coerceAtLeast(0L).toString())
    }
    var upiText by remember(product.id, quantity) {
        mutableStateOf((totalAmount - (totalAmount / 2L)).coerceAtLeast(0L).toString())
    }

    val cashVal = cashText.toLongOrNull() ?: 0L
    val upiVal = upiText.toLongOrNull() ?: 0L
    val isSplitValid = selectedMode != PaymentMode.SPLIT ||
        (cashVal > 0L && upiVal > 0L && (cashVal + upiVal) == totalAmount)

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
                        text = stringResource(R.string.payment_checkout_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${quantity}× ${product.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = Formatters.formatInr(totalAmount),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
                        .testTag("close_checkout_payment_sheet")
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

            // 3 Quick Payment Mode Tiles: Cash | UPI / Bank | Split
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PaymentModeOptionCard(
                    label = stringResource(R.string.payment_mode_cash),
                    icon = Icons.Outlined.Payments,
                    selected = selectedMode == PaymentMode.CASH,
                    onClick = { selectedMode = PaymentMode.CASH },
                    testTag = "checkout_mode_cash",
                    modifier = Modifier.weight(1f)
                )
                PaymentModeOptionCard(
                    label = stringResource(R.string.payment_mode_upi),
                    icon = Icons.Outlined.AccountBalance,
                    selected = selectedMode == PaymentMode.UPI,
                    onClick = { selectedMode = PaymentMode.UPI },
                    testTag = "checkout_mode_upi",
                    modifier = Modifier.weight(1f)
                )
                PaymentModeOptionCard(
                    label = stringResource(R.string.payment_mode_split),
                    icon = Icons.Outlined.CallSplit,
                    selected = selectedMode == PaymentMode.SPLIT,
                    onClick = {
                        selectedMode = PaymentMode.SPLIT
                        val half = totalAmount / 2L
                        cashText = half.toString()
                        upiText = (totalAmount - half).toString()
                    },
                    testTag = "checkout_mode_split",
                    modifier = Modifier.weight(1f)
                )
            }

            // Mode details / Split entry
            if (selectedMode == PaymentMode.SPLIT) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                if (entered <= totalAmount) {
                                    upiText = (totalAmount - entered).toString()
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            testTag = "checkout_split_cash_input",
                            modifier = Modifier.weight(1f)
                        )
                        ShopInputField(
                            label = stringResource(R.string.payment_upi_amount_label),
                            value = upiText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }
                                upiText = digits
                                val entered = digits.toLongOrNull() ?: 0L
                                if (entered <= totalAmount) {
                                    cashText = (totalAmount - entered).toString()
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            testTag = "checkout_split_upi_input",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = if (isSplitValid) {
                            stringResource(R.string.payment_split_hint)
                        } else {
                            stringResource(R.string.payment_split_error, Formatters.formatInr(totalAmount))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSplitValid) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedMode == PaymentMode.CASH) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            if (selectedMode == PaymentMode.CASH) R.string.payment_cash_destination
                            else R.string.payment_upi_destination,
                            Formatters.formatInr(totalAmount)
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (selectedMode == PaymentMode.CASH) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            val confirmLabel = when (selectedMode) {
                PaymentMode.CASH -> stringResource(R.string.payment_confirm_cash, Formatters.formatInr(totalAmount))
                PaymentMode.UPI -> stringResource(R.string.payment_confirm_upi, Formatters.formatInr(totalAmount))
                PaymentMode.SPLIT -> stringResource(R.string.payment_confirm_split, Formatters.formatInr(totalAmount))
            }

            Button(
                onClick = {
                    when (selectedMode) {
                        PaymentMode.CASH -> onConfirm(PaymentMode.CASH, totalAmount, 0L)
                        PaymentMode.UPI -> onConfirm(PaymentMode.UPI, 0L, totalAmount)
                        PaymentMode.SPLIT -> if (isSplitValid) {
                            onConfirm(PaymentMode.SPLIT, cashVal, upiVal)
                        }
                    }
                },
                enabled = !isSubmitting && isSplitValid,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("checkout_confirm_sale_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = confirmLabel,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PaymentModeOptionCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickSaleProductCard(
    product: Product,
    selectedQty: Long,
    smartRank: ProductSmartRank?,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onSold: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val isOut = product.stock <= 0L
    val isLow = product.stock in 1L..5L

    val stockBg = when {
        isOut -> MaterialTheme.colorScheme.errorContainer
        isLow -> extendedColors.warningContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val stockFg = when {
        isOut -> MaterialTheme.colorScheme.onErrorContainer
        isLow -> extendedColors.onWarningContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val stockLabel = if (isOut) {
        stringResource(R.string.quick_sale_out_of_stock)
    } else {
        "${product.stock} in stock"
    }

    val showTopSellerBadge = smartRank != null &&
        smartRank.rank in 1..3 &&
        smartRank.totalUnitsSold > 0L &&
        !isOut

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (showTopSellerBadge && smartRank?.rank == 1) 1.5.dp else 1.dp,
            color = if (showTopSellerBadge && smartRank?.rank == 1) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_sale_card_${product.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showTopSellerBadge && smartRank != null) {
                val badgePrefix = when (smartRank.rank) {
                    1 -> "#1 Top seller"
                    2 -> "#2 Fast mover"
                    else -> "#3 Popular"
                }
                val soldSuffix = if (smartRank.todayUnits > 0L) {
                    "${smartRank.totalUnitsSold} sold • ${smartRank.todayUnits} today"
                } else {
                    "${smartRank.totalUnitsSold} sold"
                }
                Surface(
                    shape = CircleShape,
                    color = if (isLow) extendedColors.warningContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                    contentColor = if (isLow) extendedColors.onWarningContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("top_seller_badge_${product.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TrendingUp,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "$badgePrefix • $soldSuffix",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = buildString {
                            append("Cost ${Formatters.formatInrDecimal(product.effectiveUnitCost)}/pc • Sell ${Formatters.formatInr(product.sellPrice)}")
                            if (product.hasPackPricing) {
                                append(" • Box ${Formatters.formatInr(product.packCostPrice)}/${product.unitsPerPack}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = stockBg,
                    contentColor = stockFg
                ) {
                    Text(
                        text = stockLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !isOut, onClick = onDecrement)
                                .testTag("qty_dec_${product.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Remove,
                                contentDescription = stringResource(R.string.cd_decrease_qty),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = selectedQty.toString(),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.widthIn(min = 26.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !isOut, onClick = onIncrement)
                                .testTag("qty_inc_${product.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.cd_increase_qty),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onSold,
                        enabled = !isOut,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("sold_button_${product.id}")
                    ) {
                        Icon(
                            imageVector = if (isOut) Icons.Filled.Block else Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                if (isOut) R.string.quick_sale_btn_empty else R.string.quick_sale_btn_sold
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
