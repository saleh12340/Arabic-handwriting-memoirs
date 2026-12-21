package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.CustomerNameNormalizer
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.SearchFilterType
import com.example.model.UnifiedSearchResult
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.SmartSearchUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartSearchScreen(
    uiState: SmartSearchUiState,
    settings: AppSettings,
    onQueryChange: (String) -> Unit,
    onSelectFilterType: (SearchFilterType) -> Unit,
    onSelectCustomer: (String?) -> Unit,
    onSelectDate: (String?) -> Unit,
    onSelectMonth: (String?) -> Unit,
    onSelectYear: (String?) -> Unit,
    onOpenNotebook: (String) -> Unit,
    onOpenCustomer: (String) -> Unit,
    onOpenDaily: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = settings.appLanguage == AppLanguage.ARABIC

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.cdBack)
                        }
                    },
                    title = {
                        Text(
                            text = strings.unifiedSearchTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                )
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 820.dp)
                .padding(horizontal = 12.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Search box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (uiState.query.isEmpty()) {
                            Text(
                                text = strings.unifiedSearchHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = uiState.query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unified_search_input")
                        )
                    }
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.cdClearSearch, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }

            // Honest scope disclaimer banner
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .testTag("unified_search_honesty_banner")
            ) {
                Text(
                    text = strings.unifiedSearchHonestyNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Primary filter chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                SearchFilterChip(
                    label = strings.filterAll,
                    selected = uiState.filterType == SearchFilterType.ALL,
                    onClick = { onSelectFilterType(SearchFilterType.ALL) }
                )
                SearchFilterChip(
                    label = strings.filterRecent,
                    selected = uiState.filterType == SearchFilterType.RECENT,
                    onClick = { onSelectFilterType(SearchFilterType.RECENT) }
                )
                SearchFilterChip(
                    label = strings.filterCustomer,
                    selected = uiState.filterType == SearchFilterType.CUSTOMER,
                    onClick = { onSelectFilterType(SearchFilterType.CUSTOMER) }
                )
                SearchFilterChip(
                    label = strings.filterDate,
                    selected = uiState.filterType == SearchFilterType.DATE,
                    onClick = { onSelectFilterType(SearchFilterType.DATE) }
                )
                SearchFilterChip(
                    label = strings.filterMonth,
                    selected = uiState.filterType == SearchFilterType.MONTH,
                    onClick = { onSelectFilterType(SearchFilterType.MONTH) }
                )
                SearchFilterChip(
                    label = strings.filterYear,
                    selected = uiState.filterType == SearchFilterType.YEAR,
                    onClick = { onSelectFilterType(SearchFilterType.YEAR) }
                )
            }

            // Secondary selector row when filtering by Customer / Date / Month / Year
            when (uiState.filterType) {
                SearchFilterType.CUSTOMER -> if (uiState.customers.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        uiState.customers.forEach { customer ->
                            FilterChip(
                                selected = uiState.selectedCustomerId == customer.id,
                                onClick = {
                                    onSelectCustomer(
                                        if (uiState.selectedCustomerId == customer.id) null else customer.id
                                    )
                                },
                                label = { Text(customer.displayName) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                SearchFilterType.DATE -> if (uiState.availableDates.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        uiState.availableDates.forEach { dateKey ->
                            FilterChip(
                                selected = uiState.selectedDateKey == dateKey,
                                onClick = {
                                    onSelectDate(if (uiState.selectedDateKey == dateKey) null else dateKey)
                                },
                                label = { Text(CustomerNameNormalizer.formatDisplayDate(dateKey)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                SearchFilterType.MONTH -> if (uiState.availableMonths.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        uiState.availableMonths.forEach { ym ->
                            FilterChip(
                                selected = uiState.selectedMonthKey == ym,
                                onClick = {
                                    onSelectMonth(if (uiState.selectedMonthKey == ym) null else ym)
                                },
                                label = { Text(CustomerNameNormalizer.formatMonthYear(ym, isArabic)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                SearchFilterType.YEAR -> if (uiState.availableYears.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        uiState.availableYears.forEach { year ->
                            FilterChip(
                                selected = uiState.selectedYear == year,
                                onClick = {
                                    onSelectYear(if (uiState.selectedYear == year) null else year)
                                },
                                label = { Text(year) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                else -> Unit
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (uiState.isLoaded && uiState.results.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Text(
                        text = strings.emptySearchTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(top = 2.dp, bottom = 24.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(uiState.results, key = { it.notebookId }) { result ->
                        UnifiedSearchResultRow(
                            result = result,
                            onClick = { onOpenNotebook(result.notebookId) },
                            onOpenCustomer = { result.customerId?.let(onOpenCustomer) },
                            onOpenDaily = { result.dailyNotebookId?.let(onOpenDaily) }
                        )
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.heightIn(min = 48.dp)
    )
}

@Composable
private fun UnifiedSearchResultRow(
    result: UnifiedSearchResult,
    onClick: () -> Unit,
    onOpenCustomer: () -> Unit,
    onOpenDaily: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("search_result_${result.notebookId}")
    ) {
        Text(
            text = result.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!result.customerName.isNullOrBlank() && result.customerId != null) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    modifier = Modifier.clickable(onClick = onOpenCustomer)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = result.customerName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(5.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = if (result.dailyNotebookId != null) Modifier.clickable(onClick = onOpenDaily) else Modifier
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = CustomerNameNormalizer.formatDisplayDate(result.displayDateKey),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = strings.wordsCountLabel(result.wordCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!result.snippet.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = result.snippet,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
