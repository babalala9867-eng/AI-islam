package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.AppCheckDiagnostic
import com.example.data.cloud.AppUserRecord
import com.example.data.cloud.RemoteAppConfig
import com.example.data.cloud.RemoteBackgroundConfig
import com.example.data.cloud.RemoteLanguage
import com.example.data.cloud.RemoteLibrary
import com.example.data.cloud.SupportTicket
import com.example.data.local.DirectApiConfig
import com.example.ui.screens.admin.AdminApiKeyTab
import com.example.ui.screens.admin.AdminAppearanceTab
import com.example.ui.screens.admin.AdminLanguagesTab
import com.example.ui.screens.admin.AdminLibrariesTab
import com.example.ui.screens.admin.AdminOverviewTab
import com.example.ui.screens.admin.AdminSupportTab
import com.example.ui.screens.admin.AdminTextsTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    isAdmin: Boolean,
    remoteConfig: RemoteAppConfig,
    remoteBackground: RemoteBackgroundConfig,
    languages: List<RemoteLanguage>,
    libraries: List<RemoteLibrary>,
    users: List<AppUserRecord>,
    tickets: List<SupportTicket>,
    isSaving: Boolean,
    statusMessage: String?,
    appCheckDiagnostic: AppCheckDiagnostic? = null,
    isCheckingAppCheck: Boolean = false,
    onRunAppCheckCheck: () -> Unit = {},
    directApiConfig: DirectApiConfig = DirectApiConfig(),
    isTestingApiKey: Boolean = false,
    apiKeyTestResult: Pair<Boolean, String>? = null,
    onClearApiKeyTestResult: () -> Unit = {},
    onSaveDirectApiConfig: (Boolean, String, String) -> Unit = { _, _, _ -> },
    onTestDirectApiKey: (String, String) -> Unit = { _, _ -> },
    onClearDirectApiKey: () -> Unit = {},
    onClearStatus: () -> Unit,
    onBack: () -> Unit,
    onSaveConfig: (RemoteAppConfig) -> Unit,
    onPickBackgroundImage: (Double) -> Unit,
    onSaveBackgroundSettings: (String, Double) -> Unit,
    onClearBackground: () -> Unit,
    onSaveLanguage: (RemoteLanguage) -> Unit,
    onDeleteLanguage: (String) -> Unit,
    onSeedDefaultLanguages: () -> Unit,
    onSaveLibrary: (String?, RemoteLibrary) -> Unit,
    onDeleteLibrary: (String) -> Unit,
    onSeedDefaultLibraries: () -> Unit,
    onReplyTicket: (String, String, Boolean) -> Unit,
    onDeleteTicket: (String) -> Unit
) {
    BackHandler { onBack() }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
            onClearStatus()
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val openCount = remember(tickets) { tickets.count { it.status == "open" } }
    val tabs = remember(openCount) {
        listOf(
            "Overview",
            "API Key",
            "Texts & AI",
            "Look & BG",
            "Languages",
            "Libraries",
            if (openCount > 0) "Support ($openCount)" else "Support"
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.AdminPanelSettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Admin Panel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Live Control Console",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (!isAdmin) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        "Administrator Access Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "This console is restricted to verified administrators.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
            ) {
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = 12.dp,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title, fontWeight = if (selectedTab == idx) FontWeight.SemiBold else FontWeight.Normal) },
                            modifier = Modifier.testTag("admin_tab_$idx")
                        )
                    }
                }

                when (selectedTab) {
                    0 -> AdminOverviewTab(
                        users = users,
                        tickets = tickets,
                        appCheckDiagnostic = appCheckDiagnostic,
                        isCheckingAppCheck = isCheckingAppCheck,
                        onRunAppCheckCheck = onRunAppCheckCheck
                    )
                    1 -> AdminApiKeyTab(
                        config = directApiConfig,
                        isTesting = isTestingApiKey,
                        testResult = apiKeyTestResult,
                        onClearTestResult = onClearApiKeyTestResult,
                        onSaveConfig = onSaveDirectApiConfig,
                        onTestKey = onTestDirectApiKey,
                        onClearKey = onClearDirectApiKey
                    )
                    2 -> AdminTextsTab(
                        config = remoteConfig,
                        isSaving = isSaving,
                        onSaveConfig = onSaveConfig
                    )
                    3 -> AdminAppearanceTab(
                        config = remoteConfig,
                        background = remoteBackground,
                        isSaving = isSaving,
                        onSaveConfig = onSaveConfig,
                        onPickBackgroundImage = onPickBackgroundImage,
                        onSaveBackgroundSettings = onSaveBackgroundSettings,
                        onClearBackground = onClearBackground
                    )
                    4 -> AdminLanguagesTab(
                        languages = languages,
                        onSaveLanguage = onSaveLanguage,
                        onDeleteLanguage = onDeleteLanguage,
                        onSeedDefaults = onSeedDefaultLanguages
                    )
                    5 -> AdminLibrariesTab(
                        libraries = libraries,
                        onSaveLibrary = onSaveLibrary,
                        onDeleteLibrary = onDeleteLibrary,
                        onSeedDefaults = onSeedDefaultLibraries
                    )
                    else -> AdminSupportTab(
                        tickets = tickets,
                        onReply = onReplyTicket,
                        onDelete = onDeleteTicket
                    )
                }
            }
        }
    }
}
