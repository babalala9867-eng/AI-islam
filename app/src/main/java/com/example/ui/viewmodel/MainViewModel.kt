package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AppCheckDiagnostic
import com.example.data.ai.ShamelaAiService
import com.example.data.ai.activeAppCheckProvider
import com.example.data.ai.runAppCheckDiagnostic
import com.example.data.cloud.AdminRepository
import com.example.data.cloud.AppUserRecord
import com.example.data.cloud.CloudBookmark
import com.example.data.cloud.CloudConversation
import com.example.data.cloud.CloudMessage
import com.example.data.cloud.FirestoreChatRepository
import com.example.data.cloud.RemoteAppConfig
import com.example.data.cloud.RemoteBackgroundConfig
import com.example.data.cloud.RemoteLanguage
import com.example.data.cloud.RemoteLibrary
import com.example.data.cloud.SupportTicket
import com.example.data.local.DirectApiConfig
import com.example.data.local.DirectApiKeyStore
import com.example.data.local.SettingsRepository
import com.example.data.voice.VoiceEngine
import com.example.domain.AppLanguage
import com.example.domain.AppSettings
import com.example.domain.ShamelaCatalog
import com.example.domain.ShamelaCategory
import com.example.domain.SupportedLanguages
import com.example.util.ImageHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "MainViewModel"

enum class AppScreen {
    CHAT,
    VOICE_CALL,
    SHAMELA_LIBRARY,
    BOOKMARKS,
    SETTINGS,
    SUPPORT,
    ADMIN_PANEL
}

enum class VoiceCallPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    MUTED,
    ERROR
}

