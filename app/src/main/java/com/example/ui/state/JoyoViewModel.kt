package com.example.ui.state

import android.content.Context
import android.app.Activity
import com.android.billingclient.api.Purchase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.VoiceAudioController
import com.example.audio.LiveKitVoiceRoomSession
import com.example.audio.VoiceSessionForegroundService
import com.example.data.billing.BillingAvailability
import com.example.data.billing.PlayBillingCoordinator
import com.example.data.billing.PlayPurchaseOutcome
import com.example.data.local.KarsimaDatabase
import com.example.data.local.SessionDataStore
import com.example.data.remote.AgencyCommissionListDto
import com.example.data.remote.CoinBankMovementsResponseDto
import com.example.data.remote.PublisherQuotaSnapshotDto
import com.example.data.remote.PublisherQuotaHistoryResponseDto
import com.example.data.remote.DirectCallInviteDto
import com.example.data.remote.VoiceRoomParticipantDto
import com.example.data.remote.RoomModerationActionDto
import com.example.data.remote.BackendConnectionStatus
import com.example.data.remote.MomentCommentDto
import com.example.data.remote.PublicProfileDto
import com.example.data.remote.SocialActorMessageDto
import com.example.data.remote.NetworkClient
import com.example.data.repository.JoyoFeatureRepository
import com.example.data.repository.SoMatchRepository
import com.example.data.repository.VoiceAgencyRepository
import com.example.domain.matching.NextSwipeDecision
import com.example.domain.model.ActiveCallSession
import com.example.domain.model.AgencySummary
import com.example.domain.model.AgencyTierConfig
import com.example.domain.model.AudioOutputRoute
import com.example.domain.model.BiometricVerificationStatus
import com.example.domain.model.CallMode
import com.example.domain.model.CoinPackage
import com.example.domain.model.ConnectionQuality
import com.example.domain.model.DiamondPayoutRequest
import com.example.domain.model.DirectMessage
import com.example.domain.model.FilterRelaxLevel
import com.example.domain.model.FriendItem
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.GiftHistoryEntry
import com.example.domain.model.GiftLeaderboardRow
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
import com.example.domain.model.PkHistoryEntry
import com.example.domain.model.PlayBillingProductSpec
import com.example.domain.model.PlayBillingCatalog
import com.example.domain.model.ReportItem
import com.example.domain.model.ReportReason
import com.example.domain.model.RoomAuditLogItem
import com.example.domain.model.RoomAuthorityRole
import com.example.domain.model.RoomEffectsSettings
import com.example.domain.model.RoomMusicCatalog
import com.example.domain.model.RoomParticipantInfo
import com.example.domain.model.RoomPkState
import com.example.domain.model.RoomSeatMode
import com.example.domain.model.SpeakerRequestItem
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
import com.example.domain.model.WeeklyHostBonusState
import com.example.notifications.JoyoNotificationHelper
import com.example.safety.SafetyModerator
import com.example.security.BiometricAuthHelper
import com.example.security.VoiceprintRecorder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    val activeDirectCallInviteId: String? = null,
    val directCallPeerLabel: String? = null,
    val directCallConnecting: Boolean = false,
    val directCallConnected: Boolean = false,
    val directCallError: String? = null,
    val incomingDirectCallInvites: List<DirectCallInviteDto> = emptyList(),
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
    val activeActorChatRef: String? = null,
    val actorChatProfile: PublicProfileDto? = null,
    val actorChatMessages: List<SocialActorMessageDto> = emptyList(),
    val actorChatLoading: Boolean = false,
    val actorChatError: String? = null,
    val discoveryUsers: List<com.example.data.remote.DiscoveryUserDto> = emptyList(),
    val discoveryMatches: List<com.example.data.remote.DiscoveryMatchDto> = emptyList(),
    val discoveryLoading: Boolean = false,
    val discoveryError: String? = null,
    val discoveryMatchedActorRef: String? = null,
    val discoveryMatchedName: String? = null,
    val activeVoiceRoomId: String? = null,
    val remoteRoomParticipants: List<VoiceRoomParticipantDto>? = null,
    val minimizedVoiceRoomId: String? = null,
    val liveAudioConnected: Boolean = false,
    val liveAudioMicEnabled: Boolean = false,
    val roomEffects: RoomEffectsSettings = RoomEffectsSettings(),
    val lastMiniGameResult: MiniGameSpinResult? = null,
    val showInsufficientCoinPrompt: Boolean = false,
    val isRecordingVoiceprint: Boolean = false,
    val lastVoiceRmsPeak: Float? = null,
    val moderationStats: ModerationStats? = null,
    val searchedUsers: List<UserProfile> = emptyList(),
    val agencyTiers: List<AgencyTierConfig> = emptyList(),
    val agencyCommissionReport: AgencyCommissionListDto? = null,
    val coinBankMovements: CoinBankMovementsResponseDto? = null,
    val isAgencyReportLoading: Boolean = false,
    val agencyReportError: String? = null,
    val publisherQuota: PublisherQuotaSnapshotDto? = null,
    val publisherQuotaHistory: PublisherQuotaHistoryResponseDto? = null,
    val publisherQuotaLoading: Boolean = false,
    val publisherQuotaError: String? = null,
    val publisherQuotaClaimingPlanId: String? = null,
    val agencyIncentiveSnapshot: com.example.data.remote.AgencyIncentiveSnapshotDto? = null,
    val agencyIncentiveLoading: Boolean = false,
    val agencyIncentiveError: String? = null,
    val weeklyHostBonus: WeeklyHostBonusState = WeeklyHostBonusState(),
    val backendStatus: BackendConnectionStatus = NetworkClient.getConnectionStatus(),
    val billingAvailability: BillingAvailability = BillingAvailability.Blocked("Kontrol ediliyor"),
    val billingPriceDisplays: Map<String, String> = emptyMap(),
    val isBluetoothAvailable: Boolean = false,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false
)

