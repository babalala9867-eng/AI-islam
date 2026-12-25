package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.configureAppCheck
import com.example.data.auth.signOut
import com.example.data.cloud.AdminRepository
import com.example.data.cloud.FirestoreChatRepository
import com.example.data.cloud.RemoteAppConfig
import com.example.data.local.SettingsRepository
import com.example.domain.AppStringsProvider
import com.example.domain.LocalizedStrings
import com.example.domain.SupportedLanguages
import com.example.domain.ThemeMode
import com.example.ui.components.ChatDrawerContent
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShamelaLibraryScreen
import com.example.ui.screens.SupportScreen
import com.example.ui.screens.VoiceCallScreen
import com.example.ui.theme.AiIslamTheme
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.util.ImageHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val settingsRepo = remember(context) { SettingsRepository(context.applicationContext) }
            val settings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(
                initialValue = com.example.domain.AppSettings()
            )

            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            val isDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val user = currentUser
            val layoutDir = if (
                SupportedLanguages.byCode(settings.languageCode).isRtl
            ) LayoutDirection.Rtl else LayoutDirection.Ltr

            if (user == null) {
                AiIslamTheme(
                    darkTheme = isDark,
                    dynamicColor = settings.dynamicColor
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                        AuthScreen(
                            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                        )
                    }
                }
            } else {
                val uid = user.uid
                key(uid) {
                    val app = application
                    val vm: MainViewModel = viewModel(
                        key = uid,
                        factory = viewModelFactory {
                            initializer {
                                MainViewModel(
                                    application = app,
                                    repository = FirestoreChatRepository(app),
                                    adminRepo = AdminRepository(app),
                                    settingsRepo = settingsRepo
                                )
                            }
                        }
                    )
                    val remoteConfig by vm.remoteConfig.collectAsStateWithLifecycle()
                    val availableLanguages by vm.effectiveLanguages.collectAsStateWithLifecycle()
                    val activeLang = remember(settings.languageCode, availableLanguages) {
                        availableLanguages.firstOrNull { it.code == settings.languageCode }
                            ?: SupportedLanguages.byCode(settings.languageCode)
                    }
                    val effectiveLayoutDir = if (activeLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

                    AiIslamTheme(
                        darkTheme = isDark,
                        dynamicColor = settings.dynamicColor,
                        themePreset = remoteConfig.themePreset
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides effectiveLayoutDir) {
                            AiIslamRootApp(
                                vm = vm,
                                userEmail = user.email,
                                onSignOutComplete = { currentUser = null }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiIslamRootApp(
    vm: MainViewModel,
    userEmail: String?,
    onSignOutComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentScreen by vm.currentScreen.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val remoteConfig by vm.remoteConfig.collectAsStateWithLifecycle()
    val remoteBackground by vm.remoteBackground.collectAsStateWithLifecycle()
    val availableLanguages by vm.effectiveLanguages.collectAsStateWithLifecycle()
    val rawLanguages by vm.rawLanguages.collectAsStateWithLifecycle()
    val effectiveLibraries by vm.effectiveLibraries.collectAsStateWithLifecycle()
    val rawLibraries by vm.rawLibraries.collectAsStateWithLifecycle()
    val mySupportTickets by vm.mySupportTickets.collectAsStateWithLifecycle()
    val adminUsers by vm.adminUsers.collectAsStateWithLifecycle()
    val adminSupportTickets by vm.adminSupportTickets.collectAsStateWithLifecycle()
    val adminStatusMessage by vm.adminStatusMessage.collectAsStateWithLifecycle()
    val isAdminSaving by vm.isAdminSaving.collectAsStateWithLifecycle()
    val appCheckDiagnostic by vm.appCheckDiagnostic.collectAsStateWithLifecycle()
    val isCheckingAppCheck by vm.isCheckingAppCheck.collectAsStateWithLifecycle()
    val directApiConfig by vm.directApiConfig.collectAsStateWithLifecycle()
    val isTestingApiKey by vm.isTestingApiKey.collectAsStateWithLifecycle()
    val apiKeyTestResult by vm.apiKeyTestResult.collectAsStateWithLifecycle()

    val openTicketsCount = remember(adminSupportTickets) {
        adminSupportTickets.count { it.status == "open" }
    }

    val baseStrings = remember(settings.languageCode) {
        AppStringsProvider.forLanguage(settings.languageCode)
    }
    val strings = remember(baseStrings, remoteConfig) {
        mergeRemoteStrings(baseStrings, remoteConfig)
    }

    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val activeConversationId by vm.activeConversationId.collectAsStateWithLifecycle()
    val activeCategoryId by vm.activeCategoryId.collectAsStateWithLifecycle()
    val searchQuery by vm.chatSearchQuery.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val localImagePreviews by vm.localImagePreviews.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()

    val composerText by vm.composerText.collectAsStateWithLifecycle()
    val pendingImageUri by vm.pendingImageUri.collectAsStateWithLifecycle()
    val isStreaming by vm.isStreaming.collectAsStateWithLifecycle()
    val streamingMessageId by vm.streamingMessageId.collectAsStateWithLifecycle()
    val streamingText by vm.streamingText.collectAsStateWithLifecycle()
    val speakingMessageId by vm.speakingMessageId.collectAsStateWithLifecycle()
    val lastError by vm.lastError.collectAsStateWithLifecycle()
    val isDictating by vm.isDictating.collectAsStateWithLifecycle()

    val rmsLevel by vm.voiceEngine.rmsLevel.collectAsStateWithLifecycle()
    val partialTranscript by vm.voiceEngine.partialText.collectAsStateWithLifecycle()
    val voiceCallPhase by vm.voiceCallPhase.collectAsStateWithLifecycle()
    val voiceCallMuted by vm.voiceCallMuted.collectAsStateWithLifecycle()
    val voiceCallUserTranscript by vm.voiceCallUserTranscript.collectAsStateWithLifecycle()
    val voiceCallAssistantText by vm.voiceCallAssistantText.collectAsStateWithLifecycle()
    val voiceCallError by vm.voiceCallError.collectAsStateWithLifecycle()

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingAdminBgOpacity by remember { mutableStateOf(0.14) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.attachImage(uri)
        }
    }

    val adminBgPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.uploadAdminBackground(uri, pendingAdminBgOpacity)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingCameraUri != null) {
            vm.attachImage(pendingCameraUri)
        }
    }

    val launchCamera = {
        val uri = ImageHelper.createCameraImageUri(context)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, "Camera permission is required to capture images.", Toast.LENGTH_SHORT).show()
        }
    }

    var pendingAudioAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingAudioAction?.invoke()
        } else {
            Toast.makeText(context, "Microphone permission is required for voice features.", Toast.LENGTH_SHORT).show()
        }
        pendingAudioAction = null
    }

    fun requestAudioThen(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingAudioAction = action
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun requestCameraAndCapture() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("AI Islam", text))
        Toast.makeText(context, strings.copied, Toast.LENGTH_SHORT).show()
    }

    fun shareText(text: String) {
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, "$text\n\n— AI Islam (Al-Maktaba Al-Shamela)")
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, strings.share))
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentScreen == AppScreen.CHAT,
        drawerContent = {
            ChatDrawerContent(
                conversations = conversations,
                activeConversationId = activeConversationId,
                searchQuery = searchQuery,
                strings = strings,
                emblemIconKey = remoteConfig.emblemIconKey,
                isAdmin = vm.isAdmin,
                openTicketsCount = openTicketsCount,
                onSearchChange = vm::updateChatSearch,
                onNewChat = {
                    scope.launch { drawerState.close() }
                    vm.startNewChat()
                },
                onOpenConversation = { id ->
                    scope.launch { drawerState.close() }
                    vm.openConversation(id)
                },
                onOpenShamelaLibrary = {
                    scope.launch { drawerState.close() }
                    vm.navigateTo(AppScreen.SHAMELA_LIBRARY)
                },
                onOpenBookmarks = {
                    scope.launch { drawerState.close() }
                    vm.navigateTo(AppScreen.BOOKMARKS)
                },
                onOpenSupport = {
                    scope.launch { drawerState.close() }
                    vm.navigateTo(AppScreen.SUPPORT)
                },
                onOpenAdminPanel = {
                    scope.launch { drawerState.close() }
                    vm.navigateTo(AppScreen.ADMIN_PANEL)
                },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    vm.navigateTo(AppScreen.SETTINGS)
                },
                onTogglePin = vm::togglePin,
                onRename = vm::renameConversation,
                onDelete = vm::deleteConversation
            )
        }
    ) {
        Crossfade(targetState = currentScreen, label = "screen_transition") { screen ->
            when (screen) {
                AppScreen.CHAT -> ChatScreen(
                    messages = messages,
                    localImagePreviews = localImagePreviews,
                    composerText = composerText,
                    attachedImageUri = pendingImageUri,
                    activeCategoryId = activeCategoryId,
                    libraries = effectiveLibraries,
                    emblemIconKey = remoteConfig.emblemIconKey,
                    backgroundConfig = remoteBackground,
                    announcementText = if (remoteConfig.announcementEnabled) remoteConfig.announcementBanner else "",
                    settings = settings,
                    strings = strings,
                    isStreaming = isStreaming,
                    streamingMessageId = streamingMessageId,
                    streamingText = streamingText,
                    speakingMessageId = speakingMessageId,
                    isDictating = isDictating,
                    partialTranscript = partialTranscript,
                    lastError = lastError,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onNewChat = { vm.startNewChat() },
                    onComposerChange = vm::updateComposerText,
                    onPickImageFromGallery = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onTakePhotoWithCamera = { requestCameraAndCapture() },
                    onRemoveImage = { vm.attachImage(null) },
                    onSelectCategory = vm::selectCategory,
                    onToggleDictation = { requestAudioThen { vm.toggleDictation() } },
                    onSend = { vm.sendMessage() },
                    onSendPrompt = { prompt -> vm.sendMessage(overridePrompt = prompt) },
                    onStop = vm::stopGeneration,
                    onStartVoiceCall = { requestAudioThen { vm.startVoiceCall() } },
                    onCopy = ::copyToClipboard,
                    onSpeak = { msg, text -> vm.speakMessage(msg.id, text) },
                    onToggleBookmark = vm::toggleBookmark,
                    onShare = ::shareText,
                    onRegenerate = vm::regenerateLastReply,
                    onDismissError = vm::clearError,
                    onOpenShamelaLibrary = { vm.navigateTo(AppScreen.SHAMELA_LIBRARY) }
                )

                AppScreen.VOICE_CALL -> VoiceCallScreen(
                    phase = voiceCallPhase,
                    isMuted = voiceCallMuted,
                    rmsLevel = rmsLevel,
                    partialTranscript = partialTranscript,
                    lastUserTranscript = voiceCallUserTranscript,
                    assistantText = voiceCallAssistantText,
                    errorMessage = voiceCallError,
                    languageCode = settings.languageCode,
                    strings = strings,
                    onOrbTap = vm::onVoiceOrbTapped,
                    onToggleMute = vm::toggleVoiceCallMute,
                    onEndCall = vm::endVoiceCall
                )

                AppScreen.SHAMELA_LIBRARY -> ShamelaLibraryScreen(
                    activeCategoryId = activeCategoryId,
                    libraries = effectiveLibraries,
                    strings = strings,
                    onBack = { vm.navigateTo(AppScreen.CHAT) },
                    onSelectCategoryForChat = { catId ->
                        vm.selectCategory(catId)
                        vm.navigateTo(AppScreen.CHAT)
                    },
                    onAskSamplePrompt = { prompt, catId ->
                        vm.startNewChat(catId)
                        vm.sendMessage(overridePrompt = prompt, overrideCategoryId = catId)
                    }
                )

                AppScreen.BOOKMARKS -> BookmarksScreen(
                    bookmarks = bookmarks,
                    fontScale = settings.fontSize.scale,
                    strings = strings,
                    onBack = { vm.navigateTo(AppScreen.CHAT) },
                    onOpenConversation = { id -> vm.openConversation(id) },
                    onRemoveBookmark = vm::removeBookmark,
                    onCopy = ::copyToClipboard,
                    onShare = ::shareText
                )

                AppScreen.SETTINGS -> SettingsScreen(
                    settings = settings,
                    strings = strings,
                    availableLanguages = availableLanguages,
                    userEmail = userEmail,
                    isAdmin = vm.isAdmin,
                    openTicketsCount = openTicketsCount,
                    onBack = { vm.navigateTo(AppScreen.CHAT) },
                    onUpdateSettings = vm::updateSettings,
                    onTestVoice = vm::testVoice,
                    onClearAllHistory = vm::clearAllHistory,
                    onOpenSupport = { vm.navigateTo(AppScreen.SUPPORT) },
                    onOpenAdminPanel = { vm.navigateTo(AppScreen.ADMIN_PANEL) },
                    onSignOut = {
                        signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = onSignOutComplete
                        )
                    }
                )

                AppScreen.SUPPORT -> SupportScreen(
                    appTitle = strings.appTitle,
                    tickets = mySupportTickets,
                    onBack = { vm.navigateTo(AppScreen.CHAT) },
                    onSubmitTicket = vm::submitSupportTicket
                )

                AppScreen.ADMIN_PANEL -> AdminPanelScreen(
                    isAdmin = vm.isAdmin,
                    remoteConfig = remoteConfig,
                    remoteBackground = remoteBackground,
                    languages = rawLanguages,
                    libraries = rawLibraries,
                    users = adminUsers,
                    tickets = adminSupportTickets,
                    isSaving = isAdminSaving,
                    statusMessage = adminStatusMessage,
                    appCheckDiagnostic = appCheckDiagnostic,
                    isCheckingAppCheck = isCheckingAppCheck,
                    onRunAppCheckCheck = vm::runAppCheckCheck,
                    directApiConfig = directApiConfig,
                    isTestingApiKey = isTestingApiKey,
                    apiKeyTestResult = apiKeyTestResult,
                    onClearApiKeyTestResult = vm::clearApiKeyTestResult,
                    onSaveDirectApiConfig = vm::saveDirectApiConfig,
                    onTestDirectApiKey = vm::testDirectApiKey,
                    onClearDirectApiKey = vm::clearDirectApiKey,
                    onClearStatus = vm::clearAdminStatus,
                    onBack = { vm.navigateTo(AppScreen.CHAT) },
                    onSaveConfig = vm::saveRemoteMainConfig,
                    onPickBackgroundImage = { opacity ->
                        pendingAdminBgOpacity = opacity
                        adminBgPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSaveBackgroundSettings = vm::saveAdminBackgroundSettings,
                    onClearBackground = vm::clearAdminBackground,
                    onSaveLanguage = vm::saveAdminLanguage,
                    onDeleteLanguage = vm::deleteAdminLanguage,
                    onSeedDefaultLanguages = vm::seedDefaultLanguages,
                    onSaveLibrary = vm::saveAdminLibrary,
                    onDeleteLibrary = vm::deleteAdminLibrary,
                    onSeedDefaultLibraries = vm::seedDefaultLibraries,
                    onReplyTicket = vm::replyToSupportTicket,
                    onDeleteTicket = vm::deleteSupportTicket
                )
            }
        }
    }
}

