package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActivityActionType
import com.example.data.ActivityLog
import com.example.data.Formatters
import com.example.data.StaffMembers
import com.example.ui.components.FilterPillChip
import com.example.ui.components.ScreenListPadding
import com.example.ui.components.staffBadgeColors

private enum class HistoryTypeFilter(val key: String, val labelRes: Int) {
    ALL("all", R.string.history_type_all),
    SALES("sales", R.string.history_type_sales),
    STOCK("stock", R.string.history_type_stock),
    INVENTORY("inventory", R.string.history_type_inventory),
    EXPENSES("expenses", R.string.history_type_expenses),
    DEMAND("demand", R.string.history_type_demand),
    EDITS("edits", R.string.history_type_edits)
}

@Composable
fun ActivityHistoryScreen(
    logs: List<ActivityLog>,
    activeSalesman: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedStaff by rememberSaveable { mutableStateOf("ALL") }
    var selectedTypeKey by rememberSaveable { mutableStateOf(HistoryTypeFilter.ALL.key) }

    val selectedType = remember(selectedTypeKey) {
        HistoryTypeFilter.entries.firstOrNull { it.key == selectedTypeKey } ?: HistoryTypeFilter.ALL
    }

    val filteredLogs = remember(logs, selectedStaff, selectedType) {
        logs.filter { log ->
            val staffMatches = selectedStaff == "ALL" || log.actorName.equals(selectedStaff, ignoreCase = true)
            val typeMatches = when (selectedType) {
                HistoryTypeFilter.ALL -> true
                HistoryTypeFilter.SALES -> log.actionType in setOf(
                    ActivityActionType.SALE,
                    ActivityActionType.SALE_EDIT,
                    ActivityActionType.SALE_DELETE,
                    ActivityActionType.CASH_CLOSING
                )
                HistoryTypeFilter.STOCK -> log.actionType in setOf(
                    ActivityActionType.STOCK_IN,
                    ActivityActionType.STOCK_EDIT,
                    ActivityActionType.STOCK_DELETE,
                    ActivityActionType.TRIP_ADD,
                    ActivityActionType.TRIP_EDIT,
                    ActivityActionType.TRIP_DELETE
                )
                HistoryTypeFilter.INVENTORY -> log.actionType in setOf(
                    ActivityActionType.PRODUCT_ADD,
                    ActivityActionType.PRODUCT_EDIT,
                    ActivityActionType.PRODUCT_DELETE,
                    ActivityActionType.RESTOCK,
                    ActivityActionType.CATEGORY_ADD,
                    ActivityActionType.CATEGORY_EDIT,
                    ActivityActionType.CATEGORY_DELETE
                )
                HistoryTypeFilter.EXPENSES -> log.actionType in setOf(
                    ActivityActionType.EXPENSE,
                    ActivityActionType.EXPENSE_EDIT,
                    ActivityActionType.EXPENSE_DELETE
                )
                HistoryTypeFilter.DEMAND -> log.actionType in setOf(
                    ActivityActionType.DEMAND_ADD,
                    ActivityActionType.DEMAND_EDIT,
                    ActivityActionType.DEMAND_DELETE
                )
                HistoryTypeFilter.EDITS -> log.actionType in setOf(
                    ActivityActionType.SALE_EDIT,
                    ActivityActionType.SALE_DELETE,
                    ActivityActionType.PRODUCT_EDIT,
                    ActivityActionType.PRODUCT_DELETE,
                    ActivityActionType.STOCK_EDIT,
                    ActivityActionType.STOCK_DELETE,
                    ActivityActionType.EXPENSE_EDIT,
                    ActivityActionType.EXPENSE_DELETE,
                    ActivityActionType.DEMAND_EDIT,
                    ActivityActionType.DEMAND_DELETE,
                    ActivityActionType.TRIP_EDIT,
                    ActivityActionType.TRIP_DELETE,
                    ActivityActionType.SETTINGS_EDIT,
                    ActivityActionType.CATEGORY_EDIT,
                    ActivityActionType.CATEGORY_DELETE
                )
            }
            staffMatches && typeMatches
        }
    }

    val staffCounts = remember(logs) {
        StaffMembers.ALL.associateWith { name ->
            logs.count { it.actorName.equals(name, ignoreCase = true) }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Contextual Header with Back Button
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(onClick = onBack)
                                .testTag("history_back_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.history_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.history_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (activeSalesman.isNotBlank()) {
                        val (bg, fg) = staffBadgeColors(activeSalesman)
                        Surface(
                            shape = CircleShape,
                            color = bg
                        ) {
                            Text(
                                text = activeSalesman,
                                style = MaterialTheme.typography.labelMedium,
                                color = fg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
            }
        }

        LazyColumn(
            contentPadding = ScreenListPadding,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            // Staff Activity Breakdown Card
            item(key = "history_summary_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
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
                            Text(
                                text = stringResource(R.string.history_staff_overview),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${logs.size} total",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StaffMembers.ALL.forEach { staffName ->
                                val count = staffCounts[staffName] ?: 0
                                val isSelected = selectedStaff == staffName
                                val (badgeBg, badgeFg) = staffBadgeColors(staffName)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) badgeBg else MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) badgeFg else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedStaff = if (isSelected) "ALL" else staffName
                                        }
                                        .testTag("history_staff_tile_${staffName.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "$count",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFeatureSettings = "tnum",
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (isSelected) badgeFg else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = staffName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) badgeFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Staff Filter Chips
            item(key = "history_staff_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPillChip(
                        label = stringResource(R.string.history_all_staff),
                        selected = selectedStaff == "ALL",
                        onClick = { selectedStaff = "ALL" },
                        testTag = "history_filter_staff_all"
                    )
                    StaffMembers.ALL.forEach { staffName ->
                        FilterPillChip(
                            label = staffName,
                            selected = selectedStaff == staffName,
                            onClick = { selectedStaff = staffName },
                            testTag = "history_filter_staff_${staffName.lowercase()}"
                        )
                    }
                }
            }

            // Activity Type Filter Chips
            item(key = "history_type_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryTypeFilter.entries.forEach { filter ->
                        FilterPillChip(
                            label = stringResource(filter.labelRes),
                            selected = selectedType == filter,
                            onClick = { selectedTypeKey = filter.key },
                            testTag = "history_filter_type_${filter.key}"
                        )
                    }
                }
            }

            // Feed Count Header
            item(key = "history_feed_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.history_recent_entries),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${filteredLogs.size} ${if (filteredLogs.size == 1) "entry" else "entries"}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (filteredLogs.isEmpty()) {
                item(key = "history_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = stringResource(R.string.history_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.history_empty_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredLogs, key = { it.id }) { log ->
                    ActivityLogCard(log = log)
                }
            }
        }
    }
}

