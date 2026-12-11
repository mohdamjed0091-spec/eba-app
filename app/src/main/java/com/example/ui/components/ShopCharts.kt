package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CustomerRequest
import com.example.data.DemandCategory
import com.example.data.DemandStatus
import com.example.data.Formatters
import com.example.data.Product
import com.example.data.StaffMembers
import com.example.ui.ShopDashboardData
import com.example.ui.theme.LocalExtendedColors

@Composable
fun staffChartColor(staffName: String): Color {
    val extended = LocalExtendedColors.current
    return when (staffName.trim()) {
        "Arshad" -> MaterialTheme.colorScheme.primary
        "Hamed" -> MaterialTheme.colorScheme.secondary
        "Amjed" -> extended.warning
        "Ahmed" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline
    }
}

@Composable
fun SalesBySalesmanChartCard(
    data: ShopDashboardData,
    activeSalesman: String,
    modifier: Modifier = Modifier
) {
    val normalizedActive = StaffMembers.normalize(activeSalesman)
    var periodIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Today, 1 = Weekly (7d)
    var onlyActiveStaff by rememberSaveable { mutableStateOf(false) }
    var selectedDayIndex by rememberSaveable { mutableIntStateOf(6) } // Default Today (last of 7 days)
    var inspectedStaff by rememberSaveable { mutableStateOf(normalizedActive) }

    val staffSummaries = if (periodIndex == 0) data.todaySalesByStaff else data.weeklySalesByStaff
    val activeSummary = staffSummaries.firstOrNull { it.staffName == normalizedActive }
    val inspectedSummary = staffSummaries.firstOrNull { it.staffName == inspectedStaff } ?: activeSummary
    val weeklyBuckets = data.weeklyDailyBuckets
    val safeDayIdx = selectedDayIndex.coerceIn(0, (weeklyBuckets.size - 1).coerceAtLeast(0))

    val gridLineColor = MaterialTheme.colorScheme.outlineVariant
    val trackColor = MaterialTheme.colorScheme.surfaceContainerLow

    val arshadColor = staffChartColor("Arshad")
    val hamedColor = staffChartColor("Hamed")
    val amjedColor = staffChartColor("Amjed")
    val ahmedColor = staffChartColor("Ahmed")
    val staffColorMap = remember(arshadColor, hamedColor, amjedColor, ahmedColor) {
        mapOf(
            "Arshad" to arshadColor,
            "Hamed" to hamedColor,
            "Amjed" to amjedColor,
            "Ahmed" to ahmedColor
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sales_by_salesman_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.chart_sales_by_staff_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (periodIndex == 0) {
                            stringResource(R.string.chart_sales_today_subtitle, normalizedActive)
                        } else {
                            stringResource(R.string.chart_sales_week_subtitle, normalizedActive)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = "$normalizedActive: ${Formatters.formatInr(activeSummary?.revenue ?: 0L)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Period toggle: Today vs Weekly (7d)
            SegmentedPillTabs(
                leftLabel = stringResource(R.string.chart_period_today),
                rightLabel = stringResource(R.string.chart_period_weekly),
                selectedIndex = periodIndex,
                onSelect = { periodIndex = it },
                leftTag = "chart_period_today_tab",
                rightTag = "chart_period_weekly_tab"
            )

            // Filter row: All staff vs Active salesman only
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterPillChip(
                    label = stringResource(R.string.chart_filter_all_staff),
                    selected = !onlyActiveStaff,
                    onClick = { onlyActiveStaff = false },
                    testTag = "chart_filter_all_staff"
                )
                FilterPillChip(
                    label = stringResource(R.string.chart_filter_only_active, normalizedActive),
                    selected = onlyActiveStaff,
                    onClick = {
                        onlyActiveStaff = true
                        inspectedStaff = normalizedActive
                    },
                    testTag = "chart_filter_active_staff"
                )
            }

            if (periodIndex == 0) {
                // TODAY: Vertical Bar Chart grouped by Salesman
                val displayStaff = if (onlyActiveStaff) {
                    staffSummaries.filter { it.staffName == normalizedActive }
                } else {
                    staffSummaries
                }
                val maxRev = (displayStaff.maxOfOrNull { it.revenue } ?: 0L).coerceAtLeast(100L)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Values above bars
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        displayStaff.forEach { summary ->
                            val isActive = summary.staffName == normalizedActive
                            Text(
                                text = Formatters.formatInr(summary.revenue),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Native Canvas Bar Chart
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .testTag("sales_today_bar_canvas")
                    ) {
                        val width = size.width
                        val height = size.height
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                        // Horizontal dashed gridlines
                        listOf(0.15f, 0.5f, 0.85f).forEach { frac ->
                            val y = height * frac
                            drawLine(
                                color = gridLineColor.copy(alpha = 0.7f),
                                start = Offset(0f, y),
                                end = Offset(width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dash
                            )
                        }
                        // Baseline
                        drawLine(
                            color = gridLineColor,
                            start = Offset(0f, height - 1.dp.toPx()),
                            end = Offset(width, height - 1.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx()
                        )

                        val count = displayStaff.size.coerceAtLeast(1)
                        val slotW = width / count
                        val barW = (slotW * 0.44f).coerceIn(22.dp.toPx(), 54.dp.toPx())
                        val maxBarH = height - 12.dp.toPx()

                        displayStaff.forEachIndexed { idx, summary ->
                            val centerX = slotW * idx + slotW / 2f
                            val left = centerX - barW / 2f
                            val barColor = staffColorMap[summary.staffName] ?: arshadColor

                            // Subtle track background
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(left, 6.dp.toPx()),
                                size = Size(barW, maxBarH),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )

                            val ratio = (summary.revenue.toFloat() / maxRev.toFloat()).coerceIn(0f, 1f)
                            val barH = if (summary.revenue > 0L) {
                                (maxBarH * ratio).coerceAtLeast(10.dp.toPx())
                            } else {
                                4.dp.toPx()
                            }
                            val top = height - barH - 2.dp.toPx()

                            drawRoundRect(
                                color = if (summary.revenue > 0L) barColor else gridLineColor.copy(alpha = 0.5f),
                                topLeft = Offset(left, top),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )
                        }
                    }

                    // Interactive X-axis Staff Labels
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        displayStaff.forEach { summary ->
                            val isActive = summary.staffName == normalizedActive
                            val isSelected = summary.staffName == inspectedStaff
                            val barColor = staffColorMap[summary.staffName] ?: arshadColor
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { inspectedStaff = summary.staffName }
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(barColor)
                                    )
                                    Text(
                                        text = summary.staffName,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isActive || isSelected) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isActive) {
                                    Text(
                                        text = stringResource(R.string.chart_active_tag),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }

                // Selected Staff Breakdown Strip
                if (inspectedSummary != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${inspectedSummary.staffName} • Today",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${inspectedSummary.units} units • ${inspectedSummary.entriesCount} entries",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = Formatters.formatInr(inspectedSummary.revenue),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Profit ${Formatters.formatSignedInr(inspectedSummary.profit)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            } else {
                // WEEKLY (7 DAYS): Daily Stacked/Filtered Bar Chart grouped by Salesman
                val maxDayVal = weeklyBuckets.maxOfOrNull { bucket ->
                    if (onlyActiveStaff) {
                        bucket.revenueByStaff[normalizedActive] ?: 0L
                    } else {
                        bucket.totalRevenue
                    }
                }?.coerceAtLeast(100L) ?: 100L

                val selectedBucket = weeklyBuckets.getOrNull(safeDayIdx)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp)
                            .testTag("sales_weekly_bar_canvas")
                    ) {
                        val width = size.width
                        val height = size.height
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                        listOf(0.15f, 0.5f, 0.85f).forEach { frac ->
                            val y = height * frac
                            drawLine(
                                color = gridLineColor.copy(alpha = 0.7f),
                                start = Offset(0f, y),
                                end = Offset(width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dash
                            )
                        }
                        drawLine(
                            color = gridLineColor,
                            start = Offset(0f, height - 1.dp.toPx()),
                            end = Offset(width, height - 1.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx()
                        )

                        val count = weeklyBuckets.size.coerceAtLeast(1)
                        val slotW = width / count
                        val barW = (slotW * 0.52f).coerceIn(14.dp.toPx(), 34.dp.toPx())
                        val maxBarH = height - 14.dp.toPx()

                        weeklyBuckets.forEachIndexed { idx, bucket ->
                            val centerX = slotW * idx + slotW / 2f
                            val left = centerX - barW / 2f

                            drawRoundRect(
                                color = if (idx == safeDayIdx) {
                                    trackColor.copy(alpha = 1f)
                                } else {
                                    trackColor.copy(alpha = 0.55f)
                                },
                                topLeft = Offset(left, 6.dp.toPx()),
                                size = Size(barW, maxBarH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )

                            if (onlyActiveStaff) {
                                val staffVal = bucket.revenueByStaff[normalizedActive] ?: 0L
                                val ratio = (staffVal.toFloat() / maxDayVal.toFloat()).coerceIn(0f, 1f)
                                val barH = if (staffVal > 0L) (maxBarH * ratio).coerceAtLeast(8.dp.toPx()) else 3.dp.toPx()
                                val barColor = staffColorMap[normalizedActive] ?: arshadColor
                                drawRoundRect(
                                    color = if (staffVal > 0L) barColor else gridLineColor.copy(alpha = 0.45f),
                                    topLeft = Offset(left, height - barH - 2.dp.toPx()),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                )
                            } else {
                                var cursorY = height - 2.dp.toPx()
                                val staffOrder = StaffMembers.ALL
                                staffOrder.forEach { member ->
                                    val memberRev = bucket.revenueByStaff[member] ?: 0L
                                    if (memberRev > 0L) {
                                        val segH = ((memberRev.toFloat() / maxDayVal.toFloat()) * maxBarH)
                                            .coerceAtLeast(4.dp.toPx())
                                        cursorY -= segH
                                        drawRoundRect(
                                            color = staffColorMap[member] ?: arshadColor,
                                            topLeft = Offset(left, cursorY.coerceAtLeast(4.dp.toPx())),
                                            size = Size(barW, segH),
                                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Interactive Day Labels
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        weeklyBuckets.forEachIndexed { idx, bucket ->
                            val isSelected = idx == safeDayIdx
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else Color.Transparent
                                    )
                                    .clickable { selectedDayIndex = idx }
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = bucket.dayLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Legend + Weekly Totals per Salesman
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        data.weeklySalesByStaff.forEach { summary ->
                            val barColor = staffColorMap[summary.staffName] ?: arshadColor
                            val isActive = summary.staffName == normalizedActive
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = if (isActive) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(barColor)
                                        )
                                        Text(
                                            text = summary.staffName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatInr(summary.revenue),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Inspected Day Detail Strip
                    if (selectedBucket != null) {
                        val dayRev = if (onlyActiveStaff) {
                            selectedBucket.revenueByStaff[normalizedActive] ?: 0L
                        } else {
                            selectedBucket.totalRevenue
                        }
                        val dayProfit = if (onlyActiveStaff) {
                            selectedBucket.profitByStaff[normalizedActive] ?: 0L
                        } else {
                            selectedBucket.totalProfit
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${Formatters.formatShortDate(selectedBucket.isoDate)} (${selectedBucket.dayLabel})",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${Formatters.formatInr(dayRev)} • Profit ${Formatters.formatSignedInr(dayProfit)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TopSellingItemsChartCard(
    products: List<Product>,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalExtendedColors.current
    var metricIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Units sold, 1 = Profit earned

    val ranked = remember(products, metricIndex) {
        if (metricIndex == 0) {
            products.sortedByDescending { it.soldMonthCount }.take(6)
        } else {
            products.sortedByDescending { it.monthProfitEarned }.take(6)
        }
    }
    val maxVal = remember(ranked, metricIndex) {
        if (metricIndex == 0) {
            (ranked.maxOfOrNull { it.soldMonthCount } ?: 1L).coerceAtLeast(1L)
        } else {
            (ranked.maxOfOrNull { it.monthProfitEarned } ?: 1L).coerceAtLeast(1L)
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("top_selling_items_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.QueryStats,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.chart_top_selling_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.chart_top_selling_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SegmentedPillTabs(
                leftLabel = stringResource(R.string.chart_metric_units),
                rightLabel = stringResource(R.string.chart_metric_profit),
                selectedIndex = metricIndex,
                onSelect = { metricIndex = it },
                leftTag = "top_items_units_tab",
                rightTag = "top_items_profit_tab"
            )

            if (ranked.isEmpty()) {
                Text(
                    text = stringResource(R.string.chart_no_sales_yet),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ranked.forEachIndexed { idx, product ->
                        val value = if (metricIndex == 0) product.soldMonthCount else product.monthProfitEarned
                        val rawFraction = (value.toFloat() / maxVal.toFloat()).coerceIn(0.04f, 1f)
                        val animatedFraction by animateFloatAsState(
                            targetValue = rawFraction,
                            animationSpec = spring(stiffness = 280f),
                            label = "top_item_bar_${product.id}"
                        )
                        val barColor = when (idx) {
                            0 -> MaterialTheme.colorScheme.primary
                            1 -> MaterialTheme.colorScheme.secondary
                            2 -> extendedColors.warning
                            else -> MaterialTheme.colorScheme.tertiary
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = barColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = barColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = product.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (metricIndex == 0) {
                                        "${product.soldMonthCount} sold"
                                    } else {
                                        Formatters.formatSignedInr(product.monthProfitEarned)
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (metricIndex == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedFraction)
                                        .clip(CircleShape)
                                        .background(barColor)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${product.marginPercent}% margin • Sell ${Formatters.formatInr(product.sellPrice)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (product.stock <= 5L) "Low: ${product.stock} left" else "${product.stock} in stock",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (product.stock <= 5L) extendedColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerDemandChartCard(
    requests: List<CustomerRequest>,
    onQuickIncrement: (CustomerRequest) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (CustomerRequest) -> Unit,
    onDeleteClick: (CustomerRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val extendedColors = LocalExtendedColors.current
    val sorted = remember(requests) { requests.sortedByDescending { it.askCount } }
    val maxAsks = remember(sorted) { (sorted.maxOfOrNull { it.askCount } ?: 1L).coerceAtLeast(1L) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("customer_demand_chart_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ShoppingBag,
                        contentDescription = null,
                        tint = extendedColors.warning,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.demand_chart_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.demand_chart_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onAddClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("add_customer_demand_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.demand_log_btn),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            if (sorted.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.demand_empty_message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    sorted.forEach { req ->
                        val status = DemandStatus.fromKey(req.status)
                        val category = DemandCategory.fromKey(req.category)
                        val rawFraction = (req.askCount.toFloat() / maxAsks.toFloat()).coerceIn(0.08f, 1f)
                        val animatedFraction by animateFloatAsState(
                            targetValue = rawFraction,
                            animationSpec = spring(stiffness = 280f),
                            label = "demand_bar_${req.id}"
                        )
                        val barColor = when (status) {
                            DemandStatus.NEEDED -> extendedColors.warning
                            DemandStatus.ORDERED -> MaterialTheme.colorScheme.primary
                            DemandStatus.STOCKED -> MaterialTheme.colorScheme.secondary
                        }
                        val statusBg = when (status) {
                            DemandStatus.NEEDED -> extendedColors.warningContainer
                            DemandStatus.ORDERED -> MaterialTheme.colorScheme.primaryContainer
                            DemandStatus.STOCKED -> MaterialTheme.colorScheme.secondaryContainer
                        }
                        val statusFg = when (status) {
                            DemandStatus.NEEDED -> extendedColors.onWarningContainer
                            DemandStatus.ORDERED -> MaterialTheme.colorScheme.onPrimaryContainer
                            DemandStatus.STOCKED -> MaterialTheme.colorScheme.onSecondaryContainer
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("demand_row_${req.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = req.itemName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(category.label)
                                                if (req.note.isNotBlank()) append(" • ${req.note}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = statusBg,
                                        contentColor = statusFg
                                    ) {
                                        Text(
                                            text = status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // Visual Demand Bar
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(9.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(animatedFraction)
                                                .clip(CircleShape)
                                                .background(barColor)
                                        )
                                    }
                                    Text(
                                        text = "${req.askCount} asks",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = barColor
                                    )
                                }

                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    thickness = 0.5.dp
                                )

                                // Timestamp + Staff + Actions (+1, Edit, Delete)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${Formatters.formatDateTime(req.updatedAt?.toDate())} • by ${req.performedBy.ifBlank { StaffMembers.DEFAULT_FALLBACK }}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onQuickIncrement(req) }
                                                .testTag("demand_plus_one_${req.id}")
                                        ) {
                                            Text(
                                                text = "+1",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .clickable { onEditClick(req) }
                                                .testTag("edit_demand_${req.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = stringResource(R.string.cd_edit_entry),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .clickable { onDeleteClick(req) }
                                                .testTag("delete_demand_${req.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_delete_entry),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
