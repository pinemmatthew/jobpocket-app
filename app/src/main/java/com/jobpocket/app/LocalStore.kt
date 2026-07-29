package com.jobpocket.app

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("jobpocket", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun load(): AppState = runCatching {
        prefs.getString("state", null)?.let { json.decodeFromString<AppState>(it) }
    }.getOrNull() ?: AppState()

    fun save(state: AppState) {
        prefs.edit().putString("state", json.encodeToString(state)).apply()
    }
}