private data class ActivityVisualStyle(
    val icon: ImageVector,
    val label: String,
    val iconBg: Color,
    val iconTint: Color,
    val amountTint: Color
)

@Composable
private fun styleForAction(actionType: String): ActivityVisualStyle {
    return when (actionType) {
        ActivityActionType.SALE -> ActivityVisualStyle(
            icon = Icons.Outlined.PointOfSale,
            label = "Sale",
            iconBg = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
            amountTint = MaterialTheme.colorScheme.secondary
        )

        ActivityActionType.SALE_EDIT,
        ActivityActionType.EXPENSE_EDIT,
        ActivityActionType.PRODUCT_EDIT,
        ActivityActionType.STOCK_EDIT,
        ActivityActionType.TRIP_EDIT,
        ActivityActionType.CATEGORY_EDIT -> ActivityVisualStyle(
            icon = Icons.Outlined.EditNote,
            label = "Edited",
            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
            amountTint = MaterialTheme.colorScheme.primary
        )

        ActivityActionType.SALE_DELETE,
        ActivityActionType.EXPENSE_DELETE,
        ActivityActionType.PRODUCT_DELETE,
        ActivityActionType.STOCK_DELETE,
        ActivityActionType.DEMAND_DELETE,
        ActivityActionType.CATEGORY_DELETE,
        ActivityActionType.TRIP_DELETE -> ActivityVisualStyle(
            icon = Icons.Outlined.DeleteOutline,
            label = "Deleted",
            iconBg = MaterialTheme.colorScheme.errorContainer,
            iconTint = MaterialTheme.colorScheme.onErrorContainer,
            amountTint = MaterialTheme.colorScheme.error
        )

        ActivityActionType.EXPENSE -> ActivityVisualStyle(
            icon = Icons.Outlined.ReceiptLong,
            label = "Expense",
            iconBg = MaterialTheme.colorScheme.errorContainer,
            iconTint = MaterialTheme.colorScheme.onErrorContainer,
            amountTint = MaterialTheme.colorScheme.error
        )

        ActivityActionType.STOCK_IN,
        ActivityActionType.TRIP_ADD -> ActivityVisualStyle(
            icon = Icons.Outlined.LocalShipping,
            label = if (actionType == ActivityActionType.TRIP_ADD) "Market Trip" else "Stock In",
            iconBg = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            amountTint = MaterialTheme.colorScheme.primary
        )

        ActivityActionType.PRODUCT_ADD,
        ActivityActionType.CATEGORY_ADD -> ActivityVisualStyle(
            icon = Icons.Outlined.AddBox,
            label = if (actionType == ActivityActionType.CATEGORY_ADD) "Category" else "New SKU",
            iconBg = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            amountTint = MaterialTheme.colorScheme.primary
        )

        ActivityActionType.RESTOCK -> ActivityVisualStyle(
            icon = Icons.Outlined.Inventory2,
            label = "Restock",
            iconBg = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            amountTint = MaterialTheme.colorScheme.primary
        )

        ActivityActionType.DEMAND_ADD,
        ActivityActionType.DEMAND_EDIT -> ActivityVisualStyle(
            icon = Icons.Outlined.ShoppingBag,
            label = "Customer Ask",
            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
            amountTint = MaterialTheme.colorScheme.onTertiaryContainer
        )

        ActivityActionType.CASH_CLOSING -> ActivityVisualStyle(
            icon = Icons.Outlined.Storefront,
            label = "Shop Closing",
            iconBg = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            amountTint = MaterialTheme.colorScheme.primary
        )

        else -> ActivityVisualStyle(
            icon = Icons.Outlined.Settings,
            label = "Settings Edit",
            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
            amountTint = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}

@Composable
private fun ActivityLogCard(log: ActivityLog) {
    val visual = styleForAction(log.actionType)
    val (staffBg, staffFg) = staffBadgeColors(log.actorName)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("activity_log_${log.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(visual.iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = visual.label,
                    tint = visual.iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = log.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (log.amountDisplay.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = log.amountDisplay,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = visual.amountTint
                        )
                    }
                }

                if (log.details.isNotBlank()) {
                    Text(
                        text = log.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = staffBg
                        ) {
                            Text(
                                text = log.actorName.ifBlank { StaffMembers.DEFAULT_FALLBACK },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = staffFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = visual.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = Formatters.formatDateTime(log.createdAt?.toDate()),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
