package com.example.data

import com.example.model.LiftedToken
import com.example.model.Notebook
import com.example.model.VectorStroke
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class NotebookRepository(private val dao: NotebookDao) {

    val allNotebooks: Flow<List<Notebook>> = dao.observeAllNotebooks().map { entities ->
        entities.map { it.toDomain() }
    }

    fun observeNotebook(id: String): Flow<Notebook?> = dao.observeNotebook(id).map { it?.toDomain() }

    suspend fun getNotebook(id: String): Notebook? = dao.getNotebookById(id)?.toDomain()

    suspend fun createNotebook(title: String, direction: WritingDirection): Notebook {
        val now = System.currentTimeMillis()
        val notebook = Notebook(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifEmpty { "دفتر جديد" },
            direction = direction,
            tokens = emptyList(),
            wordCount = 0,
            createdAt = now,
            updatedAt = now
        )
        dao.upsertNotebook(notebook.toEntity())
        return notebook
    }

    suspend fun renameNotebook(id: String, newTitle: String) {
        val existing = dao.getNotebookById(id) ?: return
        val trimmed = newTitle.trim().ifEmpty { existing.title }
        dao.upsertNotebook(
            existing.copy(
                title = trimmed,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateNotebookContent(
        id: String,
        title: String,
        direction: WritingDirection,
        tokens: List<LiftedToken>,
        lastScrollY: Int? = null,
        lineNotes: Map<Int, String>? = null,
        draftPadStrokes: List<VectorStroke>? = null
    ) {
        val existing = dao.getNotebookById(id) ?: return
        val wordCount = tokens.count { it.type == WordTokenType.WORD }
        dao.upsertNotebook(
            existing.copy(
                title = title.trim().ifEmpty { existing.title },
                direction = direction.name,
                tokensJson = VectorSerializer.serialize(tokens),
                wordCount = wordCount,
                updatedAt = System.currentTimeMillis(),
                lastScrollY = lastScrollY ?: existing.lastScrollY,
                lineNotesJson = lineNotes?.let { VectorSerializer.serializeLineNotes(it) } ?: existing.lineNotesJson,
                draftPadJson = draftPadStrokes?.let { VectorSerializer.serializeStrokes(it) } ?: existing.draftPadJson
            )
        )
    }

    suspend fun saveDraftAndScroll(
        id: String,
        lastScrollY: Int,
        draftPadStrokes: List<VectorStroke>
    ) {
        val existing = dao.getNotebookById(id) ?: return
        dao.upsertNotebook(
            existing.copy(
                lastScrollY = lastScrollY.coerceAtLeast(0),
                draftPadJson = VectorSerializer.serializeStrokes(draftPadStrokes)
            )
        )
    }

    suspend fun deleteNotebook(id: String) {
        dao.deleteNotebookById(id)
    }

    private fun NotebookEntity.toDomain(): Notebook {
        val dir = runCatching { WritingDirection.valueOf(direction) }.getOrDefault(WritingDirection.RTL)
        return Notebook(
            id = id,
            title = title,
            direction = dir,
            tokens = VectorSerializer.deserialize(tokensJson),
            wordCount = wordCount,
            createdAt = createdAt,
            updatedAt = updatedAt,
            lastScrollY = lastScrollY,
            lineNotes = VectorSerializer.deserializeLineNotes(lineNotesJson),
            draftPadStrokes = VectorSerializer.deserializeStrokes(draftPadJson),
            customerId = customerId,
            dailyNotebookId = dailyNotebookId
        )
    }

    private fun Notebook.toEntity(): NotebookEntity {
        return NotebookEntity(
            id = id,
            title = title,
            direction = direction.name,
            tokensJson = VectorSerializer.serialize(tokens),
            wordCount = wordCount,
            createdAt = createdAt,
            updatedAt = updatedAt,
            lastScrollY = lastScrollY,
            lineNotesJson = VectorSerializer.serializeLineNotes(lineNotes),
            draftPadJson = VectorSerializer.serializeStrokes(draftPadStrokes),
            customerId = customerId,
            dailyNotebookId = dailyNotebookId
        )
    }
}
