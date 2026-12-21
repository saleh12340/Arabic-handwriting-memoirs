package com.example.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.CustomerNameNormalizer
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.CustomerSortOption
import com.example.model.CustomerWithStats
import com.example.model.DailyNotebookWithStats
import com.example.model.HomeTab
import com.example.model.NotebookSummary
import com.example.model.WritingDirection
import com.example.ui.components.PickCustomerDialog
import com.example.ui.components.QuickAddCustomerDialog
import com.example.ui.components.QuickAddDailyNoteDialog
import com.example.ui.components.RenameNotebookSimpleDialog
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.LedgerHomeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: LedgerHomeUiState,
    settings: AppSettings,
    onSelectTab: (HomeTab) -> Unit,
    onToggleCustomerSort: () -> Unit,
    onSelectYearFilter: (String?) -> Unit,
    onSelectMonthFilter: (String?) -> Unit,
    onClearDailyFilters: () -> Unit,
    onOpenCustomer: (String) -> Unit,
    onOpenDailyJournal: (String) -> Unit,
    onOpenTodayJournal: () -> Unit,
    onOpenNotebook: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onCreateCustomer: (name: String, phone: String?, onCreated: (String) -> Unit) -> Unit,
    onCreateNoteForCustomer: (customerId: String, title: String, direction: WritingDirection, onCreated: (String) -> Unit) -> Unit,
    onCreateQuickDailyNote: (dateKey: String, existingCustomerId: String?, newCustomerName: String?, title: String, direction: WritingDirection, onCreated: (String) -> Unit) -> Unit,
    onLinkLegacyNotebook: (notebookId: String, customerId: String?) -> Unit,
    onRenameNotebook: (notebookId: String, newTitle: String) -> Unit,
    onDeleteNotebook: (notebookId: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = settings.appLanguage == AppLanguage.ARABIC

    // Preserve scroll positions smoothly across tab switches
    val customersListState = rememberLazyListState()
    val dailyListState = rememberLazyListState()

    var showCustomerQuickAdd by remember { mutableStateOf(false) }
    var showDailyQuickAdd by remember { mutableStateOf(false) }
    var legacyExpanded by rememberSaveable { mutableStateOf(true) }
    var linkTarget by remember { mutableStateOf<NotebookSummary?>(null) }
    var renameTarget by remember { mutableStateOf<NotebookSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<NotebookSummary?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Text(
                            text = strings.ledgerHubTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("open_smart_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = strings.cdSearch,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = strings.cdSettings,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )

                // Clean two-tab system: العملاء | اليوميات
                SecondaryTabRow(
                    selectedTabIndex = if (uiState.activeTab == HomeTab.CUSTOMERS) 0 else 1,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = uiState.activeTab == HomeTab.CUSTOMERS,
                        onClick = { onSelectTab(HomeTab.CUSTOMERS) },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.People,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = strings.tabCustomers,
                                    fontWeight = if (uiState.activeTab == HomeTab.CUSTOMERS) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    }
                                )
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tab_customers")
                    )
                    Tab(
                        selected = uiState.activeTab == HomeTab.DAILY,
                        onClick = { onSelectTab(HomeTab.DAILY) },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = strings.tabDaily,
                                    fontWeight = if (uiState.activeTab == HomeTab.DAILY) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    }
                                )
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tab_daily")
                    )
                }
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            ) {
                Crossfade(
                    targetState = uiState.activeTab,
                    label = "home_tab_crossfade",
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp)
                ) { tab ->
                    when (tab) {
                        HomeTab.CUSTOMERS -> {
                            CustomersTabContent(
                                customers = uiState.customers,
                                legacyNotebooks = uiState.legacyNotebooks,
                                sortOption = uiState.customerSort,
                                legacyExpanded = legacyExpanded,
                                isLoaded = uiState.isLoaded,
                                listState = customersListState,
                                onToggleSort = onToggleCustomerSort,
                                onToggleLegacyExpanded = { legacyExpanded = !legacyExpanded },
                                onOpenCustomer = onOpenCustomer,
                                onOpenNotebook = onOpenNotebook,
                                onLinkLegacy = { linkTarget = it },
                                onRenameLegacy = { renameTarget = it },
                                onDeleteLegacy = { deleteTarget = it },
                                onQuickAddClick = { showCustomerQuickAdd = true }
                            )
                        }

                        HomeTab.DAILY -> {
                            DailyJournalsTabContent(
                                todayDateKey = uiState.todayDateKey,
                                dailyJournals = uiState.dailyJournals,
                                availableYears = uiState.availableYears,
                                availableMonths = uiState.availableMonths,
                                selectedYear = uiState.selectedYearFilter,
                                selectedMonth = uiState.selectedMonthFilter,
                                isArabic = isArabic,
                                isLoaded = uiState.isLoaded,
                                listState = dailyListState,
                                onOpenToday = onOpenTodayJournal,
                                onOpenDaily = onOpenDailyJournal,
                                onSelectYear = onSelectYearFilter,
                                onSelectMonth = onSelectMonthFilter,
                                onClearFilters = onClearDailyFilters,
                                onQuickAddClick = { showDailyQuickAdd = true }
                            )
                        }
                    }
                }
            }

            // Compact, fixed bottom-right FAB that stays clear of navigation & rows in both RTL and LTR
            FloatingActionButton(
                onClick = {
                    if (uiState.activeTab == HomeTab.CUSTOMERS) {
                        showCustomerQuickAdd = true
                    } else {
                        showDailyQuickAdd = true
                    }
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 3.dp,
                    pressedElevation = 6.dp
                ),
                modifier = Modifier
                    .align(BiasAbsoluteAlignment(1f, 1f))
                    .padding(end = 16.dp, bottom = 16.dp)
                    .size(50.dp)
                    .testTag("quick_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = if (uiState.activeTab == HomeTab.CUSTOMERS) {
                        strings.quickAddCustomerTitle
                    } else {
                        strings.quickAddDailyTitle
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }

    if (showCustomerQuickAdd) {
        QuickAddCustomerDialog(
            existingCustomers = uiState.customers,
            isBusy = uiState.isBusy,
            onDismiss = { showCustomerQuickAdd = false },
            onOpenExistingCustomer = { customerId ->
                showCustomerQuickAdd = false
                onOpenCustomer(customerId)
            },
            onAddNoteForExistingCustomer = { customerId ->
                showCustomerQuickAdd = false
                val displayDate = CustomerNameNormalizer.formatDisplayDate(uiState.todayDateKey)
                val customerName = uiState.customers.firstOrNull { it.id == customerId }?.displayName
                val title = if (customerName != null) "$customerName - $displayDate" else displayDate
                onCreateNoteForCustomer(customerId, title, settings.defaultDirection) { noteId ->
                    onOpenNotebook(noteId)
                }
            },
            onCreateNewCustomer = { name, phone ->
                onCreateCustomer(name, phone) { customerId ->
                    showCustomerQuickAdd = false
                    onOpenCustomer(customerId)
                }
            }
        )
    }

    if (showDailyQuickAdd) {
        QuickAddDailyNoteDialog(
            initialDateKey = uiState.todayDateKey,
            existingCustomers = uiState.customers,
            defaultDirection = settings.defaultDirection,
            onDismiss = { showDailyQuickAdd = false },
            onCreateNote = { dateKey, existingCustomerId, newCustomerName, title, direction ->
                showDailyQuickAdd = false
                onCreateQuickDailyNote(dateKey, existingCustomerId, newCustomerName, title, direction) { noteId ->
                    onOpenNotebook(noteId)
                }
            }
        )
    }

    linkTarget?.let { notebook ->
        PickCustomerDialog(
            customers = uiState.customers,
            currentCustomerId = notebook.customerId,
            onDismiss = { linkTarget = null },
            onSelectCustomer = { customerId, _ ->
                linkTarget = null
                onLinkLegacyNotebook(notebook.id, customerId)
            }
        )
    }

    renameTarget?.let { notebook ->
        RenameNotebookSimpleDialog(
            initialTitle = notebook.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                renameTarget = null
                onRenameNotebook(notebook.id, newTitle)
            }
        )
    }

    deleteTarget?.let { notebook ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(strings.deleteNotebookConfirmTitle) },
            text = { Text(strings.deleteNotebookConfirmBody(notebook.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDeleteNotebook(notebook.id)
                    }
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun CustomersTabContent(
    customers: List<CustomerWithStats>,
    legacyNotebooks: List<NotebookSummary>,
    sortOption: CustomerSortOption,
    legacyExpanded: Boolean,
    isLoaded: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onToggleSort: () -> Unit,
    onToggleLegacyExpanded: () -> Unit,
    onOpenCustomer: (String) -> Unit,
    onOpenNotebook: (String) -> Unit,
    onLinkLegacy: (NotebookSummary) -> Unit,
    onRenameLegacy: (NotebookSummary) -> Unit,
    onDeleteLegacy: (NotebookSummary) -> Unit,
    onQuickAddClick: () -> Unit
) {
    val strings = LocalAppStrings.current

    if (isLoaded && customers.isEmpty() && legacyNotebooks.isEmpty()) {
        CompactEmptyState(
            title = strings.emptyCustomersTitle,
            subtitle = strings.emptyCustomersSubtitle,
            actionLabel = strings.createNewCustomerAction,
            onActionClick = onQuickAddClick
        )
        return
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (customers.isNotEmpty()) {
            item(key = "customers_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Text(
                        text = strings.customerCountLabel(customers.size),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onToggleSort,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sort_customers_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (sortOption == CustomerSortOption.LAST_ACTIVITY) {
                                strings.sortByLastActivity
                            } else {
                                strings.sortByName
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }

            items(customers, key = { "cust_${it.id}" }) { customer ->
                CompactCustomerRow(
                    customer = customer,
                    onClick = { onOpenCustomer(customer.id) }
                )
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                )
            }
        } else if (isLoaded) {
            item(key = "no_customers_hint") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = strings.emptyCustomersTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.emptyCustomersSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onQuickAddClick,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.createNewCustomerAction)
                        }
                    }
                }
            }
        }

        // Preserved legacy uncategorized notebooks section
        if (legacyNotebooks.isNotEmpty()) {
            item(key = "legacy_section_header") {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleLegacyExpanded)
                        .testTag("legacy_section_header")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "${strings.legacySectionTitle} (${legacyNotebooks.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = strings.legacySectionSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = if (legacyExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (legacyExpanded) {
                items(legacyNotebooks, key = { "legacy_${it.id}" }) { notebook ->
                    LegacyNotebookRow(
                        notebook = notebook,
                        onClick = { onOpenNotebook(notebook.id) },
                        onLink = { onLinkLegacy(notebook) },
                        onRename = { onRenameLegacy(notebook) },
                        onDelete = { onDeleteLegacy(notebook) }
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactCustomerRow(
    customer: CustomerWithStats,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val lastDate = remember(customer.lastActivityAt) {
        CustomerNameNormalizer.formatDisplayDate(
            CustomerNameNormalizer.dateKeyFromMillis(customer.lastActivityAt)
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("customer_row_${customer.id}")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f))
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = customer.displayName,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val subtitle = buildString {
                if (!customer.phone.isNullOrBlank()) {
                    append(customer.phone)
                    append("  ·  ")
                }
                append(strings.lastActivityPrefix)
                append(' ')
                append(lastDate)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        if (customer.notebookCount > 1) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
            ) {
                Text(
                    text = strings.notebookCountLabel(customer.notebookCount),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun LegacyNotebookRow(
    notebook: NotebookSummary,
    onClick: () -> Unit,
    onLink: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    var menuExpanded by remember { mutableStateOf(false) }
    val dateText = remember(notebook.updatedAt) {
        CustomerNameNormalizer.formatDisplayDate(CustomerNameNormalizer.dateKeyFromMillis(notebook.updatedAt))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp)
            .testTag("legacy_notebook_row_${notebook.id}")
    ) {
        Icon(
            imageVector = Icons.Rounded.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = notebook.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${strings.wordsCountLabel(notebook.wordCount)} · $dateText",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = strings.cdMoreOptions,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(strings.linkToCustomerAction) },
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onLink()
                    }
                )
                DropdownMenuItem(
                    text = { Text(strings.rename) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun DailyJournalsTabContent(
    todayDateKey: String,
    dailyJournals: List<DailyNotebookWithStats>,
    availableYears: List<String>,
    availableMonths: List<String>,
    selectedYear: String?,
    selectedMonth: String?,
    isArabic: Boolean,
    isLoaded: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onOpenToday: () -> Unit,
    onOpenDaily: (String) -> Unit,
    onSelectYear: (String?) -> Unit,
    onSelectMonth: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onQuickAddClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val todayStats = remember(dailyJournals, todayDateKey) {
        dailyJournals.firstOrNull { it.dateKey == todayDateKey }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 84.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Highlighted single Today Journal row
        item(key = "today_journal_card") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenToday)
                    .testTag("today_journal_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Today,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = strings.todayJournalTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = CustomerNameNormalizer.formatDisplayDate(todayDateKey),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = strings.noteCountLabel(todayStats?.noteCount ?: 0),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Year & month filter strips
        if (availableYears.isNotEmpty() || availableMonths.isNotEmpty()) {
            item(key = "daily_filters_row") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    if (selectedYear != null || selectedMonth != null) {
                        FilterChip(
                            selected = false,
                            onClick = onClearFilters,
                            label = { Text(strings.filterAll) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    availableYears.forEach { year ->
                        FilterChip(
                            selected = selectedYear == year,
                            onClick = { onSelectYear(year) },
                            label = { Text(year) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    availableMonths.forEach { ym ->
                        FilterChip(
                            selected = selectedMonth == ym,
                            onClick = { onSelectMonth(ym) },
                            label = { Text(CustomerNameNormalizer.formatMonthYear(ym, isArabic)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        if (isLoaded && dailyJournals.isEmpty()) {
            item(key = "empty_daily_hint") {
                CompactEmptyState(
                    title = strings.emptyDailyTitle,
                    subtitle = strings.emptyDailySubtitle,
                    actionLabel = strings.quickAddDailyTitle,
                    onActionClick = onQuickAddClick
                )
            }
        } else {
            items(dailyJournals, key = { "daily_${it.id}" }) { daily ->
                CompactDailyJournalRow(
                    daily = daily,
                    isToday = daily.dateKey == todayDateKey,
                    onClick = { onOpenDaily(daily.id) }
                )
                HorizontalDivider(
                    thickness = 0.6.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                )
            }
        }
    }
}

@Composable
private fun CompactDailyJournalRow(
    daily: DailyNotebookWithStats,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("daily_row_${daily.dateKey}")
    ) {
        Icon(
            imageVector = Icons.Rounded.CalendarToday,
            contentDescription = null,
            tint = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = CustomerNameNormalizer.formatDisplayDate(daily.dateKey),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                if (isToday) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = strings.todayJournalTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${strings.customerNoteLabel}: ${daily.customerNoteCount}  ·  ${strings.generalNoteLabel}: ${daily.generalNoteCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
        ) {
            Text(
                text = strings.noteCountLabel(daily.noteCount),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun CompactEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String,
    onActionClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_notebooks_1797696643722),
            contentDescription = strings.cdEmptyIllustration,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .widthIn(max = 180.dp)
                .height(120.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onActionClick,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(actionLabel)
        }
    }
}
