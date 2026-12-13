package com.example.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.KarsimaDatabase
import com.example.data.local.SessionDataStore
import com.example.data.repository.JoyoFeatureRepository
import com.example.data.repository.VoiceAgencyRepository
import com.example.domain.matching.NextSwipeDecision
import com.example.domain.model.ActiveCallSession
import com.example.domain.model.AgencySummary
import com.example.domain.model.AudioOutputRoute
import com.example.domain.model.BiometricVerificationStatus
import com.example.domain.model.CallMode
import com.example.domain.model.CoinPackage
import com.example.domain.model.ConnectionQuality
import com.example.domain.model.DiamondPayoutRequest
import com.example.domain.model.DirectMessage
import com.example.domain.model.FilterRelaxLevel
import com.example.domain.model.FriendItem
import com.example.domain.model.GiftType
import com.example.domain.model.HostApplicationItem
import com.example.domain.model.HostSpecialty
import com.example.domain.model.InCallMessage
import com.example.domain.model.MatchFilter
import com.example.domain.model.ModerationActionType
import com.example.domain.model.ModerationAuditEntry
import com.example.domain.model.ModerationStats
import com.example.domain.model.NotificationItem
import com.example.domain.model.ReportItem
import com.example.domain.model.ReportReason
import com.example.domain.model.UserProfile
import com.example.domain.model.UserSettingsPreferences
import com.example.domain.model.VoiceRoomCategory
import com.example.domain.model.VoiceRoomMessage
import com.example.domain.model.VoiceRoomSeat
import com.example.domain.model.VoiceRoomSummary
import com.example.domain.model.VoiceVibe
import com.example.domain.model.WalletSummary
import com.example.domain.model.WalletTransaction
import com.example.notifications.JoyoNotificationHelper
import com.example.safety.SafetyModerator
import com.example.security.BiometricAuthHelper
import com.example.security.VoiceprintRecorder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class MatchFlowStage {
    IDLE,
    SEARCHING,
    IN_CALL,
    CALL_ENDED
}

data class JoyoFeatureUiState(
    val stage: MatchFlowStage = MatchFlowStage.IDLE,
    val activeFilter: MatchFilter = MatchFilter(),
    val searchElapsedSeconds: Int = 0,
    val relaxLevel: FilterRelaxLevel = FilterRelaxLevel.NONE,
    val showRelaxSuggestion: Boolean = false,
    val activeCall: ActiveCallSession? = null,
    val lastEndedPeer: UserProfile? = null,
    val lastEndedSessionId: String? = null,
    val lastCallEndReason: String? = null,
    val isMicMuted: Boolean = false,
    val audioRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    val connectionQuality: ConnectionQuality = ConnectionQuality.EXCELLENT,
    val reconnectSecondsLeft: Int? = null,
    val inCallMessages: List<InCallMessage> = emptyList(),
    val rateLimitSecondsLeft: Long = 0L,
    val safetyWarningBanner: String? = null,
    val activeChatPeer: UserProfile? = null,
    val activeVoiceRoomId: String? = null,
    val isRecordingVoiceprint: Boolean = false,
    val lastVoiceRmsPeak: Float? = null,
    val moderationStats: ModerationStats? = null,
    val searchedUsers: List<UserProfile> = emptyList(),
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false
)

