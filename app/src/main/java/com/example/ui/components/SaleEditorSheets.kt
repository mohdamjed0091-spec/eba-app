package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Formatters
import com.example.data.PaymentMode
import com.example.data.SaleRecord
import com.example.data.StaffMembers
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayTotalSaleBottomSheet(
    initialDateIso: String,
    defaultStaff: String,
    existingSale: SaleRecord? = null,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        saleDate: String,
        cashAmount: Long,
        upiAmount: Long,
        estimatedProfit: Long?,
        label: String,
        performedBy: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetKey = existingSale?.id ?: "new_$initialDateIso"
    val defaultDayTotalName = stringResource(R.string.day_total_default_name)

    var selectedDate by remember(sheetKey) {
        mutableStateOf(existingSale?.saleDate?.ifBlank { initialDateIso } ?: initialDateIso)
    }
    var cashText by remember(sheetKey) {
        mutableStateOf(
            existingSale?.effectiveCashAmount?.takeIf { it > 0L }?.toString() ?: ""
        )
    }
    var upiText by remember(sheetKey) {
        mutableStateOf(
            existingSale?.effectiveUpiAmount?.takeIf { it > 0L }?.toString() ?: ""
        )
    }
    var estProfitText by remember(sheetKey) {
        mutableStateOf(
            existingSale?.totalProfit?.takeIf { it != 0L }?.toString() ?: ""
        )
    }
    var labelText by remember(sheetKey) {
        mutableStateOf(existingSale?.productName ?: "")
    }
    var selectedStaff by remember(sheetKey) {
        mutableStateOf(
            existingSale?.let { StaffMembers.normalize(it.performedBy) } ?: StaffMembers.normalize(defaultStaff)
        )
    }

    val cashVal = cashText.toLongOrNull() ?: 0L
    val upiVal = upiText.toLongOrNull() ?: 0L
    val totalDaySale = cashVal + upiVal
    val estProfitVal = estProfitText.toLongOrNull()
    val canSave = !isSubmitting && totalDaySale > 0L

    val paymentBreakdownLabel = when {
        cashVal > 0L && upiVal > 0L ->
            "Cash ${Formatters.formatInr(cashVal)} + Bank/UPI ${Formatters.formatInr(upiVal)}"
        upiVal > 0L -> "100% Bank / UPI (${Formatters.formatInr(upiVal)})"
        cashVal > 0L -> "100% Counter Cash (${Formatters.formatInr(cashVal)})"
        else -> "Enter Cash and/or Bank/UPI received"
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
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (existingSale != null) R.string.day_total_edit_title
                            else R.string.day_total_modal_title
                        ),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.day_total_modal_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                        .testTag("close_day_total_sale_modal")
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
                onDateSelected = { selectedDate = it },
                testTag = "day_total_date_picker"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShopInputField(
                    label = stringResource(R.string.day_total_cash_label),
                    value = cashText,
                    onValueChange = { cashText = it.filter { c -> c.isDigit() } },
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "day_total_cash_input",
                    modifier = Modifier.weight(1f)
                )
                ShopInputField(
                    label = stringResource(R.string.day_total_upi_label),
                    value = upiText,
                    onValueChange = { upiText = it.filter { c -> c.isDigit() } },
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "day_total_upi_input",
                    modifier = Modifier.weight(1f)
                )
            }

            // Live Auto-Calculated Total Day Sale Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("day_total_preview_card")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.day_total_auto_total_label),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = Formatters.formatInr(totalDaySale),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = paymentBreakdownLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }

            // Optional Estimated Profit + Quick Margin Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ShopInputField(
                    label = stringResource(R.string.day_total_est_profit_label),
                    value = estProfitText,
                    onValueChange = { estProfitText = it.filter { c -> c.isDigit() } },
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "day_total_profit_input"
                )
                if (totalDaySale > 0L) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(15, 20, 25, 30), key = { it }) { pct ->
                            val targetProfit = ((totalDaySale.toDouble() * pct) / 100.0).roundToLong()
                            FilterPillChip(
                                label = "$pct% (${Formatters.formatInr(targetProfit)})",
                                selected = estProfitVal == targetProfit && targetProfit > 0L,
                                onClick = { estProfitText = targetProfit.toString() },
                                testTag = "day_total_margin_$pct"
                            )
                        }
                        if (estProfitText.isNotEmpty()) {
                            item(key = "clear_margin") {
                                FilterPillChip(
                                    label = "Clear",
                                    selected = false,
                                    onClick = { estProfitText = "" },
                                    testTag = "day_total_margin_clear"
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.day_total_est_profit_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ShopInputField(
                label = stringResource(R.string.day_total_note_label),
                value = labelText,
                onValueChange = { labelText = it.take(120) },
                placeholder = stringResource(R.string.day_total_note_placeholder),
                testTag = "day_total_note_input"
            )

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
                            testTag = "day_total_staff_${staff.lowercase()}"
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (canSave) {
                        val finalLabel = labelText.trim().ifEmpty { defaultDayTotalName }
                        onSave(
                            selectedDate,
                            cashVal,
                            upiVal,
                            estProfitVal,
                            finalLabel,
                            selectedStaff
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
                    .testTag("save_day_total_sale_button")
            ) {
                Text(
                    text = stringResource(
                        if (existingSale != null) R.string.edit_save_changes
                        else R.string.day_total_save_btn
                    ),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSaleEntryBottomSheet(
    sale: SaleRecord,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        qty: Long,
        unitSell: Long,
        staff: String,
        paymentMode: PaymentMode,
        cashAmount: Long?,
        upiAmount: Long?,
        newSaleDate: String,
        newProductName: String?,
        newUnitCostExact: Double?
    ) -> Unit
) {
    if (sale.isDayTotalSale) {
        DayTotalSaleBottomSheet(
            initialDateIso = sale.saleDate.ifBlank { Formatters.todayIsoDate() },
            defaultStaff = StaffMembers.normalize(sale.performedBy),
            existingSale = sale,
            isSubmitting = isSubmitting,
            onDismiss = onDismiss,
            onSave = { pickedDate, cashAmt, upiAmt, estProfit, label, staff ->
                val totalRev = cashAmt + upiAmt
                val resolvedMode = when {
                    cashAmt > 0L && upiAmt > 0L -> PaymentMode.SPLIT
                    upiAmt > 0L -> PaymentMode.UPI
                    else -> PaymentMode.CASH
                }
                val cleanProfit = (estProfit ?: 0L).coerceIn(-100_000_000L, totalRev)
                val newCostExact = (totalRev - cleanProfit).coerceAtLeast(0L).toDouble()
                onSave(
                    1L,
                    totalRev,
                    staff,
                    resolvedMode,
                    cashAmt,
                    upiAmt,
                    pickedDate,
                    label,
                    newCostExact
                )
            }
        )
        return
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedDate by remember(sale.id) { mutableStateOf(sale.saleDate.ifBlank { Formatters.todayIsoDate() }) }
    var qtyText by remember(sale.id) { mutableStateOf(sale.quantity.toString()) }
    var sellPriceText by remember(sale.id) { mutableStateOf(sale.unitSell.toString()) }
    var selectedStaff by remember(sale.id) { mutableStateOf(StaffMembers.normalize(sale.performedBy)) }
    var selectedMode by remember(sale.id) { mutableStateOf(sale.effectivePaymentMode) }
    var cashText by remember(sale.id) { mutableStateOf(sale.effectiveCashAmount.toString()) }
    var upiText by remember(sale.id) { mutableStateOf(sale.effectiveUpiAmount.toString()) }

    val qtyVal = qtyText.toLongOrNull() ?: 0L
    val sellVal = sellPriceText.toLongOrNull() ?: 0L
    val previewRev = qtyVal * sellVal
    val previewProfit = Formatters.roundTo2Decimals(qtyVal * (sellVal.toDouble() - sale.effectiveUnitCost))
    val cashVal = cashText.toLongOrNull() ?: 0L
    val upiVal = upiText.toLongOrNull() ?: 0L
    val isSplitValid = selectedMode != PaymentMode.SPLIT ||
        (cashVal > 0L && upiVal > 0L && (cashVal + upiVal) == previewRev)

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.edit_sale_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = sale.productName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
                onDateSelected = { selectedDate = it },
                testTag = "edit_sale_date_picker"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShopInputField(
                    label = stringResource(R.string.edit_sale_qty_label),
                    value = qtyText,
                    onValueChange = { raw ->
                        qtyText = raw.filter { c -> c.isDigit() }
                        val newTotal = (qtyText.toLongOrNull() ?: 0L) * sellVal
                        if (selectedMode == PaymentMode.SPLIT) {
                            val half = newTotal / 2L
                            cashText = half.toString()
                            upiText = (newTotal - half).toString()
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "edit_sale_qty_input",
                    modifier = Modifier.weight(1f)
                )
                ShopInputField(
                    label = stringResource(R.string.edit_sale_price_label),
                    value = sellPriceText,
                    onValueChange = { raw ->
                        sellPriceText = raw.filter { c -> c.isDigit() }
                        val newTotal = qtyVal * (sellPriceText.toLongOrNull() ?: 0L)
                        if (selectedMode == PaymentMode.SPLIT) {
                            val half = newTotal / 2L
                            cashText = half.toString()
                            upiText = (newTotal - half).toString()
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTag = "edit_sale_price_input",
                    modifier = Modifier.weight(1f)
                )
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
                            testTag = "edit_sale_mode_${mode.key}"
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
                        testTag = "edit_sale_split_cash_input",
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
                        testTag = "edit_sale_split_upi_input",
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
                            testTag = "edit_sale_staff_${staff.lowercase()}"
                        )
                    }
                }
            }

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
                        text = "Updated total: ${Formatters.formatInr(previewRev)}",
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
                    if (qtyVal >= 1L && isSplitValid) {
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
                            qtyVal,
                            sellVal,
                            selectedStaff,
                            selectedMode,
                            finalCash,
                            finalUpi,
                            selectedDate,
                            null,
                            null
                        )
                    }
                },
                enabled = !isSubmitting && qtyVal >= 1L && isSplitValid,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_edit_sale_button")
            ) {
                Text(
                    text = stringResource(R.string.edit_save_changes),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