class JoyoViewModel(
    private val repository: JoyoFeatureRepository,
    private val voiceAgencyRepository: VoiceAgencyRepository,
    private val soMatchRepository: SoMatchRepository,
    private val currentUserId: String,
    private val appContext: Context? = null
) : ViewModel() {

    private val audioController: VoiceAudioController? = appContext?.let { VoiceAudioController(it) }
    private val liveKitVoiceRoomSession: LiveKitVoiceRoomSession? =
        appContext?.let { LiveKitVoiceRoomSession(it) }
    private var liveKitPermissionRefreshJob: Job? = null

    private val _uiState = MutableStateFlow(
        JoyoFeatureUiState(
            backendStatus = NetworkClient.getConnectionStatus(),
            billingAvailability = repository.getPlayBillingAvailability(),
            billingPriceDisplays = repository.getPlayStorePriceDisplays(),
            isBluetoothAvailable = audioController?.isBluetoothAudioAvailable() ?: false
        )
    )
    val uiState: StateFlow<JoyoFeatureUiState> = _uiState.asStateFlow()

    val settings: StateFlow<UserSettingsPreferences> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), UserSettingsPreferences())

    val onlineCount: StateFlow<Int> = repository.observeOnlineCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    private val _friends = MutableStateFlow<List<FriendItem>>(emptyList())
    val friends: StateFlow<List<FriendItem>> = _friends.asStateFlow()
    private var actorFriendRefreshGeneration: Long = 0L
    private var discoveryRequestGeneration: Long = 0L
    private var discoverySwipeInFlight = false

    val notifications: StateFlow<List<NotificationItem>> = repository.observeNotifications(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _blockedUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val blockedUsers: StateFlow<List<UserProfile>> = _blockedUsers.asStateFlow()

    val wallet: StateFlow<WalletSummary> = repository.observeWallet(currentUserId)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            WalletSummary(currentUserId, 0L, 0L, false, null)
        )

    val transactions: StateFlow<List<WalletTransaction>> = repository.observeTransactions(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _remoteRoomModerationActions = MutableStateFlow<List<RoomModerationActionDto>>(emptyList())
    val remoteRoomModerationActions: StateFlow<List<RoomModerationActionDto>> = _remoteRoomModerationActions.asStateFlow()

    val voiceRooms: StateFlow<List<VoiceRoomSummary>> = voiceAgencyRepository.observeVoiceRooms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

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

    private val _momentComments = MutableStateFlow<List<MomentCommentDto>>(emptyList())
    val momentComments: StateFlow<List<MomentCommentDto>> = _momentComments.asStateFlow()

    private val _publicProfile = MutableStateFlow<PublicProfileDto?>(null)
    val publicProfile: StateFlow<PublicProfileDto?> = _publicProfile.asStateFlow()
    private val _publicProfileLoading = MutableStateFlow(false)
    val publicProfileLoading: StateFlow<Boolean> = _publicProfileLoading.asStateFlow()
    private var publicProfileRequestId = 0L
    private var publicProfileLoadJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeFriends(currentUserId).first().let { _friends.value = it }
            refreshActorFriendLists()
            soMatchRepository.refreshRemoteMoments()
                .onFailure { err -> _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) } }
        }
    }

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

    val userGiftHistory: StateFlow<List<GiftHistoryEntry>> = repository.observeUserGiftHistory(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private var searchJob: Job? = null
    private var cooldownJob: Job? = null
    private var reconnectJob: Job? = null
    private var remoteRoomRosterJob: Job? = null
    private var incomingDirectCallRefreshJob: Job? = null
    private var directCallWaitJob: Job? = null

    init {
        repository.setPlayPurchaseUpdateHandler { purchases ->
            viewModelScope.launch {
                purchases.forEach { purchase ->
                    when (purchase.purchaseState) {
                        Purchase.PurchaseState.PENDING -> {
                            _uiState.update {
                                it.copy(
                                    bannerMessage = "Google Play ödemen beklemede. Ödeme tamamlanınca cüzdanın güncellenecek.",
                                    bannerIsError = false
                                )
                            }
                        }
                        Purchase.PurchaseState.PURCHASED -> {
                            val productIds = purchase.products.distinct()
                            if (productIds.size != 1) {
                                _uiState.update {
                                    it.copy(
                                        bannerMessage = "Satın alma birden fazla ürün içeriyor. Güvenli doğrulama için destek kaydı gerekli.",
                                        bannerIsError = true
                                    )
                                }
                            } else {
                                val productId = productIds.single()
                                val verification = runCatching {
                                    repository.verifyCompletedPlayPurchase(
                                        userId = currentUserId,
                                        productId = productId,
                                        purchaseToken = purchase.purchaseToken,
                                        orderId = purchase.orderId
                                    )
                                }
                                val (message, isError) = verification.fold(
                                    onSuccess = { outcome ->
                                        when (outcome) {
                                            is PlayPurchaseOutcome.VerifiedAndApplied ->
                                                "Satın alma doğrulandı; cüzdan güncellendi." to false
                                            is PlayPurchaseOutcome.PendingVerification ->
                                                outcome.messageTr to true
                                            is PlayPurchaseOutcome.BlockedOrUnavailable ->
                                                outcome.reasonTr to true
                                            is PlayPurchaseOutcome.DuplicateIgnored ->
                                                outcome.reasonTr to true
                                        }
                                    },
                                    onFailure = { error ->
                                        (error.message ?: "Satın alma doğrulaması tamamlanamadı; aynı fiş yeniden denenebilir.") to true
                                    }
                                )
                                _uiState.update { it.copy(bannerMessage = message, bannerIsError = isError) }
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    bannerMessage = "Google Play satın alma durumu henüz doğrulanamadı. Bakiye eklenmedi.",
                                    bannerIsError = true
                                )
                            }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            repeat(15) {
                val availability = repository.getPlayBillingAvailability()
                val prices = repository.getPlayStorePriceDisplays()
                _uiState.update { it.copy(billingAvailability = availability, billingPriceDisplays = prices) }
                if (availability is BillingAvailability.Ready) return@launch
                delay(1_000L)
            }
        }
        viewModelScope.launch {
            runCatching { repository.syncPrivacySettingsFromServer(currentUserId) }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = error.message ?: "Gizlilik ayarları eşitlenemedi.",
                            bannerIsError = true
                        )
                    }
                }
            repository.ensureWalletInitialized(currentUserId)
            repository.ensureLocalTestQueueSeeded()
            voiceAgencyRepository.ensureVoiceAndAgencySeeded()
            voiceAgencyRepository.refreshRemoteVoiceRooms()
            soMatchRepository.ensureSoMatchSeeded(currentUserId)
            refreshAgencyAndBonusPolicy()
            settings.collect { prefs ->
                _uiState.update { state ->
                    if (state.stage == MatchFlowStage.IDLE) {
                        state.copy(activeFilter = prefs.defaultFilter)
                    } else state
                }
            }
        }
    }

    override fun onCleared() {
        directCallWaitJob?.cancel()
        incomingDirectCallRefreshJob?.cancel()
        super.onCleared()
        repository.closePlayBillingConnection()
        stopAudioSessionIfIdle(forceRelease = true)
    }

    private fun startAudioSessionFor(
        title: String,
        subtitle: String,
        isMuted: Boolean,
        startForegroundMicService: Boolean = true,
        useSystemMicMute: Boolean = true
    ) {
        audioController?.startVoiceSession(_uiState.value.audioRoute)
        if (useSystemMicMute) audioController?.setMicrophoneMuted(isMuted)
        _uiState.update {
            it.copy(isBluetoothAvailable = audioController?.isBluetoothAudioAvailable() ?: false)
        }
        if (startForegroundMicService) {
            appContext?.let { ctx ->
                VoiceSessionForegroundService.startForSession(ctx, title, subtitle)
            }
        }
    }

    private fun stopAudioSessionIfIdle(forceRelease: Boolean = false) {
        val state = _uiState.value
        val hasActiveAudio = !forceRelease && (
            state.activeCall != null ||
                state.activeDirectCallInviteId != null ||
                state.activeVoiceRoomId != null ||
                state.minimizedVoiceRoomId != null
            )
        if (!hasActiveAudio) {
            audioController?.release()
            appContext?.let { VoiceSessionForegroundService.stop(it) }
        }
    }


    fun refreshAgencyMonthlyIncentives(agencyId: String) {
        if (agencyId.isBlank()) {
            _uiState.update { it.copy(agencyIncentiveError = "Ajans hesabı seçili değil.", agencyIncentiveLoading = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(agencyIncentiveLoading = true, agencyIncentiveError = null) }
            val result = voiceAgencyRepository.fetchAgencyMonthlyIncentives(agencyId)
            _uiState.update { state ->
                state.copy(
                    agencyIncentiveSnapshot = result.getOrNull() ?: state.agencyIncentiveSnapshot,
                    agencyIncentiveLoading = false,
                    agencyIncentiveError = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun refreshPublisherQuota() {
        viewModelScope.launch {
            _uiState.update { it.copy(publisherQuotaLoading = true, publisherQuotaError = null) }
            val quota = voiceAgencyRepository.fetchPublisherQuota()
            val history = voiceAgencyRepository.fetchPublisherQuotaHistory()
            _uiState.update { state ->
                state.copy(
                    publisherQuota = quota.getOrNull() ?: state.publisherQuota,
                    publisherQuotaHistory = history.getOrNull() ?: state.publisherQuotaHistory,
                    publisherQuotaLoading = false,
                    publisherQuotaError = listOfNotNull(
                        quota.exceptionOrNull()?.message,
                        history.exceptionOrNull()?.message
                    ).distinct().joinToString(" • ").ifBlank { null }
                )
            }
        }
    }

    fun claimPublisherQuota(planId: String) {
        if (planId.isBlank() || _uiState.value.publisherQuotaClaimingPlanId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(publisherQuotaClaimingPlanId = planId, publisherQuotaError = null) }
            val result = voiceAgencyRepository.claimPublisherQuota(planId)
            _uiState.update { it.copy(publisherQuotaClaimingPlanId = null) }
            result.onSuccess { claim ->
                repository.ensureWalletInitialized(currentUserId)
                _uiState.update {
                    it.copy(
                        bannerMessage = "Haftalık kota ödülü hesabına eklendi: +${claim.rewardDiamonds} Elmas.",
                        bannerIsError = false
                    )
                }
                refreshPublisherQuota()
            }.onFailure { error ->
                _uiState.update { it.copy(publisherQuotaError = error.message ?: "Kota ödülü alınamadı.", bannerIsError = true) }
            }
        }
    }

    fun refreshAgencyFinancialReports(agencyId: String, periodKey: String? = null) {
        if (agencyId.isBlank()) {
            _uiState.update { it.copy(agencyReportError = "Ajans hesabı seçili değil.", isAgencyReportLoading = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAgencyReportLoading = true, agencyReportError = null) }
            val commissions = voiceAgencyRepository.fetchAgencyCommissions(agencyId, periodKey)
            val movements = voiceAgencyRepository.fetchAgencyCoinBankMovements(agencyId, 30)
            _uiState.update { state ->
                val commissionData = commissions.getOrNull()
                val movementData = movements.getOrNull()
                state.copy(
                    agencyCommissionReport = commissionData ?: state.agencyCommissionReport,
                    coinBankMovements = movementData ?: state.coinBankMovements,
                    isAgencyReportLoading = false,
                    // 403 on Coin Bank is expected for ordinary publishers; only agency managers and
                    // authorized dealers may inspect the stock ledger. Keep commission access independent.
                    agencyReportError = listOfNotNull(
                        commissions.exceptionOrNull()?.message,
                        movements.exceptionOrNull()?.message?.takeUnless { it.contains("HTTP 403") }
                    ).distinct().joinToString(" • ").ifBlank { null }
                )
            }
        }
    }

    fun refreshAgencyAndBonusPolicy() {
        viewModelScope.launch {
            val tiers = voiceAgencyRepository.fetchAgencyTierPolicy()
            val bonus = voiceAgencyRepository.fetchWeeklyHostBonusState(currentUserId)
            _uiState.update {
                it.copy(
                    agencyTiers = tiers,
                    weeklyHostBonus = bonus,
                    backendStatus = NetworkClient.getConnectionStatus(),
                    billingAvailability = repository.getPlayBillingAvailability(),
                    isBluetoothAvailable = audioController?.isBluetoothAudioAvailable() ?: false
                )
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
                        val mutedInitially = entryMode == MatchEntryMode.YAZILI
                        _uiState.update {
                            it.copy(
                                stage = MatchFlowStage.IN_CALL,
                                activeCall = session,
                                isMicMuted = mutedInitially,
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
                        if (!mutedInitially) {
                            startAudioSessionFor(
                                title = "Joyo Sesli Görüşme",
                                subtitle = "@${session.peer.username} ile sesli görüşme devam ediyor",
                                isMuted = false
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
                val mutedInitially = _uiState.value.matchEntryMode == MatchEntryMode.YAZILI
                _uiState.update {
                    it.copy(
                        stage = MatchFlowStage.IN_CALL,
                        activeCall = match,
                        isMicMuted = mutedInitially,
                        inCallMessages = emptyList()
                    )
                }
                if (!mutedInitially) {
                    startAudioSessionFor(
                        title = "Joyo Sesli Görüşme",
                        subtitle = "@${match.peer.username} ile sesli görüşme devam ediyor",
                        isMuted = false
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
            stopAudioSessionIfIdle()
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
        _uiState.update {
            val nextMuted = !it.isMicMuted
            audioController?.setMicrophoneMuted(nextMuted)
            it.copy(isMicMuted = nextMuted)
        }
    }

    fun toggleAudioRoute() {
        val routes = audioController?.availableRoutes()
            ?: listOf(AudioOutputRoute.SPEAKER, AudioOutputRoute.EARPIECE)
        _uiState.update { state ->
            val currentIdx = routes.indexOf(state.audioRoute)
            val next = routes[(currentIdx + 1) % routes.size]
            audioController?.applyRoute(next)
            state.copy(
                audioRoute = next,
                isBluetoothAvailable = audioController?.isBluetoothAudioAvailable() ?: false
            )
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
            stopAudioSessionIfIdle()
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
                stopAudioSessionIfIdle()
            }
        } else if (result.reasonTr != null) {
            _uiState.update { it.copy(safetyWarningBanner = result.reasonTr) }
        }
    }

    // --- JOYO Dinamik Sesli Odalar, PK & Oda Eklentileri ---

    fun enterVoiceRoom(roomId: String, enteredPin: String? = null) {
        viewModelScope.launch {
            val roomTitle = voiceRooms.value.firstOrNull { it.id == roomId }?.title ?: "Sesli Oda"
            val econ = economyProgress.value
            val ghostNotice = if (econ.invisibleRoomEntry) {
                "👤 Gizli Kimlik Modu (İhtişam 1+) ile odaya sessiz giriş yaptın."
            } else if (!econ.equippedVehicleTitle.isNullOrBlank()) {
                "${econ.equippedVehicleTitle} ile odaya giriş yaptın!"
            } else null

            if (voiceAgencyRepository.isRemoteBackendConfigured()) {
                val joined = voiceAgencyRepository.joinRemoteVoiceRoom(roomId, enteredPin)
                val response = joined.getOrElse { error ->
                    _uiState.update { it.copy(bannerMessage = error.message, bannerIsError = true) }
                    return@launch
                }
                val session = liveKitVoiceRoomSession
                if (session == null) {
                    voiceAgencyRepository.leaveRemoteVoiceRoom(roomId)
                    _uiState.update {
                        it.copy(
                            bannerMessage = "LiveKit oturumu başlatılamadı; uygulama bağlamı bulunamadı.",
                            bannerIsError = true
                        )
                    }
                    return@launch
                }
                try {
                    session.connect(
                        roomId = roomId,
                        serverUrl = response.liveKit.url,
                        participantToken = response.liveKit.token,
                        canPublishAudio = response.canPublishAudio
                    )
                } catch (error: Throwable) {
                    voiceAgencyRepository.leaveRemoteVoiceRoom(roomId)
                    _uiState.update {
                        it.copy(
                            bannerMessage = error.message ?: "Canlı ses sunucusuna bağlanılamadı.",
                            bannerIsError = true
                        )
                    }
                    return@launch
                }
                voiceAgencyRepository.syncRemoteRoomSeat(
                    roomId = roomId,
                    userId = currentUserId,
                    seatIndex = response.seatIndex,
                    grantedRole = response.grantedRole
                )
                soMatchRepository.advanceRoomOrMicMission(currentUserId, "daily_room5")
                _uiState.update {
                    it.copy(
                        activeVoiceRoomId = roomId,
                        minimizedVoiceRoomId = null,
                        liveAudioConnected = true,
                        liveAudioMicEnabled = false,
                        bannerMessage = ghostNotice ?: "Canlı ses odasına bağlandın. Mikrofonun kapalı.",
                        bannerIsError = false
                    )
                }
                startAudioSessionFor(
                    title = response.room.title,
                    subtitle = "JOYO canlı sesli oda",
                    isMuted = true,
                    startForegroundMicService = false,
                    useSystemMicMute = false
                )
                startLiveKitPermissionRefresh(roomId)
                startRemoteRoomRosterRefresh(roomId)
            } else {
                voiceAgencyRepository.verifyRoomEntry(roomId, enteredPin)
                    .onSuccess {
                        soMatchRepository.advanceRoomOrMicMission(currentUserId, "daily_room5")
                        _uiState.update {
                            it.copy(
                                activeVoiceRoomId = roomId,
                                minimizedVoiceRoomId = null,
                                liveAudioConnected = false,
                                liveAudioMicEnabled = false,
                                bannerMessage = "Çevrimdışı önizleme: gerçek ses bağlantısı için sunucu gerekli.",
                                bannerIsError = false
                            )
                        }
                        startAudioSessionFor(
                            title = roomTitle,
                            subtitle = "JOYO çevrimdışı oda önizlemesi",
                            isMuted = true,
                            startForegroundMicService = false,
                            useSystemMicMute = false
                        )
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(bannerMessage = error.message, bannerIsError = true) }
                    }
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
        val roomId = _uiState.value.activeVoiceRoomId ?: _uiState.value.minimizedVoiceRoomId
        viewModelScope.launch {
            liveKitPermissionRefreshJob?.cancel()
            liveKitPermissionRefreshJob = null
            remoteRoomRosterJob?.cancel()
            remoteRoomRosterJob = null
            runCatching { liveKitVoiceRoomSession?.disconnect() }
            if (!roomId.isNullOrBlank() && voiceAgencyRepository.isRemoteBackendConfigured()) {
                voiceAgencyRepository.leaveRemoteVoiceRoom(roomId).onFailure { error ->
                    _uiState.update { it.copy(bannerMessage = error.message, bannerIsError = true) }
                }
            }
            _uiState.update {
                it.copy(
                    activeVoiceRoomId = null,
                    minimizedVoiceRoomId = null,
                    liveAudioConnected = false,
                    liveAudioMicEnabled = false,
                    remoteRoomParticipants = null
                )
            }
            _remoteRoomModerationActions.value = emptyList()
            stopAudioSessionIfIdle()
        }
    }

    private fun startRemoteRoomRosterRefresh(roomId: String) {
        remoteRoomRosterJob?.cancel()
        _uiState.update { it.copy(remoteRoomParticipants = null) }
        remoteRoomRosterJob = viewModelScope.launch {
            var retryDelayMs = 12_000L
            while (_uiState.value.activeVoiceRoomId == roomId || _uiState.value.minimizedVoiceRoomId == roomId) {
                val result = voiceAgencyRepository.fetchRemoteRoomParticipants(roomId)
                result.onSuccess { response ->
                    if (response.roomId == roomId) {
                        _uiState.update { state ->
                            if (state.activeVoiceRoomId == roomId || state.minimizedVoiceRoomId == roomId) {
                                state.copy(remoteRoomParticipants = response.participants)
                            } else state
                        }
                        retryDelayMs = 12_000L
                    }
                }.onFailure {
                    retryDelayMs = (retryDelayMs * 2).coerceAtMost(60_000L)
                }
                delay(retryDelayMs)
            }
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

    fun observeSpeakerRequests(roomId: String): Flow<List<SpeakerRequestItem>> =
        voiceAgencyRepository.observeSpeakerRequests(roomId)

    fun observeRoomMembers(roomId: String): Flow<List<RoomParticipantInfo>> =
        voiceAgencyRepository.observeRoomMembers(roomId)

    fun observePkHistory(roomId: String): Flow<List<PkHistoryEntry>> =
        voiceAgencyRepository.observePkHistory(roomId)

    fun observeRoomGiftHistory(roomId: String): Flow<List<GiftHistoryEntry>> =
        voiceAgencyRepository.observeRoomGiftHistory(roomId)

    fun observeRoomGiftLeaderboard(roomId: String): Flow<List<GiftLeaderboardRow>> =
        voiceAgencyRepository.observeRoomGiftLeaderboard(roomId)

    fun observeAgencyMembers(agencyId: String): Flow<List<UserProfile>> =
        voiceAgencyRepository.observeAgencyMembers(agencyId)

    fun requestToSpeak(roomId: String, desiredSeatIndex: Int? = null) {
        viewModelScope.launch {
            voiceAgencyRepository.requestToSpeak(roomId, currentUserId, desiredSeatIndex)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun reviewSpeakerRequest(roomId: String, requestId: String, approve: Boolean) {
        viewModelScope.launch {
            voiceAgencyRepository.reviewSpeakerRequest(roomId, currentUserId, requestId, approve)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun demoteSeatToListener(roomId: String, seatIndex: Int) {
        viewModelScope.launch {
            voiceAgencyRepository.demoteSeatToListener(roomId, currentUserId, seatIndex)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun setRoomMemberRole(roomId: String, targetUserId: String, targetUsername: String, role: RoomAuthorityRole) {
        viewModelScope.launch {
            voiceAgencyRepository.setRoomMemberRole(roomId, currentUserId, targetUserId, targetUsername, role)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun kickOrBanRoomMember(
        roomId: String,
        targetUserId: String,
        targetUsername: String,
        kickFromRoom: Boolean,
        banFromChat: Boolean
    ) {
        viewModelScope.launch {
            voiceAgencyRepository.kickOrBanMember(roomId, currentUserId, targetUserId, targetUsername, kickFromRoom, banFromChat)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }


    fun refreshRemoteRoomModerationActions(roomId: String) {
        _remoteRoomModerationActions.value = emptyList()
        viewModelScope.launch {
            voiceAgencyRepository.fetchRemoteRoomModerationActions(roomId)
                .onSuccess { actions -> _remoteRoomModerationActions.value = actions }
                .onFailure { error ->
                    _uiState.update { it.copy(bannerMessage = error.message, bannerIsError = true) }
                }
        }
    }

    fun moderateRemoteRoomParticipant(
        roomId: String,
        participantKey: String,
        action: String,
        muted: Boolean? = null,
        durationHours: Int? = null
    ) {
        viewModelScope.launch {
            voiceAgencyRepository.applyRemoteRoomModeration(
                roomId, participantKey, action, muted, durationHours
            ).onSuccess { message ->
                voiceAgencyRepository.fetchRemoteRoomParticipants(roomId).onSuccess { response ->
                    _uiState.update { state ->
                        if (state.activeVoiceRoomId == roomId || state.minimizedVoiceRoomId == roomId) {
                            state.copy(remoteRoomParticipants = response.participants)
                        } else state
                    }
                }
                refreshRemoteRoomModerationActions(roomId)
                _uiState.update { it.copy(bannerMessage = message, bannerIsError = false) }
            }.onFailure { error ->
                _uiState.update { it.copy(bannerMessage = error.message, bannerIsError = true) }
            }
        }
    }

    fun setRemoteRoomModerator(roomId: String, participantKey: String, moderator: Boolean) {
        viewModelScope.launch {
            voiceAgencyRepository.setRemoteRoomModerator(roomId, participantKey, moderator)
                .onSuccess { message ->
                    voiceAgencyRepository.fetchRemoteRoomParticipants(roomId).onSuccess { response ->
                        _uiState.update { state ->
                            if (state.activeVoiceRoomId == roomId || state.minimizedVoiceRoomId == roomId) {
                                state.copy(remoteRoomParticipants = response.participants)
                            } else state
                        }
                    }
                    refreshRemoteRoomModerationActions(roomId)
                    _uiState.update { it.copy(bannerMessage = message, bannerIsError = false) }
                }.onFailure { error ->
                    _uiState.update { it.copy(bannerMessage = error.message, bannerIsError = true) }
                }
        }
    }

    fun unbanRemoteRoomParticipant(roomId: String, actionId: String) {
        viewModelScope.launch {
            voiceAgencyRepository.revokeRemoteRoomBan(roomId, actionId)
                .onSuccess { message ->
                    refreshRemoteRoomModerationActions(roomId)
                    _uiState.update { it.copy(bannerMessage = message, bannerIsError = false) }
                }.onFailure { error ->
                    _uiState.update { it.copy(bannerMessage = error.message, bannerIsError = true) }
                }
        }
    }

    fun toggleRoomLock(roomId: String) {
        viewModelScope.launch {
            voiceAgencyRepository.toggleRoomLock(roomId, currentUserId)
                .onSuccess { locked ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = if (locked) "Oda kilitlendi." else "Oda kilidi açıldı.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun updateRoomRules(roomId: String, rawRules: String) {
        viewModelScope.launch {
            voiceAgencyRepository.updateRoomRules(roomId, currentUserId, rawRules)
                .onSuccess {
                    _uiState.update { it.copy(bannerMessage = "Oda kuralları güncellendi.", bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun closeVoiceRoom(roomId: String) {
        viewModelScope.launch {
            voiceAgencyRepository.closeVoiceRoom(roomId, currentUserId)
                .onSuccess {
                    leaveVoiceRoom()
                    _uiState.update { it.copy(bannerMessage = "Sesli oda kapatıldı.", bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    private fun startLiveKitPermissionRefresh(roomId: String) {
        liveKitPermissionRefreshJob?.cancel()
        liveKitPermissionRefreshJob = viewModelScope.launch {
            while (
                _uiState.value.activeVoiceRoomId == roomId ||
                _uiState.value.minimizedVoiceRoomId == roomId
            ) {
                voiceAgencyRepository.requestRoomAuthorityToken(roomId, RoomAuthorityRole.LISTENER)
                    .onSuccess { tokenDto ->
                        if (_uiState.value.activeVoiceRoomId != roomId &&
                            _uiState.value.minimizedVoiceRoomId != roomId
                        ) return@onSuccess
                        liveKitVoiceRoomSession?.updatePublishPermission(tokenDto.canPublishAudio)
                        voiceAgencyRepository.syncRemoteRoomSeat(
                            roomId = roomId,
                            userId = currentUserId,
                            seatIndex = tokenDto.seatIndex,
                            grantedRole = tokenDto.grantedRole
                        )
                        if (!tokenDto.canPublishAudio && _uiState.value.liveAudioMicEnabled) {
                            _uiState.update { it.copy(liveAudioMicEnabled = false) }
                            if (_uiState.value.activeCall == null) {
                                appContext?.let { context -> VoiceSessionForegroundService.stop(context) }
                            }
                        }
                    }
                    .onFailure { error ->
                        val message = error.message.orEmpty()
                        if (message.contains("HTTP 403") || message.contains("HTTP 404")) {
                            liveKitVoiceRoomSession?.disconnect()
                            voiceAgencyRepository.leaveRemoteVoiceRoom(roomId)
                            _uiState.update {
                                it.copy(
                                    activeVoiceRoomId = null,
                                    minimizedVoiceRoomId = null,
                                    liveAudioConnected = false,
                                    liveAudioMicEnabled = false,
                                    bannerMessage = "Oda üyeliğin sona erdi veya oda kapatıldı.",
                                    bannerIsError = true
                                )
                            }
                            stopAudioSessionIfIdle()
                        }
                    }
                delay(20_000L)
            }
        }
    }

    fun connectLiveKitForActiveRoom() {
        val roomId = _uiState.value.activeVoiceRoomId ?: return
        viewModelScope.launch {
            voiceAgencyRepository.requestRoomAuthorityToken(roomId, RoomAuthorityRole.LISTENER)
                .onSuccess { tokenDto ->
                    if (_uiState.value.activeVoiceRoomId != roomId) return@onSuccess
                    val session = liveKitVoiceRoomSession
                    if (session == null) {
                        _uiState.update { it.copy(bannerMessage = "LiveKit oturumu kullanılamıyor.", bannerIsError = true) }
                        return@onSuccess
                    }
                    try {
                        if (!session.isConnectedTo(roomId)) {
                            session.connect(
                                roomId = roomId,
                                serverUrl = tokenDto.serverUrl,
                                participantToken = tokenDto.participantToken,
                                canPublishAudio = tokenDto.canPublishAudio
                            )
                        } else {
                            session.updatePublishPermission(tokenDto.canPublishAudio)
                        }
                    } catch (error: Throwable) {
                        _uiState.update {
                            it.copy(
                                liveAudioConnected = false,
                                liveAudioMicEnabled = false,
                                bannerMessage = error.message ?: "Ses bağlantısı yenilenemedi.",
                                bannerIsError = true
                            )
                        }
                        return@onSuccess
                    }
                    voiceAgencyRepository.syncRemoteRoomSeat(
                        roomId = roomId,
                        userId = currentUserId,
                        seatIndex = tokenDto.seatIndex,
                        grantedRole = tokenDto.grantedRole
                    )
                    startLiveKitPermissionRefresh(roomId)
                    startRemoteRoomRosterRefresh(roomId)
                    _uiState.update {
                        it.copy(
                            liveAudioConnected = session.isConnectedTo(roomId),
                            liveAudioMicEnabled = false,
                            bannerMessage = if (tokenDto.canPublishAudio) {
                                "Ses bağlantısı doğrulandı. Mikrofonun kapalı; konuşmak için mikrofon simgesine dokun."
                            } else {
                                "Ses bağlantısı yenilendi. Dinleyici olarak bağlısın."
                            },
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            liveAudioConnected = false,
                            bannerMessage = error.message ?: "Sesli oda yetkisi doğrulanamadı.",
                            bannerIsError = true
                        )
                    }
                }
        }
    }

    fun notifyMicrophonePermissionDenied() {
        _uiState.update {
            it.copy(
                liveAudioMicEnabled = false,
                bannerMessage = "Mikrofon izni verilmedi. Odayı dinleyebilirsin ancak konuşamazsın.",
                bannerIsError = true
            )
        }
    }

    fun requestLiveKitAuthoritySync(roomId: String, role: RoomAuthorityRole) {
        viewModelScope.launch {
            voiceAgencyRepository.requestRoomAuthorityToken(roomId, role)
                .onSuccess { tokenDto ->
                    if (_uiState.value.activeVoiceRoomId == roomId ||
                        _uiState.value.minimizedVoiceRoomId == roomId
                    ) {
                        liveKitVoiceRoomSession?.updatePublishPermission(tokenDto.canPublishAudio)
                        voiceAgencyRepository.syncRemoteRoomSeat(
                            roomId = roomId,
                            userId = currentUserId,
                            seatIndex = tokenDto.seatIndex,
                            grantedRole = tokenDto.grantedRole
                        )
                        if (!tokenDto.canPublishAudio && _uiState.value.liveAudioMicEnabled) {
                            _uiState.update { it.copy(liveAudioMicEnabled = false) }
                            if (_uiState.value.activeCall == null) {
                                appContext?.let { context -> VoiceSessionForegroundService.stop(context) }
                            }
                        }
                    }
                    _uiState.update {
                        it.copy(
                            bannerMessage = "LiveKit yetkisi doğrulandı: ${tokenDto.grantedRole}",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = err.message ?: "LiveKit sunucu token'ı alınamadı.",
                            bannerIsError = true
                        )
                    }
                }
        }
    }

    fun claimWeeklyHostBonus() {
        viewModelScope.launch {
            val periodId = _uiState.value.weeklyHostBonus.periodId
            voiceAgencyRepository.claimWeeklyHostBonus(currentUserId, periodId)
                .onSuccess { msg ->
                    refreshAgencyAndBonusPolicy()
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun refreshBillingAvailability() {
        viewModelScope.launch {
            repeat(10) {
                val availability = repository.getPlayBillingAvailability()
                val prices = repository.getPlayStorePriceDisplays()
                _uiState.update { it.copy(billingAvailability = availability, billingPriceDisplays = prices) }
                if (availability is BillingAvailability.Ready) return@launch
                delay(1_000L)
            }
        }
    }

    fun requestPlayProductPurchase(product: PlayBillingProductSpec, activity: Activity?) {
        if (activity == null) {
            _uiState.update { it.copy(bannerMessage = "Google Play ödeme ekranı için etkin uygulama penceresi bulunamadı.", bannerIsError = true) }
            return
        }
        viewModelScope.launch {
            repository.requestPlayBillingPurchase(currentUserId, activity, product)
                .onSuccess { outcome ->
                    val (msg, isErr) = when (outcome) {
                        is PlayPurchaseOutcome.VerifiedAndApplied -> "Satın alma doğrulandı." to false
                        is PlayPurchaseOutcome.PendingVerification -> outcome.messageTr to false
                        is PlayPurchaseOutcome.BlockedOrUnavailable -> outcome.reasonTr to true
                        is PlayPurchaseOutcome.DuplicateIgnored -> outcome.reasonTr to true
                    }
                    _uiState.update { it.copy(bannerMessage = msg, bannerIsError = isErr) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun clearAppCache() {
        val dir = appContext?.cacheDir
        if (dir != null) {
            runCatching {
                dir.listFiles()?.forEach { it.deleteRecursively() }
            }
        }
        _uiState.update {
            it.copy(bannerMessage = "Uygulama önbelleği temizlendi.", bannerIsError = false)
        }
    }

    fun createVoiceRoom(
        title: String,
        topic: String,
        category: VoiceRoomCategory,
        seatMode: RoomSeatMode = RoomSeatMode.SEAT_8,
        passwordPin: String = ""
    ) {
        viewModelScope.launch {
            voiceAgencyRepository.createVoiceRoom(
                hostId = currentUserId,
                rawTitle = title,
                rawTopic = topic,
                category = category,
                seatMode = seatMode,
                rawPasswordPin = passwordPin
            )
                .onSuccess { roomId ->
                    voiceAgencyRepository.refreshRemoteVoiceRooms()
                    _uiState.update {
                        it.copy(
                            activeVoiceRoomId = roomId,
                            minimizedVoiceRoomId = null,
                            bannerMessage = "Sesli odan açıldı (${seatMode.seatCount} koltuk)! Sohbete başlayabilirsin.",
                            bannerIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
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
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun toggleRoomSeatMute(roomId: String, seatIndex: Int) {
        viewModelScope.launch {
            if (_uiState.value.liveAudioConnected) {
                val ownSeat = voiceAgencyRepository.observeRoomSeats(roomId).first()
                    .firstOrNull { it.occupantId == currentUserId && it.seatIndex == seatIndex }
                    ?: return@launch
                val enableMic = !_uiState.value.liveAudioMicEnabled
                val changed = liveKitVoiceRoomSession?.setMicrophoneEnabled(enableMic) == true
                if (enableMic && !changed) {
                    _uiState.update {
                        it.copy(
                            bannerMessage = "Mikrofon açılamadı. Sunucu konuşma yetkisini ve mikrofon iznini kontrol et.",
                            bannerIsError = true
                        )
                    }
                    return@launch
                }
                voiceAgencyRepository.setRoomSeatMuted(roomId, currentUserId, !enableMic)
                _uiState.update { it.copy(liveAudioMicEnabled = enableMic) }
                if (enableMic) {
                    appContext?.let { context ->
                        VoiceSessionForegroundService.startForSession(
                            context,
                            "JOYO canlı sesli oda",
                            "Mikrofon açık"
                        )
                    }
                } else if (_uiState.value.activeCall == null) {
                    appContext?.let { context -> VoiceSessionForegroundService.stop(context) }
                }
            } else {
                voiceAgencyRepository.toggleSeatMute(roomId, seatIndex, currentUserId)
            }
        }
    }

    fun toggleRoomSeatLock(roomId: String, seatIndex: Int) {
        viewModelScope.launch {
            voiceAgencyRepository.toggleSeatLock(roomId, seatIndex, currentUserId)
        }
    }

    fun sendRoomMessage(roomId: String, senderUsername: String, rawText: String) {
        viewModelScope.launch {
            voiceAgencyRepository.sendRoomMessage(roomId, senderUsername, rawText, senderId = currentUserId)
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun sendRoomEmojiReaction(roomId: String, senderUsername: String, emoji: String) {
        viewModelScope.launch {
            voiceAgencyRepository.sendRoomMessage(
                roomId = roomId,
                senderUsername = senderUsername,
                rawText = "$emoji tepki gönderdi",
                senderId = currentUserId
            )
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

    fun refreshMoments() {
        viewModelScope.launch {
            soMatchRepository.refreshRemoteMoments()
                .onFailure { err -> _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) } }
        }
    }

    suspend fun publishMoment(body: String, photoUri: String?): Boolean {
        val activeRoom = _uiState.value.activeVoiceRoomId ?: _uiState.value.minimizedVoiceRoomId
        val result = soMatchRepository.createMomentPost(currentUserId, body, photoUri, activeRoom)
        return result.fold(
            onSuccess = {
                _uiState.update {
                    it.copy(bannerMessage = "Moment paylaşımın akışa eklendi!", bannerIsError = false)
                }
                true
            },
            onFailure = { err ->
                _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                false
            }
        )
    }

    fun toggleLikeMoment(postId: String) {
        viewModelScope.launch {
            runCatching { soMatchRepository.toggleLikeMoment(postId) }
                .onFailure { err -> _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) } }
        }
    }

    fun deleteMomentPost(postId: String) {
        viewModelScope.launch {
            soMatchRepository.deleteMomentPost(postId)
                .onSuccess { _uiState.update { it.copy(bannerMessage = "Moment silindi.", bannerIsError = false) } }
                .onFailure { err -> _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) } }
        }
    }

    fun reportMomentPost(postId: String, reason: String, details: String = "") {
        viewModelScope.launch {
            soMatchRepository.reportMomentPost(postId, reason, details)
                .onSuccess { _uiState.update { it.copy(bannerMessage = "Şikayetin alındı. İnceleme kuyruğuna iletildi.", bannerIsError = false) } }
                .onFailure { err -> _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) } }
        }
    }

    fun loadMomentComments(postId: String) {
        viewModelScope.launch {
            soMatchRepository.fetchMomentComments(postId)
                .onSuccess { comments -> _momentComments.value = comments }
                .onFailure { err -> _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) } }
        }
    }

    fun addMomentComment(postId: String, body: String) {
        viewModelScope.launch {
            soMatchRepository.addMomentComment(postId, body)
                .onSuccess {
                    _uiState.update { it.copy(bannerMessage = "Yorumun paylaşıma eklendi.", bannerIsError = false) }
                    loadMomentComments(postId)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                }
        }
    }

    fun openPublicProfile(userId: String) {
        if (userId.isBlank() || userId == currentUserId) return
        loadPublicProfile { repository.fetchPublicProfile(userId) }
    }

    fun openPublicProfileByActorRef(actorRef: String) {
        if (!actorRef.startsWith("v1.") || actorRef.length > 2048) return
        loadPublicProfile { repository.fetchPublicProfileByActorRef(actorRef) }
    }

    fun openPublicProfileReference(reference: String) {
        if (reference.startsWith("v1.")) openPublicProfileByActorRef(reference)
        else openPublicProfile(reference)
    }

    private fun loadPublicProfile(fetch: suspend () -> Result<PublicProfileDto>) {
        publicProfileRequestId += 1
        val requestId = publicProfileRequestId
        publicProfileLoadJob?.cancel()
        _publicProfile.value = null
        _publicProfileLoading.value = true
        publicProfileLoadJob = viewModelScope.launch {
            try {
                fetch()
                    .onSuccess { if (requestId == publicProfileRequestId) _publicProfile.value = it }
                    .onFailure { err ->
                        if (requestId == publicProfileRequestId) {
                            _uiState.update { it.copy(bannerMessage = err.message, bannerIsError = true) }
                        }
                    }
            } finally {
                if (requestId == publicProfileRequestId) _publicProfileLoading.value = false
            }
        }
    }

    fun dismissPublicProfile() {
        publicProfileRequestId += 1
        publicProfileLoadJob?.cancel()
        publicProfileLoadJob = null
        _publicProfileLoading.value = false
        _publicProfile.value = null
    }

    fun openChatByActorRef(actorRef: String) {
        if (!actorRef.startsWith("v1.") || actorRef.length > 2048) return
        _uiState.update { it.copy(activeChatPeer = null, activeActorChatRef = actorRef, actorChatProfile = null, actorChatMessages = emptyList(), actorChatLoading = true, actorChatError = null) }
        viewModelScope.launch {
            val profileResult = repository.fetchPublicProfileByActorRef(actorRef)
            val messagesResult = repository.fetchMessagesByActorRef(actorRef)
            _uiState.update { state ->
                if (state.activeActorChatRef != actorRef) state else state.copy(
                    actorChatProfile = profileResult.getOrNull(),
                    actorChatMessages = messagesResult.getOrDefault(emptyList()),
                    actorChatLoading = false,
                    actorChatError = profileResult.exceptionOrNull()?.message ?: messagesResult.exceptionOrNull()?.message
                )
            }
        }
    }

    fun openChatByReference(reference: String) {
        if (reference.startsWith("v1.")) openChatByActorRef(reference) else openChatByAuthorId(reference)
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

    // --- Mağaza, Çantam, Parıltı (1–10) & İhtişam (1–5), Görevler & Mini Oyunlar ---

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
                            bannerMessage = if (enabled) "Gizli Kimlik Modu (İhtişam 1+) açıldı." else "Gizli Kimlik Modu kapatıldı.",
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

    fun refreshRemoteVoiceRooms() {
        if (!voiceAgencyRepository.isRemoteBackendConfigured()) return
        viewModelScope.launch {
            voiceAgencyRepository.refreshRemoteVoiceRooms()
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            bannerMessage = error.message ?: "Canlı odalar yenilenemedi.",
                            bannerIsError = true
                        )
                    }
                }
        }
    }

    fun refreshDiscovery() {
        val generation = ++discoveryRequestGeneration
        viewModelScope.launch {
            _uiState.update { it.copy(discoveryLoading = true, discoveryError = null) }
            repository.fetchDiscoveryUsers()
                .onSuccess { users ->
                    if (generation == discoveryRequestGeneration) {
                        _uiState.update { it.copy(discoveryUsers = users, discoveryLoading = false, discoveryError = null) }
                    }
                }
                .onFailure { error ->
                    if (generation == discoveryRequestGeneration) {
                        _uiState.update { it.copy(discoveryLoading = false, discoveryError = error.message ?: "Keşfet yüklenemedi.") }
                    }
                }
        }
    }

    fun refreshDiscoveryMatches() {
        viewModelScope.launch {
            repository.fetchDiscoveryMatches()
                .onSuccess { matches -> _uiState.update { it.copy(discoveryMatches = matches) } }
                .onFailure { error -> _uiState.update { it.copy(discoveryError = error.message ?: "Eşleşmeler yüklenemedi.") } }
        }
    }

    fun swipeDiscovery(actorRef: String, like: Boolean) {
        if (discoverySwipeInFlight) return
        discoverySwipeInFlight = true
        viewModelScope.launch {
            try {
                repository.submitDiscoverySwipe(actorRef, if (like) "LIKE" else "PASS")
                    .onSuccess { result ->
                        _uiState.update { state ->
                            state.copy(
                                discoveryUsers = state.discoveryUsers.filterNot { it.actorRef == actorRef },
                                discoveryMatchedActorRef = if (result.matched) result.actorRef ?: actorRef else state.discoveryMatchedActorRef,
                                discoveryMatchedName = if (result.matched) state.discoveryUsers.firstOrNull { it.actorRef == actorRef }?.username ?: "JOYO üyesi" else state.discoveryMatchedName,
                                bannerMessage = if (result.matched) "Karşılıklı eşleştiniz!" else null,
                                bannerIsError = false
                            )
                        }
                        if (result.matched) refreshDiscoveryMatches()
                        if (_uiState.value.discoveryUsers.isEmpty()) refreshDiscovery()
                    }
                    .onFailure { error -> _uiState.update { it.copy(discoveryError = error.message ?: "İşlem kaydedilemedi.") } }
            } finally {
                discoverySwipeInFlight = false
            }
        }
    }

    fun dismissDiscoveryMatch() {
        _uiState.update { it.copy(discoveryMatchedActorRef = null, discoveryMatchedName = null) }
    }

    fun openDiscoveryMatchChat(actorRef: String) {
        dismissDiscoveryMatch()
        openChatByActorRef(actorRef)
    }

    fun sendFriendRequestByReference(actorRef: String) {
        viewModelScope.launch {
            repository.sendFriendRequestByActorRef(actorRef)
                .onSuccess { message ->
                    _uiState.update { it.copy(bannerMessage = message, bannerIsError = false) }
                    refreshMoments()
                }
                .onFailure { error -> _uiState.update { it.copy(bannerMessage = error.message ?: "İstek gönderilemedi.", bannerIsError = true) } }
        }
    }

    fun blockActorByReference(actorRef: String) {
        viewModelScope.launch {
            repository.blockActorByRef(actorRef)
                .onSuccess {
                    refreshMoments()
                    refreshDiscovery()
                    refreshDiscoveryMatches()
                    _uiState.update { it.copy(bannerMessage = "Kullanıcı engellendi.", bannerIsError = false) }
                }
                .onFailure { error -> _uiState.update { it.copy(bannerMessage = error.message ?: "Kullanıcı engellenemedi.", bannerIsError = true) } }
        }
    }

    fun reportActorByReference(actorRef: String, reason: ReportReason, details: String) {
        viewModelScope.launch {
            repository.reportActorByRef(actorRef, reason, details)
                .onSuccess {
                    refreshMoments()
                    refreshDiscovery()
                    refreshDiscoveryMatches()
                    _uiState.update { it.copy(bannerMessage = "Kullanıcı şikayetin alındı ve engellendi.", bannerIsError = false) }
                }
                .onFailure { error -> _uiState.update { it.copy(bannerMessage = error.message ?: "Şikayet gönderilemedi.", bannerIsError = true) } }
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

    fun refreshActorFriendLists() {
        val generation = ++actorFriendRefreshGeneration
        viewModelScope.launch {
            val friendsResult = repository.fetchActorFriends()
            val requestsResult = repository.fetchActorFriendRequests()
            if (generation != actorFriendRefreshGeneration) return@launch
            val remoteFriends = friendsResult.getOrNull()
            val incomingRequests = requestsResult.getOrNull()
            if (remoteFriends == null || incomingRequests == null) {
                val error = friendsResult.exceptionOrNull() ?: requestsResult.exceptionOrNull()
                if (error != null && _friends.value.isEmpty()) {
                    _uiState.update { it.copy(bannerMessage = error.message ?: "Arkadaş listesi yüklenemedi.", bannerIsError = true) }
                }
                return@launch
            }

            val acceptedItems = remoteFriends.map { item ->
                FriendItem(
                    friendshipId = item.actorRef,
                    peer = UserProfile(
                        id = item.actorRef,
                        email = "",
                        username = item.username?.takeIf { it.isNotBlank() } ?: "JOYO üyesi",
                        city = item.city,
                        country = item.country,
                        actorRef = item.actorRef
                    ),
                    status = FriendshipStatus.ACCEPTED,
                    isOnlineVisible = false
                )
            }
            val incomingItems = incomingRequests.map { item ->
                FriendItem(
                    friendshipId = item.actorRef,
                    peer = UserProfile(
                        id = item.actorRef,
                        email = "",
                        username = item.username?.takeIf { it.isNotBlank() } ?: "JOYO üyesi",
                        city = item.city,
                        country = item.country,
                        actorRef = item.actorRef
                    ),
                    status = FriendshipStatus.PENDING_INCOMING,
                    isOnlineVisible = false
                )
            }
            _friends.value = acceptedItems + incomingItems
        }
    }

    fun acceptFriendRequestByReference(actorRef: String) {
        viewModelScope.launch {
            repository.acceptFriendRequestByActorRef(actorRef)
                .onSuccess {
                    refreshActorFriendLists()
                    _uiState.update { it.copy(bannerMessage = "Arkadaşlık isteği kabul edildi.", bannerIsError = false) }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(bannerMessage = error.message ?: "Arkadaşlık isteği kabul edilemedi.", bannerIsError = true) }
                }
        }
    }

    fun respondToFriendRequest(friendshipId: String, accept: Boolean) {
        viewModelScope.launch {
            if (friendshipId.startsWith("v1.")) {
                val result = if (accept) {
                    repository.acceptFriendRequestByActorRef(friendshipId)
                } else {
                    repository.declineFriendRequestByActorRef(friendshipId)
                }
                result.onSuccess {
                    refreshActorFriendLists()
                    _uiState.update {
                        it.copy(
                            bannerMessage = if (accept) "Arkadaşlık isteği kabul edildi." else "İstek reddedildi.",
                            bannerIsError = false
                        )
                    }
                }.onFailure { error ->
                    _uiState.update { it.copy(bannerMessage = error.message ?: "Arkadaşlık isteği işlenemedi.", bannerIsError = true) }
                }
                return@launch
            }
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
        peer.actorRef?.takeIf { it.startsWith("v1.") }?.let {
            openChatByReference(it)
            return
        }
        _uiState.update { it.copy(activeChatPeer = peer) }
        viewModelScope.launch {
            repository.markConversationRead(currentUserId, peer.id)
        }
    }

    fun closeChat() {
        _uiState.update { it.copy(activeChatPeer = null, activeActorChatRef = null, actorChatProfile = null, actorChatMessages = emptyList(), actorChatLoading = false, actorChatError = null) }
    }

    fun refreshActorChat() {
        val actorRef = _uiState.value.activeActorChatRef ?: return
        viewModelScope.launch {
            repository.fetchMessagesByActorRef(actorRef).fold(
                onSuccess = { messages -> _uiState.update { if (it.activeActorChatRef == actorRef) it.copy(actorChatMessages = messages, actorChatError = null) else it } },
                onFailure = { error ->
                    val message = error.message ?: "Mesajlar yenilenemedi."
                    if (message.contains("referansının süresi dolmuş", ignoreCase = true)) {
                        closeChat()
                        refreshMoments()
                        _uiState.update { it.copy(bannerMessage = "Moment akışı yenilendi. Sohbeti yeniden aç.", bannerIsError = false) }
                    } else {
                        _uiState.update { if (it.activeActorChatRef == actorRef) it.copy(actorChatError = message) else it }
                    }
                }
            )
        }
    }

    suspend fun sendActorChatMessage(body: String): Boolean {
        val actorRef = _uiState.value.activeActorChatRef ?: return false
        val sent = repository.sendMessageByActorRef(actorRef, body)
        return sent.fold(
            onSuccess = { message -> _uiState.update { state -> if (state.activeActorChatRef == actorRef) state.copy(actorChatMessages = state.actorChatMessages + message, actorChatError = null) else state }; true },
            onFailure = { error -> _uiState.update { state -> if (state.activeActorChatRef == actorRef) state.copy(actorChatError = error.message ?: "Mesaj gönderilemedi.") else state }; false }
        )
    }

    fun observeConversation(peerId: String): Flow<List<DirectMessage>> =
        repository.observeConversation(currentUserId, peerId)

    suspend fun sendDirectMessage(toId: String, text: String): Boolean {
        val result = repository.sendDirectMessage(currentUserId, toId, text)
        return result.fold(
            onSuccess = { true },
            onFailure = { err ->
                _uiState.update {
                    it.copy(bannerMessage = err.message ?: "Mesaj gönderilemedi.", bannerIsError = true)
                }
                false
            }
        )
    }

    fun startDirectAudioCallWithFriend(friend: UserProfile) {
        val actorRef = friend.actorRef
        if (actorRef?.startsWith("v1.") == true) {
            val current = _uiState.value
            if (current.activeDirectCallInviteId != null || current.directCallConnecting || current.directCallConnected) return
            // Set the guard synchronously so rapid taps cannot create duplicate invitations.
            _uiState.update {
                it.copy(
                    directCallConnecting = true,
                    directCallError = null,
                    directCallPeerLabel = friend.username ?: "JOYO üyesi"
                )
            }
            viewModelScope.launch {
                repository.createActorCallInvite(actorRef).fold(
                    onSuccess = { invite ->
                        _uiState.update {
                            it.copy(
                                activeDirectCallInviteId = invite.id,
                                directCallConnecting = false,
                                directCallPeerLabel = friend.username ?: "JOYO üyesi",
                                bannerMessage = "Sesli arama daveti gönderildi.",
                                bannerIsError = false
                            )
                        }
                        directCallWaitJob?.cancel()
                        directCallWaitJob = viewModelScope.launch {
                            waitForDirectCallAcceptance(invite.id, friend.username ?: "JOYO üyesi")
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                activeDirectCallInviteId = null,
                                directCallConnecting = false,
                                directCallPeerLabel = null,
                                directCallError = error.message ?: "Çağrı daveti gönderilemedi.",
                                bannerIsError = true
                            )
                        }
                    }
                )
            }
            return
        }
        viewModelScope.launch {
            repository.startDirectCallWithFriend(currentUserId, friend, CallMode.AUDIO).onSuccess { session ->
                _uiState.update { it.copy(stage = MatchFlowStage.IN_CALL, activeCall = session, isMicMuted = false, activeChatPeer = null, inCallMessages = emptyList()) }
                startAudioSessionFor(title = "Joyo Sesli Görüşme", subtitle = "@${session.peer.username} ile arkadaş araması", isMuted = false)
            }
        }
    }

    private suspend fun connectAcceptedDirectCall(inviteId: String, peerLabel: String) {
        val liveSession = liveKitVoiceRoomSession ?: throw IllegalStateException("LiveKit oturumu kullanılamıyor.")
        val credentials = repository.fetchDirectCallMediaToken(inviteId).getOrThrow()
        liveSession.connect(inviteId, credentials.url, credentials.token, canPublishAudio = true)
        _uiState.update {
            it.copy(
                activeDirectCallInviteId = inviteId,
                directCallPeerLabel = peerLabel,
                directCallConnecting = false,
                directCallConnected = true,
                directCallError = null,
                isMicMuted = true
            )
        }
        // Start with the microphone disabled; foreground microphone service starts only after opt-in.
        startAudioSessionFor(
            title = "JOYO Sesli Görüşme",
            subtitle = "$peerLabel ile güvenli sesli görüşme",
            isMuted = true,
            startForegroundMicService = false,
            useSystemMicMute = false
        )
    }

    private suspend fun waitForDirectCallAcceptance(inviteId: String, peerLabel: String) {
        repeat(22) {
            if (_uiState.value.activeDirectCallInviteId != inviteId) return
            delay(2_000L)
            if (_uiState.value.activeDirectCallInviteId != inviteId) return
            val status = repository.fetchDirectCallInviteStatus(inviteId).getOrNull()?.status
            if (_uiState.value.activeDirectCallInviteId != inviteId) return
            when (status) {
                "ACCEPTED" -> {
                    runCatching { connectAcceptedDirectCall(inviteId, peerLabel) }.onFailure { error ->
                        runCatching { liveKitVoiceRoomSession?.disconnect() }
                        repository.endDirectCall(inviteId)
                        _uiState.update {
                            it.copy(
                                activeDirectCallInviteId = null,
                                directCallConnecting = false,
                                directCallConnected = false,
                                directCallPeerLabel = null,
                                directCallError = error.message ?: "Ses bağlantısı kurulamadı.",
                                bannerIsError = true
                            )
                        }
                        stopAudioSessionIfIdle()
                    }
                    return
                }
                "DECLINED", "EXPIRED", "CANCELLED", "ENDED" -> {
                    _uiState.update {
                        it.copy(
                            activeDirectCallInviteId = null,
                            directCallConnecting = false,
                            directCallConnected = false,
                            directCallPeerLabel = null,
                            bannerMessage = "Sesli arama daveti yanıtlanmadı.",
                            bannerIsError = false
                        )
                    }
                    stopAudioSessionIfIdle()
                    return
                }
            }
        }
        if (_uiState.value.activeDirectCallInviteId != inviteId) return

        // A final server check closes the race where the callee accepts during the last poll.
        val cancelResult = repository.cancelActorCallInvite(inviteId)
        if (cancelResult.isFailure) {
            val finalStatus = repository.fetchDirectCallInviteStatus(inviteId).getOrNull()?.status
            if (_uiState.value.activeDirectCallInviteId != inviteId) return
            if (finalStatus == "ACCEPTED") {
                runCatching { connectAcceptedDirectCall(inviteId, peerLabel) }.onFailure { error ->
                    runCatching { liveKitVoiceRoomSession?.disconnect() }
                    repository.endDirectCall(inviteId)
                    _uiState.update {
                        it.copy(
                            activeDirectCallInviteId = null,
                            directCallConnecting = false,
                            directCallConnected = false,
                            directCallPeerLabel = null,
                            directCallError = error.message ?: "Ses bağlantısı kurulamadı.",
                            bannerIsError = true
                        )
                    }
                    stopAudioSessionIfIdle()
                }
                return
            }
        }

        _uiState.update {
            if (it.activeDirectCallInviteId != inviteId) it else it.copy(
                activeDirectCallInviteId = null,
                directCallConnecting = false,
                directCallConnected = false,
                directCallPeerLabel = null,
                directCallError = "Çağrı süresi doldu.",
                bannerIsError = true
            )
        }
        stopAudioSessionIfIdle()
    }

    fun refreshIncomingDirectCallInvites() {
        if (incomingDirectCallRefreshJob?.isActive == true) return
        incomingDirectCallRefreshJob = viewModelScope.launch {
            repository.fetchIncomingCallInvites().onSuccess { invites ->
                _uiState.update { it.copy(incomingDirectCallInvites = invites) }
            }.onFailure { error ->
                _uiState.update { it.copy(directCallError = error.message ?: "Gelen çağrılar yenilenemedi.") }
            }
        }
    }

    fun declineIncomingDirectCall(inviteId: String) {
        viewModelScope.launch {
            repository.respondToActorCallInvite(inviteId, accept = false).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(incomingDirectCallInvites = state.incomingDirectCallInvites.filterNot { it.id == inviteId })
                    }
                },
                onFailure = { error ->
                    _uiState.update { it.copy(directCallError = error.message ?: "Çağrı reddedilemedi.", bannerIsError = true) }
                }
            )
        }
    }

    fun cancelPendingDirectCall() {
        val inviteId = _uiState.value.activeDirectCallInviteId ?: return
        viewModelScope.launch {
            // Keep status polling alive until the server confirms cancellation. The callee may
            // accept at the same moment the caller presses cancel.
            val cancelResult = repository.cancelActorCallInvite(inviteId)
            if (cancelResult.isSuccess) {
                directCallWaitJob?.cancel()
                directCallWaitJob = null
                _uiState.update {
                    it.copy(
                        activeDirectCallInviteId = null,
                        directCallPeerLabel = null,
                        directCallConnecting = false,
                        directCallConnected = false,
                        directCallError = null,
                        bannerMessage = "Arama daveti iptal edildi.",
                        bannerIsError = false
                    )
                }
                stopAudioSessionIfIdle()
            } else {
                _uiState.update {
                    it.copy(
                        directCallError = cancelResult.exceptionOrNull()?.message
                            ?: "İptal sunucuda doğrulanamadı; çağrı durumu kontrol ediliyor.",
                        bannerIsError = true
                    )
                }
            }
        }
    }

    fun acceptIncomingDirectCall(inviteId: String, callerLabel: String) {
        val current = _uiState.value
        if (current.activeDirectCallInviteId != null || current.directCallConnecting || current.directCallConnected) return
        // Reserve the call slot before launching network work; rapid accept taps are ignored.
        _uiState.update {
            it.copy(
                activeDirectCallInviteId = inviteId,
                directCallPeerLabel = callerLabel,
                directCallConnecting = true,
                directCallConnected = false,
                directCallError = null
            )
        }
        viewModelScope.launch {
            repository.respondToActorCallInvite(inviteId, accept = true).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(incomingDirectCallInvites = state.incomingDirectCallInvites.filterNot { it.id == inviteId })
                    }
                    runCatching { connectAcceptedDirectCall(inviteId, callerLabel) }.onFailure { error ->
                        runCatching { liveKitVoiceRoomSession?.disconnect() }
                        repository.endDirectCall(inviteId)
                        _uiState.update {
                            it.copy(
                                activeDirectCallInviteId = null,
                                directCallPeerLabel = null,
                                directCallConnecting = false,
                                directCallConnected = false,
                                directCallError = error.message ?: "Ses bağlantısı kurulamadı.",
                                bannerIsError = true
                            )
                        }
                        stopAudioSessionIfIdle()
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            activeDirectCallInviteId = null,
                            directCallPeerLabel = null,
                            directCallConnecting = false,
                            directCallConnected = false,
                            directCallError = error.message ?: "Çağrı kabul edilemedi.",
                            bannerIsError = true
                        )
                    }
                }
            )
        }
    }

    fun setDirectCallMicrophoneEnabled(enabled: Boolean) {
        if (_uiState.value.activeDirectCallInviteId == null || !_uiState.value.directCallConnected) return
        viewModelScope.launch {
            val changed = liveKitVoiceRoomSession?.setMicrophoneEnabled(enabled) == true
            if (!changed && enabled) {
                _uiState.update { it.copy(directCallError = "Mikrofon açılamadı; izinleri ve bağlantıyı kontrol et.", bannerIsError = true) }
                return@launch
            }
            _uiState.update { it.copy(isMicMuted = !enabled) }
            if (enabled) {
                startAudioSessionFor(
                    "JOYO Sesli Görüşme",
                    "${_uiState.value.directCallPeerLabel ?: "Arkadaş"} ile görüşme",
                    isMuted = false,
                    useSystemMicMute = false
                )
            } else {
                appContext?.let { VoiceSessionForegroundService.stop(it) }
            }
        }
    }

    fun endActiveDirectCall() {
        val inviteId = _uiState.value.activeDirectCallInviteId ?: return
        directCallWaitJob?.cancel()
        directCallWaitJob = null
        viewModelScope.launch {
            runCatching { liveKitVoiceRoomSession?.disconnect() }
            val endResult = repository.endDirectCall(inviteId)
            _uiState.update {
                it.copy(
                    activeDirectCallInviteId = null,
                    directCallPeerLabel = null,
                    directCallConnecting = false,
                    directCallConnected = false,
                    directCallError = endResult.exceptionOrNull()?.message,
                    isMicMuted = false,
                    bannerMessage = if (endResult.isSuccess) "Görüşme sonlandırıldı." else "Görüşme cihazda kapatıldı; sunucu durumu yenilenemedi.",
                    bannerIsError = endResult.isFailure
                )
            }
            stopAudioSessionIfIdle()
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

    fun purchaseCoinPackage(pack: CoinPackage, activity: Activity?) {
        val product = PlayBillingCatalog.products.firstOrNull {
            !it.isVipSubscription && it.coinAmount == pack.coins
        }
        if (product == null) {
            _uiState.update { it.copy(bannerMessage = "Bu jeton paketi Google Play ürün kataloğunda tanımlı değil.", bannerIsError = true) }
            return
        }
        requestPlayProductPurchase(product, activity)
    }

    fun upgradeToVip() {
        viewModelScope.launch {
            repository.upgradeToVip(currentUserId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            bannerMessage = "JOYO PLUS üyeliğin aktif! Gelişmiş sesli filtreler ve öncelik açıldı.",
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
            runCatching { repository.saveSettings(newSettings, currentUserId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(activeFilter = newSettings.defaultFilter, bannerMessage = "Tercihlerin kaydedildi.", bannerIsError = false)
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(bannerMessage = error.message ?: "Tercihler kaydedilemedi.", bannerIsError = true) }
                }
        }
    }

    fun refreshBlockedUsers() {
        viewModelScope.launch {
            repository.fetchBlockedUsers(currentUserId)
                .onSuccess { peers ->
                    _blockedUsers.value = peers.map { peer ->
                        UserProfile(
                            id = peer.userId,
                            email = "",
                            username = peer.username?.takeIf { it.isNotBlank() } ?: peer.userId.take(8),
                            city = peer.city,
                            country = peer.country,
                            actorRef = peer.actorRef
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(bannerMessage = err.message ?: "Engellenenler listesi yüklenemedi.", bannerIsError = true) }
                }
        }
    }

    fun unblockUser(targetId: String) {
        viewModelScope.launch {
            val target = _blockedUsers.value.firstOrNull { it.actorRef == targetId || it.id == targetId }
            val result = target?.actorRef?.let(repository::unblockActorByRef)
                ?: repository.unblockUser(currentUserId, targetId)
            result.onSuccess {
                refreshBlockedUsers()
                _uiState.update { it.copy(bannerMessage = "Engel kaldırıldı.", bannerIsError = false) }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = err.message ?: "Engel kaldırılamadı.", bannerIsError = true) }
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
            val apiService = NetworkClient.createApiService(sessionStore)
            val billingCoordinator = PlayBillingCoordinator(
                featureDao = db.featureDao(),
                apiService = apiService,
                packageName = appContext.packageName,
                context = appContext
            )
            val repo = JoyoFeatureRepository(
                accountDao = db.accountDao(),
                featureDao = db.featureDao(),
                sessionDataStore = sessionStore,
                apiService = apiService,
                playBillingCoordinator = billingCoordinator
            )
            val voiceAgencyRepo = VoiceAgencyRepository(db.featureDao(), db, apiService = apiService)
            val soMatchRepo = SoMatchRepository(
                db, db.featureDao(), db.accountDao(),
                apiService = apiService,
                sessionDataStore = sessionStore,
                mediaUploadRepository = com.example.data.repository.MediaUploadRepository(appContext.contentResolver, apiService)
            )
            return JoyoViewModel(repo, voiceAgencyRepo, soMatchRepo, currentUserId, appContext) as T
        }
    }
}
