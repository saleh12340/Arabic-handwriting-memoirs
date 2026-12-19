package com.example.ui.viewmodel

import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.NotebookRepository
import com.example.engine.WordLifterEngine
import com.example.model.InkColor
import com.example.model.LiftedToken
import com.example.model.Notebook
import com.example.model.StrokeThickness
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WordTokenType
import com.example.model.WritingDirection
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

data class LiftWordEvent(
    val token: LiftedToken,
    val sourcePadRect: Rect,
    val insertIndex: Int?
)

data class EditorUiState(
    val notebookId: String = "",
    val title: String = "",
    val direction: WritingDirection = WritingDirection.LTR,
    val tokens: List<LiftedToken> = emptyList(),
    val padStrokes: List<VectorStroke> = emptyList(),
    val activeInkColor: InkColor = InkColor.BLACK,
    val activeThickness: StrokeThickness = StrokeThickness.MEDIUM,
    val selectedTokenId: String? = null,
    val editingInsertIndex: Int? = null,
    val liftProgress: Float = 0f,
    val isCountingDown: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isLoaded: Boolean = false
)

class EditorViewModel(
    private val notebookId: String,
    private val notebookRepository: NotebookRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState(notebookId = notebookId))
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _liftEvents = MutableSharedFlow<LiftWordEvent>(extraBufferCapacity = 16)
    val liftEvents: SharedFlow<LiftWordEvent> = _liftEvents.asSharedFlow()

    private val undoStack = ArrayDeque<List<LiftedToken>>()
    private val redoStack = ArrayDeque<List<LiftedToken>>()
    private var createdAt: Long = System.currentTimeMillis()
    private var countdownJob: Job? = null
    private var isTouchingPad = false
    private var padHeightPx: Float = 0f

    fun updatePadHeight(heightPx: Float) {
        if (heightPx > 0f) padHeightPx = heightPx
    }

    init {
        viewModelScope.launch {
            val loaded = notebookRepository.getNotebook(notebookId)
            if (loaded != null) {
                createdAt = loaded.createdAt
                _uiState.update {
                    it.copy(
                        title = loaded.title,
                        direction = loaded.direction,
                        tokens = loaded.tokens,
                        isLoaded = true
                    )
                }
            } else {
                _uiState.update { it.copy(isLoaded = true) }
            }
        }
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
            updatedAt = System.currentTimeMillis()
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

    fun selectInkColor(color: InkColor) {
        _uiState.update { it.copy(activeInkColor = color) }
    }

    fun selectThickness(thickness: StrokeThickness) {
        _uiState.update { it.copy(activeThickness = thickness) }
    }

    fun selectToken(tokenId: String?) {
        _uiState.update { state ->
            state.copy(selectedTokenId = if (state.selectedTokenId == tokenId) null else tokenId)
        }
    }

    fun onPadStrokeStart(point: VecPoint) {
        isTouchingPad = true
        cancelCountdown()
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
        _uiState.update { state ->
            val strokes = state.padStrokes
            if (strokes.isEmpty()) return@update state
            val last = strokes.last()
            val prev = last.points.lastOrNull()
            if (prev != null) {
                val dx = point.x - prev.x
                val dy = point.y - prev.y
                if (dx * dx + dy * dy < 2.25f) return@update state
            }
            val updatedLast = last.copy(points = last.points + point)
            state.copy(padStrokes = strokes.dropLast(1) + updatedLast)
        }
    }

    fun onPadStrokeEnd(autoLiftDelaySec: Float) {
        isTouchingPad = false
        if (_uiState.value.padStrokes.isEmpty()) return
        startCountdown(autoLiftDelaySec)
    }

    private fun startCountdown(delaySec: Float) {
        countdownJob?.cancel()
        val totalMs = (delaySec.coerceIn(0.5f, 3.0f) * 1000f).toLong()
        countdownJob = viewModelScope.launch {
            _uiState.update { it.copy(isCountingDown = true, liftProgress = 0f) }
            val start = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - start
                val progress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                _uiState.update { it.copy(liftProgress = progress) }
                if (elapsed >= totalMs) break
                delay(16L)
            }
            if (!isTouchingPad && _uiState.value.padStrokes.isNotEmpty()) {
                triggerLiftNow()
            } else {
                _uiState.update { it.copy(isCountingDown = false, liftProgress = 0f) }
            }
        }
    }

    private fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
    }

    fun clearPad() {
        cancelCountdown()
        _uiState.update {
            it.copy(
                padStrokes = emptyList(),
                editingInsertIndex = null,
                liftProgress = 0f,
                isCountingDown = false
            )
        }
    }

    fun triggerLiftNow() {
        cancelCountdown()
        val currentState = _uiState.value
        val strokesToLift = currentState.padStrokes
        if (strokesToLift.isEmpty()) return

        val baselineY = if (padHeightPx > 0f) padHeightPx * WordLifterEngine.PAD_BASELINE_RATIO else null
        val normalized = WordLifterEngine.normalizeWord(strokesToLift, padBaselineY = baselineY) ?: return
        val insertIdx = currentState.editingInsertIndex

        pushUndoSnapshot(currentState.tokens)
        val updatedTokens = currentState.tokens.toMutableList()
        val actualInsertIdx = if (insertIdx != null && insertIdx in 0..updatedTokens.size) {
            updatedTokens.add(insertIdx, normalized.token)
            insertIdx
        } else {
            updatedTokens.add(normalized.token)
            null
        }

        // Clear bottom pad immediately so the user can keep writing without delay
        _uiState.update {
            it.copy(
                tokens = updatedTokens,
                padStrokes = emptyList(),
                editingInsertIndex = null,
                liftProgress = 0f,
                isCountingDown = false,
                selectedTokenId = null,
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
    }

    fun insertNewLine() {
        val current = _uiState.value
        pushUndoSnapshot(current.tokens)
        val lineBreak = LiftedToken(id = UUID.randomUUID().toString(), type = WordTokenType.LINE_BREAK)
        _uiState.update {
            it.copy(
                tokens = it.tokens + lineBreak,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun insertExtraSpace() {
        val current = _uiState.value
        pushUndoSnapshot(current.tokens)
        val space = LiftedToken(id = UUID.randomUUID().toString(), type = WordTokenType.SPACE)
        _uiState.update {
            it.copy(
                tokens = it.tokens + space,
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
        pushUndoSnapshot(state.tokens)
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
        pushUndoSnapshot(state.tokens)
        val restoredStrokes = WordLifterEngine.denormalizeWordIntoPad(
            token = token,
            padWidthPx = padWidthPx,
            padHeightPx = padHeightPx
        )

        _uiState.update {
            it.copy(
                tokens = it.tokens.toMutableList().apply { removeAt(index) },
                padStrokes = restoredStrokes,
                editingInsertIndex = index,
                selectedTokenId = null,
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
        val currentTokens = _uiState.value.tokens
        redoStack.addLast(currentTokens)
        val previous = undoStack.removeLast()
        _uiState.update {
            it.copy(
                tokens = previous,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val currentTokens = _uiState.value.tokens
        undoStack.addLast(currentTokens)
        val next = redoStack.removeLast()
        _uiState.update {
            it.copy(
                tokens = next,
                selectedTokenId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistNow()
    }

    private fun pushUndoSnapshot(tokens: List<LiftedToken>) {
        if (undoStack.size >= 40) {
            undoStack.removeFirst()
        }
        undoStack.addLast(tokens)
        redoStack.clear()
    }

    private fun persistNow() {
        val state = _uiState.value
        viewModelScope.launch {
            notebookRepository.updateNotebookContent(
                id = state.notebookId,
                title = state.title,
                direction = state.direction,
                tokens = state.tokens
            )
        }
    }

    override fun onCleared() {
        cancelCountdown()
        super.onCleared()
    }

    class Factory(
        private val notebookId: String,
        private val notebookRepository: NotebookRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditorViewModel(notebookId, notebookRepository) as T
        }
    }
}
