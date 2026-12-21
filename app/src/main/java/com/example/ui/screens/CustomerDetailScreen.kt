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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.CustomerNameNormalizer
import com.example.model.AppSettings
import com.example.model.NotebookSummary
import com.example.model.WritingDirection
import com.example.ui.components.EditCustomerDialog
import com.example.ui.components.RenameNotebookSimpleDialog
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.CustomerDetailUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailScreen(
    uiState: CustomerDetailUiState,
    settings: AppSettings,
    onSearchChange: (String) -> Unit,
    onOpenNotebook: (String) -> Unit,
    onOpenDailyJournal: (String) -> Unit,
    onCreateNote: (title: String, direction: WritingDirection, linkToTodayDaily: Boolean) -> Unit,
    onUpdateCustomerInfo: (name: String, phone: String?, onResult: (Boolean) -> Unit) -> Unit,
    onDeleteCustomerKeepNotebooks: () -> Unit,
    onRenameNotebook: (String, String) -> Unit,
    onUnlinkNotebook: (String) -> Unit,
    onDeleteNotebook: (String) -> Unit,
    onOpenSearchForCustomer: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val customer = uiState.customer

    var showCreateNoteDialog by remember { mutableStateOf(false) }
    var showEditCustomerDialog by remember { mutableStateOf(false) }
    var editDuplicateError by remember { mutableStateOf(false) }
    var showDeleteCustomerDialog by remember { mutableStateOf(false) }
    var headerMenuExpanded by remember { mutableStateOf(false) }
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
                        IconButton(onClick = onBack, modifier = Modifier.testTag("customer_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.cdBack
                            )
                        }
                    },
                    title = {
                        Text(
                            text = customer?.displayName ?: "",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        IconButton(onClick = onOpenSearchForCustomer) {
                            Icon(Icons.Rounded.Search, contentDescription = strings.cdSearch, modifier = Modifier.size(20.dp))
                        }
                        Box {
                            IconButton(onClick = { headerMenuExpanded = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = strings.cdMoreOptions)
                            }
                            DropdownMenu(
                                expanded = headerMenuExpanded,
                                onDismissRequest = { headerMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.editCustomerTitle) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        headerMenuExpanded = false
                                        editDuplicateError = false
                                        showEditCustomerDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.deleteCustomerTitle, color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        headerMenuExpanded = false
                                        showDeleteCustomerDialog = true
                                    }
                                )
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
                if (customer != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    // Compact permanent customer summary header
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = customer.displayName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!customer.phone.isNullOrBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Phone,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = customer.phone,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "${strings.notebookCountLabel(customer.notebookCount)} · ${strings.lastActivityPrefix} ${CustomerNameNormalizer.formatDisplayDate(CustomerNameNormalizer.dateKeyFromMillis(customer.lastActivityAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Inline search inside this customer's notebooks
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
                                .padding(start = 10.dp, end = 4.dp)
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
                                if (uiState.searchQuery.isEmpty()) {
                                    Text(
                                        text = strings.searchCustomerNotebooksHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = uiState.searchQuery,
                                    onValueChange = onSearchChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("customer_notebooks_search_input")
                                )
                            }
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = strings.cdClearSearch, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (uiState.isLoaded && uiState.notebooks.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = strings.noCustomerNotebooksYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { showCreateNoteDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addNewNoteAction)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 4.dp, bottom = 84.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(uiState.notebooks, key = { it.id }) { nb ->
                            CustomerNotebookRow(
                                notebook = nb,
                                onClick = { onOpenNotebook(nb.id) },
                                onOpenDaily = { nb.dailyNotebookId?.let(onOpenDailyJournal) },
                                onRename = { renameTarget = nb },
                                onUnlink = { unlinkTarget = nb },
                                onDelete = { deleteTarget = nb }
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
                onClick = { showCreateNoteDialog = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .align(BiasAbsoluteAlignment(1f, 1f))
                    .padding(end = 16.dp, bottom = 16.dp)
                    .size(50.dp)
                    .testTag("customer_add_note_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = strings.addNewNoteAction, modifier = Modifier.size(22.dp))
            }
        }
    }

    if (showCreateNoteDialog && customer != null) {
        val todayDisplay = CustomerNameNormalizer.formatDisplayDate(CustomerNameNormalizer.todayDateKey())
        var title by remember { mutableStateOf("") }
        var linkToToday by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showCreateNoteDialog = false },
            title = { Text(strings.addNewNoteAction) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(strings.noteTitleOptionalLabel) },
                        placeholder = { Text("${customer.displayName} - $todayDisplay") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${strings.linkToTodayJournalToggle} ($todayDisplay)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = linkToToday,
                            onCheckedChange = { linkToToday = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateNoteDialog = false
                        val finalTitle = title.trim().ifEmpty { "${customer.displayName} - $todayDisplay" }
                        onCreateNote(finalTitle, settings.defaultDirection, linkToToday)
                    }
                ) {
                    Text(strings.create)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateNoteDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showEditCustomerDialog && customer != null) {
        EditCustomerDialog(
            initialName = customer.displayName,
            initialPhone = customer.phone,
            duplicateError = editDuplicateError,
            onDismiss = { showEditCustomerDialog = false },
            onConfirm = { newName, newPhone ->
                onUpdateCustomerInfo(newName, newPhone) { ok ->
                    if (ok) {
                        showEditCustomerDialog = false
                    } else {
                        editDuplicateError = true
                    }
                }
            }
        )
    }

    if (showDeleteCustomerDialog && customer != null) {
        AlertDialog(
            onDismissRequest = { showDeleteCustomerDialog = false },
            title = { Text(strings.deleteCustomerTitle) },
            text = { Text(strings.deleteCustomerBody(customer.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteCustomerDialog = false
                        onDeleteCustomerKeepNotebooks()
                    }
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCustomerDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    renameTarget?.let { target ->
        RenameNotebookSimpleDialog(
            initialTitle = target.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                renameTarget = null
                onRenameNotebook(target.id, newTitle)
            }
        )
    }

    unlinkTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { unlinkTarget = null },
            title = { Text(strings.unlinkCustomerConfirmTitle) },
            text = { Text(strings.unlinkCustomerConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        unlinkTarget = null
                        onUnlinkNotebook(target.id)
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

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(strings.deleteNotebookConfirmTitle) },
            text = { Text(strings.deleteNotebookConfirmBody(target.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        onDeleteNotebook(target.id)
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
private fun CustomerNotebookRow(
    notebook: NotebookSummary,
    onClick: () -> Unit,
    onOpenDaily: () -> Unit,
    onRename: () -> Unit,
    onUnlink: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    var menuExpanded by remember { mutableStateOf(false) }
    val updatedDate = remember(notebook.updatedAt) {
        CustomerNameNormalizer.formatDisplayDate(CustomerNameNormalizer.dateKeyFromMillis(notebook.updatedAt))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp)
            .testTag("customer_notebook_row_${notebook.id}")
    ) {
        Icon(
            imageVector = Icons.Rounded.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = notebook.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${strings.wordsCountLabel(notebook.wordCount)} · $updatedDate",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (notebook.dailyDateKey != null && notebook.dailyNotebookId != null) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.clickable(onClick = onOpenDaily)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = CustomerNameNormalizer.formatDisplayDate(notebook.dailyDateKey),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = strings.cdMoreOptions, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(
                    text = { Text(strings.rename) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text(strings.unlinkCustomerAction) },
                    leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onUnlink()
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
