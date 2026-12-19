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

    fun serialize(tokens: List<LiftedToken>): String {
        return tokenAdapter.toJson(tokens) ?: "[]"
    }

    fun deserialize(json: String): List<LiftedToken> {
        if (json.isBlank()) return emptyList()
        return runCatching { tokenAdapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }

    fun serializeStrokes(strokes: List<VectorStroke>): String {
        return strokeAdapter.toJson(strokes) ?: "[]"
    }

    fun deserializeStrokes(json: String): List<VectorStroke> {
        if (json.isBlank()) return emptyList()
        return runCatching { strokeAdapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }

    fun serializeLineNotes(notes: Map<Int, String>): String {
        val stringMap = notes.entries
            .filter { it.value.isNotBlank() }
            .associate { it.key.toString() to it.value.trim() }
        return lineNotesAdapter.toJson(stringMap) ?: "{}"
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
