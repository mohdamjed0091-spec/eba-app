package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Formatters

@Composable
fun WeekNavigatorCard(
    weekEndIso: String,
    onWeekEndSelected: (String) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val todayIso = Formatters.todayIsoDate()
    val (weekStart, weekEnd) = Formatters.weekRangeEndingOn(weekEndIso)
    val canGoNext = weekEnd < todayIso

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_week_navigator")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { onWeekEndSelected(Formatters.shiftIsoDate(weekEndIso, -7)) }
                        .testTag("${testTagPrefix}_prev_week_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronLeft,
                        contentDescription = stringResource(R.string.cd_previous_date),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DateRange,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Formatters.formatRangeLabel(weekStart, weekEnd),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (canGoNext) MaterialTheme.colorScheme.surfaceContainerLow
                            else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
                        )
                        .clickable(enabled = canGoNext) {
                            val nextEnd = Formatters.shiftIsoDate(weekEndIso, 7)
                            onWeekEndSelected(if (nextEnd > todayIso) todayIso else nextEnd)
                        }
                        .testTag("${testTagPrefix}_next_week_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = stringResource(R.string.cd_next_date),
                        tint = if (canGoNext) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (weekEnd != todayIso) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    FilterPillChip(
                        label = stringResource(R.string.range_preset_7d),
                        selected = false,
                        onClick = { onWeekEndSelected(todayIso) },
                        testTag = "${testTagPrefix}_jump_current_week"
                    )
                }
            }
        }
    }
}

@Composable
fun MonthNavigatorCard(
    selectedYearMonth: String,
    onYearMonthSelected: (String) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val currentYm = Formatters.currentMonthPrefix()
    val canGoNext = selectedYearMonth < currentYm

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_month_navigator")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable { onYearMonthSelected(Formatters.shiftYearMonth(selectedYearMonth, -1)) }
                        .testTag("${testTagPrefix}_prev_month_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronLeft,
                        contentDescription = stringResource(R.string.cd_previous_date),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = Formatters.formatFullMonthYear(selectedYearMonth),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (canGoNext) MaterialTheme.colorScheme.surfaceContainerLow
                            else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f)
                        )
                        .clickable(enabled = canGoNext) {
                            onYearMonthSelected(Formatters.shiftYearMonth(selectedYearMonth, 1))
                        }
                        .testTag("${testTagPrefix}_next_month_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = stringResource(R.string.cd_next_date),
                        tint = if (canGoNext) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (selectedYearMonth != currentYm) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    FilterPillChip(
                        label = stringResource(R.string.range_preset_this_month),
                        selected = false,
                        onClick = { onYearMonthSelected(currentYm) },
                        testTag = "${testTagPrefix}_jump_current_month"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangePickerCard(
    startIsoDate: String,
    endIsoDate: String,
    onRangeChange: (startIso: String, endIso: String) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    val todayIso = Formatters.todayIsoDate()
    val dayCount = Formatters.daysBetweenInclusive(startIsoDate, endIsoDate)
    val last7Start = Formatters.shiftIsoDate(todayIso, -6)
    val last30Start = Formatters.shiftIsoDate(todayIso, -29)
    val thisMonthRange = Formatters.monthRangeIso(Formatters.currentMonthPrefix())
    val lastMonthRange = Formatters.monthRangeIso(Formatters.shiftYearMonth(Formatters.currentMonthPrefix(), -1))

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_date_range_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Select Date Range",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$dayCount ${if (dayCount == 1) "day" else "days"}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RangeDatePillButton(
                    caption = stringResource(R.string.range_from_label),
                    isoDate = startIsoDate,
                    onClick = { pickingStart = true },
                    testTag = "${testTagPrefix}_range_from_button",
                    modifier = Modifier.weight(1f)
                )

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )

                RangeDatePillButton(
                    caption = stringResource(R.string.range_to_label),
                    isoDate = endIsoDate,
                    onClick = { pickingEnd = true },
                    testTag = "${testTagPrefix}_range_to_button",
                    modifier = Modifier.weight(1f)
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "preset_7d") {
                    FilterPillChip(
                        label = stringResource(R.string.range_preset_7d),
                        selected = startIsoDate == last7Start && endIsoDate == todayIso,
                        onClick = { onRangeChange(last7Start, todayIso) },
                        testTag = "${testTagPrefix}_preset_7d"
                    )
                }
                item(key = "preset_30d") {
                    FilterPillChip(
                        label = stringResource(R.string.range_preset_30d),
                        selected = startIsoDate == last30Start && endIsoDate == todayIso,
                        onClick = { onRangeChange(last30Start, todayIso) },
                        testTag = "${testTagPrefix}_preset_30d"
                    )
                }
                item(key = "preset_this_month") {
                    val endCap = if (thisMonthRange.second > todayIso) todayIso else thisMonthRange.second
                    FilterPillChip(
                        label = stringResource(R.string.range_preset_this_month),
                        selected = startIsoDate == thisMonthRange.first && endIsoDate == endCap,
                        onClick = { onRangeChange(thisMonthRange.first, endCap) },
                        testTag = "${testTagPrefix}_preset_this_month"
                    )
                }
                item(key = "preset_last_month") {
                    FilterPillChip(
                        label = stringResource(R.string.range_preset_last_month),
                        selected = startIsoDate == lastMonthRange.first && endIsoDate == lastMonthRange.second,
                        onClick = { onRangeChange(lastMonthRange.first, lastMonthRange.second) },
                        testTag = "${testTagPrefix}_preset_last_month"
                    )
                }
            }
        }
    }

    if (pickingStart) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.isoDateToUtcMillis(startIsoDate)
        )
        DatePickerDialog(
            onDismissRequest = { pickingStart = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val picked = Formatters.utcMillisToIsoDate(millis)
                            val nextEnd = if (picked > endIsoDate) picked else endIsoDate
                            onRangeChange(picked, nextEnd)
                        }
                        pickingStart = false
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_confirm_from_date")
                ) {
                    Text(stringResource(R.string.date_picker_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingStart = false }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (pickingEnd) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = Formatters.isoDateToUtcMillis(endIsoDate)
        )
        DatePickerDialog(
            onDismissRequest = { pickingEnd = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val picked = Formatters.utcMillisToIsoDate(millis)
                            val nextStart = if (picked < startIsoDate) picked else startIsoDate
                            onRangeChange(nextStart, picked)
                        }
                        pickingEnd = false
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_confirm_to_date")
                ) {
                    Text(stringResource(R.string.date_picker_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingEnd = false }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun RangeDatePillButton(
    caption: String,
    isoDate: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = Formatters.formatFullDate(isoDate),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
