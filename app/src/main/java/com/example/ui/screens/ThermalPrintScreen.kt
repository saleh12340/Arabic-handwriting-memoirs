package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.NotebookExporter
import com.example.engine.NotebookLayoutEngine
import com.example.engine.PairedPrinterDevice
import com.example.engine.ThermalPaperWidth
import com.example.engine.ThermalPrintEngine
import com.example.engine.ThermalPrintMode
import com.example.engine.ThermalPrintOptions
import com.example.engine.ThermalPrintResult
import com.example.engine.ThermalPrinterClient
import com.example.engine.ThermalRenderResult
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.Notebook
import com.example.ui.theme.LocalAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThermalPrintScreen(
    notebook: Notebook,
    initialSelectedLines: Set<Int>,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val printerClient = remember { ThermalPrinterClient(context) }

    var hasBtPermission by remember { mutableStateOf(printerClient.hasBluetoothPermission()) }
    var pairedPrinters by remember { mutableStateOf(printerClient.listPairedPrinters()) }
    var selectedPrinter by remember { mutableStateOf<PairedPrinterDevice?>(pairedPrinters.firstOrNull()) }

    val layoutSummary = remember(notebook.tokens, notebook.direction, settings) {
        NotebookLayoutEngine.layoutTokens(
            tokens = notebook.tokens,
            direction = notebook.direction,
            canvasWidthPx = 960f,
            lineHeightPx = NotebookLayoutEngine.lineHeightDpForPaper(
                settings.paperStyle,
                settings.lineHeightScale
            ) * 2.5f,
            topPaddingPx = 20f,
            horizontalPaddingPx = 36f,
            wordSpacingPx = settings.wordSpacingDp * 2.5f,
            liftedWordScale = settings.liftedWordScale,
            padReferenceHeightPx = 260f
        )
    }
    val nonEmptyLines = remember(layoutSummary) {
        layoutSummary.placedWords.map { it.lineIndex }.distinct().sorted()
    }
    val totalPages = layoutSummary.totalPages

    var paperWidth by remember { mutableStateOf(ThermalPaperWidth.MM_58) }
    var printMode by remember {
        mutableStateOf(
            if (initialSelectedLines.isNotEmpty()) ThermalPrintMode.SELECTED_LINES
            else ThermalPrintMode.CURRENT_NOTE
        )
    }
    var customSelectedLines by remember(initialSelectedLines, nonEmptyLines) {
        mutableStateOf(
            if (initialSelectedLines.isNotEmpty()) initialSelectedLines
            else nonEmptyLines.lastOrNull()?.let { setOf(it) } ?: emptySet()
        )
    }
    var targetPageIndex by remember(totalPages) {
        mutableIntStateOf((totalPages - 1).coerceAtLeast(0))
    }
    var economicMode by remember { mutableStateOf(true) }
    var showGuidelines by remember { mutableStateOf(false) }
    var monochromeBlackOnly by remember { mutableStateOf(true) }
    var minimalTearFeed by remember { mutableStateOf(false) }

    var previewResult by remember { mutableStateOf<ThermalRenderResult?>(null) }
    var isPrinting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasBtPermission = granted
        if (granted) {
            pairedPrinters = printerClient.listPairedPrinters()
            selectedPrinter = pairedPrinters.firstOrNull()
        }
    }

    val printOptions = remember(
        paperWidth,
        printMode,
        economicMode,
        showGuidelines,
        monochromeBlackOnly,
        minimalTearFeed,
        customSelectedLines,
        targetPageIndex
    ) {
        ThermalPrintOptions(
            paperWidth = paperWidth,
            mode = printMode,
            economicMode = economicMode,
            showGuidelines = showGuidelines,
            monochromeBlackOnly = monochromeBlackOnly,
            minimalTearFeed = minimalTearFeed,
            selectedLineIndices = customSelectedLines,
            targetPageIndex = targetPageIndex
        )
    }

    // Re-render exact cropped thermal bitmap in the background whenever options change
    LaunchedEffect(notebook.tokens, notebook.direction, settings, printOptions) {
        val rendered = withContext(Dispatchers.Default) {
            val (slice, _) = ThermalPrintEngine.selectTokensToPrint(
                tokens = notebook.tokens,
                direction = notebook.direction,
                settings = settings,
                options = printOptions
            )
            ThermalPrintEngine.renderThermalBitmap(
                tokens = slice,
                direction = notebook.direction,
                settings = settings,
                options = printOptions
            )
        }
        val old = previewResult
        previewResult = rendered
        if (old != null && old.bitmap !== rendered.bitmap && !old.bitmap.isRecycled) {
            old.bitmap.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            printerClient.requestStop()
            val bmp = previewResult?.bitmap
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    val isArabic = settings.appLanguage == AppLanguage.ARABIC

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Text(
                        text = strings.thermalTitle,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("thermal_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.cdBack
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    statusText?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (statusIsError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isPrinting) {
                            Button(
                                onClick = { printerClient.requestStop() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("thermal_stop_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.thermalStopButton)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    val bmp = previewResult?.bitmap ?: return@OutlinedButton
                                    if (previewResult?.isEmpty == true) return@OutlinedButton
                                    coroutineScope.launch {
                                        NotebookExporter.shareThermalBitmap(
                                            context = context,
                                            bitmap = bmp,
                                            name = notebook.title
                                        )
                                    }
                                },
                                enabled = previewResult?.isEmpty == false,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("thermal_share_preview_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.thermalSharePreviewButton, maxLines = 1)
                            }

                            Button(
                                onClick = {
                                    val currentPreview = previewResult ?: return@Button
                                    if (currentPreview.isEmpty || isPrinting) return@Button
                                    val printer = selectedPrinter
                                    if (printer == null) {
                                        statusText = strings.thermalNoPrinters
                                        statusIsError = true
                                        return@Button
                                    }
                                    isPrinting = true
                                    statusIsError = false
                                    coroutineScope.launch {
                                        val bytes = withContext(Dispatchers.Default) {
                                            ThermalPrintEngine.encodeEscPosRaster(
                                                bitmap = currentPreview.bitmap,
                                                minimalTearFeed = minimalTearFeed
                                            )
                                        }
                                        when (val result = printerClient.printBytes(
                                            deviceAddress = printer.address,
                                            escPosBytes = bytes,
                                            onStatusChanged = { s ->
                                                coroutineScope.launch { statusText = s }
                                            }
                                        )) {
                                            ThermalPrintResult.Success -> {
                                                statusIsError = false
                                                statusText = if (isArabic) "تم إرسال الطباعة بنجاح" else "Sent to printer"
                                            }
                                            ThermalPrintResult.Stopped -> {
                                                statusIsError = false
                                                statusText = if (isArabic) "تم إيقاف الطباعة" else "Printing stopped"
                                            }
                                            is ThermalPrintResult.Error -> {
                                                statusIsError = true
                                                statusText = result.message
                                            }
                                        }
                                        isPrinting = false
                                    }
                                },
                                enabled = !isPrinting && previewResult?.isEmpty == false && selectedPrinter != null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("thermal_print_button")
                            ) {
                                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.thermalPrintButton, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // 1. Printer selection
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Bluetooth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.thermalPrinterLabel, style = MaterialTheme.typography.titleSmall)
                            }
                            IconButton(
                                onClick = {
                                    hasBtPermission = printerClient.hasBluetoothPermission()
                                    pairedPrinters = printerClient.listPairedPrinters()
                                    if (selectedPrinter == null) {
                                        selectedPrinter = pairedPrinters.firstOrNull()
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh printers")
                            }
                        }

                        if (!hasBtPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Button(
                                onClick = {
                                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(strings.thermalGrantPermission)
                            }
                        } else if (pairedPrinters.isEmpty()) {
                            Text(
                                text = strings.thermalNoPrinters,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                    }
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(strings.thermalOpenBtSettings)
                            }
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                pairedPrinters.forEach { device ->
                                    val active = device.address == selectedPrinter?.address
                                    FilterChip(
                                        selected = active,
                                        onClick = { selectedPrinter = device },
                                        label = { Text(device.name) },
                                        leadingIcon = if (active) {
                                            { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp)) }
                                        } else null,
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Paper Width & Print Scope
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(strings.thermalPaperWidthLabel, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThermalPaperWidth.entries.forEach { w ->
                                FilterChip(
                                    selected = paperWidth == w,
                                    onClick = { paperWidth = w },
                                    label = { Text(w.labelAr) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("paper_width_${w.mm}")
                                )
                            }
                        }

                        Text(strings.thermalPrintModeLabel, style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ThermalPrintMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = printMode == mode,
                                    onClick = { printMode = mode },
                                    label = { Text(if (isArabic) mode.labelAr else mode.labelEn) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("print_mode_${mode.name}")
                                )
                            }
                        }

                        if (printMode == ThermalPrintMode.FULL_PAGE && totalPages > 1) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                (0 until totalPages).forEach { pageIdx ->
                                    FilterChip(
                                        selected = targetPageIndex == pageIdx,
                                        onClick = { targetPageIndex = pageIdx },
                                        label = { Text(strings.editorPageIndicator(pageIdx + 1, totalPages)) },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }

                        if (printMode == ThermalPrintMode.SELECTED_LINES || printMode == ThermalPrintMode.CUSTOM_GROUP) {
                            if (nonEmptyLines.isEmpty()) {
                                Text(
                                    text = strings.thermalNoContentSelected,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    nonEmptyLines.forEach { lineIdx ->
                                        val checked = lineIdx in customSelectedLines
                                        val noteLabel = notebook.lineNotes[lineIdx]
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    val updated = customSelectedLines.toMutableSet()
                                                    if (!updated.add(lineIdx)) updated.remove(lineIdx)
                                                    customSelectedLines = updated
                                                }
                                                .padding(horizontal = 4.dp)
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { isChecked ->
                                                    val updated = customSelectedLines.toMutableSet()
                                                    if (isChecked) updated.add(lineIdx) else updated.remove(lineIdx)
                                                    customSelectedLines = updated
                                                }
                                            )
                                            Text(
                                                text = if (!noteLabel.isNullOrBlank()) {
                                                    "${if (isArabic) "سطر" else "Line"} ${lineIdx + 1}: $noteLabel"
                                                } else {
                                                    "${if (isArabic) "سطر" else "Line"} ${lineIdx + 1}"
                                                },
                                                style = MaterialTheme.typography.bodyMedium,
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

                // 3. Economic Print Options
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        ThermalToggleRow(
                            title = strings.thermalEconomicMode,
                            subtitle = strings.thermalEconomicDesc,
                            checked = economicMode,
                            onCheckedChange = { economicMode = it },
                            testTag = "toggle_economic_mode"
                        )
                        ThermalToggleRow(
                            title = strings.thermalBlackOnly,
                            checked = monochromeBlackOnly,
                            onCheckedChange = { monochromeBlackOnly = it },
                            testTag = "toggle_black_only"
                        )
                        ThermalToggleRow(
                            title = strings.thermalShowGuidelines,
                            checked = showGuidelines,
                            onCheckedChange = { showGuidelines = it },
                            testTag = "toggle_guidelines"
                        )
                        ThermalToggleRow(
                            title = strings.thermalMinimalTear,
                            checked = minimalTearFeed,
                            onCheckedChange = { minimalTearFeed = it },
                            testTag = "toggle_minimal_tear"
                        )
                    }
                }

                // 4. Live Actual Cropped Preview
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(strings.thermalPreviewLabel, style = MaterialTheme.typography.titleSmall)
                            previewResult?.takeIf { !it.isEmpty }?.let { res ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = strings.thermalEstimatedLength(res.estimatedLengthMm, res.linesCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        val current = previewResult
                        if (current == null || current.isEmpty) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(80.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = strings.thermalNoContentSelected,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(12.dp)
                            ) {
                                Image(
                                    bitmap = current.bitmap.asImageBitmap(),
                                    contentDescription = strings.thermalPreviewLabel,
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .widthIn(max = if (paperWidth == ThermalPaperWidth.MM_58) 260.dp else 360.dp)
                                        .fillMaxWidth()
                                        .heightIn(min = 24.dp)
                                        .background(Color.White)
                                        .border(1.dp, Color(0xFFD0D5DD))
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ThermalToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
