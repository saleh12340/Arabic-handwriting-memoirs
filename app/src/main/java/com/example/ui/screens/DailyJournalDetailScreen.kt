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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.CustomerNameNormalizer
import com.example.model.AppSettings
import com.example.model.NotebookSummary
import com.example.model.WritingDirection
import com.example.ui.components.PickCustomerDialog
import com.example.ui.components.QuickAddDailyNoteDialog
import com.example.ui.components.RenameNotebookSimpleDialog
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.DailyJournalDetailUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyJournalDetailScreen(
    uiState: DailyJournalDetailUiState,
    settings: AppSettings,
    onOpenNotebook: (String) -> Unit,
    onOpenCustomer: (String) -> Unit,
    onOpenPrevDay: () -> Unit,
    onOpenNextDay: () -> Unit,
    onCreateEntry: (title: String, direction: WritingDirection, existingCustomerId: String?, newCustomerName: String?) -> Unit,
    onLinkEntryToCustomer: (notebookId: String, customerId: String?) -> Unit,
    onRenameEntry: (String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val daily = uiState.daily
    val dateKey = daily?.dateKey ?: CustomerNameNormalizer.todayDateKey()
    val formattedDate = CustomerNameNormalizer.formatDisplayDate(dateKey)

    var showAddDialog by remember { mutableStateOf(false) }
    var linkTarget by remember { mutableStateOf<NotebookSummary?>(null) }
    var renameTarget by remember { mutableStateOf<NotebookSummary?>(null) }
    var unlinkTarget by remember { mutableStateOf<NotebookSummary?>(null) }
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
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("daily_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.cdBack)
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onOpenPrevDay) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = strings.prevDayCd)
                            }
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                            IconButton(onClick = onOpenNextDay) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = strings.nextDayCd)
                            }
                        }
                    }
                )
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp)
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // Compact daily summary counters
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 8.dp)
                    ) {
                        DailyCounterPill(label = strings.filterAll, count = daily?.noteCount ?: uiState.entries.size)
                        DailyCounterPill(
                            label = strings.customerNoteLabel,
                            count = daily?.customerNoteCount ?: uiState.entries.count { it.customerId != null }
                        )
                        DailyCounterPill(
                            label = strings.generalNoteLabel,
                            count = daily?.generalNoteCount ?: uiState.entries.count { it.customerId == null }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (uiState.isLoaded && uiState.entries.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = strings.noDailyEntriesYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { showAddDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addNoteHere)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 2.dp, bottom = 84.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(uiState.entries, key = { it.id }) { entry ->
                            DailyEntryRow(
                                entry = entry,
                                onClick = { onOpenNotebook(entry.id) },
                                onOpenCustomer = { entry.customerId?.let(onOpenCustomer) },
                                onLinkCustomer = { linkTarget = entry },
                                onUnlinkCustomer = { unlinkTarget = entry },
                                onRename = { renameTarget = entry },
                                onDelete = { deleteTarget = entry }
                            )
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { showAddDialog = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .align(BiasAbsoluteAlignment(1f, 1f))
                    .padding(end = 16.dp, bottom = 16.dp)
                    .size(50.dp)
                    .testTag("daily_add_entry_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = strings.addNoteHere, modifier = Modifier.size(22.dp))
            }
        }
    }

    if (showAddDialog) {
        QuickAddDailyNoteDialog(
            initialDateKey = dateKey,
            existingCustomers = uiState.customers,
            defaultDirection = settings.defaultDirection,
            allowDateChange = false,
            onDismiss = { showAddDialog = false },
            onCreateNote = { _, existingCustomerId, newCustomerName, title, direction ->
                showAddDialog = false
                onCreateEntry(title, direction, existingCustomerId, newCustomerName)
            }
        )
    }

    linkTarget?.let { entry ->
        PickCustomerDialog(
            customers = uiState.customers,
            currentCustomerId = entry.customerId,
            onDismiss = { linkTarget = null },
            onSelectCustomer = { customerId, _ ->
                linkTarget = null
                onLinkEntryToCustomer(entry.id, customerId)
            }
        )
    }

    renameTarget?.let { entry ->
        RenameNotebookSimpleDialog(
            initialTitle = entry.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                renameTarget = null
                onRenameEntry(entry.id, newTitle)
            }
        )
    }

    unlinkTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { unlinkTarget = null },
            title = { Text(strings.unlinkCustomerConfirmTitle) },
            text = { Text(strings.unlinkCustomerConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        unlinkTarget = null
                        onLinkEntryToCustomer(entry.id, null)
                    }
                ) {
                    Text(strings.unlinkCustomerAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { unlinkTarget = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(strings.deleteNotebookConfirmTitle) },
            text = { Text(strings.deleteNotebookConfirmBody(entry.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDeleteEntry(entry.id)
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
private fun DailyCounterPill(label: String, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$count",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DailyEntryRow(
    entry: NotebookSummary,
    onClick: () -> Unit,
    onOpenCustomer: () -> Unit,
    onLinkCustomer: () -> Unit,
    onUnlinkCustomer: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    var menuExpanded by remember { mutableStateOf(false) }
    val timeText = remember(entry.createdAt) {
        CustomerNameNormalizer.formatTimeShort(entry.createdAt)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp)
            .testTag("daily_entry_row_${entry.id}")
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (entry.customerId != null && !entry.customerName.isNullOrBlank()) {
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
                                text = entry.customerName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = strings.generalNoteLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                Text(
                    text = strings.wordsCountLabel(entry.wordCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = strings.cdMoreOptions, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(strings.linkToCustomerAction) },
                    leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onLinkCustomer()
                    }
                )
                if (entry.customerId != null) {
                    DropdownMenuItem(
                        text = { Text(strings.unlinkCustomerAction) },
                        leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            menuExpanded = false
                            onUnlinkCustomer()
                        }
                    )
                }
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