private fun mergeRemoteStrings(
    base: LocalizedStrings,
    remote: RemoteAppConfig
): LocalizedStrings {
    if (remote.updatedAt == null) return base
    return base.copy(
        appTitle = remote.appTitle.ifBlank { base.appTitle },
        shamelaBadge = remote.shamelaBadge.ifBlank { base.shamelaBadge },
        welcomeTitle = remote.welcomeTitle.ifBlank { base.welcomeTitle },
        welcomeSubtitle = remote.welcomeSubtitle.ifBlank { base.welcomeSubtitle },
        askPlaceholder = remote.askPlaceholder.ifBlank { base.askPlaceholder },
        scopeNote = remote.scopeNote.ifBlank { base.scopeNote },
        starter1Title = remote.starter1Title.ifBlank { base.starter1Title },
        starter1Prompt = remote.starter1Prompt.ifBlank { base.starter1Prompt },
        starter2Title = remote.starter2Title.ifBlank { base.starter2Title },
        starter2Prompt = remote.starter2Prompt.ifBlank { base.starter2Prompt },
        starter3Title = remote.starter3Title.ifBlank { base.starter3Title },
        starter3Prompt = remote.starter3Prompt.ifBlank { base.starter3Prompt },
        starter4Title = remote.starter4Title.ifBlank { base.starter4Title },
        starter4Prompt = remote.starter4Prompt.ifBlank { base.starter4Prompt }
    )
}
