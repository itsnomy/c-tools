package com.ctools.itsnomy.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ClipboardTab {
    CLIPS, NOTES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipboardScreen(dataVersion: Int = 0) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboardManager = remember {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }

    var activeTab by remember { mutableStateOf(ClipboardTab.CLIPS) }
    var currentClipText by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    val clips = remember { mutableStateListOf<ClipItem>().apply { addAll(ClipboardStore.loadClips(context)) } }
    val notes = remember { mutableStateListOf<NoteItem>().apply { addAll(ClipboardStore.loadNotes(context)) } }

    LaunchedEffect(dataVersion) {
        clips.clear()
        clips.addAll(ClipboardStore.loadClips(context))
        notes.clear()
        notes.addAll(ClipboardStore.loadNotes(context))
    }

    var editingNote by remember { mutableStateOf<NoteItem?>(null) }
    var showNoteDialog by remember { mutableStateOf(false) }

    fun readSystemClipboard(autoSave: Boolean = false) {
        val clip = clipboardManager.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
        } else ""
        currentClipText = text
        if (autoSave && text.isNotEmpty() && clips.none { it.text == text }) {
            clips.add(0, ClipItem(text = text))
            ClipboardStore.saveClips(context, clips)
        }
    }

    fun copyToClipboard(text: String) {
        clipboardManager.setPrimaryClip(ClipData.newPlainText("C Tools", text))
        currentClipText = text
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun clearSystemClipboard() {
        clipboardManager.clearPrimaryClip()
        currentClipText = ""
        Toast.makeText(context, "System clipboard cleared", Toast.LENGTH_SHORT).show()
    }

    fun addClip(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val existingIdx = clips.indexOfFirst { it.text == trimmed }
        if (existingIdx >= 0) {
            val existing = clips.removeAt(existingIdx)
            clips.add(0, existing.copy(timestamp = System.currentTimeMillis()))
        } else {
            clips.add(0, ClipItem(text = trimmed))
        }
        ClipboardStore.saveClips(context, clips)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                readSystemClipboard(autoSave = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        readSystemClipboard(autoSave = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header + Sub-tab Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    SubTabChip("Clipboard (${clips.size})", activeTab == ClipboardTab.CLIPS) {
                        activeTab = ClipboardTab.CLIPS
                    }
                    SubTabChip("Notes (${notes.size})", activeTab == ClipboardTab.NOTES) {
                        activeTab = ClipboardTab.NOTES
                    }
                }
            }

            if (activeTab == ClipboardTab.NOTES) {
                Button(
                    onClick = {
                        editingNote = null
                        showNoteDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("+ New Note", fontSize = 12.sp)
                }
            } else {
                OutlinedButton(
                    onClick = { readSystemClipboard(autoSave = true) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Refresh", fontSize = 12.sp)
                }
            }
        }

        // Search
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(if (activeTab == ClipboardTab.CLIPS) "Search clips..." else "Search notes...")
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (activeTab == ClipboardTab.CLIPS) {
            // Current System Clipboard Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Current System Clipboard",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (currentClipText.isNotEmpty()) {
                            Text(
                                "Clear",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { clearSystemClipboard() }
                            )
                        }
                    }
                    Text(
                        text = currentClipText.ifEmpty { "Clipboard is empty" },
                        fontSize = 14.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (currentClipText.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { addClip(currentClipText) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Save Clip", fontSize = 12.sp)
                            }
                            FilledTonalButton(
                                onClick = {
                                    editingNote = NoteItem(
                                        title = currentClipText.lines().firstOrNull()?.take(32) ?: "Clip Note",
                                        body = currentClipText
                                    )
                                    showNoteDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Save as Note", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Clips List
            val filteredClips = remember(clips.toList(), searchQuery) {
                val q = searchQuery.trim().lowercase()
                clips.filter { q.isEmpty() || it.text.lowercase().contains(q) }
                    .sortedWith(compareByDescending<ClipItem> { it.isPinned }.thenByDescending { it.timestamp })
            }

            if (filteredClips.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No saved clips yet. Copy text anywhere and tap Refresh.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredClips, key = { it.id }) { clip ->
                        ClipCard(
                            clip = clip,
                            onCopy = { copyToClipboard(clip.text) },
                            onTogglePin = {
                                val idx = clips.indexOfFirst { it.id == clip.id }
                                if (idx >= 0) {
                                    clips[idx] = clips[idx].copy(isPinned = !clips[idx].isPinned)
                                    ClipboardStore.saveClips(context, clips)
                                }
                            },
                            onSaveAsNote = {
                                editingNote = NoteItem(
                                    title = clip.text.lines().firstOrNull()?.take(32) ?: "Clip Note",
                                    body = clip.text
                                )
                                showNoteDialog = true
                            },
                            onDelete = {
                                clips.removeAll { it.id == clip.id }
                                ClipboardStore.saveClips(context, clips)
                            }
                        )
                    }
                }
            }
        } else {
            // Notes List
            val filteredNotes = remember(notes.toList(), searchQuery) {
                val q = searchQuery.trim().lowercase()
                notes.filter {
                    q.isEmpty() || it.title.lowercase().contains(q) || it.body.lowercase().contains(q)
                }.sortedWith(compareByDescending<NoteItem> { it.isPinned }.thenByDescending { it.updatedAt })
            }

            if (filteredNotes.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No saved notes yet. Tap + New Note to create one.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredNotes, key = { it.id }) { note ->
                        NoteCard(
                            note = note,
                            onEdit = {
                                editingNote = note
                                showNoteDialog = true
                            },
                            onCopy = { copyToClipboard(note.body.ifEmpty { note.title }) },
                            onTogglePin = {
                                val idx = notes.indexOfFirst { it.id == note.id }
                                if (idx >= 0) {
                                    notes[idx] = notes[idx].copy(isPinned = !notes[idx].isPinned)
                                    ClipboardStore.saveNotes(context, notes)
                                }
                            },
                            onDelete = {
                                notes.removeAll { it.id == note.id }
                                ClipboardStore.saveNotes(context, notes)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        NoteEditorDialog(
            initial = editingNote,
            onSave = { title, body ->
                val existingIdx = editingNote?.let { target -> notes.indexOfFirst { it.id == target.id } } ?: -1
                if (existingIdx >= 0) {
                    notes[existingIdx] = notes[existingIdx].copy(
                        title = title.ifBlank { "Untitled" },
                        body = body,
                        updatedAt = System.currentTimeMillis()
                    )
                } else {
                    notes.add(
                        0,
                        NoteItem(
                            title = title.ifBlank { "Untitled" },
                            body = body
                        )
                    )
                }
                ClipboardStore.saveNotes(context, notes)
                showNoteDialog = false
                activeTab = ClipboardTab.NOTES
            },
            onDismiss = { showNoteDialog = false }
        )
    }
}

@Composable
private fun SubTabChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ClipCard(
    clip: ClipItem,
    onCopy: () -> Unit,
    onTogglePin: () -> Unit,
    onSaveAsNote: () -> Unit,
    onDelete: () -> Unit
) {
    val timeStr = remember(clip.timestamp) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(clip.timestamp))
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (if (clip.isPinned) "Pinned • " else "") + timeStr,
                    fontSize = 11.sp,
                    color = if (clip.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (clip.isPinned) FontWeight.Bold else FontWeight.Normal
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (clip.isPinned) "Unpin" else "Pin",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onTogglePin)
                    )
                    Text(
                        "Note",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.clickable(onClick = onSaveAsNote)
                    )
                    Text(
                        "Copy",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onCopy)
                    )
                    Text(
                        "Del",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable(onClick = onDelete)
                    )
                }
            }
            Text(
                text = clip.text,
                fontSize = 14.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun NoteCard(
    note: NoteItem,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val timeStr = remember(note.updatedAt) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(note.updatedAt))
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (if (note.isPinned) "★ " else "") + note.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = timeStr,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (note.body.isNotEmpty()) {
                Text(
                    text = note.body,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (note.isPinned) "Unpin" else "Pin",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onTogglePin)
                    )
                    Text(
                        "Copy",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onCopy)
                    )
                    Text(
                        "Edit",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.clickable(onClick = onEdit)
                    )
                    Text(
                        "Del",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable(onClick = onDelete)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorDialog(
    initial: NoteItem?,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var body by remember { mutableStateOf(initial?.body ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Note" else "Edit Note", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Note content") },
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, body) },
                enabled = title.isNotBlank() || body.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
