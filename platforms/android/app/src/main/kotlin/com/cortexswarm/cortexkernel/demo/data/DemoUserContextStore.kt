package com.cortexswarm.cortexkernel.demo.data

import android.content.Context

/** Demo-only persisted user context (not part of the orchestration SDK). */
class DemoUserContextStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(note: String) {
        prefs.edit().putString(KEY_NOTE, note.trim()).apply()
    }

    fun load(): String? = prefs.getString(KEY_NOTE, null)?.takeIf { it.isNotEmpty() }

    companion object {
        private const val PREFS_NAME = "cortexkernel_demo_user_context"
        private const val KEY_NOTE = "note"
    }
}
