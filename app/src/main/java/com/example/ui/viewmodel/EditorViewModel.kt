package com.example.ui.viewmodel

import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.LedgerRepository
import com.example.data.NotebookRepository
import com.example.engine.LineTapTarget
import com.example.engine.NotebookLayoutEngine
import com.example.engine.NotebookLayoutResult
import com.example.engine.TypedTextRenderer
import com.example.engine.WordLifterEngine
import com.example.model.DrawingTool
import com.example.model.InkColor
import com.example.model.InputMode
import com.example.model.LiftedToken
import com.example.model.Notebook
import com.example.model.StrokeThickness
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot

data class LiftWordEvent(
    val token: LiftedToken,
    val sourcePadRect: Rect,
    val insertIndex: Int?
)

private data class EditorSnapshot(
    val tokens: List<LiftedToken>,
    val lineNotes: Map<Int, String>,
    val activeTargetLineIndex: Int?,
    val editingInsertIndex: Int?
)

data class EditorUiState(
    val notebookId: String = "",
    val title: String = "",
    val direction: WritingDirection = WritingDirection.RTL,
    val tokens: List<LiftedToken> = emptyList(),
    val padStrokes: List<VectorStroke> = emptyList(),
    val lineNotes: Map<Int, String> = emptyMap(),
    val initialScrollY: Int = 0,
    val activeTool: DrawingTool = DrawingTool.PEN,
    val inputMode: InputMode = InputMode.HANDWRITING,
    val keyboardDraft: String = "",
    val activeInkColor: InkColor = InkColor.BLACK,
    val activeThickness: StrokeThickness = StrokeThickness.MEDIUM,
    val selectedTokenId: String? = null,
    val isSelectLinesMode: Boolean = false,
    val selectedLineIndices: Set<Int> = emptySet(),
    val editingInsertIndex: Int? = null,
    val activeTargetLineIndex: Int? = null,
    val liftProgress: Float = 0f,
    val isCountingDown: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isLoaded: Boolean = false,
    val customerId: String? = null,
    val customerName: String? = null,
    val dailyNotebookId: String? = null,
    val dailyDateKey: String? = null
)

