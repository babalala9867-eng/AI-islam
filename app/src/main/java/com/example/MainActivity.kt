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
import com.example.data.cloud.FirestoreChatRepository
import com.example.data.local.SettingsRepository
import com.example.domain.AppStringsProvider
import com.example.domain.SupportedLanguages
import com.example.domain.ThemeMode
import com.example.ui.components.ChatDrawerContent
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShamelaLibraryScreen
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

            val language = remember(settings.languageCode) {
                SupportedLanguages.byCode(settings.languageCode)
            }
            val layoutDir = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            AiIslamTheme(
                darkTheme = isDark,
                dynamicColor = settings.dynamicColor
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                    val user = currentUser
                    if (user == null) {
                        AuthScreen(
                            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                        )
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
                                            settingsRepo = settingsRepo
                                        )
                                    }
                                }
                            )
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
    val strings = remember(settings.languageCode) {
        AppStringsProvider.forLanguage(settings.languageCode)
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

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.attachImage(uri)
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
                    userEmail = userEmail,
                    onBack = { vm.navigateTo(AppScreen.CHAT) },
                    onUpdateSettings = vm::updateSettings,
                    onTestVoice = vm::testVoice,
                    onClearAllHistory = vm::clearAllHistory,
                    onSignOut = {
                        signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = onSignOutComplete
                        )
                    }
                )
            }
        }
    }
}
