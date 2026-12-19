package com.example.data

import com.example.model.LiftedToken
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

object VectorSerializer {
    private val moshi: Moshi = Moshi.Builder().build()
    private val tokenListType = Types.newParameterizedType(List::class.java, LiftedToken::class.java)
    private val adapter: JsonAdapter<List<LiftedToken>> = moshi.adapter(tokenListType)

    fun serialize(tokens: List<LiftedToken>): String {
        return adapter.toJson(tokens) ?: "[]"
    }

    fun deserialize(json: String): List<LiftedToken> {
        if (json.isBlank()) return emptyList()
        return runCatching { adapter.fromJson(json) ?: emptyList() }.getOrDefault(emptyList())
    }
}
