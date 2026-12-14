package com.example.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.KarsimaDatabase
import com.example.data.local.SessionDataStore
import com.example.data.repository.JoyoFeatureRepository
import com.example.data.remote.KarsimaApiClient
import com.example.data.remote.KarsimaApiService
import com.example.data.remote.CreateVoiceRoomRequestDto
import com.example.data.remote.JoinVoiceRoomRequestDto
import com.example.data.remote.VoiceRoomDto
import com.example.data.remote.AuthResponseDto
import com.example.domain.model.SessionTokens
import io.livekit.android.LiveKit
import io.livekit.android.room.Room
import com.example.data.repository.SoMatchRepository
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
import com.example.domain.model.InventoryItemSummary
import com.example.domain.model.MatchEntryMode
import com.example.domain.model.MatchFilter
import com.example.domain.model.MiniGameSpinResult
import com.example.domain.model.MiniGameType
import com.example.domain.model.MissionTaskItem
import com.example.domain.model.ModerationActionType
import com.example.domain.model.ModerationAuditEntry
import com.example.domain.model.ModerationStats
import com.example.domain.model.MomentFilter
import com.example.domain.model.MomentPostItem
import com.example.domain.model.NotificationItem
import com.example.domain.model.PkBattleMode
import com.example.domain.model.PkDurationOption
import com.example.domain.model.ReportItem
import com.example.domain.model.ReportReason
import com.example.domain.model.RoomAuditLogItem
import com.example.domain.model.RoomEffectsSettings
import com.example.domain.model.RoomMusicCatalog
import com.example.domain.model.RoomPkState
import com.example.domain.model.RoomSeatMode
import com.example.domain.model.StoreCatalogItem
import com.example.domain.model.UserEconomyProgress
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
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
    val matchEntryMode: MatchEntryMode = MatchEntryMode.RASTGELE_SESLI,
    val momentFilter: MomentFilter = MomentFilter.POPULER,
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
    val minimizedVoiceRoomId: String? = null,
    val roomEffects: RoomEffectsSettings = RoomEffectsSettings(),
    val lastMiniGameResult: MiniGameSpinResult? = null,
    val showInsufficientCoinPrompt: Boolean = false,
    val isRecordingVoiceprint: Boolean = false,
    val lastVoiceRmsPeak: Float? = null,
    val moderationStats: ModerationStats? = null,
    val searchedUsers: List<UserProfile> = emptyList(),
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false,
    val liveAudioConnected: Boolean = false,
    val liveAudioMicEnabled: Boolean = false
)

