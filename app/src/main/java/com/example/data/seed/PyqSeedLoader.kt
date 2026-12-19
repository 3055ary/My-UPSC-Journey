package com.example.data.seed

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PyqSeedRecord(
    val questionText: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctOption: String,
    val explanation: String,
    val examYear: Int,
    val subjectId: Long,
    val microthemeIds: List<Long>,
    val referenceOrdinal: Int,
    val sourcePdfName: String,
    val sourcePageNumber: Int,
    val verificationStatus: String
) {
    val introducedIn: Int get() = if (sourcePdfName == "Geography 2013-2024.pdf") 7 else 5
}

@Serializable
data class SeedSource(val hash: String, val name: String, val page: Int)

object PyqSeedLoader {
    const val CURRENT_SEED_VERSION = 8
    private val json = Json { ignoreUnknownKeys = true }

    fun sourceVariants(context: Context): Map<String, List<SeedSource>> {
        val raw = context.assets.open("pyq_variants.json").bufferedReader().use { it.readText() }
        return json.decodeFromString<List<List<SeedSource>>>(raw)
            .flatMap { group -> group.map { it.hash to group } }.toMap()
    }

    fun readGroups(context: Context): List<List<PyqSeedRecord>> {
        val raw = context.assets.open("upsc_pyq_seed.json").bufferedReader().use { it.readText() }
        val items = json.decodeFromString<List<PyqSeedRecord>>(raw)
        // Ordinals refer to the full 1,994-question PDF, not the local number within a theme.
        // Zero means a thematic match only, so never collapse unrelated zero entries.
        return items.withIndex().groupBy { (index, item) ->
            item.referenceOrdinal.takeIf { it > 0 } ?: -(index + 1)
        }.values.map { group -> group.map { it.value } }
    }
}
