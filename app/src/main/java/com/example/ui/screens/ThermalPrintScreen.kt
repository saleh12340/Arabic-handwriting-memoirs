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
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.material3.Slider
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.NotebookExporter
import com.example.engine.NotebookLayoutEngine
import com.example.engine.PairedPrinterDevice
import com.example.engine.PrintJobStatus
import com.example.engine.ThermalPaperWidth
import com.example.engine.ThermalPrintDiagnostics
import com.example.engine.ThermalPrintEngine
import com.example.engine.ThermalPrintMode
import com.example.engine.ThermalPrintOptions
import com.example.engine.ThermalPrintResult
import com.example.engine.ThermalPrinterClient
import com.example.engine.ThermalRenderResult
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.Notebook
import com.example.model.ThermalPrinterSettings
import com.example.ui.theme.LocalAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThermalPrintScreen(
    notebook: Notebook,
    initialSelectedLines: Set<Int>,
    settings: AppSettings,
    thermalSettings: ThermalPrinterSettings,
    printerClient: ThermalPrinterClient,
    onSavePrinter: (String, String) -> Unit,
    onSaveThermalSettings: (ThermalPrinterSettings) -> Unit,
    onRecordSuccessfulPrint: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val printStatus by printerClient.status.collectAsStateWithLifecycle()

    var hasBtPermission by remember { mutableStateOf(printerClient.hasBluetoothPermission()) }
    var pairedPrinters by remember { mutableStateOf(printerClient.listPairedPrinters()) }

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

    var printMode by remember {
        mutableStateOf(
            if (initialSelectedLines.isNotEmpty()) ThermalPrintMode.SELECTED_LINES
            else ThermalPrintMode.FULL_PAGE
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
    var selectedPageIndices by remember(totalPages) {
        mutableStateOf(setOf((totalPages - 1).coerceAtLeast(0)))
    }
    val latestDiagnostic = remember(printStatus) { ThermalPrintDiagnostics.latest() }

    // Active printer prefers the persistently saved printer; never clears saved printer on disconnect
    val savedAddress = thermalSettings.savedPrinterAddress
    val savedPrinterName = thermalSettings.savedPrinterName.ifBlank { savedAddress }
    val savedPrinterIsCurrentlyPaired = remember(pairedPrinters, savedAddress) {
        savedAddress.isNotBlank() && pairedPrinters.any { it.address.equals(savedAddress, ignoreCase = true) }
    }
    val selectedPrinter: PairedPrinterDevice? = remember(pairedPrinters, savedAddress, savedPrinterName) {
        pairedPrinters.firstOrNull { it.address.equals(savedAddress, ignoreCase = true) }
            ?: if (savedAddress.isNotBlank()) PairedPrinterDevice(savedPrinterName, savedAddress) else null
    }

    var previewResult by remember { mutableStateOf<ThermalRenderResult?>(null) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasBtPermission = granted
        if (granted) {
            pairedPrinters = printerClient.listPairedPrinters()
            if (!thermalSettings.hasSavedPrinter) {
                pairedPrinters.firstOrNull()?.let { first ->
                    onSavePrinter(first.name, first.address)
                }
            }
        }
    }

    val printOptions = remember(thermalSettings, printMode, customSelectedLines, selectedPageIndices, targetPageIndex) {
        ThermalPrintOptions.fromSettings(
            printerSettings = thermalSettings,
            mode = printMode,
            selectedLineIndices = customSelectedLines,
            selectedPageIndices = selectedPageIndices,
            targetPageIndex = targetPageIndex
        )
    }

    // Preview-only bitmap (isolated completely from the print job path!)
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

    // Only recycle our local UI preview bitmap; NEVER abort an active Bluetooth print on navigate back!
    DisposableEffect(Unit) {
        onDispose {
            val bmp = previewResult?.bitmap
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    val isArabic = settings.appLanguage == AppLanguage.ARABIC
    val isPrinting = printStatus is PrintJobStatus.Preparing ||
        printStatus is PrintJobStatus.Connecting ||
        printStatus is PrintJobStatus.Sending

    fun launchIsolatedPrint() {
        val printer = selectedPrinter ?: return
        if (isPrinting || previewResult?.isEmpty == true) return
        val snapshotOptions = printOptions.copy()
        val snapshotSettings = thermalSettings.copy()
        coroutineScope.launch(Dispatchers.Default) {
            val result = printerClient.printIsolatedPayload(
                printerName = printer.name,
                deviceAddress = printer.address,
                pacingMs = snapshotSettings.chunkPacingMs(),
                buildPayload = {
                    ThermalPrintEngine.buildIsolatedPrintPayload(
                        notebook = notebook,
                        appSettings = settings,
                        options = snapshotOptions
                    )
                }
            )
            if (result is ThermalPrintResult.Success) {
                val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                onRecordSuccessfulPrint("${snapshotSettings.paperWidthMm}mm • $timeStr")
            }
        }
    }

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
                    val statusMsg = when (val st = printStatus) {
                        PrintJobStatus.Idle -> null
                        PrintJobStatus.Preparing -> if (isArabic) "جاري تجهيز بيانات طباعة جديدة ونظيفة…" else "Preparing clean isolated print job…"
                        is PrintJobStatus.Connecting -> if (isArabic) "جاري الاتصال بـ ${st.printerName}…" else "Connecting to ${st.printerName}…"
                        is PrintJobStatus.Sending -> if (isArabic) "جاري الإرسال الآمن… ${(st.progress * 100).toInt()}%" else "Sending safely… ${(st.progress * 100).toInt()}%"
                        is PrintJobStatus.Success -> strings.thermalQuickPrintSuccess(st.linesCount, st.lengthMm)
                        PrintJobStatus.Stopped -> if (isArabic) "تم إيقاف الطباعة" else "Printing stopped"
                        is PrintJobStatus.Error -> st.message
                    }
                    if (statusMsg != null) {
                        Text(
                            text = statusMsg,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (printStatus is PrintJobStatus.Error) {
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
                                    if (previewResult?.isEmpty == true || bmp.isRecycled) return@OutlinedButton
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
                                onClick = { launchIsolatedPrint() },
                                enabled = !isPrinting && previewResult?.isEmpty == false && selectedPrinter != null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("thermal_print_button")
                            ) {
                                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (printStatus is PrintJobStatus.Error) strings.thermalReconnect else strings.thermalPrintButton,
                                    maxLines = 1
                                )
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
                // 1. Saved Printer & Bluetooth Selection (auto-persisted!)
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
                                }
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh printers")
                            }
                        }

                        if (thermalSettings.hasSavedPrinter) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (savedPrinterIsCurrentlyPaired) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = if (savedPrinterIsCurrentlyPaired) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            }
                                        )
                                        Text(
                                            text = "${strings.thermalSavedBadge}: $savedPrinterName",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    if (thermalSettings.lastSuccessfulSummary.isNotBlank()) {
                                        Text(
                                            text = "${strings.thermalLastSuccessLabel}: ${thermalSettings.lastSuccessfulSummary}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (latestDiagnostic != null) {
                                        Text(
                                            text = "${strings.thermalDiagnosticsLabel}: ${latestDiagnostic.crc32Hex} • ${latestDiagnostic.bandCount}b • ${latestDiagnostic.byteCount}B • ${if (latestDiagnostic.framingValid) "OK" else "ERR"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (latestDiagnostic.framingValid) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            modifier = Modifier.testTag("thermal_crc_diagnostic")
                                        )
                                    }
                                    if (!savedPrinterIsCurrentlyPaired) {
                                        Text(
                                            text = if (isArabic) {
                                                "الطابعة المحفوظة غير متصلة حالياً — لن تُحذف إعداداتك، يمكنك إعادة التوصيل أو اختيار طابعة بديلة."
                                            } else {
                                                "Saved printer is offline — your settings are kept. Reconnect or pick a replacement."
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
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
                                    val active = device.address.equals(savedAddress, ignoreCase = true)
                                    FilterChip(
                                        selected = active,
                                        onClick = { onSavePrinter(device.name, device.address) },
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
                                    selected = thermalSettings.paperWidthMm == w.mm,
                                    onClick = {
                                        onSaveThermalSettings(thermalSettings.copy(paperWidthMm = w.mm))
                                    },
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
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

                        if (printMode == ThermalPrintMode.SELECTED_PAGES) {
                            Text(
                                text = strings.thermalSelectedPagesHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                (0 until totalPages.coerceAtLeast(1)).forEach { pageIdx ->
                                    val isSelected = pageIdx in selectedPageIndices
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            val updated = selectedPageIndices.toMutableSet()
                                            if (!updated.add(pageIdx) && updated.size > 1) {
                                                updated.remove(pageIdx)
                                            }
                                            selectedPageIndices = updated
                                        },
                                        label = { Text(strings.editorPageIndicator(pageIdx + 1, totalPages.coerceAtLeast(1))) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("select_page_chip_$pageIdx")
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

                // 3. Persistent Print Quality, Speed, Layout & Economic Options
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        ThermalToggleRow(
                            title = strings.thermalEconomicMode,
                            subtitle = strings.thermalEconomicDesc,
                            checked = thermalSettings.economicMode,
                            onCheckedChange = {
                                onSaveThermalSettings(thermalSettings.copy(economicMode = it))
                            },
                            testTag = "toggle_economic_mode"
                        )
                        ThermalToggleRow(
                            title = strings.thermalBlackOnly,
                            checked = thermalSettings.monochromeBlackOnly,
                            onCheckedChange = {
                                onSaveThermalSettings(thermalSettings.copy(monochromeBlackOnly = it))
                            },
                            testTag = "toggle_black_only"
                        )
                        ThermalToggleRow(
                            title = strings.thermalShowGuidelines,
                            checked = thermalSettings.showGuidelines,
                            onCheckedChange = {
                                onSaveThermalSettings(thermalSettings.copy(showGuidelines = it))
                            },
                            testTag = "toggle_guidelines"
                        )
                        ThermalToggleRow(
                            title = strings.thermalMinimalTear,
                            checked = thermalSettings.minimalTearFeed,
                            onCheckedChange = {
                                onSaveThermalSettings(thermalSettings.copy(minimalTearFeed = it))
                            },
                            testTag = "toggle_minimal_tear"
                        )

                        ThermalSliderRow(
                            label = strings.thermalDensityLabel,
                            valueText = "${thermalSettings.printDensity}/5",
                            value = thermalSettings.printDensity.toFloat(),
                            range = 1f..5f,
                            steps = 3,
                            onValueChange = {
                                onSaveThermalSettings(thermalSettings.copy(printDensity = it.toInt().coerceIn(1, 5)))
                            }
                        )
                        ThermalSliderRow(
                            label = strings.thermalSpeedLabel,
                            valueText = when (thermalSettings.printSpeed) {
                                1 -> if (isArabic) "هادئة وآمنة" else "Safe slow"
                                3 -> if (isArabic) "سريعة" else "Fast"
                                else -> if (isArabic) "متوازنة" else "Balanced"
                            },
                            value = thermalSettings.printSpeed.toFloat(),
                            range = 1f..3f,
                            steps = 1,
                            onValueChange = {
                                onSaveThermalSettings(thermalSettings.copy(printSpeed = it.toInt().coerceIn(1, 3)))
                            }
                        )
                        ThermalSliderRow(
                            label = strings.thermalTextScaleLabel,
                            valueText = String.format(Locale.US, "%.2fx", thermalSettings.textScale),
                            value = thermalSettings.textScale,
                            range = 0.60f..1.25f,
                            steps = 12,
                            onValueChange = {
                                onSaveThermalSettings(thermalSettings.copy(textScale = (it * 20f).toInt() / 20f))
                            }
                        )
                        ThermalSliderRow(
                            label = strings.thermalLineSpacingLabel,
                            valueText = String.format(Locale.US, "%.2fx", thermalSettings.lineSpacingScale),
                            value = thermalSettings.lineSpacingScale,
                            range = 0.65f..1.25f,
                            steps = 11,
                            onValueChange = {
                                onSaveThermalSettings(thermalSettings.copy(lineSpacingScale = (it * 20f).toInt() / 20f))
                            }
                        )
                        ThermalSliderRow(
                            label = strings.thermalMarginsLabel,
                            valueText = "${thermalSettings.horizontalMarginDots} px",
                            value = thermalSettings.horizontalMarginDots.toFloat(),
                            range = 0f..32f,
                            steps = 7,
                            onValueChange = {
                                onSaveThermalSettings(thermalSettings.copy(horizontalMarginDots = it.toInt().coerceIn(0, 32)))
                            }
                        )
                        ThermalSliderRow(
                            label = strings.thermalFeedAfterPrintLabel,
                            valueText = String.format(Locale.US, "%.1f mm", thermalSettings.feedDotsAfterPrint / 8f),
                            value = thermalSettings.feedDotsAfterPrint.toFloat(),
                            range = 0f..80f,
                            steps = 7,
                            onValueChange = {
                                onSaveThermalSettings(thermalSettings.copy(feedDotsAfterPrint = it.toInt().coerceIn(0, 80)))
                            }
                        )

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = strings.thermalArabicRasterNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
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
                        if (current == null || current.isEmpty || current.bitmap.isRecycled) {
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
                                        .widthIn(max = if (thermalSettings.paperWidthMm == 58) 260.dp else 360.dp)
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

@Composable
private fun ThermalSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps
        )
    }
}
