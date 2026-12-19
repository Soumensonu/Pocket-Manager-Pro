package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.NoteEntity
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily

private val NoteBg = Color(0xFF0B1A16)
private val NoteCard = Color(0xFF102620)
private val NoteBorder = Color(0xFF21463B)
private val NoteMint = Color(0xFF52E0A1)
private val NoteMintSoft = Color(0xFFA7EED0)
private val NoteCoral = Color(0xFFFF7A6E)

fun noteWordCount(text: String): Int {
    val t = text.trim()
    if (t.isEmpty()) return 0
    return t.split(Regex("\\s+")).size
}

/**
 * Compact pill chip displayed on transaction cards whenever linkedNoteId != null.
 * Keeps cards uncluttered even for 100+ word notes.
 */
@Composable
fun LinkedNoteCardChip(
    label: String = "Linked Note",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(NoteCard)
            .border(1.dp, NoteMint.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Description,
            contentDescription = "Linked note attached",
            tint = NoteMint,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.5.sp,
            color = NoteMint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Dark-emerald dialog allowing the user to search/pick an existing Note from the Notes module
 * or jump straight into creating a new long note.
 */
@Composable
fun LinkNotePickerDialog(
    open: Boolean,
    notes: List<NoteEntity>,
    currentLinkedNoteId: Int?,
    onDismiss: () -> Unit,
    onSelectNote: (Int?) -> Unit,
    onCreateNew: () -> Unit
) {
    if (!open) return

    var query by remember { mutableStateOf("") }
    val filtered = remember(notes, query) {
        val q = query.trim().lowercase()
        notes
            .filter { !it.isArchived }
            .filter { n ->
                q.isEmpty() ||
                    n.title.lowercase().contains(q) ||
                    n.content.lowercase().contains(q) ||
                    n.tagsCsv.lowercase().contains(q)
            }
            .sortedWith(compareByDescending<NoteEntity> { it.id == currentLinkedNoteId }.thenByDescending { it.isPinned }.thenByDescending { it.updatedAt })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoteBg,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Text(
                text = "Link Note to Transaction",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search notes...", color = NoteMintSoft.copy(alpha = 0.55f), fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NoteMint, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NoteMint,
                        unfocusedBorderColor = NoteBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = NoteMint
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        onDismiss()
                        onCreateNew()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NoteMint.copy(alpha = 0.16f),
                        contentColor = NoteMint
                    ),
                    border = BorderStroke(1.dp, NoteMint.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("link_note_create_new_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create New Long Note", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }

                if (currentLinkedNoteId != null) {
                    TextButton(
                        onClick = {
                            onSelectNote(null)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("link_note_unlink_btn")
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, tint = NoteCoral, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove Linked Note", fontFamily = PlusJakartaFontFamily, color = NoteCoral, fontSize = 12.sp)
                    }
                }

                if (filtered.isEmpty()) {
                    Text(
                        text = if (query.isBlank()) "No notes saved yet. Tap Create New Long Note above." else "No notes match \"$query\".",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = NoteMintSoft.copy(alpha = 0.7f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { note ->
                            val isSelected = note.id == currentLinkedNoteId
                            val wc = noteWordCount(note.content)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) NoteMint.copy(alpha = 0.14f) else NoteCard)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) NoteMint else NoteBorder,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        onSelectNote(note.id)
                                        onDismiss()
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.Description,
                                    contentDescription = note.title,
                                    tint = if (isSelected) NoteMint else NoteMintSoft.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = note.title,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val snippet = note.content.replace("\n", " ").trim()
                                    if (snippet.isNotBlank()) {
                                        Text(
                                            text = "$wc words · $snippet",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 10.5.sp,
                                            color = NoteMintSoft.copy(alpha = 0.72f),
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
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close", fontFamily = PlusJakartaFontFamily, color = NoteMintSoft)
            }
        }
    )
}

/**
 * Full dark-emerald reader/editor dialog for creating a new note or reading/editing
 * a linked long note (100+ words) straight from TransactionDetailSheet or QuickAddModal.
 */
@Composable
fun NoteReaderEditorDialog(
    open: Boolean,
    existingNote: NoteEntity?,
    initialTitleSuggestion: String = "",
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, tagsCsv: String) -> Unit,
    onUnlink: (() -> Unit)? = null
) {
    if (!open) return

    var title by remember(existingNote?.id, open) {
        mutableStateOf(existingNote?.title ?: initialTitleSuggestion)
    }
    var content by remember(existingNote?.id, open) {
        mutableStateOf(existingNote?.content ?: "")
    }
    var tags by remember(existingNote?.id, open) {
        mutableStateOf(existingNote?.tagsCsv ?: "")
    }
    val wc = remember(content) { noteWordCount(content) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoteBg,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existingNote != null) "Linked Note" else "New Long Note",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
                Text(
                    text = "$wc words",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = NoteMint
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title", color = NoteMintSoft.copy(alpha = 0.8f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NoteMint,
                        unfocusedBorderColor = NoteBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = NoteMint
                    ),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Full note content", color = NoteMintSoft.copy(alpha = 0.8f)) },
                    placeholder = {
                        Text(
                            "Write full invoice terms, receipts, context, or multi-paragraph notes...",
                            color = NoteMintSoft.copy(alpha = 0.45f),
                            fontSize = 12.sp
                        )
                    },
                    minLines = 6,
                    maxLines = 14,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NoteMint,
                        unfocusedBorderColor = NoteBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = NoteMint
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (comma separated, optional)", color = NoteMintSoft.copy(alpha = 0.8f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NoteMint,
                        unfocusedBorderColor = NoteBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = NoteMint
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (existingNote != null && onUnlink != null) {
                    TextButton(
                        onClick = {
                            onUnlink()
                            onDismiss()
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.LinkOff, contentDescription = null, tint = NoteCoral, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Unlink from this transaction", color = NoteCoral, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title.trim().ifBlank { "Transaction note" },
                        content,
                        tags
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = NoteMint,
                    contentColor = NoteBg
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("linked_note_save_btn")
            ) {
                Text("Save Note", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = NoteMintSoft)
            }
        }
    )
}
