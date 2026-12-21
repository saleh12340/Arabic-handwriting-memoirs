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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.CustomerNameNormalizer
import com.example.model.AppLanguage
import com.example.model.CustomerWithStats
import com.example.model.WritingDirection
import com.example.ui.theme.LocalAppStrings
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun formatCompactDateTime(millis: Long, language: AppLanguage): String {
    val locale = if (language == AppLanguage.ARABIC) Locale.forLanguageTag("ar") else Locale.getDefault()
    return remember(millis, language) {
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(millis))
    }
}

/**
 * Smart Quick-Add Customer dialog with instant exact-match duplicate blocking and
 * non-automatic similar-name suggestions.
 */
@Composable
fun QuickAddCustomerDialog(
    existingCustomers: List<CustomerWithStats>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onOpenExistingCustomer: (String) -> Unit,
    onAddNoteForExistingCustomer: (String) -> Unit,
    onCreateNewCustomer: (name: String, phone: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    var nameInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }

    val exactMatch = remember(nameInput, existingCustomers) {
        CustomerNameNormalizer.findExactCustomer(nameInput, existingCustomers)
    }
    val similarMatches = remember(nameInput, existingCustomers) {
        CustomerNameNormalizer.findSimilarCustomers(nameInput, existingCustomers, limit = 4)
    }
    val canCreate = nameInput.trim().isNotEmpty() && exactMatch == null && !isBusy

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.quickAddCustomerTitle, style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(strings.customerNameLabel) },
                    placeholder = { Text(strings.customerNamePlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_customer_name_input")
                )

                if (exactMatch == null) {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text(strings.customerPhoneLabel) },
                        placeholder = { Text(strings.customerPhonePlaceholder) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_add_customer_phone_input")
                    )
                }

                // Exact duplicate detection prompt
                if (exactMatch != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("duplicate_customer_alert")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.duplicateCustomerTitle,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Text(
                                text = exactMatch.displayName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${strings.notebookCountLabel(exactMatch.notebookCount)} · ${strings.lastActivityPrefix} ${CustomerNameNormalizer.formatDisplayDate(CustomerNameNormalizer.dateKeyFromMillis(exactMatch.lastActivityAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { onOpenExistingCustomer(exactMatch.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("duplicate_open_customer_button")
                                ) {
                                    Text(
                                        text = strings.openCustomerLedger,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onAddNoteForExistingCustomer(exactMatch.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("duplicate_add_note_button")
                                ) {
                                    Text(
                                        text = strings.addNewNoteAction,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Similar customer suggestions (never auto-merged)
                if (similarMatches.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = strings.similarCustomersHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        similarMatches.forEach { candidate ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenExistingCustomer(candidate.id) }
                                    .testTag("similar_customer_suggestion_${candidate.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = candidate.displayName,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = strings.notebookCountLabel(candidate.notebookCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (exactMatch == null) {
                Button(
                    enabled = canCreate,
                    onClick = { onCreateNewCustomer(nameInput, phoneInput.takeIf { it.isNotBlank() }) },
                    modifier = Modifier.testTag("confirm_create_customer_button")
                ) {
                    Text(strings.createNewCustomerAction)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

/**
 * Quick-Add Daily Journal note dialog. Lets the user record either a general daily note or
 * a single-source-of-truth note linked to an existing (or newly created) customer.
 */
@Composable
fun QuickAddDailyNoteDialog(
    initialDateKey: String,
    existingCustomers: List<CustomerWithStats>,
    defaultDirection: WritingDirection,
    allowDateChange: Boolean = true,
    onDismiss: () -> Unit,
    onCreateNote: (dateKey: String, existingCustomerId: String?, newCustomerName: String?, title: String, direction: WritingDirection) -> Unit
) {
    val strings = LocalAppStrings.current
    var dateKey by remember(initialDateKey) { mutableStateOf(initialDateKey) }
    var isGeneralNote by remember { mutableStateOf(false) }
    var customerQuery by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf<CustomerWithStats?>(null) }
    var noteTitle by remember { mutableStateOf("") }

    val exactMatch = remember(customerQuery, existingCustomers) {
        if (customerQuery.isBlank()) null else CustomerNameNormalizer.findExactCustomer(customerQuery, existingCustomers)
    }
    val suggestions = remember(customerQuery, existingCustomers) {
        if (customerQuery.isBlank()) {
            existingCustomers.take(4)
        } else {
            val similar = CustomerNameNormalizer.findSimilarCustomers(customerQuery, existingCustomers, limit = 4)
            val exact = CustomerNameNormalizer.findExactCustomer(customerQuery, existingCustomers)
            if (exact != null) listOf(exact) + similar else similar
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(strings.quickAddDailyTitle, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Date badge with optional day shifting
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        if (allowDateChange) {
                            IconButton(onClick = { dateKey = CustomerNameNormalizer.shiftDateKey(dateKey, -1) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = strings.prevDayCd
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = CustomerNameNormalizer.formatDisplayDate(dateKey),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        if (allowDateChange) {
                            IconButton(onClick = { dateKey = CustomerNameNormalizer.shiftDateKey(dateKey, 1) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = strings.nextDayCd
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }

                // General note toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.generalDailyNoteToggle,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = isGeneralNote,
                        onCheckedChange = {
                            isGeneralNote = it
                            if (it) {
                                selectedCustomer = null
                            }
                        },
                        modifier = Modifier.testTag("general_daily_note_switch")
                    )
                }

                if (!isGeneralNote) {
                    OutlinedTextField(
                        value = selectedCustomer?.displayName ?: customerQuery,
                        onValueChange = {
                            selectedCustomer = null
                            customerQuery = it
                        },
                        label = { Text(strings.customerNameLabel) },
                        placeholder = { Text(strings.customerNamePlaceholder) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_add_daily_customer_input")
                    )

                    if (selectedCustomer == null && suggestions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            suggestions.take(3).forEach { candidate ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        selectedCustomer = candidate
                                        customerQuery = candidate.displayName
                                    },
                                    label = {
                                        Text(
                                            text = "${candidate.displayName} (${candidate.notebookCount})",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = noteTitle,
                    onValueChange = { noteTitle = it },
                    label = { Text(strings.noteTitleOptionalLabel) },
                    placeholder = {
                        Text(
                            text = if (isGeneralNote) {
                                "${strings.generalNoteLabel} ${CustomerNameNormalizer.formatDisplayDate(dateKey)}"
                            } else {
                                CustomerNameNormalizer.formatDisplayDate(dateKey)
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_daily_title_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosenCustomer = if (isGeneralNote) null else (selectedCustomer ?: exactMatch)
                    val newCustName = if (isGeneralNote || chosenCustomer != null) {
                        null
                    } else {
                        customerQuery.trim().takeIf { it.isNotEmpty() }
                    }
                    val displayDate = CustomerNameNormalizer.formatDisplayDate(dateKey)
                    val fallbackTitle = when {
                        isGeneralNote -> "${strings.generalNoteLabel} $displayDate"
                        chosenCustomer != null -> "${chosenCustomer.displayName} - $displayDate"
                        newCustName != null -> "$newCustName - $displayDate"
                        else -> "${strings.generalNoteLabel} $displayDate"
                    }
                    onCreateNote(
                        dateKey,
                        chosenCustomer?.id,
                        newCustName,
                        noteTitle.trim().ifEmpty { fallbackTitle },
                        defaultDirection
                    )
                },
                modifier = Modifier.testTag("confirm_quick_add_daily_button")
            ) {
                Text(strings.addNewNoteAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun PickCustomerDialog(
    customers: List<CustomerWithStats>,
    currentCustomerId: String?,
    onDismiss: () -> Unit,
    onSelectCustomer: (customerId: String?, customerName: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    var search by remember { mutableStateOf("") }
    val filtered = remember(customers, search) {
        if (search.isBlank()) customers
        else {
            val norm = CustomerNameNormalizer.looseNormalize(search)
            customers.filter {
                CustomerNameNormalizer.looseNormalize(it.displayName).contains(norm) ||
                    (it.phone?.contains(search.trim()) == true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.pickCustomerTitle) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(strings.customerNamePlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (currentCustomerId != null) {
                    TextButton(
                        onClick = { onSelectCustomer(null, null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.unlinkCustomerAction, color = MaterialTheme.colorScheme.error)
                    }
                }
                if (filtered.isEmpty()) {
                    Text(
                        text = strings.emptyCustomersTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        items(filtered, key = { it.id }) { customer ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectCustomer(customer.id, customer.displayName) }
                                    .padding(horizontal = 6.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = if (customer.id == currentCustomerId) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = customer.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = strings.notebookCountLabel(customer.notebookCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun EditCustomerDialog(
    initialName: String,
    initialPhone: String?,
    duplicateError: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var phone by remember(initialPhone) { mutableStateOf(initialPhone.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.editCustomerTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.customerNameLabel) },
                    singleLine = true,
                    isError = duplicateError,
                    supportingText = if (duplicateError) {
                        { Text(strings.customerUpdatedErrorDuplicate) }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(strings.customerPhoneLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = { onConfirm(name, phone.takeIf { it.isNotBlank() }) }
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun RenameNotebookSimpleDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.dialogRenameNotebookTitle) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(strings.notebookTitleLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(title.ifBlank { initialTitle }) }) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
