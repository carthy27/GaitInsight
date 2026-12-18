package com.gaitinsight.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import java.io.File

/**
 * Stores daily checks as a small JSON file in the app's private storage.
 * A year of daily checks is well under 1 MB, so a database isn't needed yet.
 * Writes go to a temp file first so a crash can't leave a half-written history.
 */
class SessionRepository(private val file: File, private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        File(context.filesDir, "sessions.json"),
        context.getSharedPreferences("settings", Context.MODE_PRIVATE),
    )

    @Synchronized
    fun all(): List<SessionRecord> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            List(array.length()) { SessionRecord.fromJson(array.getJSONObject(it)) }.sortedBy { it.timestampMs }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun add(record: SessionRecord) = write(all() + record)

    @Synchronized
    fun delete(id: Long) = write(all().filterNot { it.id == id })

    /** Deletes every saved check and setting. */
    @Synchronized
    fun deleteEverything() {
        file.delete()
        prefs.edit().clear().apply()
    }

    private fun write(records: List<SessionRecord>) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(JSONArray(records.map { it.toJson() }).toString())
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    var heightCm: Int?
        get() = prefs.getInt(KEY_HEIGHT, 0).takeIf { it > 0 }
        set(value) = prefs.edit().putInt(KEY_HEIGHT, value ?: 0).apply()

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING, value).apply()

    private companion object {
        const val KEY_HEIGHT = "height_cm"
        const val KEY_ONBOARDING = "onboarding_done"
    }
}
