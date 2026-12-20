package com.example.data

import com.example.model.LiftedToken
import com.example.model.VectorStroke
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

object VectorSerializer {
    private val moshi: Moshi = Moshi.Builder().build()

    private val tokenListType = Types.newParameterizedType(List::class.java, LiftedToken::class.java)
    private val tokenAdapter: JsonAdapter<List<LiftedToken>> = moshi.adapter(tokenListType)

    private val strokeListType = Types.newParameterizedType(List::class.java, VectorStroke::class.java)
    private val strokeAdapter: JsonAdapter<List<VectorStroke>> = moshi.adapter(strokeListType)

    private val lineNotesType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        String::class.java
    )
    private val lineNotesAdapter: JsonAdapter<Map<String, String>> = moshi.adapter(lineNotesType)

    private fun sanitizeStroke(stroke: com.example.model.VectorStroke): com.example.model.VectorStroke {
        val cleanPoints = stroke.points.filter { it.x.isFinite() && it.y.isFinite() }
        return stroke.copy(points = cleanPoints)
    }

    private fun sanitizeToken(token: com.example.model.LiftedToken): com.example.model.LiftedToken {
        val cleanText = token.text?.takeIf { it.isNotBlank() }
        return token.copy(
            strokes = if (cleanText != null) emptyList() else token.strokes.map(::sanitizeStroke).filter { it.points.isNotEmpty() },
            width = if (token.width.isFinite()) token.width else 0f,
            height = if (token.height.isFinite()) token.height else 0f,
            baselineRatio = if (token.baselineRatio.isFinite()) token.baselineRatio else 1f,
            scaleFactor = if (token.scaleFactor.isFinite()) token.scaleFactor else 0.78f,
            text = cleanText
        )
    }

    fun serialize(tokens: List<LiftedToken>): String {
        val clean = tokens.map(::sanitizeToken)
        return runCatching { tokenAdapter.toJson(clean) }.getOrNull() ?: "[]"
    }

    fun deserialize(json: String): List<LiftedToken> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            (tokenAdapter.fromJson(json) ?: emptyList()).map(::sanitizeToken)
        }.getOrDefault(emptyList())
    }

    fun serializeStrokes(strokes: List<VectorStroke>): String {
        val clean = strokes.map(::sanitizeStroke).filter { it.points.isNotEmpty() }
        return runCatching { strokeAdapter.toJson(clean) }.getOrNull() ?: "[]"
    }

    fun deserializeStrokes(json: String): List<VectorStroke> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            (strokeAdapter.fromJson(json) ?: emptyList()).map(::sanitizeStroke).filter { it.points.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    fun serializeLineNotes(notes: Map<Int, String>): String {
        val stringMap = notes.entries
            .filter { it.value.isNotBlank() }
            .associate { it.key.toString() to it.value.trim() }
        return runCatching { lineNotesAdapter.toJson(stringMap) }.getOrNull() ?: "{}"
    }

    fun deserializeLineNotes(json: String): Map<Int, String> {
        if (json.isBlank()) return emptyMap()
        return runCatching {
            val raw = lineNotesAdapter.fromJson(json) ?: emptyMap()
            raw.mapNotNull { (k, v) ->
                val idx = k.toIntOrNull()
                if (idx != null && v.isNotBlank()) idx to v else null
            }.toMap()
        }.getOrDefault(emptyMap())
    }
}
