package com.example.data.seed

import kotlinx.serialization.Serializable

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
    val sourcePdfName: String,
    val sourcePageNumber: Int,
    val verificationStatus: String,
    // v5: Reasoning seed enrichment (all optional so older seeds still decode)
    val topicName: String = "",
    val examName: String = "UPSC",
    val examCategory: String = "UPSC",
    val examTag: String = ""
)