class JoyoViewModel(
    private val repository: JoyoFeatureRepository,
    private val voiceAgencyRepository: VoiceAgencyRepository,
    private val soMatchRepository: SoMatchRepository,
    private val currentUserId: String,
    private val appContext: Context? = null,
    private val sessionStore: SessionDataStore? = null,
    private val remoteApi: KarsimaApiService? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(JoyoFeatureUiState())
    private var liveKitRoom: Room? = null
    private var liveKitLocalRoomId: String? = null
    private val remoteRoomIds = mutableMapOf<String, String>()
    private val remoteRoomPins = mutableMapOf<String, String?>()
    private val remoteRoomOwners = mutableSetOf<String>()
    private val remoteVoiceRooms = MutableStateFlow<List<VoiceRoomDto>>(emptyList())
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

    val voiceRooms: StateFlow<List<VoiceRoomSummary>> = combine(
        voiceAgencyRepository.observeVoiceRooms(), remoteVoiceRooms
    ) { localRooms, remoteRooms ->
        val locallyMirroredRemoteIds = remoteRoomIds
            .filter { (localId, remoteId) -> localId != remoteId }
            .values
            .toSet()
        val local = localRooms
        val remote = remoteRooms.filterNot { it.id in locallyMirroredRemoteIds }.map { room ->
            VoiceRoomSummary(
                id = room.id,
                title = room.title,
                topic = room.topic,
                category = when (room.category) {
                    "TANISMA" -> VoiceRoomCategory.TANISMA
                    "MUZIK" -> VoiceRoomCategory.MUZIK
                    "GAMING" -> VoiceRoomCategory.OYUN
                    "GURBET" -> VoiceRoomCategory.GURBET
                    else -> VoiceRoomCategory.SOHBET
                },
                hostId = room.hostId,
                hostUsername = if (room.hostId == currentUserId) "Sen" else "Joyo yayıncısı",
                agencyName = null,
                roomLevel = 1,
                seatCapacity = room.capacity,
                isPasswordLocked = room.isLocked,
                listenerCount = room.memberCount,
                occupiedSeatsCount = 0,
                isSimulatedRoom = false,
                isActive = true
            )
        }
        (local + remote).sortedByDescending { it.isActive }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun refreshRemoteVoiceRooms() {
        viewModelScope.launch {
            runCatching {
                val api = remoteApi ?: return@runCatching
                val response = api.listVoiceRooms(authorizationHeader())
                if (response.isSuccessful) {
                    remoteVoiceRooms.value = response.body()?.rooms.orEmpty()
                }
            }
        }
    }

    val followedRoomIds: StateFlow<List<String>> = voiceAgencyRepository.observeFollowedRoomIds(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val economyProgress: StateFlow<UserEconomyProgress> = soMatchRepository.observeEconomyProgress(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UserEconomyProgress(currentUserId))

    val inventory: StateFlow<List<InventoryItemSummary>> = soMatchRepository.observeInventory(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val missions: StateFlow<List<MissionTaskItem>> = soMatchRepository.observeMissions(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val momentPosts: StateFlow<List<MomentPostItem>> = soMatchRepository.observeMomentPosts()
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
            soMatchRepository.ensureSoMatchSeeded(currentUserId)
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
        _uiState.update {
            it.copy(
                bannerMessage = null,
                safetyWarningBanner = null,
                showInsufficientCoinPrompt = false
            )
        }
    }

    fun setMatchEntryMode(mode: MatchEntryMode) {
        _uiState.update { it.copy(matchEntryMode = mode, showInsufficientCoinPrompt = false) }
    }

    fun setMomentFilter(filter: MomentFilter) {
        _uiState.update { it.copy(momentFilter = filter) }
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

    // --- 1-1 Sesli & Yazılı Eşleşme ---

    fun startSearch(requester: UserProfile) {
        if (requester.id != currentUserId) return
        when (val decision = repository.checkNextSwipeRateLimit()) {
            is NextSwipeDecision.RateLimited -> {
                startCooldownCountdown(decision.cooldownSeconds)
                return
            }
            NextSwipeDecision.Allowed -> Unit
        }

        val entryMode = _uiState.value.matchEntryMode
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val feeResult = soMatchRepository.checkOrConsumeMatchEntryFee(currentUserId, entryMode)
            if (feeResult.isFailure) {
                val msg = feeResult.exceptionOrNull()?.message ?: "Eşleşme başlatılamadı."
                _uiState.update {
                    it.copy(
                        bannerMessage = msg,
                        bannerIsError = true,
                        showInsufficientCoinPrompt = entryMode == MatchEntryMode.SESLI_ARAMA
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    stage = MatchFlowStage.SEARCHING,
                    searchElapsedSeconds = 0,
                    relaxLevel = FilterRelaxLevel.NONE,
                    showRelaxSuggestion = false,
                    bannerMessage = feeResult.getOrNull(),
                    bannerIsError = false,
                    showInsufficientCoinPrompt = false,
                    safetyWarningBanner = null
                )
            }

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
                                isMicMuted = entryMode == MatchEntryMode.YAZILI,
                                connectionQuality = ConnectionQuality.EXCELLENT,
                                reconnectSecondsLeft = null,
                                inCallMessages = if (entryMode == MatchEntryMode.YAZILI) {
                                    listOf(
                                        InCallMessage(
                                            id = UUID.randomUUID().toString(),
                                            senderId = "SYSTEM",
                                            senderLabel = "Yazılı Sohbet",
                                            text = "Ücretsiz yazılı sohbet eşleşmesi kuruldu! Sohbet kutusundan yazışabilirsin.",
                                            sentAtMillis = System.currentTimeMillis()
                                        )
                                    )
                                } else emptyList()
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

    // --- Xena / Somatch Tarzı Dinamik Sesli Odalar, PK & Oda Eklentileri ---

    fun enterVoiceRoom(roomId: String, enteredPin: String? = null) {
        viewModelScope.launch {
            if (remoteVoiceRooms.value.any { it.id == roomId }) {
                remoteRoomIds[roomId] = roomId
                remoteRoomPins[roomId] = enteredPin
                if (remoteVoiceRooms.value.firstOrNull { it.id == roomId }?.hostId == currentUserId) {
                    remoteRoomOwners.add(roomId)
                } else {
                    remoteRoomOwners.remove(roomId)
                }
                soMatchRepository.advanceRoomOrMicMission(currentUserId, "daily_room5")
                _uiState.update {
                    it.copy(
                        activeVoiceRoomId = roomId,
                        minimizedVoiceRoomId = null,
                        bannerMessage = "Odaya katılıyorsun. Canlı ses bağlantısı kuruluyor…",
                        bannerIsError = false
                    )
                }
                return@launch
            }
            voiceAgencyRepository.verifyRoomEntry(roomId, enteredPin)
                .onSuccess {
                    soMatchRepository.advanceRoomOrMicMission(currentUserId, "daily_room5")
                    val econ = economyProgress.value
                    val ghostNotice = if (econ.invisibleRoomEntry) {
                        "👻 Hayalet Modu (R5+) ile odaya sessiz giriş yaptın."
                    } else if (!econ.equippedVehicleTitle.isNullOrBlank()) {
                        "${econ.equippedVehicleTitle} ile odaya giriş yaptın!"
                    } else null
                    _uiState.update {
                        it.copy(
                            activeVoiceRoomId = roomId,
                            minimizedVoiceRoomId = null,
                            bannerMessage = ghostNotice,
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun minimizeVoiceRoom() {
        val active = _uiState.value.activeVoiceRoomId ?: return
        _uiState.update {
            it.copy(
                activeVoiceRoomId = null,
                minimizedVoiceRoomId = active
            )
        }
    }

    fun restoreMinimizedVoiceRoom() {
        val minId = _uiState.value.minimizedVoiceRoomId ?: return
        _uiState.update {
            it.copy(
                activeVoiceRoomId = minId,
                minimizedVoiceRoomId = null
            )
        }
    }

    fun leaveVoiceRoom() {
        val localRoomId = _uiState.value.activeVoiceRoomId
        val remoteRoomId = localRoomId?.let { remoteRoomIds.remove(it) }
        val shouldCloseRemote = localRoomId != null && remoteRoomOwners.remove(localRoomId)
        localRoomId?.let { remoteRoomPins.remove(it) }
        val room = liveKitRoom
        liveKitRoom = null
        liveKitLocalRoomId = null
        room?.disconnect()
        room?.release()
        if (remoteRoomId != null) {
            viewModelScope.launch {
                runCatching {
                    val api = remoteApi ?: return@runCatching
                    val auth = authorizationHeader()
                    if (shouldCloseRemote) api.closeVoiceRoom(auth, remoteRoomId)
                    api.leaveVoiceRoom(auth, remoteRoomId)
                    refreshRemoteVoiceRooms()
                }
            }
        }
        _uiState.update {
            it.copy(
                activeVoiceRoomId = null, minimizedVoiceRoomId = null,
                liveAudioConnected = false, liveAudioMicEnabled = false
            )
        }
    }

    fun toggleFollowRoom(roomId: String) {
        viewModelScope.launch {
            val isFollowed = roomId in followedRoomIds.value
            voiceAgencyRepository.toggleFollowRoom(currentUserId, roomId, isFollowed)
        }
    }

    fun observeRoomSeats(roomId: String): Flow<List<VoiceRoomSeat>> =
        voiceAgencyRepository.observeRoomSeats(roomId)

    fun observeRoomMessages(roomId: String): Flow<List<VoiceRoomMessage>> =
        voiceAgencyRepository.observeRoomMessages(roomId)

    fun observeRoomPk(roomId: String): Flow<RoomPkState> =
        voiceAgencyRepository.observeRoomPk(roomId)

    fun observeRoomAuditLogs(roomId: String): Flow<List<RoomAuditLogItem>> =
        voiceAgencyRepository.observeRoomAuditLogs(roomId)

    fun createVoiceRoom(
        title: String,
        topic: String,
        category: VoiceRoomCategory,
        seatMode: RoomSeatMode = RoomSeatMode.SEAT_8,
        passwordPin: String = ""
    ) {
        viewModelScope.launch {
            var remoteRoomId: String? = null
            var remoteRoomDto: VoiceRoomDto? = null
            try {
                val api = remoteApi
                if (api != null) {
                    val auth = authorizationHeader()
                    val response = api.createVoiceRoom(
                        auth,
                        CreateVoiceRoomRequestDto(
                            title = title.trim(),
                            topic = topic.trim(),
                            category = when (category) {
                                VoiceRoomCategory.SOHBET -> "GENERAL"
                                VoiceRoomCategory.TANISMA -> "TANISMA"
                                VoiceRoomCategory.MUZIK -> "MUZIK"
                                VoiceRoomCategory.OYUN -> "GAMING"
                                VoiceRoomCategory.GURBET -> "GURBET"
                            },
                            capacity = if (biometricStatus.value.isFullyVerified) seatMode.seatCount else minOf(seatMode.seatCount, 12),
                            pin = passwordPin.trim().takeIf { it.isNotEmpty() }
                        )
                    )
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Sunucu oda oluşturamadı (${response.code()}).")
                    }
                    remoteRoomDto = response.body()
                        ?: throw IllegalStateException("Sunucu oda kimliği döndürmedi.")
                    remoteRoomId = remoteRoomDto.id
                }
                val localRoomId = voiceAgencyRepository.createVoiceRoom(
                    hostId = currentUserId,
                    rawTitle = title,
                    rawTopic = topic,
                    category = category,
                    seatMode = seatMode,
                    rawPasswordPin = passwordPin
                ).getOrThrow()
                if (remoteRoomId != null) {
                    remoteRoomIds[localRoomId] = remoteRoomId
                    remoteRoomOwners.add(localRoomId)
                    remoteRoomDto?.let { dto -> remoteVoiceRooms.update { listOf(dto) + it.filterNot { old -> old.id == dto.id } } }
                }
                _uiState.update {
                    it.copy(
                        activeVoiceRoomId = localRoomId,
                        minimizedVoiceRoomId = null,
                        bannerMessage = if (remoteRoomId != null)
                            "Sesli odan açıldı. Canlı ses bağlantısı kuruluyor…"
                        else "Yerel geliştirme odası açıldı. Canlı ses için API adresi gerekli.",
                        bannerIsError = false
                    )
                }
            } catch (error: Throwable) {
                if (remoteRoomId != null) {
                    runCatching {
                        remoteApi?.closeVoiceRoom(authorizationHeader(), remoteRoomId!!)
                    }
                }
                _uiState.update {
                    it.copy(
                        bannerMessage = error.message ?: "Sesli oda açılamadı.",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    private suspend fun authorizationHeader(): String {
        val store = sessionStore ?: throw IllegalStateException("Oturum deposu hazır değil.")
        val api = remoteApi ?: throw IllegalStateException("Joyo API adresi tanımlanmamış.")
        val session = store.sessionFlow.first()
        var accessToken = session.accessToken ?: throw IllegalStateException("Oturum bulunamadı.")
        if (session.accessExpiresAtMillis <= System.currentTimeMillis() + 60_000L) {
            val refresh = session.refreshToken ?: throw IllegalStateException("Oturum süresi doldu.")
            val refreshed = api.refreshToken(
                com.example.data.remote.RefreshTokenRequestDto(refresh, store.getOrCreateDeviceId())
            )
            if (!refreshed.isSuccessful) throw IllegalStateException("Oturum yenilenemedi. Yeniden giriş yap.")
            val auth = refreshed.body() ?: throw IllegalStateException("Oturum yanıtı boş.")
            store.saveSession(
                SessionTokens(
                    auth.userId, auth.accessToken, auth.refreshToken,
                    auth.accessExpiresAtMillis, store.getOrCreateDeviceId()
                )
            )
            accessToken = auth.accessToken
        }
        return "Bearer $accessToken"
    }

    fun connectLiveKitForActiveRoom() {
        val localRoomId = _uiState.value.activeVoiceRoomId ?: return
        val remoteRoomId = remoteRoomIds[localRoomId] ?: return
        if (liveKitLocalRoomId == localRoomId && liveKitRoom != null) return
        viewModelScope.launch {
            try {
                val context = appContext ?: throw IllegalStateException("Android context bulunamadı.")
                val api = remoteApi ?: throw IllegalStateException("Joyo API bağlantısı yapılandırılmamış.")
                val response = api.joinVoiceRoom(
                    authorizationHeader(),
                    remoteRoomId,
                    JoinVoiceRoomRequestDto(pin = remoteRoomPins[localRoomId])
                )
                if (!response.isSuccessful) {
                    val reason = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                    val message = when {
                        reason.contains("VOICE_MEDIA_NOT_CONFIGURED") -> "LiveKit sunucusu henüz yapılandırılmamış."
                        reason.contains("ROOM_FULL") -> "Sesli oda dolu."
                        else -> "Canlı ses odasına bağlanılamadı (${response.code()})."
                    }
                    throw IllegalStateException(message)
                }
                val join = response.body() ?: throw IllegalStateException("Canlı ses erişim bilgisi boş.")
                liveKitRoom?.disconnect()
                liveKitRoom?.release()
                val room = LiveKit.create(context.applicationContext)
                room.connect(join.liveKit.url, join.liveKit.token)
                liveKitRoom = room
                liveKitLocalRoomId = localRoomId
                val seats = voiceAgencyRepository.observeRoomSeats(localRoomId).first()
                val ownSeat = seats.firstOrNull { it.occupantId == currentUserId }
                val shouldPublish = ownSeat != null && !ownSeat.isMuted
                room.localParticipant.setMicrophoneEnabled(shouldPublish)
                _uiState.update {
                    it.copy(
                        liveAudioConnected = true,
                        liveAudioMicEnabled = shouldPublish,
                        bannerMessage = "Canlı ses bağlantısı kuruldu.",
                        bannerIsError = false
                    )
                }
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        liveAudioConnected = false,
                        liveAudioMicEnabled = false,
                        bannerMessage = error.message ?: "Canlı ses bağlantısı kurulamadı.",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun notifyMicrophonePermissionDenied() {
        _uiState.update {
            it.copy(
                bannerMessage = "Canlı ses için mikrofon izni vermen gerekiyor.",
                bannerIsError = true
            )
        }
    }

    private suspend fun syncLiveKitMicrophone(localRoomId: String) {
        val room = liveKitRoom ?: return
        if (liveKitLocalRoomId != localRoomId) return
        val seats = voiceAgencyRepository.observeRoomSeats(localRoomId).first()
        val ownSeat = seats.firstOrNull { it.occupantId == currentUserId }
        val enabled = ownSeat != null && !ownSeat.isMuted
        room.localParticipant.setMicrophoneEnabled(enabled)
        _uiState.update { it.copy(liveAudioMicEnabled = enabled) }
    }

    fun changeRoomSeatMode(roomId: String, targetMode: RoomSeatMode) {
        viewModelScope.launch {
            voiceAgencyRepository.changeRoomSeatMode(roomId, currentUserId, targetMode)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            bannerMessage = "Oda koltuk düzeni ${targetMode.seatCount} koltuk olarak güncellendi.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun startRoomPk(roomId: String, mode: PkBattleMode, duration: PkDurationOption) {
        viewModelScope.launch {
            voiceAgencyRepository.startRoomPk(roomId, currentUserId, mode, duration)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            bannerMessage = "${mode.labelTr} başlatıldı (${duration.labelTr})!",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun stopRoomPk(roomId: String) {
        viewModelScope.launch {
            voiceAgencyRepository.stopRoomPk(roomId, currentUserId)
                .onSuccess { winner ->
                    _uiState.update { it.copy(bannerMessage = winner, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun clearRoomChat(roomId: String) {
        viewModelScope.launch {
            voiceAgencyRepository.clearRoomChat(roomId, currentUserId)
                .onSuccess {
                    _uiState.update { it.copy(bannerMessage = "Oda sohbeti temizlendi.", bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun inviteRoomMembersDaily(roomId: String) {
        viewModelScope.launch {
            voiceAgencyRepository.inviteRoomMembersDaily(roomId, currentUserId)
                .onSuccess {
                    _uiState.update {
                        it.copy(bannerMessage = "Oda üyelerine çağrı bildirimi gönderildi!", bannerIsError = false)
                    }
                }
        }
    }

    fun toggleMusicTrack(trackId: String?) {
        _uiState.update { state ->
            val current = state.roomEffects
            val nextTrack = trackId ?: current.playingTrackId ?: RoomMusicCatalog.tracks.first().id
            val nextPlaying = if (trackId != null && trackId != current.playingTrackId) true else !current.isMusicPlaying
            state.copy(
                roomEffects = current.copy(
                    playingTrackId = nextTrack,
                    isMusicPlaying = nextPlaying
                )
            )
        }
    }

    fun updateRoomEffects(
        muteEntrance: Boolean? = null,
        muteBellAndGiftRain: Boolean? = null,
        roomGloballyMuted: Boolean? = null
    ) {
        _uiState.update { state ->
            val cur = state.roomEffects
            state.copy(
                roomEffects = cur.copy(
                    muteEntranceEffects = muteEntrance ?: cur.muteEntranceEffects,
                    muteBellAndGiftRain = muteBellAndGiftRain ?: cur.muteBellAndGiftRain,
                    isRoomGloballyMuted = roomGloballyMuted ?: cur.isRoomGloballyMuted
                )
            )
        }
    }

    fun takeOrLeaveRoomSeat(roomId: String, seatIndex: Int) {
        viewModelScope.launch {
            voiceAgencyRepository.takeOrLeaveSeat(roomId, seatIndex, currentUserId)
                .onSuccess {
                    soMatchRepository.advanceRoomOrMicMission(currentUserId, "daily_mic")
                    syncLiveKitMicrophone(roomId)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun toggleRoomSeatMute(roomId: String, seatIndex: Int) {
        viewModelScope.launch {
            voiceAgencyRepository.toggleSeatMute(roomId, seatIndex, currentUserId)
            syncLiveKitMicrophone(roomId)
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
                val bonus = soMatchRepository.recordGiftProgressAndLevels(currentUserId, recipientId, gift)
                val bonusText = if (bonus > 15L) " • 🍀 Şanslı İade: +$bonus Puan!" else ""
                _uiState.update {
                    it.copy(
                        bannerMessage = "@$recipientUsername yayıncısına ${gift.emoji} ${gift.labelTr} gönderildi. Kalan: $remaining jeton$bonusText",
                        bannerIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
            }
        }
    }

    // --- Momentler (Sosyal Akış) ---

    fun publishMoment(body: String, photoUri: String?) {
        viewModelScope.launch {
            val activeRoom = _uiState.value.activeVoiceRoomId ?: _uiState.value.minimizedVoiceRoomId
            soMatchRepository.createMomentPost(currentUserId, body, photoUri, activeRoom)
                .onSuccess {
                    _uiState.update {
                        it.copy(bannerMessage = "Moment paylaşımın akışa eklendi!", bannerIsError = false)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun toggleLikeMoment(postId: String) {
        viewModelScope.launch {
            soMatchRepository.toggleLikeMoment(postId)
        }
    }

    fun addMomentComment(postId: String) {
        viewModelScope.launch {
            soMatchRepository.addMomentComment(postId)
            _uiState.update {
                it.copy(bannerMessage = "Yorumun paylaşıma eklendi.", bannerIsError = false)
            }
        }
    }

    fun openChatByAuthorId(authorId: String) {
        if (authorId == currentUserId) return
        viewModelScope.launch {
            val peer = soMatchRepository.lookupPeerProfile(authorId)
            if (peer != null) {
                openChatWith(peer)
            } else {
                _uiState.update {
                    it.copy(bannerMessage = "Kullanıcı profili açılamadı.", bannerIsError = true)
                }
            }
        }
    }

    // --- Mağaza, Çantam, Zengin Club (R1-R10), Görevler & Mini Oyunlar ---

    fun purchaseStoreItem(item: StoreCatalogItem) {
        viewModelScope.launch {
            soMatchRepository.purchaseStoreItem(currentUserId, item)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun equipInventoryItem(inventoryId: String) {
        viewModelScope.launch {
            soMatchRepository.equipInventoryItem(currentUserId, inventoryId)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun toggleInvisibleRoomEntry() {
        viewModelScope.launch {
            soMatchRepository.toggleInvisibleEntry(currentUserId)
                .onSuccess { enabled ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = if (enabled) "Hayalet oda girişi (R5+) açıldı." else "Hayalet oda girişi kapatıldı.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun claimMission(missionId: String) {
        viewModelScope.launch {
            soMatchRepository.claimMissionReward(currentUserId, missionId)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun playMiniGame(game: MiniGameType, choiceLabel: String) {
        viewModelScope.launch {
            soMatchRepository.playVirtualMiniGame(currentUserId, game, choiceLabel)
                .onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            lastMiniGameResult = result,
                            bannerMessage = result.outcomeSummaryTr,
                            bannerIsError = !result.won
                        )
                    }
                }
                .onFailure { err ->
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
                    val bonus = soMatchRepository.recordGiftProgressAndLevels(currentUserId, call.peer.id, gift)
                    val notice = InCallMessage(
                        id = UUID.randomUUID().toString(),
                        senderId = "SYSTEM",
                        senderLabel = "Hediye",
                        text = "${gift.emoji} ${gift.labelTr} gönderildi (+${gift.diamondReward} Elmas)${if (bonus > 15L) " • 🍀 +$bonus Puan!" else ""}.",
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
                            bannerIsError = false,
                            showInsufficientCoinPrompt = false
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

    override fun onCleared() {
        liveKitRoom?.disconnect()
        liveKitRoom?.release()
        liveKitRoom = null
        liveKitLocalRoomId = null
        super.onCleared()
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
            val voiceAgencyRepo = VoiceAgencyRepository(db.featureDao(), db)
            val soMatchRepo = SoMatchRepository(db, db.featureDao(), db.accountDao())
            return JoyoViewModel(repo, voiceAgencyRepo, soMatchRepo, currentUserId, appContext, sessionStore, KarsimaApiClient.createOrNull()) as T
        }
    }
}