class MainViewModel(
    private val application: Application,
    private val repository: FirestoreChatRepository,
    private val adminRepo: AdminRepository,
    private val settingsRepo: SettingsRepository
) : ViewModel() {

    val isAdmin: Boolean = adminRepo.isCurrentUserAdmin()

    private val aiService = ShamelaAiService()
    private val directApiKeyStore = DirectApiKeyStore(application)
    val voiceEngine = VoiceEngine(application)

    val directApiConfig: StateFlow<DirectApiConfig> = directApiKeyStore.config

    private val _isTestingApiKey = MutableStateFlow(false)
    val isTestingApiKey: StateFlow<Boolean> = _isTestingApiKey.asStateFlow()

    private val _apiKeyTestResult = MutableStateFlow<Pair<Boolean, String>?>(null)
    val apiKeyTestResult: StateFlow<Pair<Boolean, String>?> = _apiKeyTestResult.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    private val _currentScreen = MutableStateFlow(AppScreen.CHAT)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _activeCategoryId = MutableStateFlow("all")
    val activeCategoryId: StateFlow<String> = _activeCategoryId.asStateFlow()

    private val _chatSearchQuery = MutableStateFlow("")
    val chatSearchQuery: StateFlow<String> = _chatSearchQuery.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _pendingImageUri = MutableStateFlow<Uri?>(null)
    val pendingImageUri: StateFlow<Uri?> = _pendingImageUri.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _streamingMessageId = MutableStateFlow<String?>(null)
    val streamingMessageId: StateFlow<String?> = _streamingMessageId.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _isDictating = MutableStateFlow(false)
    val isDictating: StateFlow<Boolean> = _isDictating.asStateFlow()

    // Track local session image preview URIs without uploading heavy images into Firestore
    private val _localImagePreviews = MutableStateFlow<Map<String, String>>(emptyMap())
    val localImagePreviews: StateFlow<Map<String, String>> = _localImagePreviews.asStateFlow()

    // Voice Call State
    private val _voiceCallPhase = MutableStateFlow(VoiceCallPhase.IDLE)
    val voiceCallPhase: StateFlow<VoiceCallPhase> = _voiceCallPhase.asStateFlow()

    private val _voiceCallMuted = MutableStateFlow(false)
    val voiceCallMuted: StateFlow<Boolean> = _voiceCallMuted.asStateFlow()

    private val _voiceCallUserTranscript = MutableStateFlow("")
    val voiceCallUserTranscript: StateFlow<String> = _voiceCallUserTranscript.asStateFlow()

    private val _voiceCallAssistantText = MutableStateFlow("")
    val voiceCallAssistantText: StateFlow<String> = _voiceCallAssistantText.asStateFlow()

    private val _voiceCallError = MutableStateFlow<String?>(null)
    val voiceCallError: StateFlow<String?> = _voiceCallError.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var voiceCallJob: Job? = null
    private var isVoiceCallActive = false

    private val allConversations: StateFlow<List<CloudConversation>> = repository
        .observeConversations()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            _lastError.value = (firestoreError ?: error).localizedMessage ?: "Failed to sync conversations."
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val conversations: StateFlow<List<CloudConversation>> = combine(
        allConversations,
        _chatSearchQuery
    ) { list, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) list else list.filter { it.title.lowercase().contains(q) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<CloudMessage>> = _activeConversationId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(id)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _lastError.value = (firestoreError ?: error).localizedMessage ?: "Failed to load messages."
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val bookmarks: StateFlow<List<CloudBookmark>> = repository
        .observeBookmarks()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            _lastError.value = (firestoreError ?: error).localizedMessage ?: "Failed to load bookmarks."
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val remoteConfig: StateFlow<RemoteAppConfig> = adminRepo
        .observeMainConfig()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = RemoteAppConfig()
        )

    val remoteBackground: StateFlow<RemoteBackgroundConfig> = adminRepo
        .observeBackgroundConfig()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = RemoteBackgroundConfig()
        )

    val rawLanguages: StateFlow<List<RemoteLanguage>> = adminRepo
        .observeLanguages()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val effectiveLanguages: StateFlow<List<AppLanguage>> = rawLanguages
        .map { list ->
            val enabled = list.filter { it.enabled && it.code.isNotBlank() }
            if (enabled.isEmpty()) {
                SupportedLanguages.all
            } else {
                enabled.map {
                    AppLanguage(
                        code = it.code,
                        englishName = it.englishName.ifBlank { it.code.uppercase() },
                        nativeName = it.nativeName.ifBlank { it.englishName.ifBlank { it.code } },
                        bcp47 = it.bcp47.ifBlank { it.code },
                        isRtl = it.rtl
                    )
                }.sortedBy { if (it.code == "en") "" else it.englishName }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = SupportedLanguages.all
        )

    val rawLibraries: StateFlow<List<RemoteLibrary>> = adminRepo
        .observeLibraries()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val effectiveLibraries: StateFlow<List<RemoteLibrary>> = rawLibraries
        .map { list ->
            val enabled = list.filter { it.enabled && it.titleEn.isNotBlank() }
            if (enabled.isEmpty()) {
                ShamelaCatalog.categories.map { cat ->
                    RemoteLibrary(
                        id = cat.id,
                        titleEn = cat.titleEn,
                        titleAr = cat.titleAr,
                        description = cat.description,
                        keyWorks = cat.keyWorks,
                        samplePrompt = cat.samplePrompt,
                        iconKey = when (cat.id) {
                            "tafsir" -> "quran"
                            "hadith" -> "hadith"
                            "fiqh" -> "fiqh"
                            "aqeedah" -> "star"
                            "seerah" -> "history"
                            "adhkar" -> "dua"
                            "arabic" -> "arabic"
                            else -> "book"
                        },
                        enabled = true
                    )
                }
            } else {
                enabled
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ShamelaCatalog.categories.map { cat ->
                RemoteLibrary(
                    id = cat.id,
                    titleEn = cat.titleEn,
                    titleAr = cat.titleAr,
                    description = cat.description,
                    keyWorks = cat.keyWorks,
                    samplePrompt = cat.samplePrompt,
                    iconKey = when (cat.id) {
                        "tafsir" -> "quran"
                        "hadith" -> "hadith"
                        "fiqh" -> "fiqh"
                        "aqeedah" -> "star"
                        "seerah" -> "history"
                        "adhkar" -> "dua"
                        "arabic" -> "arabic"
                        else -> "book"
                    },
                    enabled = true
                )
            }
        )

    val mySupportTickets: StateFlow<List<SupportTicket>> = adminRepo
        .observeMySupportTickets()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val adminUsers: StateFlow<List<AppUserRecord>> = (
        if (isAdmin) adminRepo.observeAllUsersForAdmin() else flowOf(emptyList())
    )
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            _adminStatusMessage.value = "Could not load users: ${(firestoreError ?: error).localizedMessage}"
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val adminSupportTickets: StateFlow<List<SupportTicket>> = (
        if (isAdmin) adminRepo.observeAllSupportTicketsForAdmin() else flowOf(emptyList())
    )
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            _adminStatusMessage.value = "Could not load tickets: ${(firestoreError ?: error).localizedMessage}"
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _adminStatusMessage = MutableStateFlow<String?>(null)
    val adminStatusMessage: StateFlow<String?> = _adminStatusMessage.asStateFlow()

    private val _isAdminSaving = MutableStateFlow(false)
    val isAdminSaving: StateFlow<Boolean> = _isAdminSaving.asStateFlow()

    private val _appCheckDiagnostic = MutableStateFlow<AppCheckDiagnostic?>(null)
    val appCheckDiagnostic: StateFlow<AppCheckDiagnostic?> = _appCheckDiagnostic.asStateFlow()

    private val _isCheckingAppCheck = MutableStateFlow(false)
    val isCheckingAppCheck: StateFlow<Boolean> = _isCheckingAppCheck.asStateFlow()

    fun runAppCheckCheck() {
        viewModelScope.launch {
            _isCheckingAppCheck.value = true
            _appCheckDiagnostic.value = runAppCheckDiagnostic(application)
            _isCheckingAppCheck.value = false
        }
    }

    init {
        viewModelScope.launch {
            adminRepo.recordUserHeartbeat(settings.value.languageCode)
        }
        viewModelScope.launch {
            combine(settings, effectiveLanguages) { s, langs -> s to langs }
                .collect { (s, langs) ->
                    val lang = langs.firstOrNull { it.code == s.languageCode }
                        ?: SupportedLanguages.byCode(s.languageCode)
                    voiceEngine.configureVoice(lang.bcp47, s.speechRate, s.speechPitch)
                }
        }
    }

    private fun resolveActiveLanguage(code: String): AppLanguage =
        effectiveLanguages.value.firstOrNull { it.code == code }
            ?: SupportedLanguages.byCode(code)

    private fun resolveActiveLibrary(id: String): RemoteLibrary? =
        effectiveLibraries.value.firstOrNull { it.id == id }

    fun clearAdminStatus() {
        _adminStatusMessage.value = null
    }

    fun navigateTo(screen: AppScreen) {
        if (screen != AppScreen.VOICE_CALL && isVoiceCallActive) {
            endVoiceCall()
        }
        _currentScreen.value = screen
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepo.updateSettings(transform)
            adminRepo.recordUserHeartbeat(settings.value.languageCode)
        }
    }

    fun updateChatSearch(query: String) {
        _chatSearchQuery.value = query
    }

    fun updateComposerText(text: String) {
        _composerText.value = text
    }

    fun attachImage(uri: Uri?) {
        _pendingImageUri.value = uri
    }

    fun clearError() {
        _lastError.value = null
    }

    fun selectCategory(categoryId: String) {
        _activeCategoryId.value = categoryId
        val convId = _activeConversationId.value
        if (!convId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.updateConversationCategory(convId, categoryId)
                    .onFailure { _lastError.value = it.localizedMessage ?: "Could not update category." }
            }
        }
    }

    fun startNewChat(categoryId: String = "all") {
        stopGeneration()
        voiceEngine.stopSpeaking()
        _speakingMessageId.value = null
        _activeConversationId.value = null
        _activeCategoryId.value = categoryId
        _composerText.value = ""
        _pendingImageUri.value = null
        _lastError.value = null
        _currentScreen.value = AppScreen.CHAT
    }

    fun openConversation(conversationId: String) {
        stopGeneration()
        voiceEngine.stopSpeaking()
        _speakingMessageId.value = null
        _activeConversationId.value = conversationId
        _lastError.value = null
        _currentScreen.value = AppScreen.CHAT
        viewModelScope.launch {
            repository.getConversation(conversationId).getOrNull()?.let { conv ->
                _activeCategoryId.value = conv.shamelaCategoryId
            }
        }
    }

    fun togglePin(conversation: CloudConversation) {
        viewModelScope.launch {
            repository.updateConversationPinned(conversation.id, !conversation.pinned)
                .onFailure { _lastError.value = it.localizedMessage ?: "Could not update pin." }
        }
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            repository.updateConversationTitle(conversationId, cleaned)
                .onFailure { _lastError.value = it.localizedMessage ?: "Could not rename chat." }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
                .onSuccess {
                    if (_activeConversationId.value == conversationId) {
                        _activeConversationId.value = null
                    }
                }
                .onFailure { _lastError.value = it.localizedMessage ?: "Could not delete chat." }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            stopGeneration()
            repository.clearAllHistory()
                .onSuccess { _activeConversationId.value = null }
                .onFailure { _lastError.value = it.localizedMessage ?: "Could not clear history." }
        }
    }

    fun toggleBookmark(message: CloudMessage) {
        val convId = _activeConversationId.value ?: return
        viewModelScope.launch {
            repository.toggleBookmark(convId, message)
                .onFailure { _lastError.value = it.localizedMessage ?: "Could not update bookmark." }
        }
    }

    fun removeBookmark(bookmark: CloudBookmark) {
        viewModelScope.launch {
            repository.removeBookmark(bookmark)
                .onFailure { _lastError.value = it.localizedMessage ?: "Could not remove bookmark." }
        }
    }

    fun sendMessage(overridePrompt: String? = null, overrideCategoryId: String? = null) {
        if (_isStreaming.value) return
        val text = (overridePrompt ?: _composerText.value).trim()
        val imageUri = if (overridePrompt == null) _pendingImageUri.value else null
        if (text.isBlank() && imageUri == null) return

        val currentCategory = overrideCategoryId ?: _activeCategoryId.value
        if (overrideCategoryId != null) {
            _activeCategoryId.value = overrideCategoryId
        }

        _composerText.value = ""
        _pendingImageUri.value = null
        _lastError.value = null
        _currentScreen.value = AppScreen.CHAT

        activeGenerationJob = viewModelScope.launch {
            var currentConvId: String? = null
            var placeholderId: String? = null
            try {
                val convId = _activeConversationId.value ?: run {
                    val initialTitle = text.ifBlank { "Image Inquiry" }.take(38)
                    val createdId = repository.createConversation(initialTitle, currentCategory)
                        .getOrElse { err ->
                            _lastError.value = err.localizedMessage ?: "Failed to create conversation."
                            return@launch
                        }
                    _activeConversationId.value = createdId
                    createdId
                }
                currentConvId = convId

                val historyBefore = repository.getMessagesSnapshot(convId).getOrDefault(emptyList())

                val userMsgText = text.ifBlank { "Please analyze this image." }
                val userMsgId = repository.addMessage(
                    conversationId = convId,
                    role = "user",
                    text = userMsgText,
                    shamelaCategoryId = currentCategory,
                    hasImage = imageUri != null
                ).getOrElse { err ->
                    _lastError.value = err.localizedMessage ?: "Failed to send message."
                    return@launch
                }

                if (imageUri != null) {
                    _localImagePreviews.value = _localImagePreviews.value + (userMsgId to imageUri.toString())
                }
                repository.touchConversation(convId)

                placeholderId = repository.addMessage(
                    conversationId = convId,
                    role = "model",
                    text = "",
                    shamelaCategoryId = currentCategory
                ).getOrElse { err ->
                    _lastError.value = err.localizedMessage ?: "Failed to prepare response."
                    return@launch
                }

                _isStreaming.value = true
                _streamingMessageId.value = placeholderId
                _streamingText.value = ""

                val bitmap = imageUri?.let { uri ->
                    withContext(Dispatchers.IO) {
                        ImageHelper.loadScaledBitmap(application, uri)
                    }
                }

                val currentSettings = settings.value
                val currentLang = resolveActiveLanguage(currentSettings.languageCode)
                val currentLibrary = resolveActiveLibrary(currentCategory)
                val customPrompt = remoteConfig.value.customSystemPrompt

                launch {
                    adminRepo.recordUserHeartbeat(currentSettings.languageCode, incrementMessagesBy = 1L)
                }

                val fullText = aiService.streamReply(
                    historyMessages = historyBefore,
                    userText = userMsgText,
                    attachedBitmap = bitmap,
                    settings = currentSettings,
                    shamelaCategoryId = currentCategory,
                    isVoiceCall = false,
                    activeLanguage = currentLang,
                    activeLibrary = currentLibrary,
                    customSystemPrompt = customPrompt,
                    directApiConfig = directApiConfig.value,
                    onChunk = { accumulated ->
                        _streamingText.value = accumulated
                    }
                )

                if (fullText.isNotBlank()) {
                    repository.updateMessageText(convId, placeholderId, fullText, failed = false)
                    repository.touchConversation(convId)
                    if (currentSettings.autoSpeakReplies) {
                        speakMessage(placeholderId, fullText)
                    }
                    if (historyBefore.isEmpty()) {
                        launch {
                            val smartTitle = aiService.generateTitle(
                                userMsgText,
                                currentSettings.languageCode,
                                activeLanguage = currentLang,
                                directApiConfig = directApiConfig.value
                            )
                            repository.updateConversationTitle(convId, smartTitle)
                        }
                    }
                } else {
                    val emptyMsg = "AI Islam returned an empty response. Please try again."
                    repository.updateMessageText(convId, placeholderId, emptyMsg, failed = true)
                    _lastError.value = emptyMsg
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI response timed out", e)
                handleGenerationError(
                    currentConvId,
                    placeholderId,
                    "The response timed out. Please check your connection and try again."
                )
            } catch (e: CancellationException) {
                val partial = _streamingText.value
                if (currentConvId != null && placeholderId != null) {
                    if (partial.isNotBlank()) {
                        repository.updateMessageText(currentConvId, placeholderId, partial, failed = false)
                    } else {
                        repository.deleteMessage(currentConvId, placeholderId)
                    }
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                val baseErr = e.localizedMessage ?: "Unable to reach AI Islam. Please try again."
                val finalErr = if (!directApiConfig.value.isActive && baseErr.contains("App Check", ignoreCase = true)) {
                    "$baseErr\nProvider: $activeAppCheckProvider. Please wait a few minutes before retrying."
                } else {
                    baseErr
                }
                handleGenerationError(currentConvId, placeholderId, finalErr)
            } finally {
                _isStreaming.value = false
                _streamingMessageId.value = null
                _streamingText.value = ""
            }
        }
    }

    private suspend fun handleGenerationError(
        convId: String?,
        msgId: String?,
        errorText: String
    ) {
        if (convId != null && msgId != null) {
            val partial = _streamingText.value
            val body = if (partial.isNotBlank()) "$partial\n\n[$errorText]" else errorText
            repository.updateMessageText(convId, msgId, body, failed = true)
        }
        _lastError.value = errorText
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
    }

    fun regenerateLastReply() {
        if (_isStreaming.value) return
        val convId = _activeConversationId.value ?: return
        viewModelScope.launch {
            val snapshot = repository.getMessagesSnapshot(convId).getOrDefault(emptyList())
            val lastMsg = snapshot.lastOrNull() ?: return@launch
            val lastUserMsg = snapshot.lastOrNull { it.role == "user" } ?: return@launch
            if (lastMsg.role == "model") {
                repository.deleteMessage(convId, lastMsg.id)
            }
            val savedPreview = _localImagePreviews.value[lastUserMsg.id]?.let { Uri.parse(it) }
            val currentCategory = lastUserMsg.shamelaCategoryId
            repository.deleteMessage(convId, lastUserMsg.id)
            _pendingImageUri.value = savedPreview
            sendMessage(overridePrompt = lastUserMsg.text, overrideCategoryId = currentCategory)
        }
    }

    fun speakMessage(messageId: String, text: String) {
        if (_speakingMessageId.value == messageId && voiceEngine.isSpeaking.value) {
            voiceEngine.stopSpeaking()
            _speakingMessageId.value = null
            return
        }
        _speakingMessageId.value = messageId
        voiceEngine.speak(text) {
            _speakingMessageId.value = null
        }
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
        _speakingMessageId.value = null
    }

    fun testVoice() {
        val lang = resolveActiveLanguage(settings.value.languageCode)
        val appTitle = remoteConfig.value.appTitle.ifBlank { "AI Islam" }
        val sample = when (lang.code) {
            "ar" -> "السلام عليكم ورحمة الله وبركاته. أهلاً بك في $appTitle."
            "ps" -> "السلام علیکم ورحمة الله وبرکاته. $appTitle ته ښه راغلاست."
            "ur" -> "السلام علیکم ورحمۃ اللہ وبرکاتہ۔ $appTitle میں خوش آمدید۔"
            "fa" -> "السلام علیکم و رحمة الله و برکاته. به $appTitle خوش آمدید."
            "tr" -> "Esselamu aleykum ve rahmetullahi ve berekatuh. $appTitle'a hoş geldiniz."
            else -> "Assalamu alaykum. Welcome to $appTitle, powered by ${remoteConfig.value.shamelaBadge}."
        }
        voiceEngine.configureVoice(lang.bcp47, settings.value.speechRate, settings.value.speechPitch)
        voiceEngine.speak(sample)
    }

    fun toggleDictation() {
        if (_isDictating.value) {
            voiceEngine.stopListening()
            _isDictating.value = false
            return
        }
        val lang = resolveActiveLanguage(settings.value.languageCode)
        _isDictating.value = true
        voiceEngine.startListening(
            localeTag = lang.bcp47,
            onResult = { spoken ->
                _isDictating.value = false
                val existing = _composerText.value.trim()
                _composerText.value = if (existing.isEmpty()) spoken else "$existing $spoken"
            },
            onError = { err ->
                _isDictating.value = false
                if (err != "NO_MATCH" && err != "TIMEOUT") {
                    _lastError.value = err
                }
            }
        )
    }

    fun startVoiceCall() {
        stopGeneration()
        voiceEngine.stopSpeaking()
        _speakingMessageId.value = null
        isVoiceCallActive = true
        _voiceCallMuted.value = false
        _voiceCallError.value = null
        _voiceCallUserTranscript.value = ""
        _voiceCallAssistantText.value = ""
        _currentScreen.value = AppScreen.VOICE_CALL
        listenInVoiceCall()
    }

    fun endVoiceCall() {
        isVoiceCallActive = false
        voiceCallJob?.cancel()
        voiceCallJob = null
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        _voiceCallPhase.value = VoiceCallPhase.IDLE
        if (_currentScreen.value == AppScreen.VOICE_CALL) {
            _currentScreen.value = AppScreen.CHAT
        }
    }

    fun toggleVoiceCallMute() {
        val nextMuted = !_voiceCallMuted.value
        _voiceCallMuted.value = nextMuted
        if (nextMuted) {
            voiceEngine.stopListening()
            _voiceCallPhase.value = VoiceCallPhase.MUTED
        } else if (isVoiceCallActive) {
            listenInVoiceCall()
        }
    }

    fun onVoiceOrbTapped() {
        if (!isVoiceCallActive) return
        when (_voiceCallPhase.value) {
            VoiceCallPhase.SPEAKING -> {
                voiceEngine.stopSpeaking()
                listenInVoiceCall()
            }
            VoiceCallPhase.THINKING -> {
                voiceCallJob?.cancel()
                listenInVoiceCall()
            }
            VoiceCallPhase.MUTED -> {
                _voiceCallMuted.value = false
                listenInVoiceCall()
            }
            VoiceCallPhase.ERROR, VoiceCallPhase.IDLE -> listenInVoiceCall()
            VoiceCallPhase.LISTENING -> Unit
        }
    }

    private fun listenInVoiceCall() {
        if (!isVoiceCallActive || _voiceCallMuted.value) return
        val lang = resolveActiveLanguage(settings.value.languageCode)
        _voiceCallPhase.value = VoiceCallPhase.LISTENING
        _voiceCallError.value = null

        voiceEngine.startListening(
            localeTag = lang.bcp47,
            onResult = { spoken ->
                if (!isVoiceCallActive) return@startListening
                _voiceCallUserTranscript.value = spoken
                handleVoiceCallQuery(spoken)
            },
            onError = { err ->
                if (!isVoiceCallActive) return@startListening
                if (err == "NO_MATCH" || err == "TIMEOUT") {
                    viewModelScope.launch {
                        delay(450)
                        if (isVoiceCallActive && !_voiceCallMuted.value && _voiceCallPhase.value == VoiceCallPhase.LISTENING) {
                            listenInVoiceCall()
                        }
                    }
                } else {
                    _voiceCallError.value = err
                    _voiceCallPhase.value = VoiceCallPhase.ERROR
                }
            }
        )
    }

    private fun handleVoiceCallQuery(spokenQuestion: String) {
        voiceCallJob?.cancel()
        voiceCallJob = viewModelScope.launch {
            _voiceCallPhase.value = VoiceCallPhase.THINKING
            _voiceCallAssistantText.value = ""
            try {
                val convId = _activeConversationId.value ?: run {
                    val createdId = repository.createConversation(
                        spokenQuestion.take(36),
                        _activeCategoryId.value
                    ).getOrElse { err ->
                        _voiceCallError.value = err.localizedMessage ?: "Cloud sync error."
                        _voiceCallPhase.value = VoiceCallPhase.ERROR
                        return@launch
                    }
                    _activeConversationId.value = createdId
                    createdId
                }

                val historyBefore = repository.getMessagesSnapshot(convId).getOrDefault(emptyList())
                repository.addMessage(convId, "user", spokenQuestion, _activeCategoryId.value)

                val reply = aiService.streamReply(
                    historyMessages = historyBefore,
                    userText = spokenQuestion,
                    attachedBitmap = null,
                    settings = settings.value,
                    shamelaCategoryId = _activeCategoryId.value,
                    isVoiceCall = true,
                    activeLanguage = resolveActiveLanguage(settings.value.languageCode),
                    activeLibrary = resolveActiveLibrary(_activeCategoryId.value),
                    customSystemPrompt = remoteConfig.value.customSystemPrompt,
                    directApiConfig = directApiConfig.value,
                    onChunk = { accumulated ->
                        _voiceCallAssistantText.value = accumulated
                    }
                )
                launch {
                    adminRepo.recordUserHeartbeat(settings.value.languageCode, incrementMessagesBy = 1L)
                }

                if (reply.isNotBlank()) {
                    repository.addMessage(convId, "model", reply, _activeCategoryId.value)
                    repository.touchConversation(convId)

                    if (!isVoiceCallActive) return@launch
                    _voiceCallPhase.value = VoiceCallPhase.SPEAKING
                    voiceEngine.speak(reply) {
                        viewModelScope.launch {
                            if (isVoiceCallActive && !_voiceCallMuted.value) {
                                delay(350)
                                listenInVoiceCall()
                            }
                        }
                    }
                } else {
                    _voiceCallError.value = "Empty reply received."
                    _voiceCallPhase.value = VoiceCallPhase.ERROR
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice call AI error", e)
                val baseErr = e.localizedMessage ?: "Voice response failed."
                val finalErr = if (!directApiConfig.value.isActive && baseErr.contains("App Check", ignoreCase = true)) {
                    "$baseErr\nProvider: $activeAppCheckProvider. Please wait a few minutes before retrying."
                } else {
                    baseErr
                }
                _voiceCallError.value = finalErr
                _voiceCallPhase.value = VoiceCallPhase.ERROR
            }
        }
    }

    // --- Support Tickets (User) ---
    fun submitSupportTicket(
        category: String,
        subject: String,
        message: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            adminRepo.submitSupportTicket(category, subject, message)
                .onSuccess { onResult(true, "Message sent to the Admin team.") }
                .onFailure { onResult(false, it.localizedMessage ?: "Failed to send message.") }
        }
    }

    // --- Admin Panel Mutations ---
    private fun runAdminTask(successMsg: String, block: suspend () -> Result<Unit>) {
        if (!isAdmin) {
            _adminStatusMessage.value = "Admin privileges required."
            return
        }
        viewModelScope.launch {
            _isAdminSaving.value = true
            block()
                .onSuccess { _adminStatusMessage.value = successMsg }
                .onFailure { _adminStatusMessage.value = it.localizedMessage ?: "Operation failed." }
            _isAdminSaving.value = false
        }
    }

    fun saveRemoteMainConfig(config: RemoteAppConfig) {
        runAdminTask("App text, branding, and AI settings published live.") {
            adminRepo.saveMainConfig(config)
        }
    }

    fun uploadAdminBackground(uri: Uri, opacity: Double) {
        if (!isAdmin) {
            _adminStatusMessage.value = "Admin privileges required."
            return
        }
        viewModelScope.launch {
            _isAdminSaving.value = true
            val encoded = withContext(Dispatchers.IO) {
                ImageHelper.encodeBackgroundToBase64(application, uri)
            }
            if (encoded.isNullOrBlank()) {
                _adminStatusMessage.value = "Could not compress image. Choose a smaller photo."
            } else {
                adminRepo.saveBackgroundConfig(imageUrl = "", imageDataBase64 = encoded, opacity = opacity)
                    .onSuccess { _adminStatusMessage.value = "Background image published to all users." }
                    .onFailure { _adminStatusMessage.value = it.localizedMessage ?: "Failed to save background." }
            }
            _isAdminSaving.value = false
        }
    }

    fun saveAdminBackgroundSettings(imageUrl: String, opacity: Double) {
        val cleaned = imageUrl.trim()
        if (cleaned.isNotEmpty() && !cleaned.startsWith("https://", ignoreCase = true)) {
            _adminStatusMessage.value = "Background URL must start with https://"
            return
        }
        val keepBase64 = if (cleaned.isEmpty()) remoteBackground.value.imageDataBase64 else ""
        runAdminTask("Background updated live.") {
            adminRepo.saveBackgroundConfig(
                imageUrl = cleaned,
                imageDataBase64 = keepBase64,
                opacity = opacity
            )
        }
    }

    fun clearAdminBackground() {
        runAdminTask("Background image removed for all users.") {
            adminRepo.clearBackground()
        }
    }

    fun saveAdminLanguage(language: RemoteLanguage) {
        runAdminTask("Language saved and synced.") {
            adminRepo.saveLanguage(language)
        }
    }

    fun deleteAdminLanguage(code: String) {
        runAdminTask("Language removed.") {
            adminRepo.deleteLanguage(code)
        }
    }

    fun seedDefaultLanguages() {
        runAdminTask("Default 24 languages synced to Firestore.") {
            adminRepo.seedDefaultLanguages()
        }
    }

    fun saveAdminLibrary(idOverride: String?, library: RemoteLibrary) {
        runAdminTask("Library section saved and synced.") {
            adminRepo.saveLibrary(idOverride, library)
        }
    }

    fun deleteAdminLibrary(libraryId: String) {
        runAdminTask("Library section deleted.") {
            adminRepo.deleteLibrary(libraryId)
        }
    }

    fun seedDefaultLibraries() {
        runAdminTask("Default Shamela library sections synced.") {
            adminRepo.seedDefaultLibraries()
        }
    }

    fun replyToSupportTicket(ticketId: String, reply: String, markResolved: Boolean) {
        runAdminTask(if (markResolved) "Reply sent and ticket resolved." else "Reply sent to user.") {
            adminRepo.replyToTicket(ticketId, reply, markResolved)
        }
    }

    fun deleteSupportTicket(ticketId: String) {
        runAdminTask("Support ticket deleted.") {
            adminRepo.deleteTicket(ticketId)
        }
    }

    // --- Admin Direct Gemini API Key (Encrypted Local Admin Device Only) ---
    fun clearApiKeyTestResult() {
        _apiKeyTestResult.value = null
    }

    fun saveDirectApiConfig(enabled: Boolean, apiKey: String, modelId: String) {
        if (!isAdmin) {
            _adminStatusMessage.value = "Admin privileges required."
            return
        }
        val cleaned = apiKey.trim()
        if (enabled && cleaned.isEmpty()) {
            _adminStatusMessage.value = "Paste a Gemini API key before enabling Direct API mode."
            return
        }
        val saved = directApiKeyStore.save(enabled = enabled, apiKey = cleaned, modelId = modelId)
        _adminStatusMessage.value = when {
            !saved -> "Could not securely store API key on this device."
            enabled && cleaned.isNotEmpty() -> "Direct Gemini API key saved locally and enabled."
            else -> "Switched back to Firebase AI Logic."
        }
    }

    fun clearDirectApiKey() {
        if (!isAdmin) {
            _adminStatusMessage.value = "Admin privileges required."
            return
        }
        directApiKeyStore.clearKey()
        _apiKeyTestResult.value = null
        _adminStatusMessage.value = "Local API key removed. Using Firebase AI Logic."
    }

    fun testDirectApiKey(apiKey: String, modelId: String) {
        if (!isAdmin) {
            _adminStatusMessage.value = "Admin privileges required."
            return
        }
        viewModelScope.launch {
            _isTestingApiKey.value = true
            _apiKeyTestResult.value = null
            aiService.testDirectApiKey(apiKey, modelId)
                .onSuccess { msg -> _apiKeyTestResult.value = true to msg }
                .onFailure { err ->
                    _apiKeyTestResult.value = false to (err.localizedMessage ?: "API key test failed.")
                }
            _isTestingApiKey.value = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }
}
