package com.askalsheikh

import android.content.Context
import org.json.JSONObject
import java.io.File

data class AppSettings(
    val sheikhName: String = "الشيخ",
    val lectureTitle: String = "",
    val lectureStartTime: Long = System.currentTimeMillis()
)

class SettingsStore(context: Context) {

    private val settingsFile = File(context.filesDir, "settings.json")
    private val lock = Any()

    fun load(): AppSettings = synchronized(lock) {
        if (!settingsFile.exists()) {
            val defaults = AppSettings()
            save(defaults)
            return defaults
        }
        return try {
            val json = JSONObject(settingsFile.readText(Charsets.UTF_8))
            AppSettings(
                sheikhName = json.optString("sheikhName", "الشيخ"),
                lectureTitle = json.optString("lectureTitle", ""),
                lectureStartTime = json.optLong("lectureStartTime", System.currentTimeMillis())
            )
        } catch (e: Exception) {
            AppSettings()
        }
    }

    fun save(settings: AppSettings) = synchronized(lock) {
        val json = JSONObject().apply {
            put("sheikhName", settings.sheikhName)
            put("lectureTitle", settings.lectureTitle)
            put("lectureStartTime", settings.lectureStartTime)
        }
        val tempFile = File(settingsFile.parentFile, "settings.json.tmp")
        tempFile.writeText(json.toString(), Charsets.UTF_8)
        tempFile.renameTo(settingsFile)
    }

    fun resetLectureStartTime() {
        val current = load()
        save(current.copy(lectureStartTime = System.currentTimeMillis()))
    }
}
