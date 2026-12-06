package com.ctools.itsnomy.contacts

import android.content.ContentProviderOperation
import android.content.Context
import android.provider.ContactsContract
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ContactEntry(
    val id: Long,
    val name: String,
    val phones: List<String>,
    val emails: List<String>
)

data class LocalBackupInfo(
    val fileName: String,
    val createdAt: String,
    val contactCount: Int
)

object ContactsHelper {

    fun loadContacts(context: Context): List<ContactEntry> {
        return try {
            val resolver = context.contentResolver
            val contactMap = linkedMapOf<Long, MutableContact>()

            // 1. Read display names
            resolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
                ),
                null,
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                if (idIdx >= 0 && nameIdx >= 0) {
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        val name = cursor.getString(nameIdx)?.trim().orEmpty()
                        if (name.isNotEmpty()) {
                            contactMap[id] = MutableContact(id, name)
                        }
                    }
                }
            }

            // 2. Read phone numbers
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (idIdx >= 0 && numIdx >= 0) {
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        val num = cursor.getString(numIdx)?.trim().orEmpty()
                        if (num.isNotEmpty()) {
                            contactMap[id]?.phones?.add(num)
                        }
                    }
                }
            }

            // 3. Read emails
            resolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Email.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Email.ADDRESS
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
                val emailIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                if (idIdx >= 0 && emailIdx >= 0) {
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        val email = cursor.getString(emailIdx)?.trim().orEmpty()
                        if (email.isNotEmpty()) {
                            contactMap[id]?.emails?.add(email)
                        }
                    }
                }
            }

            contactMap.values.map {
                ContactEntry(
                    id = it.id,
                    name = it.name,
                    phones = it.phones.distinct(),
                    emails = it.emails.distinct()
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addContact(
        context: Context,
        name: String,
        phone: String,
        email: String
    ): Boolean {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return false

        val ops = ArrayList<ContentProviderOperation>()
        val rawContactIndex = 0

        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .build()
        )

        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                )
                .withValue(
                    ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                    trimmedName
                )
                .build()
        )

        val trimmedPhone = phone.trim()
        if (trimmedPhone.isNotEmpty()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, trimmedPhone)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )
        }

        val trimmedEmail = email.trim()
        if (trimmedEmail.isNotEmpty()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, trimmedEmail)
                    .withValue(
                        ContactsContract.CommonDataKinds.Email.TYPE,
                        ContactsContract.CommonDataKinds.Email.TYPE_HOME
                    )
                    .build()
            )
        }

        return try {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun toVCard(contacts: List<ContactEntry>): String {
        val sb = StringBuilder()
        contacts.forEach { c ->
            sb.append("BEGIN:VCARD\r\n")
            sb.append("VERSION:3.0\r\n")
            sb.append("FN:").append(escapeVCard(c.name)).append("\r\n")
            sb.append("N:;").append(escapeVCard(c.name)).append(";;;\r\n")
            c.phones.forEach { phone ->
                sb.append("TEL;TYPE=CELL:").append(phone).append("\r\n")
            }
            c.emails.forEach { email ->
                sb.append("EMAIL;TYPE=INTERNET:").append(email).append("\r\n")
            }
            sb.append("END:VCARD\r\n")
        }
        return sb.toString()
    }

    fun parseVCard(vcardText: String): List<ContactEntry> {
        val result = mutableListOf<ContactEntry>()
        val lines = vcardText.replace("\r\n ", "").replace("\n ", "").lines()
        var inCard = false
        var name = ""
        val phones = mutableListOf<String>()
        val emails = mutableListOf<String>()
        var syntheticId = 1L

        for (rawLine in lines) {
            val line = rawLine.trim()
            when {
                line.equals("BEGIN:VCARD", ignoreCase = true) -> {
                    inCard = true
                    name = ""
                    phones.clear()
                    emails.clear()
                }
                line.equals("END:VCARD", ignoreCase = true) -> {
                    if (inCard && name.isNotBlank()) {
                        result.add(ContactEntry(syntheticId++, name, phones.toList(), emails.toList()))
                    }
                    inCard = false
                }
                inCard -> {
                    val colonIdx = line.indexOf(':')
                    if (colonIdx > 0) {
                        val key = line.substring(0, colonIdx).uppercase(Locale.ROOT)
                        val value = unescapeVCard(line.substring(colonIdx + 1).trim())
                        when {
                            key == "FN" -> if (value.isNotEmpty()) name = value
                            key.startsWith("N") && (key == "N" || key.startsWith("N;")) -> {
                                if (name.isEmpty()) {
                                    val parts = value.split(";").filter { it.isNotBlank() }
                                    if (parts.isNotEmpty()) name = parts.reversed().joinToString(" ")
                                }
                            }
                            key == "TEL" || key.startsWith("TEL;") -> {
                                if (value.isNotEmpty()) phones.add(value)
                            }
                            key == "EMAIL" || key.startsWith("EMAIL;") -> {
                                if (value.isNotEmpty()) emails.add(value)
                            }
                        }
                    }
                }
            }
        }
        return result
    }

    fun restoreContacts(
        context: Context,
        toRestore: List<ContactEntry>,
        existing: List<ContactEntry>
    ): Pair<Int, Int> {
        val existingKeys = existing.map {
            "${it.name.lowercase(Locale.ROOT)}|${it.phones.firstOrNull().orEmpty()}"
        }.toHashSet()

        var added = 0
        var skipped = 0
        for (c in toRestore) {
            val key = "${c.name.lowercase(Locale.ROOT)}|${c.phones.firstOrNull().orEmpty()}"
            if (existingKeys.contains(key)) {
                skipped++
                continue
            }
            val ok = addContact(
                context = context,
                name = c.name,
                phone = c.phones.firstOrNull().orEmpty(),
                email = c.emails.firstOrNull().orEmpty()
            )
            if (ok) {
                added++
                existingKeys.add(key)
            } else {
                skipped++
            }
        }
        return added to skipped
    }

    fun saveLocalBackup(context: Context, contacts: List<ContactEntry>): LocalBackupInfo? {
        return try {
            val dir = File(context.filesDir, "contact_backups").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(dir, "contacts_$stamp.vcf")
            file.writeText(toVCard(contacts))
            LocalBackupInfo(
                fileName = file.name,
                createdAt = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date()),
                contactCount = contacts.size
            )
        } catch (_: Exception) {
            null
        }
    }

    fun listLocalBackups(context: Context): List<LocalBackupInfo> {
        val dir = File(context.filesDir, "contact_backups")
        if (!dir.exists()) return emptyList()
        val fmt = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault())
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".vcf") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                val count = parseVCard(file.readText()).size
                LocalBackupInfo(
                    fileName = file.name,
                    createdAt = fmt.format(Date(file.lastModified())),
                    contactCount = count
                )
            } ?: emptyList()
    }

    fun readLocalBackup(context: Context, fileName: String): List<ContactEntry> {
        val file = File(File(context.filesDir, "contact_backups"), fileName)
        if (!file.exists()) return emptyList()
        return parseVCard(file.readText())
    }

    fun deleteLocalBackup(context: Context, fileName: String) {
        File(File(context.filesDir, "contact_backups"), fileName).delete()
    }

    private fun escapeVCard(s: String): String =
        s.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;").replace("\n", "\\n")

    private fun unescapeVCard(s: String): String =
        s.replace("\\n", "\n").replace("\\;", ";").replace("\\,", ",").replace("\\\\", "\\")

    private class MutableContact(
        val id: Long,
        val name: String,
        val phones: MutableList<String> = mutableListOf(),
        val emails: MutableList<String> = mutableListOf()
    )
}
