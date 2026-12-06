package com.ctools.itsnomy.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.ctools.itsnomy.clipboard.ClipItem
import com.ctools.itsnomy.clipboard.ClipboardStore
import com.ctools.itsnomy.clipboard.NoteItem
import com.ctools.itsnomy.contacts.ContactEntry
import com.ctools.itsnomy.contacts.ContactsHelper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FullBackupSummary(
    val calcHistoryCount: Int,
    val clipsCount: Int,
    val notesCount: Int,
    val contactsCount: Int,
    val contactsSkippedPermission: Boolean
)

object FullBackupManager {

    private const val CAL_PREFS = "c_tools_calendar_prefs"
    private const val KEY_REGION_ID = "hijri_region_id"
    private const val KEY_OFFSET_DAYS = "hijri_offset_days"

    fun exportAllToJson(context: Context): Pair<String, FullBackupSummary> {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("package", "com.ctools.itsnomy")

        // 1. Theme settings
        val theme = AppSettingsStore.loadThemeConfig(context)
        root.put(
            "appSettings",
            JSONObject().apply {
                put("themeMode", theme.themeMode.name)
                put("accent", theme.accent.name)
            }
        )

        // 2. Calculator history
        val calcHistory = AppSettingsStore.loadCalcHistory(context)
        val calcArr = JSONArray()
        calcHistory.forEach { (expr, res) ->
            calcArr.put(JSONObject().apply {
                put("expr", expr)
                put("res", res)
            })
        }
        root.put("calculatorHistory", calcArr)

        // 3. Calendar settings
        val calPrefs = context.getSharedPreferences(CAL_PREFS, Context.MODE_PRIVATE)
        root.put(
            "calendarSettings",
            JSONObject().apply {
                put("regionId", calPrefs.getString(KEY_REGION_ID, "pk") ?: "pk")
                put("offsetDays", calPrefs.getInt(KEY_OFFSET_DAYS, -1))
            }
        )

        // 4. Clipboard & Notes
        val clips = ClipboardStore.loadClips(context)
        val clipsArr = JSONArray()
        clips.forEach { c ->
            clipsArr.put(JSONObject().apply {
                put("id", c.id)
                put("text", c.text)
                put("timestamp", c.timestamp)
                put("isPinned", c.isPinned)
            })
        }
        root.put("clipboardClips", clipsArr)

        val notes = ClipboardStore.loadNotes(context)
        val notesArr = JSONArray()
        notes.forEach { n ->
            notesArr.put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("body", n.body)
                put("updatedAt", n.updatedAt)
                put("isPinned", n.isPinned)
            })
        }
        root.put("clipboardNotes", notesArr)

        // 5. Contacts (if permission granted)
        val canReadContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        val contacts = if (canReadContacts) ContactsHelper.loadContacts(context) else emptyList()
        val contactsArr = JSONArray()
        contacts.forEach { contact ->
            contactsArr.put(JSONObject().apply {
                put("name", contact.name)
                put("phones", JSONArray(contact.phones))
                put("emails", JSONArray(contact.emails))
            })
        }
        root.put("contacts", contactsArr)

        val summary = FullBackupSummary(
            calcHistoryCount = calcHistory.size,
            clipsCount = clips.size,
            notesCount = notes.size,
            contactsCount = contacts.size,
            contactsSkippedPermission = !canReadContacts
        )
        return root.toString(2) to summary
    }

    fun restoreAllFromJson(context: Context, jsonText: String): FullBackupSummary {
        val root = JSONObject(jsonText)

        // 1. Theme settings
        root.optJSONObject("appSettings")?.let { s ->
            val mode = ThemeMode.values().firstOrNull { it.name == s.optString("themeMode") }
                ?: ThemeMode.SYSTEM
            val accent = AccentPreset.values().firstOrNull { it.name == s.optString("accent") }
                ?: AccentPreset.BLUE
            AppSettingsStore.saveThemeConfig(context, AppThemeConfig(mode, accent))
        }

        // 2. Calculator history
        var calcCount = 0
        root.optJSONArray("calculatorHistory")?.let { arr ->
            val list = (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val expr = obj.optString("expr", "")
                val res = obj.optString("res", "")
                if (expr.isNotEmpty()) expr to res else null
            }
            AppSettingsStore.saveCalcHistory(context, list)
            calcCount = list.size
        }

        // 3. Calendar settings
        root.optJSONObject("calendarSettings")?.let { cal ->
            context.getSharedPreferences(CAL_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_REGION_ID, cal.optString("regionId", "pk"))
                .putInt(KEY_OFFSET_DAYS, cal.optInt("offsetDays", -1))
                .apply()
        }

        // 4. Clipboard & Notes
        var clipsCount = 0
        root.optJSONArray("clipboardClips")?.let { arr ->
            val list = (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val text = obj.optString("text", "")
                if (text.isEmpty()) null else ClipItem(
                    id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                    text = text,
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    isPinned = obj.optBoolean("isPinned", false)
                )
            }
            ClipboardStore.saveClips(context, list)
            clipsCount = list.size
        }

        var notesCount = 0
        root.optJSONArray("clipboardNotes")?.let { arr ->
            val list = (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = obj.optString("title", "")
                val body = obj.optString("body", "")
                if (title.isEmpty() && body.isEmpty()) null else NoteItem(
                    id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                    title = title,
                    body = body,
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                    isPinned = obj.optBoolean("isPinned", false)
                )
            }
            ClipboardStore.saveNotes(context, list)
            notesCount = list.size
        }

        // 5. Contacts
        var contactsRestored = 0
        val canWriteContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        val contactsArr = root.optJSONArray("contacts")
        var skippedPermission = false
        if (contactsArr != null && contactsArr.length() > 0) {
            if (canWriteContacts) {
                val parsed = (0 until contactsArr.length()).mapNotNull { i ->
                    val obj = contactsArr.optJSONObject(i) ?: return@mapNotNull null
                    val name = obj.optString("name", "").trim()
                    if (name.isEmpty()) return@mapNotNull null
                    val phonesArr = obj.optJSONArray("phones")
                    val phones = if (phonesArr != null) {
                        (0 until phonesArr.length()).mapNotNull { phonesArr.optString(it).takeIf { p -> p.isNotBlank() } }
                    } else emptyList()
                    val emailsArr = obj.optJSONArray("emails")
                    val emails = if (emailsArr != null) {
                        (0 until emailsArr.length()).mapNotNull { emailsArr.optString(it).takeIf { e -> e.isNotBlank() } }
                    } else emptyList()
                    ContactEntry(i.toLong() + 1L, name, phones, emails)
                }
                val existing = ContactsHelper.loadContacts(context)
                val (added, _) = ContactsHelper.restoreContacts(context, parsed, existing)
                contactsRestored = added
            } else {
                skippedPermission = true
            }
        }

        return FullBackupSummary(
            calcHistoryCount = calcCount,
            clipsCount = clipsCount,
            notesCount = notesCount,
            contactsCount = contactsRestored,
            contactsSkippedPermission = skippedPermission
        )
    }

    fun defaultBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "ctools_full_backup_$stamp.json"
    }

    fun saveInternalSnapshot(context: Context): File? {
        return try {
            val dir = File(context.filesDir, "full_backups").apply { mkdirs() }
            val file = File(dir, defaultBackupFileName())
            val (json, _) = exportAllToJson(context)
            file.writeText(json)
            file
        } catch (_: Exception) {
            null
        }
    }
}