class JoyoViewModel(
    private val repository: JoyoFeatureRepository,
    private val voiceAgencyRepository: VoiceAgencyRepository,
    private val currentUserId: String,
    private val appContext: Context? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(JoyoFeatureUiState())
    val uiState: StateFlow<JoyoFeatureUiState> = _uiState.asStateFlow()

    val settings: StateFlow<UserSettingsPreferences> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UserSettingsPreferences())

    val onlineCount: StateFlow<Int> = repository.observeOnlineCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    val friends: StateFlow<List<FriendItem>> = repository.observeFriends(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val notifications: StateFlow<List<NotificationItem>> = repository.observeNotifications(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val blockedUsers: StateFlow<List<UserProfile>> = repository.observeBlockedUsers(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val wallet: StateFlow<WalletSummary> = repository.observeWallet(currentUserId)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            WalletSummary(currentUserId, 0L, 0L, false, null)
        )

    val transactions: StateFlow<List<WalletTransaction>> = repository.observeTransactions(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val voiceRooms: StateFlow<List<VoiceRoomSummary>> = voiceAgencyRepository.observeVoiceRooms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val agencies: StateFlow<List<AgencySummary>> = voiceAgencyRepository.observeAgencies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val hostApplications: StateFlow<List<HostApplicationItem>> = voiceAgencyRepository.observeHostApplications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val diamondPayouts: StateFlow<List<DiamondPayoutRequest>> = voiceAgencyRepository.observeDiamondPayouts(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val hardwareCap = appContext?.let { BiometricAuthHelper.checkCapability(it) }
    val biometricStatus: StateFlow<BiometricVerificationStatus> = voiceAgencyRepository
        .observeBiometricProfile(
            userId = currentUserId,
            hardwareAvailable = hardwareCap?.isAvailable ?: false,
            hardwareLabelTr = hardwareCap?.statusLabelTr ?: "Cihaz biyometrisi kontrol ediliyor"
        )
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            BiometricVerificationStatus(false, "Kontrol ediliyor", false, false, false, null, null)
        )

    val allReports: StateFlow<List<ReportItem>> = repository.observeAllReports()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val moderationAudit: StateFlow<List<ModerationAuditEntry>> = repository.observeModerationActions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private var searchJob: Job? = null
    private var cooldownJob: Job? = null
    private var reconnectJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureWalletInitialized(currentUserId)
            repository.ensureLocalTestQueueSeeded()
            voiceAgencyRepository.ensureVoiceAndAgencySeeded()
            settings.collect { prefs ->
                _uiState.update { state ->
                    if (state.stage == MatchFlowStage.IDLE) {
                        state.copy(activeFilter = prefs.defaultFilter)
                    } else state
                }
            }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null, safetyWarningBanner = null) }
    }

    fun updateFilter(filter: MatchFilter) {
        val audioOnlyFilter = filter.copy(mode = CallMode.AUDIO)
        _uiState.update { it.copy(activeFilter = audioOnlyFilter) }
        viewModelScope.launch {
            repository.saveSettings(settings.value.copy(defaultFilter = audioOnlyFilter), currentUserId)
        }
    }

    fun setVoiceVibe(vibe: VoiceVibe) {
        updateFilter(_uiState.value.activeFilter.copy(vibe = vibe))
    }

    // --- 1-1 Sesli Eşleşme ---

    fun startSearch(requester: UserProfile) {
        if (requester.id != currentUserId) return
        when (val decision = repository.checkNextSwipeRateLimit()) {
            is NextSwipeDecision.RateLimited -> {
                startCooldownCountdown(decision.cooldownSeconds)
                return
            }
            NextSwipeDecision.Allowed -> Unit
        }

        searchJob?.cancel()
        _uiState.update {
            it.copy(
                stage = MatchFlowStage.SEARCHING,
                searchElapsedSeconds = 0,
                relaxLevel = FilterRelaxLevel.NONE,
                showRelaxSuggestion = false,
                bannerMessage = null,
                safetyWarningBanner = null
            )
        }

        searchJob = viewModelScope.launch {
            val startMillis = System.currentTimeMillis()
            for (sec in 0..60) {
                if (sec == 30) {
                    _uiState.update {
                        it.copy(
                            showRelaxSuggestion = true,
                            relaxLevel = FilterRelaxLevel.CITY_RELAXED
                        )
                    }
                } else if (sec == 45) {
                    _uiState.update {
                        it.copy(
                            showRelaxSuggestion = true,
                            relaxLevel = FilterRelaxLevel.COUNTRY_RELAXED
                        )
                    }
                }

                if (sec >= 1) {
                    val waitMs = System.currentTimeMillis() - startMillis
                    val result = repository.findAndStartMatch(
                        requester = requester,
                        filter = _uiState.value.activeFilter,
                        relaxLevel = _uiState.value.relaxLevel,
                        waitDurationMillis = waitMs
                    )
                    val session = result.getOrNull()
                    if (session != null) {
                        _uiState.update {
                            it.copy(
                                stage = MatchFlowStage.IN_CALL,
                                activeCall = session,
                                isMicMuted = false,
                                connectionQuality = ConnectionQuality.EXCELLENT,
                                reconnectSecondsLeft = null,
                                inCallMessages = emptyList()
                            )
                        }
                        return@launch
                    }
                }
                delay(1_000L)
                _uiState.update { it.copy(searchElapsedSeconds = sec + 1) }
            }

            _uiState.update {
                it.copy(
                    stage = MatchFlowStage.IDLE,
                    bannerMessage = "Şu an sesli filtrelerine uygun kimse bulunamadı. Filtreni genişleterek tekrar dene.",
                    bannerIsError = true
                )
            }
        }
    }

    fun relaxFiltersNow(requester: UserProfile) {
        val currentRelax = _uiState.value.relaxLevel
        val nextRelax = when (currentRelax) {
            FilterRelaxLevel.NONE -> FilterRelaxLevel.CITY_RELAXED
            FilterRelaxLevel.CITY_RELAXED -> FilterRelaxLevel.COUNTRY_RELAXED
            FilterRelaxLevel.COUNTRY_RELAXED -> FilterRelaxLevel.COUNTRY_RELAXED
        }
        _uiState.update {
            it.copy(
                relaxLevel = nextRelax,
                showRelaxSuggestion = false,
                bannerMessage = nextRelax.noticeTr,
                bannerIsError = false
            )
        }
        viewModelScope.launch {
            val match = repository.findAndStartMatch(
                requester = requester,
                filter = _uiState.value.activeFilter,
                relaxLevel = nextRelax,
                waitDurationMillis = _uiState.value.searchElapsedSeconds * 1000L
            ).getOrNull()
            if (match != null) {
                searchJob?.cancel()
                _uiState.update {
                    it.copy(
                        stage = MatchFlowStage.IN_CALL,
                        activeCall = match,
                        inCallMessages = emptyList()
                    )
                }
            }
        }
    }

    fun cancelSearch() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                stage = MatchFlowStage.IDLE,
                searchElapsedSeconds = 0,
                showRelaxSuggestion = false
            )
        }
    }

    fun nextMatch(requester: UserProfile) {
        val currentCall = _uiState.value.activeCall
        viewModelScope.launch {
            if (currentCall != null) {
                repository.finishCallSession(currentCall.sessionId, "NEXT_PRESSED")
            }
            startSearch(requester)
        }
    }

    fun endCurrentCall(reason: String = "USER_LEFT") {
        val call = _uiState.value.activeCall ?: return
        reconnectJob?.cancel()
        viewModelScope.launch {
            repository.finishCallSession(call.sessionId, reason)
            _uiState.update {
                it.copy(
                    stage = MatchFlowStage.CALL_ENDED,
                    activeCall = null,
                    lastEndedPeer = call.peer,
                    lastEndedSessionId = call.sessionId,
                    lastCallEndReason = reason
                )
            }
        }
    }

    fun dismissCallEnded() {
        _uiState.update {
            it.copy(
                stage = MatchFlowStage.IDLE,
                lastEndedPeer = null,
                lastEndedSessionId = null,
                lastCallEndReason = null
            )
        }
    }

    fun toggleMic() {
        _uiState.update { it.copy(isMicMuted = !it.isMicMuted) }
    }

    fun toggleAudioRoute() {
        _uiState.update {
            val next = if (it.audioRoute == AudioOutputRoute.SPEAKER) {
                AudioOutputRoute.EARPIECE
            } else {
                AudioOutputRoute.SPEAKER
            }
            it.copy(audioRoute = next)
        }
    }

    fun cycleConnectionQualityForTest() {
        val next = when (_uiState.value.connectionQuality) {
            ConnectionQuality.EXCELLENT -> ConnectionQuality.GOOD
            ConnectionQuality.GOOD -> ConnectionQuality.WEAK
            ConnectionQuality.WEAK -> ConnectionQuality.EXCELLENT
            ConnectionQuality.RECONNECTING -> ConnectionQuality.EXCELLENT
        }
        _uiState.update { it.copy(connectionQuality = next) }
    }

    fun simulateConnectionDropAndReconnect() {
        if (_uiState.value.activeCall == null) return
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    connectionQuality = ConnectionQuality.RECONNECTING,
                    reconnectSecondsLeft = 10
                )
            }
            for (sec in 10 downTo 1) {
                _uiState.update { it.copy(reconnectSecondsLeft = sec) }
                delay(1_000L)
            }
            val call = _uiState.value.activeCall ?: return@launch
            repository.finishCallSession(call.sessionId, "RECONNECT_TIMEOUT")
            _uiState.update {
                it.copy(
                    stage = MatchFlowStage.CALL_ENDED,
                    activeCall = null,
                    lastEndedPeer = call.peer,
                    lastEndedSessionId = call.sessionId,
                    reconnectSecondsLeft = null,
                    bannerMessage = "Ses bağlantısı 10 saniye içinde kurulamadı. Yeniden eşleşebilirsin.",
                    bannerIsError = true
                )
            }
        }
    }

    fun sendInCallMessage(rawText: String, senderName: String) {
        val clean = SafetyModerator.sanitizePlainText(rawText, SafetyModerator.MAX_IN_CALL_CHAT_LENGTH)
        if (clean.isEmpty()) return
        val msg = InCallMessage(
            id = UUID.randomUUID().toString(),
            senderId = currentUserId,
            senderLabel = senderName,
            text = clean,
            sentAtMillis = System.currentTimeMillis()
        )
        _uiState.update { it.copy(inCallMessages = it.inCallMessages + msg) }
    }

    fun runSafetyAudioInspection(abuseAudioScore: Float, underageRiskScore: Float) {
        val call = _uiState.value.activeCall ?: return
        val result = SafetyModerator.evaluateAudioSample(abuseAudioScore, underageRiskScore)
        if (result.shouldForceEndCall) {
            viewModelScope.launch {
                val reason = SafetyModerator.mappedReportReasonForSafetyViolation(result.verdict)
                if (reason != null) {
                    repository.submitReport(
                        reporterId = currentUserId,
                        targetId = call.peer.id,
                        reason = reason,
                        note = result.reasonTr ?: "Otomatik ses güvenlik denetimi ihlali",
                        sessionId = call.sessionId
                    )
                }
                repository.finishCallSession(call.sessionId, "SAFETY_FORCE_END")
                _uiState.update {
                    it.copy(
                        stage = MatchFlowStage.CALL_ENDED,
                        activeCall = null,
                        lastEndedPeer = call.peer,
                        lastEndedSessionId = call.sessionId,
                        safetyWarningBanner = result.reasonTr,
                        bannerMessage = result.reasonTr,
                        bannerIsError = true
                    )
                }
            }
        } else if (result.reasonTr != null) {
            _uiState.update { it.copy(safetyWarningBanner = result.reasonTr) }
        }
    }

    // --- Xena / Somatch Tarzı Sesli Odalar ---

    fun enterVoiceRoom(roomId: String) {
        _uiState.update { it.copy(activeVoiceRoomId = roomId) }
    }

    fun leaveVoiceRoom() {
        _uiState.update { it.copy(activeVoiceRoomId = null) }
    }

    fun observeRoomSeats(roomId: String): Flow<List<VoiceRoomSeat>> =
        voiceAgencyRepository.observeRoomSeats(roomId)

    fun observeRoomMessages(roomId: String): Flow<List<VoiceRoomMessage>> =
        voiceAgencyRepository.observeRoomMessages(roomId)

    fun createVoiceRoom(title: String, topic: String, category: VoiceRoomCategory) {
        viewModelScope.launch {
            voiceAgencyRepository.createVoiceRoom(currentUserId, title, topic, category)
                .onSuccess { roomId ->
                    _uiState.update {
                        it.copy(
                            activeVoiceRoomId = roomId,
                            bannerMessage = "Sesli odan açıldı! Mikrofona oturup sohbete başlayabilirsin.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun takeOrLeaveRoomSeat(roomId: String, seatIndex: Int) {
        viewModelScope.launch {
            voiceAgencyRepository.takeOrLeaveSeat(roomId, seatIndex, currentUserId)
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun toggleRoomSeatMute(roomId: String, seatIndex: Int) {
        viewModelScope.launch {
            voiceAgencyRepository.toggleSeatMute(roomId, seatIndex, currentUserId)
        }
    }

    fun toggleRoomSeatLock(roomId: String, seatIndex: Int) {
        viewModelScope.launch {
            voiceAgencyRepository.toggleSeatLock(roomId, seatIndex, currentUserId)
        }
    }

    fun sendRoomMessage(roomId: String, senderUsername: String, rawText: String) {
        viewModelScope.launch {
            voiceAgencyRepository.sendRoomMessage(roomId, senderUsername, rawText)
        }
    }

    fun sendGiftInVoiceRoom(
        roomId: String,
        senderUsername: String,
        recipientId: String,
        recipientUsername: String,
        gift: GiftType
    ) {
        viewModelScope.launch {
            voiceAgencyRepository.sendGiftInVoiceRoom(
                roomId = roomId,
                senderId = currentUserId,
                senderUsername = senderUsername,
                recipientId = recipientId,
                recipientUsername = recipientUsername,
                gift = gift
            ).onSuccess { remaining ->
                _uiState.update {
                    it.copy(
                        bannerMessage = "@$recipientUsername yayıncısına ${gift.emoji} ${gift.labelTr} gönderildi. Kalan: $remaining jeton.",
                        bannerIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
            }
        }
    }

    // --- Biyometrik Doğrulama ---

    fun markDeviceBiometricPassed() {
        viewModelScope.launch {
            voiceAgencyRepository.recordDeviceBiometricPassed(currentUserId)
            _uiState.update {
                it.copy(
                    bannerMessage = "Cihaz biyometrik doğrulaması onaylandı.",
                    bannerIsError = false
                )
            }
        }
    }

    fun captureAndSaveVoiceprint() {
        val ctx = appContext ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRecordingVoiceprint = true, bannerMessage = null) }
            VoiceprintRecorder.captureVoiceprintSample(ctx)
                .onSuccess { capture ->
                    voiceAgencyRepository.recordVoiceprint(currentUserId, capture.digestHex)
                    _uiState.update {
                        it.copy(
                            isRecordingVoiceprint = false,
                            lastVoiceRmsPeak = capture.peakRmsNormalized,
                            bannerMessage = "Ses imzan kaydedildi (İmza: ${capture.digestHex.take(10)}).",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isRecordingVoiceprint = false,
                            bannerMessage = err.message ?: "Ses imzası alınamadı.",
                            bannerIsError = true
                        )
                    }
                }
        }
    }

    fun saveLivenessSelfie(tokenOrUri: String) {
        viewModelScope.launch {
            voiceAgencyRepository.recordLivenessSelfie(currentUserId, tokenOrUri)
            _uiState.update {
                it.copy(
                    bannerMessage = "Canlılık / yüz biyometri adımı kaydedildi.",
                    bannerIsError = false
                )
            }
        }
    }

    // --- Ajans Kaydı & Yayıncı Ekonomisi ---

    fun applyToAgency(inviteCodeOrAgencyId: String, specialty: HostSpecialty, pitch: String) {
        viewModelScope.launch {
            voiceAgencyRepository.applyToAgency(currentUserId, inviteCodeOrAgencyId, specialty, pitch)
                .onSuccess { agency ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = "${agency.name} ajansına yayıncı başvurun gönderildi!",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun createAgency(
        name: String,
        inviteCode: String,
        city: String,
        description: String,
        commissionPercent: Int
    ) {
        viewModelScope.launch {
            voiceAgencyRepository.createAgency(currentUserId, name, inviteCode, city, description, commissionPercent)
                .onSuccess { agency ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = "${agency.name} ajansı kuruldu! Davet kodun: ${agency.inviteCode}",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun reviewHostApplication(applicationId: String, approve: Boolean, note: String = "") {
        viewModelScope.launch {
            voiceAgencyRepository.reviewHostApplication(currentUserId, applicationId, approve, note)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            bannerMessage = if (approve) "Yayıncı başvurusu onaylandı." else "Yayıncı başvurusu reddedildi.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun requestDiamondPayout(ibanOrAccount: String, diamondsAmount: Long, biometricConfirmed: Boolean) {
        viewModelScope.launch {
            voiceAgencyRepository.requestDiamondPayout(currentUserId, ibanOrAccount, diamondsAmount, biometricConfirmed)
                .onSuccess { payout ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = "Çekim talebi alındı: Net ${payout.netDiamonds} Elmas (Ajans payı: ${payout.agencyCommissionDiamonds}).",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    // --- Şikayet, Sosyal, Cüzdan ve Ayarlar ---

    fun submitReportAndEndIfActive(
        targetId: String,
        reason: ReportReason,
        note: String,
        sessionId: String?
    ) {
        viewModelScope.launch {
            repository.submitReport(currentUserId, targetId, reason, note, sessionId)
                .onSuccess { autoSuspended ->
                    val currentCall = _uiState.value.activeCall
                    if (currentCall != null && currentCall.peer.id == targetId) {
                        repository.finishCallSession(currentCall.sessionId, "REPORTED")
                    }
                    val msg = buildString {
                        append("Şikayetin alındı. Bu kişi bir daha karşına çıkmayacak.")
                        if (reason == ReportReason.UNDERAGE_SUSPICION) {
                            append(" En yüksek öncelikli incelemeye yönlendirildi.")
                        } else if (autoSuspended) {
                            append(" Kullanıcı otomatik inceleme için geçici askıya alındı.")
                        }
                    }
                    _uiState.update {
                        it.copy(
                            stage = if (it.stage == MatchFlowStage.IN_CALL) MatchFlowStage.IDLE else it.stage,
                            activeCall = if (it.activeCall?.peer?.id == targetId) null else it.activeCall,
                            bannerMessage = msg,
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(bannerMessage = err.message ?: "Şikayet gönderilemedi.", bannerIsError = true)
                    }
                }
        }
    }

    fun sendFriendRequest(targetId: String) {
        viewModelScope.launch {
            repository.sendFriendRequest(currentUserId, targetId)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                    appContext?.let { ctx ->
                        if (settings.value.notificationsFriendRequests) {
                            JoyoNotificationHelper.postLocalNotification(
                                ctx,
                                notificationId = targetId.hashCode(),
                                title = "Arkadaşlık isteği",
                                body = msg
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(bannerMessage = err.message ?: "İstek gönderilemedi.", bannerIsError = true)
                    }
                }
        }
    }

    fun respondToFriendRequest(friendshipId: String, accept: Boolean) {
        viewModelScope.launch {
            repository.respondToFriendRequest(friendshipId, accept)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            bannerMessage = if (accept) "Arkadaşlık isteği kabul edildi." else "İstek reddedildi.",
                            bannerIsError = false
                        )
                    }
                }
        }
    }

    fun openChatWith(peer: UserProfile) {
        _uiState.update { it.copy(activeChatPeer = peer) }
        viewModelScope.launch {
            repository.markConversationRead(currentUserId, peer.id)
        }
    }

    fun closeChat() {
        _uiState.update { it.copy(activeChatPeer = null) }
    }

    fun observeConversation(peerId: String): Flow<List<DirectMessage>> =
        repository.observeConversation(currentUserId, peerId)

    fun sendDirectMessage(toId: String, text: String) {
        viewModelScope.launch {
            repository.sendDirectMessage(currentUserId, toId, text)
                .onFailure { err ->
                    _uiState.update {
                        it.copy(bannerMessage = err.message ?: "Mesaj gönderilemedi.", bannerIsError = true)
                    }
                }
        }
    }

    fun startDirectAudioCallWithFriend(friend: UserProfile) {
        viewModelScope.launch {
            repository.startDirectCallWithFriend(currentUserId, friend, CallMode.AUDIO)
                .onSuccess { session ->
                    _uiState.update {
                        it.copy(
                            stage = MatchFlowStage.IN_CALL,
                            activeCall = session,
                            activeChatPeer = null,
                            inCallMessages = emptyList()
                        )
                    }
                }
        }
    }

    fun sendGiftInCall(gift: GiftType) {
        val call = _uiState.value.activeCall ?: return
        viewModelScope.launch {
            repository.sendGift(currentUserId, call.peer.id, gift)
                .onSuccess { remaining ->
                    val notice = InCallMessage(
                        id = UUID.randomUUID().toString(),
                        senderId = "SYSTEM",
                        senderLabel = "Hediye",
                        text = "${gift.emoji} ${gift.labelTr} gönderildi (+${gift.diamondReward} Elmas).",
                        sentAtMillis = System.currentTimeMillis()
                    )
                    _uiState.update {
                        it.copy(
                            inCallMessages = it.inCallMessages + notice,
                            bannerMessage = "Hediye gönderildi. Kalan bakiye: $remaining jeton.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(bannerMessage = err.message ?: "Hediye gönderilemedi.", bannerIsError = true)
                    }
                }
        }
    }

    fun purchaseCoinPackage(pack: CoinPackage) {
        viewModelScope.launch {
            repository.purchaseCoinPackage(currentUserId, pack)
                .onSuccess { newBalance ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = "${pack.coins} jeton eklendi. Yeni bakiye: $newBalance jeton.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun upgradeToVip() {
        viewModelScope.launch {
            repository.upgradeToVip(currentUserId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            bannerMessage = "VIP üyeliğin aktif! Gelişmiş sesli filtreler ve öncelik açıldı.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun updateSettings(newSettings: UserSettingsPreferences) {
        viewModelScope.launch {
            repository.saveSettings(newSettings, currentUserId)
            _uiState.update {
                it.copy(
                    activeFilter = newSettings.defaultFilter,
                    bannerMessage = "Tercihlerin kaydedildi.",
                    bannerIsError = false
                )
            }
        }
    }

    fun unblockUser(targetId: String) {
        viewModelScope.launch {
            repository.unblockUser(currentUserId, targetId)
                .onSuccess {
                    _uiState.update {
                        it.copy(bannerMessage = "Engel kaldırıldı.", bannerIsError = false)
                    }
                }
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead(currentUserId)
        }
    }

    fun refreshModerationData(query: String = "") {
        viewModelScope.launch {
            val stats = repository.getModerationStats()
            val users = repository.searchUsersForModeration(query)
            _uiState.update { it.copy(moderationStats = stats, searchedUsers = users) }
        }
    }

    fun applyModerationAction(
        reportId: String?,
        targetUserId: String,
        action: ModerationActionType,
        reason: String
    ) {
        viewModelScope.launch {
            repository.applyModerationAction(currentUserId, reportId, targetUserId, action, reason)
                .onSuccess {
                    refreshModerationData()
                    _uiState.update {
                        it.copy(bannerMessage = "Moderasyon işlemi kaydedildi: ${action.labelTr}.", bannerIsError = false)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    private fun startCooldownCountdown(seconds: Long) {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (s in seconds downTo 1) {
                _uiState.update {
                    it.copy(
                        rateLimitSecondsLeft = s,
                        bannerMessage = "Çok hızlı geçiş yaptın. $s saniye bekle.",
                        bannerIsError = true
                    )
                }
                delay(1_000L)
            }
            _uiState.update { it.copy(rateLimitSecondsLeft = 0L, bannerMessage = null) }
        }
    }

    class Factory(
        private val context: Context,
        private val currentUserId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appContext = context.applicationContext
            val db = KarsimaDatabase.getInstance(appContext)
            val sessionStore = SessionDataStore(appContext)
            val repo = JoyoFeatureRepository(db.accountDao(), db.featureDao(), sessionStore)
            val voiceAgencyRepo = VoiceAgencyRepository(db.featureDao())
            return JoyoViewModel(repo, voiceAgencyRepo, currentUserId, appContext) as T
        }
    }
}
