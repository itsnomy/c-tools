package com.ctools.itsnomy.contacts

import android.Manifest
import android.accounts.Account
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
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

data class AddContactResult(
    val success: Boolean,
    val errorMessage: String? = null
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
    ): Boolean = addContactDetailed(context, name, phone, email).success

    fun addContactDetailed(
        context: Context,
        name: String,
        phone: String,
        email: String
    ): AddContactResult {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            return AddContactResult(false, "Contact name is required")
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return AddContactResult(false, "Write contacts permission required")
        }

        val trimmedPhone = phone.trim()
        val trimmedEmail = email.trim()
        val targets = collectAccountTargets(context)
        var lastError: String? = null

        for (target in targets) {
            val ops = buildInsertOperations(target, trimmedName, trimmedPhone, trimmedEmail)
            try {
                val results = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
                if (results.isNotEmpty() && results[0].uri != null) {
                    return AddContactResult(true)
                }
                lastError = "Contacts provider returned empty result"
            } catch (_: SecurityException) {
                return AddContactResult(false, "Contacts write permission denied")
            } catch (e: Exception) {
                lastError = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
            }
        }

        return AddContactResult(false, lastError ?: "Unable to save contact")
    }

    private sealed class AccountTarget {
        data class Named(val name: String, val type: String) : AccountTarget()
        object Unspecified : AccountTarget()
        object ExplicitNull : AccountTarget()
    }

    private fun collectAccountTargets(context: Context): List<AccountTarget> {
        val targets = linkedSetOf<AccountTarget>()

        // 1. Respect system default account (Android 16 DefaultAccount, Android 13-15 Settings)
        val defaultAccount = resolveSystemDefaultAccount(context)
        if (defaultAccount != null && defaultAccount.name.isNotBlank() && defaultAccount.type.isNotBlank()) {
            targets.add(AccountTarget.Named(defaultAccount.name, defaultAccount.type))
        }

        // 2. Try device-designated local account (Android 11+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getLocalAccountApi30(context)?.let { (localName, localType) ->
                targets.add(AccountTarget.Named(localName, localType))
            }
        }

        // 3. Try local insert without explicit account, then legacy null pair
        targets.add(AccountTarget.Unspecified)
        targets.add(AccountTarget.ExplicitNull)

        // 4. Fallback to existing writable accounts if provider rejects local/null inserts
        collectWritableDeviceAccounts(context).forEach { (accName, accType) ->
            targets.add(AccountTarget.Named(accName, accType))
        }

        return targets.toList()
    }

    private fun resolveSystemDefaultAccount(context: Context): Account? {
        return try {
            when {
                Build.VERSION.SDK_INT >= 36 -> getDefaultAccountApi36(context.contentResolver)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> getDefaultAccountApi33(context.contentResolver)
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    @RequiresApi(36)
    private fun getDefaultAccountApi36(resolver: ContentResolver): Account? =
        ContactsContract.RawContacts.DefaultAccount.getDefaultAccountForNewContacts(resolver).account

    @Suppress("DEPRECATION")
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun getDefaultAccountApi33(resolver: ContentResolver): Account? =
        ContactsContract.Settings.getDefaultAccount(resolver)

    @RequiresApi(Build.VERSION_CODES.R)
    private fun getLocalAccountApi30(context: Context): Pair<String, String>? {
        return try {
            val localName = ContactsContract.RawContacts.getLocalAccountName(context)?.trim()
            val localType = ContactsContract.RawContacts.getLocalAccountType(context)?.trim()
            if (!localName.isNullOrEmpty() && !localType.isNullOrEmpty()) {
                localName to localType
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun collectWritableDeviceAccounts(context: Context): List<Pair<String, String>> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }

        val readOnlyTypes = hashSetOf<String>()
        val writableTypes = hashSetOf<String>()
        try {
            ContentResolver.getSyncAdapterTypes()
                .filter { it.authority == ContactsContract.AUTHORITY }
                .forEach { adapter ->
                    if (adapter.supportsUploading()) writableTypes.add(adapter.accountType)
                    else readOnlyTypes.add(adapter.accountType)
                }
        } catch (_: Throwable) {
        }

        val discovered = linkedSetOf<Pair<String, String>>()
        val resolver = context.contentResolver

        queryAccountPairs(
            resolver = resolver,
            uri = ContactsContract.Settings.CONTENT_URI,
            nameCol = ContactsContract.Settings.ACCOUNT_NAME,
            typeCol = ContactsContract.Settings.ACCOUNT_TYPE,
            readOnlyCol = null,
            selection = "${ContactsContract.Settings.DATA_SET} IS NULL",
            readOnlyTypes = readOnlyTypes,
            out = discovered
        )
        queryAccountPairs(
            resolver = resolver,
            uri = ContactsContract.RawContacts.CONTENT_URI,
            nameCol = ContactsContract.RawContacts.ACCOUNT_NAME,
            typeCol = ContactsContract.RawContacts.ACCOUNT_TYPE,
            readOnlyCol = ContactsContract.RawContacts.RAW_CONTACT_IS_READ_ONLY,
            selection = "${ContactsContract.RawContacts.DELETED} = 0 AND ${ContactsContract.RawContacts.DATA_SET} IS NULL",
            readOnlyTypes = readOnlyTypes,
            out = discovered
        )

        // Prefer syncable/uploading accounts first, then remaining non-read-only accounts
        return discovered.sortedByDescending { (_, type) -> type in writableTypes }
    }

    private fun queryAccountPairs(
        resolver: ContentResolver,
        uri: android.net.Uri,
        nameCol: String,
        typeCol: String,
        readOnlyCol: String?,
        selection: String?,
        readOnlyTypes: Set<String>,
        out: MutableSet<Pair<String, String>>
    ) {
        val projection = if (readOnlyCol != null) arrayOf(nameCol, typeCol, readOnlyCol) else arrayOf(nameCol, typeCol)
        try {
            resolver.query(uri, projection, selection, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(nameCol)
                val typeIdx = cursor.getColumnIndex(typeCol)
                val roIdx = readOnlyCol?.let { cursor.getColumnIndex(it) } ?: -1
                if (nameIdx < 0 || typeIdx < 0) return
                while (cursor.moveToNext()) {
                    val isReadOnly = roIdx >= 0 && cursor.getInt(roIdx) != 0
                    val accName = cursor.getString(nameIdx)?.trim()
                    val accType = cursor.getString(typeIdx)?.trim()
                    if (!isReadOnly && !accName.isNullOrEmpty() && !accType.isNullOrEmpty() && accType !in readOnlyTypes) {
                        out.add(accName to accType)
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun buildInsertOperations(
        target: AccountTarget,
        name: String,
        phone: String,
        email: String
    ): ArrayList<ContentProviderOperation> {
        val ops = ArrayList<ContentProviderOperation>()
        val rawContactIndex = 0

        val rawBuilder = ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
        when (target) {
            is AccountTarget.Named -> {
                rawBuilder
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, target.name)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, target.type)
            }
            AccountTarget.Unspecified -> {
                rawBuilder.withValue(
                    ContactsContract.RawContacts.AGGREGATION_MODE,
                    ContactsContract.RawContacts.AGGREGATION_MODE_DEFAULT
                )
            }
            AccountTarget.ExplicitNull -> {
                rawBuilder
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
            }
        }
        ops.add(rawBuilder.build())

        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                )
                .withValue(
                    ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                    name
                )
                .build()
        )

        if (phone.isNotEmpty()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )
        }

        if (email.isNotEmpty()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawContactIndex)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                    .withValue(
                        ContactsContract.CommonDataKinds.Email.TYPE,
                        ContactsContract.CommonDataKinds.Email.TYPE_HOME
                    )
                    .build()
            )
        }

        return ops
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
