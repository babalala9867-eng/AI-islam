package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.cloud.AppUserRecord
import com.example.data.cloud.RemoteAppConfig
import com.example.data.cloud.RemoteBackgroundConfig
import com.example.data.cloud.SupportTicket
import com.example.ui.components.AppEmblem
import com.example.ui.components.EMBLEM_ICON_OPTIONS
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.example.BuildConfig
import com.example.data.ai.AppCheckDiagnostic
import com.example.data.ai.activeDebugToken
import com.example.ui.components.THEME_PRESET_OPTIONS
import com.example.ui.theme.themePreviewColor
import com.example.util.ImageHelper
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AdminOverviewTab(
    users: List<AppUserRecord>,
    tickets: List<SupportTicket>,
    appCheckDiagnostic: AppCheckDiagnostic? = null,
    isCheckingAppCheck: Boolean = false,
    onRunAppCheckCheck: () -> Unit = {}
) {
    val clipboardManager = LocalClipboardManager.current
    var search by remember { mutableStateOf("") }
    val nowSec = remember { System.currentTimeMillis() / 1000L }
    val active24h = remember(users, nowSec) {
        users.count { u -> (u.lastActiveAt?.seconds ?: 0L) >= (nowSec - 86_400L) }
    }
    val totalMessages = remember(users) { users.sumOf { it.messageCount } }
    val openTickets = remember(tickets) { tickets.count { it.status == "open" } }
    val filteredUsers = remember(users, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) users else users.filter {
            it.displayName.lowercase().contains(q) ||
                it.email.lowercase().contains(q) ||
                it.preferredLanguage.lowercase().contains(q)
        }
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiCard(
                    title = "Total Users",
                    value = users.size.toString(),
                    icon = Icons.Outlined.Groups,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Active (24h)",
                    value = active24h.toString(),
                    icon = Icons.Outlined.AccessTime,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiCard(
                    title = "Messages Sent",
                    value = totalMessages.toString(),
                    icon = Icons.Outlined.Forum,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Open Tickets",
                    value = openTickets.toString(),
                    icon = Icons.Outlined.SupportAgent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(18.dp),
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
                                "Firebase App Check & Play Store",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                appCheckDiagnostic?.let { "Provider: ${it.provider}" }
                                    ?: "Verify token & signing SHA-256",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onRunAppCheckCheck,
                            enabled = !isCheckingAppCheck,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp).testTag("admin_appcheck_test_button")
                        ) {
                            if (isCheckingAppCheck) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Test")
                            }
                        }
                    }

                    appCheckDiagnostic?.let { diag ->
                        Surface(
                            color = if (diag.tokenValid) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = diag.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (diag.tokenValid) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                },
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Text(
                            text = "Project: ${diag.projectId}\nPackage: ${diag.packageName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SHA-256: ${diag.sha256.take(29)}...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(diag.sha256))
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Copy SHA-256")
                            }
                        }
                    }

                    val currentDebugToken = if (BuildConfig.DEBUG) {
                        appCheckDiagnostic?.debugToken ?: activeDebugToken
                    } else {
                        null
                    }
                    if (!currentDebugToken.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Debug: $currentDebugToken",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(currentDebugToken))
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).testTag("admin_copy_debug_token_button")
                            ) {
                                Text("Copy Token")
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search users by name, email, language...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .testTag("admin_user_search")
            )
        }

        item {
            Text(
                text = "Registered Users (${filteredUsers.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (filteredUsers.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No matching users found yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(filteredUsers, key = { it.id }) { user ->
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
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (user.displayName.firstOrNull() ?: user.email.firstOrNull() ?: 'U').uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user.displayName.ifBlank { "AI Islam User" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = user.email.ifBlank { "No email" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val lastSeen = user.lastActiveAt?.toDate()?.let { dateFmt.format(it) } ?: "—"
                            Text(
                                text = "Lang: ${user.preferredLanguage.uppercase()}  •  Last: $lastSeen",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "${user.messageCount} msgs",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AdminTextsTab(
    config: RemoteAppConfig,
    isSaving: Boolean,
    onSaveConfig: (RemoteAppConfig) -> Unit
) {
    var draft by remember(config.updatedAt) { mutableStateOf(config) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionCard(title = "Branding & Main Texts", icon = Icons.Outlined.Save) {
                OutlinedTextField(
                    value = draft.appTitle,
                    onValueChange = { draft = draft.copy(appTitle = it.take(40)) },
                    label = { Text("App Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_app_title_input")
                )
                OutlinedTextField(
                    value = draft.shamelaBadge,
                    onValueChange = { draft = draft.copy(shamelaBadge = it.take(80)) },
                    label = { Text("Library Badge Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.welcomeTitle,
                    onValueChange = { draft = draft.copy(welcomeTitle = it.take(120)) },
                    label = { Text("Welcome Headline") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.welcomeSubtitle,
                    onValueChange = { draft = draft.copy(welcomeSubtitle = it.take(400)) },
                    label = { Text("Welcome Subtitle") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.askPlaceholder,
                    onValueChange = { draft = draft.copy(askPlaceholder = it.take(80)) },
                    label = { Text("Input Placeholder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.scopeNote,
                    onValueChange = { draft = draft.copy(scopeNote = it.take(300)) },
                    label = { Text("Scope / Disclaimer Note") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            SectionCard(title = "Live Announcement Banner", icon = Icons.Outlined.Campaign) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show banner to all users", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = draft.announcementEnabled,
                        onCheckedChange = { draft = draft.copy(announcementEnabled = it) },
                        modifier = Modifier.testTag("admin_announcement_switch")
                    )
                }
                OutlinedTextField(
                    value = draft.announcementBanner,
                    onValueChange = { draft = draft.copy(announcementBanner = it.take(300)) },
                    label = { Text("Announcement Text") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            SectionCard(title = "4 Starter Prompt Cards", icon = Icons.Outlined.Forum) {
                StarterEditor("Starter 1", draft.starter1Title, draft.starter1Prompt) { t, p ->
                    draft = draft.copy(starter1Title = t, starter1Prompt = p)
                }
                StarterEditor("Starter 2", draft.starter2Title, draft.starter2Prompt) { t, p ->
                    draft = draft.copy(starter2Title = t, starter2Prompt = p)
                }
                StarterEditor("Starter 3", draft.starter3Title, draft.starter3Prompt) { t, p ->
                    draft = draft.copy(starter3Title = t, starter3Prompt = p)
                }
                StarterEditor("Starter 4", draft.starter4Title, draft.starter4Prompt) { t, p ->
                    draft = draft.copy(starter4Title = t, starter4Prompt = p)
                }
            }
        }

        item {
            SectionCard(title = "Custom AI Instructions", icon = Icons.Outlined.AutoAwesome) {
                Text(
                    text = "Optional extra scholarly instructions added to AI Islam's system prompt immediately for all users.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draft.customSystemPrompt,
                    onValueChange = { draft = draft.copy(customSystemPrompt = it.take(2000)) },
                    label = { Text("Custom System Prompt Addendum") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            Button(
                onClick = { onSaveConfig(draft) },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_save_texts_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text("Publish Texts & AI Live", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StarterEditor(
    label: String,
    title: String,
    prompt: String,
    onChange: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        OutlinedTextField(
            value = title,
            onValueChange = { onChange(it.take(80), prompt) },
            label = { Text("Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = prompt,
            onValueChange = { onChange(title, it.take(500)) },
            label = { Text("Prompt") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun AdminAppearanceTab(
    config: RemoteAppConfig,
    background: RemoteBackgroundConfig,
    isSaving: Boolean,
    onSaveConfig: (RemoteAppConfig) -> Unit,
    onPickBackgroundImage: (Double) -> Unit,
    onSaveBackgroundSettings: (String, Double) -> Unit,
    onClearBackground: () -> Unit
) {
    var selectedIcon by remember(config.emblemIconKey) { mutableStateOf(config.emblemIconKey) }
    var selectedTheme by remember(config.themePreset) { mutableStateOf(config.themePreset) }
    var bgUrl by remember(background.imageUrl) { mutableStateOf(background.imageUrl) }
    var opacity by remember(background.opacity) { mutableDoubleStateOf(background.opacity.coerceIn(0.0, 0.6)) }

    LaunchedEffect(config.emblemIconKey, config.themePreset) {
        selectedIcon = config.emblemIconKey
        selectedTheme = config.themePreset
    }

    val previewBitmap = remember(background.imageDataBase64) {
        ImageHelper.decodeBase64Bitmap(background.imageDataBase64)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionCard(title = "App Emblem Icon", icon = Icons.Outlined.AutoAwesome) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EMBLEM_ICON_OPTIONS.forEach { opt ->
                        val active = selectedIcon == opt.key
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                if (active) 2.dp else 1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedIcon = opt.key }
                                .testTag("admin_icon_${opt.key}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AppEmblem(iconKey = opt.key, size = 44.dp, contentDescription = opt.label)
                                Text(
                                    opt.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "Color Theme Preset", icon = Icons.Outlined.Palette) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    THEME_PRESET_OPTIONS.forEach { opt ->
                        val active = selectedTheme == opt.key
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                if (active) 2.dp else 1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedTheme = opt.key }
                                .testTag("admin_theme_${opt.key}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(themePreviewColor(opt.key))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (active) {
                                    Text(
                                        text = "Selected",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onSaveConfig(
                            config.copy(
                                emblemIconKey = selectedIcon,
                                themePreset = selectedTheme
                            )
                        )
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_look_button")
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Icon & Theme Live")
                }
            }
        }

        item {
            SectionCard(title = "Chat Background Image (All Users)", icon = Icons.Outlined.Image) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        bgUrl.startsWith("https://", ignoreCase = true) -> {
                            AsyncImage(
                                model = bgUrl,
                                contentDescription = "Background preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                alpha = opacity.toFloat().coerceIn(0.05f, 1f)
                            )
                        }
                        previewBitmap != null -> {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "Uploaded background preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                alpha = opacity.toFloat().coerceIn(0.05f, 1f)
                            )
                        }
                        else -> {
                            Text(
                                "No custom background set",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "Preview • ${(opacity * 100).toInt()}% opacity",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Opacity: ${(opacity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = opacity.toFloat(),
                    onValueChange = { opacity = it.toDouble() },
                    valueRange = 0.04f..0.55f
                )

                Button(
                    onClick = { onPickBackgroundImage(opacity) },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_upload_bg_button")
                ) {
                    Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Upload Photo from Device")
                }

                OutlinedTextField(
                    value = bgUrl,
                    onValueChange = { bgUrl = it.take(1000) },
                    label = { Text("Or HTTPS Image URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSaveBackgroundSettings(bgUrl, opacity) },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Apply URL / Opacity")
                    }
                    OutlinedButton(
                        onClick = {
                            bgUrl = ""
                            onClearBackground()
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp).testTag("admin_clear_bg_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear background", modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}
