package com.askalsheikh

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

data class QuestionItem(
    val id: String,
    val text: String,
    val timestamp: Long
)

class QuestionStore(context: Context) {

    private val questionsDir = File(context.filesDir, "questions").apply {
        if (!exists()) mkdirs()
    }
    private val random = SecureRandom()

    fun addQuestion(sanitizedText: String): QuestionItem {
        val timestamp = System.currentTimeMillis()
        val rand = 100000 + random.nextInt(900000)
        val id = "${timestamp}_${rand}"
        val file = File(questionsDir, "$id.json")

        val json = JSONObject().apply {
            put("id", id)
            put("text", sanitizedText)
            put("timestamp", timestamp)
        }
        file.writeText(json.toString(), Charsets.UTF_8)
        return QuestionItem(id, sanitizedText, timestamp)
    }

    fun getAllQuestions(): List<QuestionItem> {
        val files = questionsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?: return emptyList()

        return files.mapNotNull { file ->
            try {
                val json = JSONObject(file.readText(Charsets.UTF_8))
                QuestionItem(
                    id = json.optString("id", file.nameWithoutExtension),
                    text = json.optString("text", ""),
                    timestamp = json.optLong("timestamp", 0L)
                )
            } catch (e: Exception) {
                null
            }
        }.sortedBy { it.timestamp }
    }

    fun count(): Int {
        return questionsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.size ?: 0
    }

    fun clearAll() {
        questionsDir.listFiles()?.forEach { it.delete() }
    }
}
