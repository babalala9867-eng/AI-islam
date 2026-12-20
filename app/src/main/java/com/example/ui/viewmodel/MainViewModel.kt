package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.ShamelaAiService
import com.example.data.cloud.CloudBookmark
import com.example.data.cloud.CloudConversation
import com.example.data.cloud.CloudMessage
import com.example.data.cloud.FirestoreChatRepository
import com.example.data.local.SettingsRepository
import com.example.data.voice.VoiceEngine
import com.example.domain.AppSettings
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "MainViewModel"

enum class AppScreen {
    CHAT,
    VOICE_CALL,
    SHAMELA_LIBRARY,
    BOOKMARKS,
    SETTINGS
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
    private val settingsRepo: SettingsRepository
) : ViewModel() {

    private val aiService = ShamelaAiService()
    val voiceEngine = VoiceEngine(application)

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

    init {
        viewModelScope.launch {
            settings.collect { s ->
                val lang = SupportedLanguages.byCode(s.languageCode)
                voiceEngine.configureVoice(lang.bcp47, s.speechRate, s.speechPitch)
            }
        }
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
                val fullText = aiService.streamReply(
                    historyMessages = historyBefore,
                    userText = userMsgText,
                    attachedBitmap = bitmap,
                    settings = currentSettings,
                    shamelaCategoryId = currentCategory,
                    isVoiceCall = false,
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
                                currentSettings.languageCode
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
                handleGenerationError(
                    currentConvId,
                    placeholderId,
                    e.localizedMessage ?: "Unable to reach AI Islam. Please try again."
                )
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
        val lang = SupportedLanguages.byCode(settings.value.languageCode)
        val sample = when (lang.code) {
            "ar" -> "السلام عليكم ورحمة الله وبركاته. أهلاً بك في AI Islam."
            "ps" -> "السلام علیکم ورحمة الله وبرکاته. AI Islam ته ښه راغلاست."
            "ur" -> "السلام علیکم ورحمۃ اللہ وبرکاتہ۔ AI Islam میں خوش آمدید۔"
            "fa" -> "السلام علیکم و رحمة الله و برکاته. به AI Islam خوش آمدید."
            "tr" -> "Esselamu aleykum ve rahmetullahi ve berekatuh. AI Islam'a hoş geldiniz."
            else -> "Assalamu alaykum. Welcome to AI Islam, powered by Al-Maktaba Al-Shamela."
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
        val lang = SupportedLanguages.byCode(settings.value.languageCode)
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
        val lang = SupportedLanguages.byCode(settings.value.languageCode)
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
                    onChunk = { accumulated ->
                        _voiceCallAssistantText.value = accumulated
                    }
                )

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
                _voiceCallError.value = e.localizedMessage ?: "Voice response failed."
                _voiceCallPhase.value = VoiceCallPhase.ERROR
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }
}
