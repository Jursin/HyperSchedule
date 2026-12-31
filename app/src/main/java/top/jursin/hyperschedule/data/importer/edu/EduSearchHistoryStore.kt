package top.jursin.hyperschedule.data.importer.edu

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

internal const val EduSearchHistoryPrefsName = "edu_search_history"

class EduSearchHistoryStore private constructor(
    context: Context,
) {
    private val preferences = context.getSharedPreferences(EduSearchHistoryPrefsName, Context.MODE_PRIVATE)

    var entries by mutableStateOf(load())
        private set

    fun reload() {
        entries = load()
    }

    fun record(query: String) {
        val text = query.trim()
        if (text.isEmpty()) return
        val next = (listOf(text) + entries.filterNot { it == text }).take(MAX_ENTRIES)
        if (next == entries) return
        entries = next
        save()
    }

    fun remove(query: String) {
        if (query !in entries) return
        entries = entries - query
        save()
    }

    fun clear() {
        if (entries.isEmpty()) return
        entries = emptyList()
        save()
    }

    private fun save() {
        preferences.edit { putString(KEY, entries.joinToString("\n")) }
    }

    private fun load(): List<String> =
        preferences.getString(KEY, null)
            ?.split('\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            .orEmpty()

    companion object {
        private const val KEY = "queries"
        private const val MAX_ENTRIES = 100

        @SuppressLint("StaticFieldLeak")
        @Volatile private var instance: EduSearchHistoryStore? = null

        fun get(context: Context): EduSearchHistoryStore =
            instance ?: synchronized(this) {
                instance ?: EduSearchHistoryStore(context.applicationContext).also { instance = it }
            }
    }
}
