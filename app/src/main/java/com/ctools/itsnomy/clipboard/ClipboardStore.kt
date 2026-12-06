package com.ctools.itsnomy.clipboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ClipItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false
)

object ClipboardStore {
    private const val PREFS_NAME = "c_tools_clipboard_prefs"
    private const val KEY_CLIPS = "clips_json"
    private const val KEY_NOTES = "notes_json"

    fun loadClips(context: Context): List<ClipItem> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CLIPS, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                ClipItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    text = obj.optString("text", ""),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    isPinned = obj.optBoolean("isPinned", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveClips(context: Context, clips: List<ClipItem>) {
        val arr = JSONArray()
        clips.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("text", c.text)
                    put("timestamp", c.timestamp)
                    put("isPinned", c.isPinned)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CLIPS, arr.toString())
            .apply()
    }

    fun loadNotes(context: Context): List<NoteItem> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_NOTES, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                NoteItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.optString("title", ""),
                    body = obj.optString("body", ""),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                    isPinned = obj.optBoolean("isPinned", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveNotes(context: Context, notes: List<NoteItem>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("body", n.body)
                    put("updatedAt", n.updatedAt)
                    put("isPinned", n.isPinned)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_NOTES, arr.toString())
            .apply()
    }
}
