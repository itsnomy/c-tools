package com.ctools.itsnomy.contacts

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun hasContactsPermissions(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(hasContactsPermissions(context))
    }
    var permissionDenied by remember { mutableStateOf(false) }

    var contacts by remember { mutableStateOf<List<ContactEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var selectedContact by remember { mutableStateOf<ContactEntry?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    fun refreshContacts() {
        if (!hasPermission) return
        scope.launch {
            isLoading = true
            contacts = withContext(Dispatchers.IO) { ContactsHelper.loadContacts(context) }
            isLoading = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = hasContactsPermissions(context)
        hasPermission = granted
        permissionDenied = !granted
        if (granted) refreshContacts()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = hasContactsPermissions(context)
                if (granted != hasPermission) {
                    hasPermission = granted
                    if (granted) permissionDenied = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exportVcfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/vcard")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val vcf = withContext(Dispatchers.Default) { ContactsHelper.toVCard(contacts) }
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(vcf.toByteArray(Charsets.UTF_8))
                        }
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                statusBanner = if (ok) {
                    "Exported ${contacts.size} contacts to .vcf"
                } else {
                    "Failed to export contacts"
                }
            }
        }
    }

    val importVcfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isLoading = true
                val (added, skipped) = withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val parsed = ContactsHelper.parseVCard(text)
                    ContactsHelper.restoreContacts(context, parsed, contacts)
                }
                contacts = withContext(Dispatchers.IO) { ContactsHelper.loadContacts(context) }
                isLoading = false
                statusBanner = "Restored $added contacts ($skipped skipped)"
            }
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) refreshContacts()
    }

    val filtered = remember(contacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) contacts
        else contacts.filter { c ->
            c.name.lowercase().contains(q) ||
                c.phones.any { it.lowercase().contains(q) } ||
                c.emails.any { it.lowercase().contains(q) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(12.dp)
    ) {
        if (!hasPermission) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Contacts Permission Needed",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Allow C Tools to read and write contacts so you can view, add, backup, and restore your contacts.",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.READ_CONTACTS,
                                    Manifest.permission.WRITE_CONTACTS
                                )
                            )
                        }) {
                            Text("Grant Permission")
                        }
                        if (permissionDenied) {
                            OutlinedButton(onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            }) {
                                Text("Open App Settings")
                            }
                        }
                    }
                }
            }
        } else {

        // Top Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Contacts (${contacts.size})",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { showBackupDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Backup / Restore", fontSize = 12.sp)
                }
                Button(
                    onClick = { showAddDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("+ Add", fontSize = 12.sp)
                }
            }
        }

        if (statusBanner != null) {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        statusBanner!!,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "✕",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .clickable { statusBanner = null }
                            .padding(start = 8.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Search box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search name, phone, or email...") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        if (isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (searchQuery.isBlank()) "No contacts found. Tap + Add to create one."
                    else "No contacts match \"$searchQuery\"",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.id }) { contact ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedContact = contact }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = contact.name.firstOrNull()?.uppercase() ?: "?",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.name,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = contact.phones.firstOrNull() ?: contact.emails.firstOrNull() ?: "No details"
                                Text(
                                    text = sub,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showAddDialog) {
        AddContactDialog(
            onSave = { name, phone, email ->
                showAddDialog = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        ContactsHelper.addContactDetailed(context, name, phone, email)
                    }
                    if (result.success) {
                        contacts = withContext(Dispatchers.IO) { ContactsHelper.loadContacts(context) }
                        statusBanner = "Added contact \"${name.trim()}\""
                    } else {
                        hasPermission = hasContactsPermissions(context)
                        statusBanner = result.errorMessage?.let { "Failed to add contact: $it" }
                            ?: "Failed to add contact"
                    }
                }
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (selectedContact != null) {
        ContactDetailDialog(
            contact = selectedContact!!,
            onCopy = { text ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Contact", text))
                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            },
            onDial = { phone ->
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                context.startActivity(intent)
            },
            onDismiss = { selectedContact = null }
        )
    }

    if (showBackupDialog) {
        BackupRestoreDialog(
            context = context,
            contactCount = contacts.size,
            onCreateLocalBackup = {
                scope.launch {
                    val info = withContext(Dispatchers.IO) {
                        ContactsHelper.saveLocalBackup(context, contacts)
                    }
                    statusBanner = if (info != null) {
                        "Saved backup (${info.contactCount} contacts)"
                    } else {
                        "Failed to create backup"
                    }
                }
            },
            onRestoreLocalBackup = { fileName ->
                showBackupDialog = false
                scope.launch {
                    isLoading = true
                    val (added, skipped) = withContext(Dispatchers.IO) {
                        val parsed = ContactsHelper.readLocalBackup(context, fileName)
                        ContactsHelper.restoreContacts(context, parsed, contacts)
                    }
                    contacts = withContext(Dispatchers.IO) { ContactsHelper.loadContacts(context) }
                    isLoading = false
                    statusBanner = "Restored $added contacts ($skipped skipped)"
                }
            },
            onExportVcfFile = {
                showBackupDialog = false
                exportVcfLauncher.launch("contacts_backup.vcf")
            },
            onImportVcfFile = {
                showBackupDialog = false
                importVcfLauncher.launch(arrayOf("text/x-vcard", "text/vcard", "*/*"))
            },
            onDismiss = { showBackupDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddContactDialog(
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Contact", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email Address") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, email) },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ContactDetailDialog(
    contact: ContactEntry,
    onCopy: (String) -> Unit,
    onDial: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(contact.name, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (contact.phones.isEmpty() && contact.emails.isEmpty()) {
                    Text("No phone numbers or email addresses saved.")
                }
                contact.phones.forEach { phone ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Phone", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(phone, fontWeight = FontWeight.Medium)
                            }
                            Row {
                                TextButton(onClick = { onCopy(phone) }) { Text("Copy") }
                                TextButton(onClick = { onDial(phone) }) { Text("Call") }
                            }
                        }
                    }
                }
                contact.emails.forEach { email ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Email", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(email, fontWeight = FontWeight.Medium)
                            }
                            TextButton(onClick = { onCopy(email) }) { Text("Copy") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun BackupRestoreDialog(
    context: Context,
    contactCount: Int,
    onCreateLocalBackup: () -> Unit,
    onRestoreLocalBackup: (String) -> Unit,
    onExportVcfFile: () -> Unit,
    onImportVcfFile: () -> Unit,
    onDismiss: () -> Unit
) {
    var localBackups by remember { mutableStateOf(ContactsHelper.listLocalBackups(context)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Backup & Restore", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("File Export / Import (.vcf)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onExportVcfFile,
                        modifier = Modifier.weight(1f),
                        enabled = contactCount > 0
                    ) {
                        Text("Export .vcf", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onImportVcfFile,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Import .vcf", fontSize = 12.sp)
                    }
                }

                Divider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quick Local Snapshots", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Button(
                        onClick = {
                            onCreateLocalBackup()
                            localBackups = ContactsHelper.listLocalBackups(context)
                        },
                        enabled = contactCount > 0,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Backup Now", fontSize = 12.sp)
                    }
                }

                if (localBackups.isEmpty()) {
                    Text(
                        "No local snapshots yet.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        localBackups.take(4).forEach { b ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(b.createdAt, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Text("${b.contactCount} contacts", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { onRestoreLocalBackup(b.fileName) }) {
                                        Text("Restore", fontSize = 12.sp)
                                    }
                                    TextButton(onClick = {
                                        ContactsHelper.deleteLocalBackup(context, b.fileName)
                                        localBackups = ContactsHelper.listLocalBackups(context)
                                    }) {
                                        Text("Del", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
