package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.RemoteLanguage
import com.example.data.cloud.RemoteLibrary
import com.example.data.cloud.SupportTicket
import com.example.ui.components.LIBRARY_ICON_OPTIONS
import com.example.ui.components.libraryIconForKey

@Composable
fun AdminLanguagesTab(
    languages: List<RemoteLanguage>,
    onSaveLanguage: (RemoteLanguage) -> Unit,
    onDeleteLanguage: (String) -> Unit,
    onSeedDefaults: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("admin_add_language_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Language")
                }
                OutlinedButton(
                    onClick = onSeedDefaults,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("admin_seed_languages_button")
                ) {
                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync 24")
                }
            }
        }

        if (languages.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Tap \"Sync 24\" to import the built-in languages into Firestore so you can toggle, add, or remove any language live.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(languages, key = { it.code.ifBlank { it.id } }) { lang ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${lang.englishName} (${lang.nativeName})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Code: ${lang.code}  •  ${lang.bcp47}  •  ${if (lang.rtl) "RTL" else "LTR"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lang.enabled,
                            onCheckedChange = { enabled ->
                                onSaveLanguage(lang.copy(enabled = enabled))
                            }
                        )
                        IconButton(
                            onClick = { onDeleteLanguage(lang.code.ifBlank { lang.id }) }
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete language ${lang.englishName}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showAddDialog) {
        AddLanguageDialog(
            onDismiss = { showAddDialog = false },
            onSave = { lang ->
                onSaveLanguage(lang)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddLanguageDialog(
    onDismiss: () -> Unit,
    onSave: (RemoteLanguage) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var englishName by remember { mutableStateOf("") }
    var nativeName by remember { mutableStateOf("") }
    var bcp47 by remember { mutableStateOf("") }
    var rtl by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Language") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(12) },
                    label = { Text("Code (e.g. ps, tr, ml)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = englishName,
                    onValueChange = { englishName = it.take(60) },
                    label = { Text("English Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nativeName,
                    onValueChange = { nativeName = it.take(60) },
                    label = { Text("Native Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bcp47,
                    onValueChange = { bcp47 = it.take(16) },
                    label = { Text("Voice Locale (e.g. ps-AF)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Right-to-Left (RTL)")
                    Switch(checked = rtl, onCheckedChange = { rtl = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        RemoteLanguage(
                            code = code.trim().lowercase(),
                            englishName = englishName.trim(),
                            nativeName = nativeName.trim().ifBlank { englishName.trim() },
                            bcp47 = bcp47.trim().ifBlank { code.trim().lowercase() },
                            rtl = rtl,
                            enabled = true
                        )
                    )
                },
                enabled = code.trim().length >= 2 && englishName.trim().isNotEmpty()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AdminLibrariesTab(
    libraries: List<RemoteLibrary>,
    onSaveLibrary: (String?, RemoteLibrary) -> Unit,
    onDeleteLibrary: (String) -> Unit,
    onSeedDefaults: () -> Unit
) {
    var editing by remember { mutableStateOf<RemoteLibrary?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        editing = null
                        showDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("admin_add_library_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Library")
                }
                OutlinedButton(
                    onClick = onSeedDefaults,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("admin_seed_libraries_button")
                ) {
                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync Shamela")
                }
            }
        }

        if (libraries.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Tap \"Sync Shamela\" to load all 8 default library sections into Firestore, then add new Maktabas or edit existing ones.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(libraries, key = { it.id.ifBlank { it.titleEn } }) { lib ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = libraryIconForKey(lib.iconKey),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                lib.titleEn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (lib.titleAr.isNotBlank()) {
                                Text(
                                    lib.titleAr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                "${lib.keyWorks.size} books • ${if (lib.enabled) "Visible" else "Hidden"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                editing = lib
                                showDialog = true
                            }
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit ${lib.titleEn}")
                        }
                        IconButton(
                            onClick = { onDeleteLibrary(lib.id) }
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete ${lib.titleEn}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showDialog) {
        LibraryEditorDialog(
            initial = editing,
            onDismiss = { showDialog = false },
            onSave = { idOverride, lib ->
                onSaveLibrary(idOverride, lib)
                showDialog = false
            }
        )
    }
}

@Composable
private fun LibraryEditorDialog(
    initial: RemoteLibrary?,
    onDismiss: () -> Unit,
    onSave: (String?, RemoteLibrary) -> Unit
) {
    var titleEn by remember { mutableStateOf(initial?.titleEn.orEmpty()) }
    var titleAr by remember { mutableStateOf(initial?.titleAr.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var keyWorksCsv by remember { mutableStateOf(initial?.keyWorks?.joinToString(", ").orEmpty()) }
    var samplePrompt by remember { mutableStateOf(initial?.samplePrompt.orEmpty()) }
    var iconKey by remember { mutableStateOf(initial?.iconKey ?: "book") }
    var enabled by remember { mutableStateOf(initial?.enabled ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Library / Maktaba" else "Edit Library") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = titleEn,
                    onValueChange = { titleEn = it.take(80) },
                    label = { Text("English Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = titleAr,
                    onValueChange = { titleAr = it.take(100) },
                    label = { Text("Arabic / Native Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(400) },
                    label = { Text("Description") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keyWorksCsv,
                    onValueChange = { keyWorksCsv = it },
                    label = { Text("Books / Works (comma separated)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = samplePrompt,
                    onValueChange = { samplePrompt = it.take(400) },
                    label = { Text("Sample Question") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LIBRARY_ICON_OPTIONS.forEach { opt ->
                        FilterChip(
                            selected = iconKey == opt.key,
                            onClick = { iconKey = opt.key },
                            label = { Text(opt.label) },
                            leadingIcon = {
                                Icon(libraryIconForKey(opt.key), contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Visible to users")
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val works = keyWorksCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(20)
                    onSave(
                        initial?.id,
                        RemoteLibrary(
                            id = initial?.id.orEmpty(),
                            titleEn = titleEn.trim(),
                            titleAr = titleAr.trim(),
                            description = description.trim(),
                            keyWorks = works,
                            samplePrompt = samplePrompt.trim(),
                            iconKey = iconKey,
                            enabled = enabled
                        )
                    )
                },
                enabled = titleEn.trim().isNotEmpty()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AdminSupportTab(
    tickets: List<SupportTicket>,
    onReply: (ticketId: String, reply: String, markResolved: Boolean) -> Unit,
    onDelete: (ticketId: String) -> Unit
) {
    var filter by remember { mutableStateOf("all") }
    var replyingTo by remember { mutableStateOf<SupportTicket?>(null) }

    val filtered = remember(tickets, filter) {
        when (filter) {
            "open" -> tickets.filter { it.status == "open" }
            "resolved" -> tickets.filter { it.status == "resolved" }
            else -> tickets
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == "all",
                    onClick = { filter = "all" },
                    label = { Text("All (${tickets.size})") }
                )
                FilterChip(
                    selected = filter == "open",
                    onClick = { filter = "open" },
                    label = { Text("Open (${tickets.count { it.status == "open" }})") }
                )
                FilterChip(
                    selected = filter == "resolved",
                    onClick = { filter = "resolved" },
                    label = { Text("Resolved (${tickets.count { it.status == "resolved" }})") }
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No support messages in this filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { ticket ->
                val resolved = ticket.status == "resolved"
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    ticket.subject,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "${ticket.userName.ifBlank { "User" }} • ${ticket.userEmail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = if (resolved) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        if (resolved) Icons.Outlined.CheckCircle else Icons.Outlined.HourglassTop,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        if (resolved) "Resolved" else "Open",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Text(
                            "Category: ${ticket.category.replaceFirstChar { it.uppercase() }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(ticket.message, style = MaterialTheme.typography.bodyMedium)

                        if (ticket.adminReply.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Your Reply: ${ticket.adminReply}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onDelete(ticket.id) }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete ticket",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Button(
                                onClick = { replyingTo = ticket },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (ticket.adminReply.isBlank()) "Reply" else "Update Reply")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    replyingTo?.let { ticket ->
        var replyText by remember(ticket.id) { mutableStateOf(ticket.adminReply) }
        var markResolved by remember(ticket.id) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { replyingTo = null },
            title = { Text("Reply to ${ticket.userName.ifBlank { "User" }}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        ticket.subject,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it.take(3000) },
                        label = { Text("Admin Reply") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = markResolved, onCheckedChange = { markResolved = it })
                        Text("Mark ticket as Resolved")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReply(ticket.id, replyText, markResolved)
                        replyingTo = null
                    },
                    enabled = replyText.trim().isNotEmpty()
                ) { Text("Send Reply") }
            },
            dismissButton = {
                TextButton(onClick = { replyingTo = null }) { Text("Cancel") }
            }
        )
    }
}