class EditorViewModel(
    private val notebookId: String,
    private val notebookRepository: NotebookRepository,
    private val ledgerRepository: LedgerRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState(notebookId = notebookId))
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    /**
     * Separate high-frequency StateFlow for the auto-lift countdown bar so 16ms progress
     * ticks invalidate only the 3.dp progress Canvas instead of recomposing EditorScreen.
     */
    private val _liftProgress = MutableStateFlow(0f)
    val liftProgress: StateFlow<Float> = _liftProgress.asStateFlow()

    private val _liftEvents = MutableSharedFlow<LiftWordEvent>(extraBufferCapacity = 16)
    val liftEvents: SharedFlow<LiftWordEvent> = _liftEvents.asSharedFlow()

    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()
    private var createdAt: Long = System.currentTimeMillis()
    private var countdownJob: Job? = null
    private var draftSaveJob: Job? = null
    private var isTouchingPad = false
    private val isLifting = AtomicBoolean(false)
    private var padHeightPx: Float = 0f
    private var latestScrollY: Int = 0
    private var latestNewWordScale: Float = 0.68f

    init {
        viewModelScope.launch {
            val loaded = runCatching { notebookRepository.getNotebook(notebookId) }.getOrNull()
            if (loaded != null) {
                createdAt = loaded.createdAt
                latestScrollY = loaded.lastScrollY
                val resolvedCustomerName = loaded.customerId?.let { cid ->
                    runCatching { ledgerRepository?.getCustomerById(cid)?.displayName }.getOrNull()
                }
                val resolvedDateKey = loaded.dailyNotebookId?.let { did ->
                    runCatching { ledgerRepository?.getDailyNotebookById(did)?.dateKey }.getOrNull()
                }
                _uiState.update {
                    it.copy(
                        title = loaded.title,
                        direction = loaded.direction,
                        tokens = loaded.tokens,
                        padStrokes = loaded.draftPadStrokes,
                        lineNotes = loaded.lineNotes,
                        initialScrollY = loaded.lastScrollY,
                        isLoaded = true,
                        customerId = loaded.customerId,
                        customerName = resolvedCustomerName,
                        dailyNotebookId = loaded.dailyNotebookId,
                        dailyDateKey = resolvedDateKey
                    )
                }
            } else {
                _uiState.update { it.copy(isLoaded = true) }
            }
        }
    }

    fun linkToCustomer(customerId: String?, customerName: String?) {
        val repo = ledgerRepository ?: return
        viewModelScope.launch {
            runCatching { repo.linkNotebookToCustomer(notebookId, customerId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            customerId = customerId,
                            customerName = if (customerId != null) customerName else null
                        )
                    }
                }
        }
    }

    fun updatePadHeight(heightPx: Float) {
        if (heightPx > 0f) padHeightPx = heightPx
    }

    fun updateNewWordScale(scale: Float) {
        latestNewWordScale = scale.coerceIn(0.50f, 1.40f)
    }

    fun onScrollChanged(scrollY: Int) {
        if (scrollY == latestScrollY) return
        latestScrollY = scrollY.coerceAtLeast(0)
        scheduleDraftSave()
    }

    fun buildCurrentNotebookSnapshot(): Notebook {
        val state = _uiState.value
        return Notebook(
            id = state.notebookId,
            title = state.title,
            direction = state.direction,
            tokens = state.tokens,
            wordCount = state.tokens.count { it.type == WordTokenType.WORD },
            createdAt = createdAt,
            updatedAt = System.currentTimeMillis(),
            lastScrollY = latestScrollY,
            lineNotes = state.lineNotes,
            draftPadStrokes = state.padStrokes,
            customerId = state.customerId,
            dailyNotebookId = state.dailyNotebookId
        )
    }

    fun updateTitle(newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { it.copy(title = trimmed) }
        persistNow()
    }

    fun toggleDirection() {
        val next = if (_uiState.value.direction == WritingDirection.LTR) {
            WritingDirection.RTL
        } else {
            WritingDirection.LTR
        }
        _uiState.update { it.copy(direction = next, selectedTokenId = null) }
        persistNow()
    }

    fun selectTool(tool: DrawingTool) {
        if (tool == DrawingTool.ERASER) {
            cancelCountdown()
            _liftProgress.value = 0f
        }
        _uiState.update {
            it.copy(
                activeTool = tool,
                inputMode = InputMode.HANDWRITING,
                isCountingDown = if (tool == DrawingTool.ERASER) false else it.isCountingDown,
                liftProgress = 0f
            )
        }
    }

    fun setInputMode(mode: InputMode) {
        if (mode == _uiState.value.inputMode) return
        if (mode == InputMode.KEYBOARD) {
            cancelCountdown()
            _liftProgress.value = 0f
            _uiState.update {
                it.copy(
                    inputMode = InputMode.KEYBOARD,
                    isCountingDown = false,
                    liftProgress = 0f,
                    selectedTokenId = null
                )
            }
        } else {
            // Auto-commit any active inline typed word before switching back to the pen
            if (_uiState.value.keyboardDraft.isNotBlank()) {
                commitKeyboardText()
            }
            _uiState.update {
                it.copy(
                    inputMode = InputMode.HANDWRITING,
                    activeTool = DrawingTool.PEN,
                    selectedTokenId = null
                )
            }
        }
    }

    fun updateKeyboardDraft(text: String) {
        _uiState.update { it.copy(keyboardDraft = text) }
    }

    fun clearKeyboardDraft() {
        _uiState.update { it.copy(keyboardDraft = "") }
    }

    /**
     * Handles real-time keystrokes directly onto the notebook sheet using a leading invisible
     * sentinel (\u200B) so Backspace works even when the current word is empty.
     */
    fun onInlineKeyboardInput(rawValue: String) {
        if (!rawValue.contains(INLINE_SENTINEL) && rawValue.isEmpty()) {
            deletePreviousForKeyboard()
            return
        }
        val clean = rawValue.replace(INLINE_SENTINEL, "").replace("\r\n", "\n").replace('\r', '\n')
        if (clean.isEmpty()) {
            if (_uiState.value.keyboardDraft.isNotEmpty()) {
                _uiState.update { it.copy(keyboardDraft = "") }
            }
            return
        }

        // If user hit Enter or Space, commit complete words/newlines straight onto the page
        if (clean.contains('\n') || clean.any { it == ' ' || it == '\t' }) {
            val endsWithBreakOrSpace = clean.last() == '\n' || clean.last() == ' ' || clean.last() == '\t'
            val parts = mutableListOf<LiftedToken>()
            var trailingDraft = ""
            val currentState = _uiState.value

            val lines = clean.split('\n')
            lines.forEachIndexed { lineIdx, lineText ->
                if (lineIdx > 0) {
                    parts.add(LiftedToken(id = UUID.randomUUID().toString(), type = WordTokenType.LINE_BREAK))
                }
                val isLastLine = lineIdx == lines.lastIndex
                if (isLastLine && !endsWithBreakOrSpace) {
                    val lastSpaceIdx = lineText.indexOfLast { it == ' ' || it == '\t' }
                    if (lastSpaceIdx >= 0) {
                        val readyPart = lineText.substring(0, lastSpaceIdx)
                        trailingDraft = lineText.substring(lastSpaceIdx + 1)
                        val readyWords = readyPart.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                        for (w in readyWords) {
                            parts.add(
                                TypedTextRenderer.buildTypedWordToken(
                                    word = w,
                                    colorName = currentState.activeInkColor.name,
                                    thicknessName = currentState.activeThickness.name,
                                    scaleFactor = latestNewWordScale
                                )
                            )
                        }
                    } else {
                        trailingDraft = lineText
                    }
                } else {
                    val readyWords = lineText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                    for (w in readyWords) {
                        parts.add(
                            TypedTextRenderer.buildTypedWordToken(
                                word = w,
                                colorName = currentState.activeInkColor.name,
                                thicknessName = currentState.activeThickness.name,
                                scaleFactor = latestNewWordScale
                            )
                        )
                    }
                }
            }

            if (parts.isNotEmpty()) {
                pushUndoSnapshot(currentState)
                val updatedTokens = currentState.tokens.toMutableList()
                val insertIdx = currentState.editingInsertIndex
                val keepTargetLine = currentState.activeTargetLineIndex
                val lineBreaksAdded = parts.count { it.type == WordTokenType.LINE_BREAK }
                val nextInsertIdx: Int?
                val nextTargetLine: Int?
                if (insertIdx != null && insertIdx in 0..updatedTokens.size) {
                    updatedTokens.addAll(insertIdx, parts)
                    nextInsertIdx = insertIdx + parts.size
                    nextTargetLine = if (keepTargetLine != null) keepTargetLine + lineBreaksAdded else null
                } else {
                    updatedTokens.addAll(parts)
                    nextInsertIdx = null
                    nextTargetLine = null
                }
                _uiState.update {
                    it.copy(
                        tokens = updatedTokens,
                        keyboardDraft = trailingDraft,
                        editingInsertIndex = nextInsertIdx,
                        activeTargetLineIndex = nextTargetLine,
                        selectedTokenId = null,
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty()
                    )
                }
                persistNow()
            } else {
                _uiState.update { it.copy(keyboardDraft = trailingDraft) }
            }
        } else {
            _uiState.update { it.copy(keyboardDraft = clean, selectedTokenId = null) }
        }
    }

    /**
     * Deletes the last typed character of the live inline word, or if empty, deletes the
     * previous word/space/line-break token right before the active cursor on the page.
     */
    fun deletePreviousForKeyboard() {
        val state = _uiState.value
        if (state.keyboardDraft.isNotEmpty()) {
            _uiState.update { it.copy(keyboardDraft = it.keyboardDraft.dropLast(1)) }
            return
        }
        if (state.tokens.isEmpty()) return
        val removeIdx = state.editingInsertIndex?.let { it - 1 } ?: state.tokens.lastIndex
        if (removeIdx !in state.tokens.indices) return

        pushUndoSnapshot(state)
        val removed = state.tokens[removeIdx]
        val updated = state.tokens.toMutableList().apply { removeAt(removeIdx) }
        val nextInsertIdx = if (state.editingInsertIndex != null) removeIdx else null
        val nextTargetLine = when {
            state.activeTargetLineIndex == null -> null
            removed.type == WordTokenType.LINE_BREAK -> (state.activeTargetLineIndex - 1).coerceAtLeast(0)
            else -> state.activeTargetLineIndex
        }
        _uiState.update {
            it.copy(
                tokens = updated,
                editingInsertIndex = nextInsertIdx,
                activeTargetLineIndex = nextTargetLine,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    /**
     * Removes only the most recent stroke drawn inside the handwriting pad.
     */
    fun undoLastPadStroke() {
        if (_uiState.value.inputMode == InputMode.KEYBOARD) {
            deletePreviousForKeyboard()
            return
        }
        cancelCountdown()
        _liftProgress.value = 0f
        val strokes = _uiState.value.padStrokes
        if (strokes.isEmpty()) return
        val remaining = strokes.dropLast(1)
        _uiState.update {
            it.copy(
                padStrokes = remaining,
                liftProgress = 0f,
                isCountingDown = false
            )
        }
        scheduleDraftSave()
    }

    fun commitKeyboardText() {
        if (!isLifting.compareAndSet(false, true)) return
        try {
            val currentState = _uiState.value
            val raw = currentState.keyboardDraft
            if (raw.isBlank()) return

            val newTokens = TypedTextRenderer.tokenizeTypedInput(
                rawText = raw,
                colorName = currentState.activeInkColor.name,
                thicknessName = currentState.activeThickness.name,
                scaleFactor = latestNewWordScale
            )
            if (newTokens.isEmpty()) return

            val insertIdx = currentState.editingInsertIndex
            val keepTargetLine = currentState.activeTargetLineIndex
            pushUndoSnapshot(currentState)

            val updatedTokens = currentState.tokens.toMutableList()
            val hasLineBreak = newTokens.any { it.type == WordTokenType.LINE_BREAK }
            val nextInsertIdx: Int?
            val nextTargetLine: Int?
            if (insertIdx != null && insertIdx in 0..updatedTokens.size) {
                updatedTokens.addAll(insertIdx, newTokens)
                if (keepTargetLine != null && !hasLineBreak) {
                    nextInsertIdx = insertIdx + newTokens.size
                    nextTargetLine = keepTargetLine
                } else {
                    nextInsertIdx = null
                    nextTargetLine = null
                }
            } else {
                updatedTokens.addAll(newTokens)
                nextInsertIdx = null
                nextTargetLine = null
            }

            _uiState.update {
                it.copy(
                    tokens = updatedTokens,
                    keyboardDraft = "",
                    editingInsertIndex = nextInsertIdx,
                    activeTargetLineIndex = nextTargetLine,
                    selectedTokenId = null,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
            persistNow()
        } finally {
            isLifting.set(false)
        }
    }

    fun selectInkColor(color: InkColor) {
        _uiState.update {
            it.copy(
                activeInkColor = color,
                activeTool = if (it.inputMode == InputMode.HANDWRITING) DrawingTool.PEN else it.activeTool
            )
        }
    }

    fun selectThickness(thickness: StrokeThickness) {
        _uiState.update { it.copy(activeThickness = thickness) }
    }

    fun selectToken(tokenId: String?) {
        _uiState.update { state ->
            state.copy(selectedTokenId = if (state.selectedTokenId == tokenId) null else tokenId)
        }
    }

    /**
     * Tapping an empty or freed line positions the active insertion cursor directly inside
     * that line so new handwriting fills the deleted/empty space immediately.
     */
    fun selectLineForWriting(lineIndex: Int, layout: NotebookLayoutResult) {
        val state = _uiState.value
        val insertIdx = NotebookLayoutEngine.findInsertionIndexForLine(
            tokens = state.tokens,
            layout = layout,
            targetLineIndex = lineIndex
        )
        _uiState.update {
            it.copy(
                selectedTokenId = null,
                editingInsertIndex = insertIdx,
                activeTargetLineIndex = lineIndex.coerceAtLeast(0)
            )
        }
    }

    /**
     * Positions the active writing cursor precisely at the tapped start/middle/end slot
     * of a line (including empty or freed lines) without moving any existing words.
     */
    fun selectLineAtTap(target: LineTapTarget) {
        if (_uiState.value.inputMode == InputMode.KEYBOARD && _uiState.value.keyboardDraft.isNotBlank()) {
            commitKeyboardText()
        }
        val state = _uiState.value
        val safeInsert = target.insertTokenIndex.coerceIn(0, state.tokens.size)
        _uiState.update {
            it.copy(
                selectedTokenId = null,
                editingInsertIndex = safeInsert,
                activeTargetLineIndex = target.lineIndex.coerceAtLeast(0)
            )
        }
    }

    fun clearTargetLine() {
        _uiState.update {
            it.copy(editingInsertIndex = null, activeTargetLineIndex = null)
        }
    }

    fun toggleSelectLinesMode() {
        _uiState.update { state ->
            state.copy(
                isSelectLinesMode = !state.isSelectLinesMode,
                selectedTokenId = null
            )
        }
    }

    fun toggleLineSelection(lineIndex: Int) {
        _uiState.update { state ->
            val updated = state.selectedLineIndices.toMutableSet()
            if (!updated.add(lineIndex)) {
                updated.remove(lineIndex)
            }
            state.copy(selectedLineIndices = updated)
        }
    }

    fun clearLineSelection() {
        _uiState.update { it.copy(selectedLineIndices = emptySet(), isSelectLinesMode = false) }
    }

    fun saveLineNote(lineIndex: Int, noteText: String) {
        val trimmed = noteText.trim()
        _uiState.update { state ->
            val updated = state.lineNotes.toMutableMap()
            if (trimmed.isEmpty()) {
                updated.remove(lineIndex)
            } else {
                updated[lineIndex] = trimmed
            }
            state.copy(lineNotes = updated)
        }
        persistNow()
    }

    /**
     * Deletes a single line's content, keeping its line slot intact and immediately placing
     * the active writing cursor inside that freed space. Fully Undo/Redo-able.
     */
    fun deleteLine(lineIndex: Int, layout: NotebookLayoutResult) {
        val state = _uiState.value
        val result = NotebookLayoutEngine.deleteLines(
            tokens = state.tokens,
            layout = layout,
            lineIndices = setOf(lineIndex),
            lineNotes = state.lineNotes
        )
        if (result.tokens == state.tokens && result.lineNotes == state.lineNotes) return

        pushUndoSnapshot(state)
        _uiState.update {
            it.copy(
                tokens = result.tokens,
                lineNotes = result.lineNotes,
                editingInsertIndex = result.insertIndex,
                activeTargetLineIndex = result.targetLineIndex,
                selectedTokenId = null,
                selectedLineIndices = it.selectedLineIndices - lineIndex,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun deleteSelectedLines(layout: NotebookLayoutResult) {
        val state = _uiState.value
        if (state.selectedLineIndices.isEmpty()) return
        val result = NotebookLayoutEngine.deleteLines(
            tokens = state.tokens,
            layout = layout,
            lineIndices = state.selectedLineIndices,
            lineNotes = state.lineNotes
        )
        if (result.tokens == state.tokens && result.lineNotes == state.lineNotes) return

        pushUndoSnapshot(state)
        _uiState.update {
            it.copy(
                tokens = result.tokens,
                lineNotes = result.lineNotes,
                editingInsertIndex = result.insertIndex,
                activeTargetLineIndex = result.targetLineIndex,
                selectedTokenId = null,
                selectedLineIndices = emptySet(),
                isSelectLinesMode = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    /**
     * Compacts redundant empty lines upward on user request, keeping all remaining content
     * and remapping lineNotes safely. Fully Undo/Redo-able.
     */
    fun compactEmptyLines() {
        val state = _uiState.value
        val (compactedTokens, remappedNotes) = NotebookLayoutEngine.compactEmptyLines(
            tokens = state.tokens,
            lineNotes = state.lineNotes
        )
        if (compactedTokens == state.tokens && remappedNotes == state.lineNotes) return

        pushUndoSnapshot(state)
        _uiState.update {
            it.copy(
                tokens = compactedTokens,
                lineNotes = remappedNotes,
                editingInsertIndex = null,
                activeTargetLineIndex = null,
                selectedTokenId = null,
                selectedLineIndices = emptySet(),
                isSelectLinesMode = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    /**
     * Explicitly resizes ALL existing words on the page (separate from the new-word size preset).
     * Preserves original vector coordinates and stroke quality; fully Undo/Redo-able.
     */
    fun resizeAllTokens(newScale: Float) {
        val state = _uiState.value
        if (state.tokens.none { it.type == WordTokenType.WORD }) return
        val clamped = newScale.coerceIn(0.50f, 1.40f)
        pushUndoSnapshot(state)
        val resized = state.tokens.map { token ->
            if (token.type == WordTokenType.WORD) token.copy(scaleFactor = clamped) else token
        }
        _uiState.update {
            it.copy(
                tokens = resized,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun addNewPage(currentTotalLines: Int): Int {
        val state = _uiState.value
        val updated = NotebookLayoutEngine.tokensForNewPage(
            tokens = state.tokens,
            currentTotalLines = currentTotalLines
        )
        if (updated.size != state.tokens.size) {
            pushUndoSnapshot(state)
            _uiState.update {
                it.copy(
                    tokens = updated,
                    editingInsertIndex = null,
                    activeTargetLineIndex = null,
                    selectedTokenId = null,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
            persistNow()
        }
        val newLineCount = updated.count { it.type == WordTokenType.LINE_BREAK } + 1
        return NotebookLayoutEngine.pageIndexForLine(newLineCount - 1)
    }

    /**
     * Fast-path touch lifecycle handlers used by the layered [WritingPadCanvas].
     * No per-point state emissions occur while the pen is moving on screen.
     */
    fun onPadTouchStart() {
        isTouchingPad = true
        cancelCountdown()
        _liftProgress.value = 0f
        val cur = _uiState.value
        if (cur.isCountingDown || cur.selectedTokenId != null) {
            _uiState.update {
                it.copy(
                    selectedTokenId = null,
                    isCountingDown = false,
                    liftProgress = 0f
                )
            }
        }
    }

    fun onPadTouchCancel() {
        isTouchingPad = false
        _liftProgress.value = 0f
        if (_uiState.value.isCountingDown) {
            _uiState.update { it.copy(isCountingDown = false, liftProgress = 0f) }
        }
    }

    /**
     * Commits one completed stroke atomically on pointer-up (eliminating O(N²) allocations
     * and full-screen Compose recompositions during live writing).
     * Preserves single-point strokes so tiny Arabic dots (nuqta) are never dropped.
     */
    fun onPadStrokeCommitted(
        points: List<VecPoint>,
        colorName: String,
        thicknessName: String,
        autoLiftDelaySec: Float
    ) {
        isTouchingPad = false
        val clean = points.filter { it.x.isFinite() && it.y.isFinite() }
        if (clean.isEmpty()) {
            onPadTouchCancel()
            return
        }
        val committed = VectorStroke(
            points = clean,
            colorName = colorName,
            thicknessName = thicknessName
        )
        _uiState.update { state ->
            state.copy(
                padStrokes = state.padStrokes + committed,
                selectedTokenId = null,
                isCountingDown = false,
                liftProgress = 0f
            )
        }
        scheduleDraftSave()
        if (_uiState.value.activeTool == DrawingTool.PEN) {
            startCountdown(autoLiftDelaySec)
        }
    }

    fun onPadEraseStart(point: VecPoint) {
        if (!point.x.isFinite() || !point.y.isFinite()) return
        isTouchingPad = true
        cancelCountdown()
        _liftProgress.value = 0f
        eraseNearPoint(point)
    }

    fun onPadEraseMove(point: VecPoint) {
        if (!point.x.isFinite() || !point.y.isFinite()) return
        eraseNearPoint(point)
    }

    fun onPadEraseEnd() {
        isTouchingPad = false
        scheduleDraftSave()
    }

    fun onPadStrokeStart(point: VecPoint) {
        if (!point.x.isFinite() || !point.y.isFinite()) return
        if (_uiState.value.activeTool == DrawingTool.ERASER) {
            onPadEraseStart(point)
            return
        }

        isTouchingPad = true
        cancelCountdown()
        _liftProgress.value = 0f
        _uiState.update { state ->
            val newStroke = VectorStroke(
                points = listOf(point),
                colorName = state.activeInkColor.name,
                thicknessName = state.activeThickness.name
            )
            state.copy(
                padStrokes = state.padStrokes + newStroke,
                selectedTokenId = null,
                liftProgress = 0f,
                isCountingDown = false
            )
        }
    }

    fun onPadStrokeMove(point: VecPoint) {
        if (!point.x.isFinite() || !point.y.isFinite()) return
        if (_uiState.value.activeTool == DrawingTool.ERASER) {
            eraseNearPoint(point)
            return
        }

        _uiState.update { state ->
            val strokes = state.padStrokes
            if (strokes.isEmpty()) return@update state
            val last = strokes.last()
            val prev = last.points.lastOrNull()
            if (prev != null) {
                val dx = point.x - prev.x
                val dy = point.y - prev.y
                if (dx * dx + dy * dy < 0.25f) return@update state
            }
            val updatedLast = last.copy(points = last.points + point)
            state.copy(padStrokes = strokes.dropLast(1) + updatedLast)
        }
    }

    fun onPadStrokeEnd(autoLiftDelaySec: Float, finalizedPoints: List<VecPoint>? = null) {
        isTouchingPad = false
        if (!finalizedPoints.isNullOrEmpty() && _uiState.value.activeTool != DrawingTool.ERASER) {
            val clean = finalizedPoints.filter { it.x.isFinite() && it.y.isFinite() }
            if (clean.isNotEmpty()) {
                _uiState.update { state ->
                    val strokes = state.padStrokes
                    if (strokes.isEmpty()) return@update state
                    val updatedLast = strokes.last().copy(points = clean)
                    state.copy(padStrokes = strokes.dropLast(1) + updatedLast)
                }
            }
        }
        scheduleDraftSave()
        if (_uiState.value.activeTool == DrawingTool.ERASER) return
        if (_uiState.value.padStrokes.isEmpty()) return
        startCountdown(autoLiftDelaySec)
    }

    private fun eraseNearPoint(point: VecPoint, radiusPx: Float = 26f) {
        val hadChange = AtomicBoolean(false)
        _uiState.update { state ->
            val remaining = state.padStrokes.filterNot { stroke ->
                stroke.points.any { pt ->
                    hypot((pt.x - point.x).toDouble(), (pt.y - point.y).toDouble()) <= radiusPx
                }
            }
            if (remaining.size == state.padStrokes.size) state
            else {
                hadChange.set(true)
                state.copy(padStrokes = remaining, isCountingDown = false, liftProgress = 0f)
            }
        }
        if (hadChange.get()) {
            _liftProgress.value = 0f
        }
    }

    private fun startCountdown(delaySec: Float) {
        countdownJob?.cancel()
        val totalMs = (delaySec.coerceIn(0.5f, 3.0f) * 1000f).toLong()
        countdownJob = viewModelScope.launch {
            _liftProgress.value = 0f
            _uiState.update { it.copy(isCountingDown = true, liftProgress = 0f) }
            val start = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - start
                val progress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                // Updates ONLY the lightweight progress Canvas flow (zero EditorScreen recomposition!)
                _liftProgress.value = progress
                if (elapsed >= totalMs) break
                delay(16L)
            }
            if (!isTouchingPad &&
                _uiState.value.activeTool == DrawingTool.PEN &&
                _uiState.value.padStrokes.isNotEmpty()
            ) {
                triggerLiftNow()
            } else {
                _liftProgress.value = 0f
                _uiState.update { it.copy(isCountingDown = false, liftProgress = 0f) }
            }
        }
    }

    private fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _liftProgress.value = 0f
    }

    fun clearPad() {
        cancelCountdown()
        _liftProgress.value = 0f
        _uiState.update {
            it.copy(
                padStrokes = emptyList(),
                liftProgress = 0f,
                isCountingDown = false
            )
        }
        persistNow()
    }

    fun clearPage() {
        cancelCountdown()
        val state = _uiState.value
        if (state.tokens.isEmpty() && state.padStrokes.isEmpty()) return
        pushUndoSnapshot(state)
        _uiState.update {
            it.copy(
                tokens = emptyList(),
                padStrokes = emptyList(),
                lineNotes = emptyMap(),
                selectedTokenId = null,
                selectedLineIndices = emptySet(),
                isSelectLinesMode = false,
                editingInsertIndex = null,
                activeTargetLineIndex = null,
                liftProgress = 0f,
                isCountingDown = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun triggerLiftNow() {
        if (_uiState.value.inputMode == InputMode.KEYBOARD) {
            commitKeyboardText()
            return
        }
        // Prevent duplicate word lifts on rapid double-taps or timer/manual race
        if (!isLifting.compareAndSet(false, true)) return
        try {
            cancelCountdown()
            val currentState = _uiState.value
            val strokesToLift = currentState.padStrokes
            if (strokesToLift.isEmpty()) return

            val baselineY = if (padHeightPx > 0f) padHeightPx * WordLifterEngine.PAD_BASELINE_RATIO else null
            // Stamp latestNewWordScale ONLY on the new word — old words remain completely untouched!
            val normalized = WordLifterEngine.normalizeWord(
                strokes = strokesToLift,
                padBaselineY = baselineY,
                tokenScale = latestNewWordScale
            ) ?: return

            val insertIdx = currentState.editingInsertIndex
            val keepTargetLine = currentState.activeTargetLineIndex

            pushUndoSnapshot(currentState)
            val updatedTokens = currentState.tokens.toMutableList()
            val actualInsertIdx: Int?
            val nextInsertIdx: Int?
            val nextTargetLine: Int?
            if (insertIdx != null && insertIdx in 0..updatedTokens.size) {
                updatedTokens.add(insertIdx, normalized.token)
                actualInsertIdx = insertIdx
                // Stay inside the freed/selected line so the user can keep writing multi-word entries!
                if (keepTargetLine != null) {
                    nextInsertIdx = insertIdx + 1
                    nextTargetLine = keepTargetLine
                } else {
                    nextInsertIdx = null
                    nextTargetLine = null
                }
            } else {
                updatedTokens.add(normalized.token)
                actualInsertIdx = null
                nextInsertIdx = null
                nextTargetLine = null
            }

            // Clear pad strokes ONLY after normalization succeeded and updatedTokens is ready
            _uiState.update {
                it.copy(
                    tokens = updatedTokens,
                    padStrokes = emptyList(),
                    editingInsertIndex = nextInsertIdx,
                    activeTargetLineIndex = nextTargetLine,
                    liftProgress = 0f,
                    isCountingDown = false,
                    selectedTokenId = null,
                    activeTool = DrawingTool.PEN,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }

            _liftEvents.tryEmit(
                LiftWordEvent(
                    token = normalized.token,
                    sourcePadRect = normalized.sourceBounds,
                    insertIndex = actualInsertIdx
                )
            )
            persistNow()
        } finally {
            isLifting.set(false)
        }
    }

    fun insertNewLine() {
        val current = _uiState.value
        pushUndoSnapshot(current)
        val lineBreak = LiftedToken(id = UUID.randomUUID().toString(), type = WordTokenType.LINE_BREAK)
        val insertIdx = current.editingInsertIndex
        val updatedTokens = if (insertIdx != null && insertIdx in 0..current.tokens.size) {
            current.tokens.toMutableList().apply { add(insertIdx, lineBreak) }
        } else {
            current.tokens + lineBreak
        }
        _uiState.update {
            it.copy(
                tokens = updatedTokens,
                editingInsertIndex = null,
                activeTargetLineIndex = null,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun insertExtraSpace() {
        val current = _uiState.value
        pushUndoSnapshot(current)
        val space = LiftedToken(id = UUID.randomUUID().toString(), type = WordTokenType.SPACE)
        val insertIdx = current.editingInsertIndex
        val (updatedTokens, nextIdx) = if (insertIdx != null && insertIdx in 0..current.tokens.size) {
            current.tokens.toMutableList().apply { add(insertIdx, space) } to (insertIdx + 1)
        } else {
            (current.tokens + space) to null
        }
        _uiState.update {
            it.copy(
                tokens = updatedTokens,
                editingInsertIndex = if (current.activeTargetLineIndex != null) nextIdx else null,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun deleteSelectedWord() {
        val state = _uiState.value
        val targetId = state.selectedTokenId ?: return
        val removedIdx = state.tokens.indexOfFirst { it.id == targetId }
        if (removedIdx < 0) return
        pushUndoSnapshot(state)
        _uiState.update {
            it.copy(
                tokens = it.tokens.filterNot { token -> token.id == targetId },
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun editSelectedWord(padWidthPx: Float, padHeightPx: Float) {
        val state = _uiState.value
        val targetId = state.selectedTokenId ?: return
        val index = state.tokens.indexOfFirst { it.id == targetId }
        if (index < 0) return
        val token = state.tokens[index]
        if (token.type != WordTokenType.WORD) return

        cancelCountdown()
        pushUndoSnapshot(state)

        if (token.isTypedText) {
            _uiState.update {
                it.copy(
                    tokens = it.tokens.toMutableList().apply { removeAt(index) },
                    inputMode = InputMode.KEYBOARD,
                    keyboardDraft = token.text.orEmpty(),
                    activeInkColor = InkColor.fromName(token.textColorName),
                    activeThickness = StrokeThickness.fromName(token.textThicknessName),
                    editingInsertIndex = index,
                    activeTargetLineIndex = null,
                    selectedTokenId = null,
                    liftProgress = 0f,
                    isCountingDown = false,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
            persistNow()
            return
        }

        val restoredStrokes = WordLifterEngine.denormalizeWordIntoPad(
            token = token,
            padWidthPx = padWidthPx,
            padHeightPx = padHeightPx
        )

        _uiState.update {
            it.copy(
                tokens = it.tokens.toMutableList().apply { removeAt(index) },
                inputMode = InputMode.HANDWRITING,
                padStrokes = restoredStrokes,
                editingInsertIndex = index,
                activeTargetLineIndex = null,
                selectedTokenId = null,
                activeTool = DrawingTool.PEN,
                liftProgress = 0f,
                isCountingDown = false,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _uiState.value
        redoStack.addLast(
            EditorSnapshot(
                tokens = current.tokens,
                lineNotes = current.lineNotes,
                activeTargetLineIndex = current.activeTargetLineIndex,
                editingInsertIndex = current.editingInsertIndex
            )
        )
        val previous = undoStack.removeLast()
        _uiState.update {
            it.copy(
                tokens = previous.tokens,
                lineNotes = previous.lineNotes,
                activeTargetLineIndex = previous.activeTargetLineIndex,
                editingInsertIndex = previous.editingInsertIndex,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _uiState.value
        undoStack.addLast(
            EditorSnapshot(
                tokens = current.tokens,
                lineNotes = current.lineNotes,
                activeTargetLineIndex = current.activeTargetLineIndex,
                editingInsertIndex = current.editingInsertIndex
            )
        )
        val next = redoStack.removeLast()
        _uiState.update {
            it.copy(
                tokens = next.tokens,
                lineNotes = next.lineNotes,
                activeTargetLineIndex = next.activeTargetLineIndex,
                editingInsertIndex = next.editingInsertIndex,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    private fun pushUndoSnapshot(state: EditorUiState) {
        if (undoStack.size >= 40) {
            undoStack.removeFirst()
        }
        undoStack.addLast(
            EditorSnapshot(
                tokens = state.tokens,
                lineNotes = state.lineNotes,
                activeTargetLineIndex = state.activeTargetLineIndex,
                editingInsertIndex = state.editingInsertIndex
            )
        )
        redoStack.clear()
    }

    private fun scheduleDraftSave() {
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(350L)
            val state = _uiState.value
            if (!state.isLoaded) return@launch
            val scrollSnapshot = latestScrollY
            val strokesSnapshot = state.padStrokes
            val idSnapshot = state.notebookId
            runCatching {
                notebookRepository.saveDraftAndScroll(
                    id = idSnapshot,
                    lastScrollY = scrollSnapshot,
                    draftPadStrokes = strokesSnapshot
                )
            }
        }
    }

    fun persistNow() {
        val state = _uiState.value
        if (!state.isLoaded) return
        // Cancel pending debounced draft write so an older job never runs redundantly after a full save
        draftSaveJob?.cancel()
        draftSaveJob = null
        val idSnapshot = state.notebookId
        val titleSnapshot = state.title
        val dirSnapshot = state.direction
        val tokensSnapshot = state.tokens
        val scrollSnapshot = latestScrollY
        val notesSnapshot = state.lineNotes
        val strokesSnapshot = state.padStrokes
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                notebookRepository.updateNotebookContent(
                    id = idSnapshot,
                    title = titleSnapshot,
                    direction = dirSnapshot,
                    tokens = tokensSnapshot,
                    lastScrollY = scrollSnapshot,
                    lineNotes = notesSnapshot,
                    draftPadStrokes = strokesSnapshot
                )
            }
        }
    }

    override fun onCleared() {
        cancelCountdown()
        draftSaveJob?.cancel()
        super.onCleared()
    }

    companion object {
        const val INLINE_SENTINEL: String = "\u200B"
    }

    class Factory(
        private val notebookId: String,
        private val notebookRepository: NotebookRepository,
        private val ledgerRepository: LedgerRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditorViewModel(notebookId, notebookRepository, ledgerRepository) as T
        }
    }
}
