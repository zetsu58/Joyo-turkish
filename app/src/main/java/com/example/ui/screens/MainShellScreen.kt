package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.local.StoredSessionState
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.UserProfile
import com.example.ui.state.AccountUiState
import com.example.ui.state.JoyoViewModel
import com.example.ui.state.MatchFlowStage
import com.example.notifications.JoyoNotificationHelper
import com.example.ui.theme.JoyoNavigationBackground
import com.example.ui.theme.JoyoNavigationContent
import com.example.ui.theme.JoyoNavigationIndicator
import com.example.ui.theme.JoyoNavigationMuted
import com.example.ui.theme.JoyoNavigationSelected

private enum class MainTab(val label: String) {
    MATCH("Eşleş"),
    DISCOVER("Keşfet"),
    ROOMS("Odalar"),
    MOMENTS("Momentler"),
    MESSAGES("Mesajlar"),
    PROFILE("Profil")
}

private enum class ShellSubScreen {
    NONE,
    WALLET,
    STORE,
    RICH_CLUB,
    MISSIONS,
    MINI_GAMES,
    MODERATOR,
    BLOCKED_USERS,
    BIOMETRIC,
    AGENCY
}

@Composable
fun MainShellScreen(
    profile: UserProfile,
    sessionState: StoredSessionState,
    uiState: AccountUiState,
    joyoViewModel: JoyoViewModel,
    onEditProfile: () -> Unit,
    onOpenEmailVerification: () -> Unit,
    onRefreshSessionToken: () -> Unit,
    onFreezeAccount: () -> Unit,
    onDeleteAccount: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(MainTab.MATCH) }
    var activeSubScreen by rememberSaveable { mutableStateOf(ShellSubScreen.NONE) }
    var showNotificationsDialog by rememberSaveable { mutableStateOf(false) }

    val joyoState by joyoViewModel.uiState.collectAsStateWithLifecycle()
    val localContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, joyoViewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Refresh immediately on foreground entry, then poll only while the screen is visible.
            joyoViewModel.refreshIncomingDirectCallInvites()
            while (true) {
                kotlinx.coroutines.delay(5_000L)
                joyoViewModel.refreshIncomingDirectCallInvites()
            }
        }
    }
    val firstIncomingDirectCall = joyoState.incomingDirectCallInvites.firstOrNull()
    LaunchedEffect(firstIncomingDirectCall?.id) {
        firstIncomingDirectCall?.let { invite ->
            // The authenticated in-app prompt is now visible; remove the matching OS alert.
            JoyoNotificationHelper.cancelNotification(localContext, invite.id.hashCode())
        }
    }
    val billingActivity = remember(localContext) {
        var currentContext: Context = localContext
        while (currentContext is ContextWrapper && currentContext !is Activity) {
            currentContext = currentContext.baseContext
        }
        currentContext as? Activity
    }
    val settings by joyoViewModel.settings.collectAsStateWithLifecycle()
    val onlineCount by joyoViewModel.onlineCount.collectAsStateWithLifecycle()
    val friends by joyoViewModel.friends.collectAsStateWithLifecycle()
    val notifications by joyoViewModel.notifications.collectAsStateWithLifecycle()
    val blockedUsers by joyoViewModel.blockedUsers.collectAsStateWithLifecycle()
    val wallet by joyoViewModel.wallet.collectAsStateWithLifecycle()
    val transactions by joyoViewModel.transactions.collectAsStateWithLifecycle()
    val allReports by joyoViewModel.allReports.collectAsStateWithLifecycle()
    val moderationAudit by joyoViewModel.moderationAudit.collectAsStateWithLifecycle()
    val userGiftHistory by joyoViewModel.userGiftHistory.collectAsStateWithLifecycle()
    val agencyMembers by remember(profile.agencyId) {
        val aid = profile.agencyId
        if (aid.isNullOrBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
        else joyoViewModel.observeAgencyMembers(aid)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val voiceRooms by joyoViewModel.voiceRooms.collectAsStateWithLifecycle()
    val followedRoomIds by joyoViewModel.followedRoomIds.collectAsStateWithLifecycle()
    val economy by joyoViewModel.economyProgress.collectAsStateWithLifecycle()
    val inventory by joyoViewModel.inventory.collectAsStateWithLifecycle()
    val missions by joyoViewModel.missions.collectAsStateWithLifecycle()
    val momentPosts by joyoViewModel.momentPosts.collectAsStateWithLifecycle()
    val momentComments by joyoViewModel.momentComments.collectAsStateWithLifecycle()
    val publicProfile by joyoViewModel.publicProfile.collectAsStateWithLifecycle()
    val publicProfileLoading by joyoViewModel.publicProfileLoading.collectAsStateWithLifecycle()
    val agencies by joyoViewModel.agencies.collectAsStateWithLifecycle()
    val hostApplications by joyoViewModel.hostApplications.collectAsStateWithLifecycle()
    val diamondPayouts by joyoViewModel.diamondPayouts.collectAsStateWithLifecycle()
    val agencyCommissionReport = joyoState.agencyCommissionReport
    val coinBankReport = joyoState.coinBankMovements
    val biometricStatus by joyoViewModel.biometricStatus.collectAsStateWithLifecycle()

    LaunchedEffect(activeTab) {
        when (activeTab) {
            MainTab.DISCOVER -> { joyoViewModel.refreshDiscovery(); joyoViewModel.refreshDiscoveryMatches() }
            MainTab.ROOMS -> joyoViewModel.refreshRemoteVoiceRooms()
            MainTab.MESSAGES -> joyoViewModel.refreshActorFriendLists()
            else -> Unit
        }
    }

    LaunchedEffect(activeSubScreen) {
        when (activeSubScreen) {
            ShellSubScreen.WALLET -> joyoViewModel.refreshBillingAvailability()
            ShellSubScreen.AGENCY -> profile.agencyId?.takeIf { it.isNotBlank() }?.let { agencyId -> joyoViewModel.refreshAgencyFinancialReports(agencyId) }
            ShellSubScreen.BLOCKED_USERS -> joyoViewModel.refreshBlockedUsers()
            else -> Unit
        }
    }

    val unreadNotificationsCount = remember(notifications) { notifications.count { !it.isRead } }
    val acceptedFriendsCount = remember(friends) {
        friends.count { it.status == FriendshipStatus.ACCEPTED }
    }
    val pendingFriendRequests = remember(friends) {
        friends.count { it.status == FriendshipStatus.PENDING_INCOMING }
    }
    val unreadMessagesCount = remember(friends) { friends.sumOf { it.unreadCount } }

    // 1) Tam ekran eşleşme arama / görüşme / görüşme sonu akışı
    when (joyoState.stage) {
        MatchFlowStage.SEARCHING -> {
            SearchingOverlayScreen(
                elapsedSeconds = joyoState.searchElapsedSeconds,
                vibe = joyoState.activeFilter.vibe,
                showRelaxSuggestion = joyoState.showRelaxSuggestion,
                relaxNotice = joyoState.relaxLevel.noticeTr,
                onRelaxFilters = { joyoViewModel.relaxFiltersNow(profile) },
                onCancel = joyoViewModel::cancelSearch,
                modifier = modifier
            )
            return
        }
        MatchFlowStage.IN_CALL -> {
            val session = joyoState.activeCall
            if (session != null) {
                ActiveCallScreen(
                    currentUser = profile,
                    session = session,
                    joyoState = joyoState,
                    settings = settings,
                    wallet = wallet,
                    onToggleMic = joyoViewModel::toggleMic,
                    onToggleAudioRoute = joyoViewModel::toggleAudioRoute,
                    onCycleConnectionQuality = joyoViewModel::cycleConnectionQualityForTest,
                    onSimulateReconnectDrop = joyoViewModel::simulateConnectionDropAndReconnect,
                    onTriggerSafetyInspection = joyoViewModel::runSafetyAudioInspection,
                    onSendInCallMessage = { text ->
                        joyoViewModel.sendInCallMessage(text, "@${profile.username}")
                    },
                    onSendGift = joyoViewModel::sendGiftInCall,
                    onAddFriend = joyoViewModel::sendFriendRequest,
                    onSubmitReport = joyoViewModel::submitReportAndEndIfActive,
                    onNextMatch = { joyoViewModel.nextMatch(profile) },
                    onEndCall = { joyoViewModel.endCurrentCall("USER_LEFT") },
                    modifier = modifier
                )
                return
            }
        }
        MatchFlowStage.CALL_ENDED -> {
            val endedPeer = joyoState.lastEndedPeer
            if (endedPeer != null) {
                CallEndedScreen(
                    peer = endedPeer,
                    sessionId = joyoState.lastEndedSessionId,
                    endReason = joyoState.lastCallEndReason,
                    bannerMessage = joyoState.bannerMessage,
                    onAddFriend = joyoViewModel::sendFriendRequest,
                    onSubmitReport = joyoViewModel::submitReportAndEndIfActive,
                    onMatchAgain = {
                        joyoViewModel.dismissCallEnded()
                        joyoViewModel.startSearch(profile)
                    },
                    onBackHome = joyoViewModel::dismissCallEnded,
                    modifier = modifier
                )
                return
            }
        }
        MatchFlowStage.IDLE -> Unit
    }

    // 2) Aktif JOYO çoklu sesli oda ekranı
    val activeRoomId = joyoState.activeVoiceRoomId
    val roomContext = LocalContext.current
    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) joyoViewModel.connectLiveKitForActiveRoom()
        else joyoViewModel.notifyMicrophonePermissionDenied()
    }
    LaunchedEffect(activeRoomId) {
        if (activeRoomId != null) {
            val granted = ContextCompat.checkSelfPermission(
                roomContext, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) joyoViewModel.connectLiveKitForActiveRoom()
            else microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    if (activeRoomId != null) {
        val activeRoom = voiceRooms.firstOrNull { it.id == activeRoomId }
        if (activeRoom != null) {
            val seats by joyoViewModel.observeRoomSeats(activeRoomId)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val messages by joyoViewModel.observeRoomMessages(activeRoomId)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val pkState by joyoViewModel.observeRoomPk(activeRoomId)
                .collectAsStateWithLifecycle(
                    initialValue = com.example.domain.model.RoomPkState(roomId = activeRoomId)
                )
            val auditLogs by joyoViewModel.observeRoomAuditLogs(activeRoomId)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val speakerRequests by joyoViewModel.observeSpeakerRequests(activeRoomId)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val participants by joyoViewModel.observeRoomMembers(activeRoomId)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val pkHistory by joyoViewModel.observePkHistory(activeRoomId)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val roomGiftHistory by joyoViewModel.observeRoomGiftHistory(activeRoomId)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val roomGiftLeaderboard by joyoViewModel.observeRoomGiftLeaderboard(activeRoomId)
                .collectAsStateWithLifecycle(initialValue = emptyList())
            val roomModerationActions by joyoViewModel.remoteRoomModerationActions
                .collectAsStateWithLifecycle(initialValue = emptyList())
            ActiveVoiceRoomScreen(
                room = activeRoom,
                currentUser = profile,
                economy = economy,
                seats = seats,
                messages = messages,
                pkState = pkState,
                auditLogs = auditLogs,
                effects = joyoState.roomEffects,
                wallet = wallet,
                audioRoute = joyoState.audioRoute,
                speakerRequests = speakerRequests,
                participants = participants,
                remoteParticipants = joyoState.remoteRoomParticipants,
                moderationActions = roomModerationActions,
                onRemoteModeration = { participantKey, action, durationHours ->
                    joyoViewModel.moderateRemoteRoomParticipant(activeRoomId, participantKey, action, durationHours)
                },
                onRemoteModerator = { participantKey, moderator ->
                    joyoViewModel.setRemoteRoomModerator(activeRoomId, participantKey, moderator)
                },
                onUnbanRemote = { actionId ->
                    joyoViewModel.unbanRemoteRoomParticipant(activeRoomId, actionId)
                },
                onRefreshModerationActions = {
                    joyoViewModel.refreshRemoteRoomModerationActions(activeRoomId)
                },
                pkHistory = pkHistory,
                giftHistory = roomGiftHistory,
                giftLeaderboard = roomGiftLeaderboard,
                bannerMessage = joyoState.bannerMessage,
                bannerIsError = joyoState.bannerIsError,
                onDismissBanner = joyoViewModel::clearBanner,
                onToggleAudioRoute = joyoViewModel::toggleAudioRoute,
                onRequestToSpeak = { joyoViewModel.requestToSpeak(activeRoomId) },
                onReviewSpeakerRequest = { reqId, approve ->
                    joyoViewModel.reviewSpeakerRequest(activeRoomId, reqId, approve)
                },
                onSetMemberRole = { targetId, targetName, role ->
                    joyoViewModel.setRoomMemberRole(activeRoomId, targetId, targetName, role)
                },
                onDemoteSeat = { seatIdx ->
                    joyoViewModel.demoteSeatToListener(activeRoomId, seatIdx)
                },
                onKickOrBanMember = { targetId, targetName, kick, ban ->
                    joyoViewModel.kickOrBanRoomMember(activeRoomId, targetId, targetName, kick, ban)
                },
                onToggleRoomLock = { joyoViewModel.toggleRoomLock(activeRoomId) },
                onUpdateRoomRules = { rules -> joyoViewModel.updateRoomRules(activeRoomId, rules) },
                onRequestLiveKitSync = { role ->
                    joyoViewModel.requestLiveKitAuthoritySync(activeRoomId, role)
                },
                onCloseRoom = { joyoViewModel.closeVoiceRoom(activeRoomId) },
                onReportUser = { targetId, reason, note ->
                    joyoViewModel.submitReportAndEndIfActive(targetId, reason, note, activeRoomId)
                },
                onSendEmojiReaction = { emoji ->
                    joyoViewModel.sendRoomEmojiReaction(activeRoomId, profile.username, emoji)
                },
                onTakeOrLeaveSeat = { seatIdx ->
                    joyoViewModel.takeOrLeaveRoomSeat(activeRoomId, seatIdx)
                },
                onToggleSeatMute = { seatIdx ->
                    joyoViewModel.toggleRoomSeatMute(activeRoomId, seatIdx)
                },
                onToggleSeatLock = { seatIdx ->
                    joyoViewModel.toggleRoomSeatLock(activeRoomId, seatIdx)
                },
                onSendMessage = { body ->
                    joyoViewModel.sendRoomMessage(activeRoomId, profile.username, body)
                },
                onSendGiftToSpeaker = { recipientId, recipientName, gift ->
                    joyoViewModel.sendGiftInVoiceRoom(
                        roomId = activeRoomId,
                        senderUsername = profile.username,
                        recipientId = recipientId,
                        recipientUsername = recipientName,
                        gift = gift
                    )
                },
                onChangeSeatMode = { mode ->
                    joyoViewModel.changeRoomSeatMode(activeRoomId, mode)
                },
                onStartPk = { mode, duration ->
                    joyoViewModel.startRoomPk(activeRoomId, mode, duration)
                },
                onStopPk = {
                    joyoViewModel.stopRoomPk(activeRoomId)
                },
                onToggleMusicTrack = joyoViewModel::toggleMusicTrack,
                onUpdateEffects = joyoViewModel::updateRoomEffects,
                onClearChat = { joyoViewModel.clearRoomChat(activeRoomId) },
                onInviteMembersDaily = { joyoViewModel.inviteRoomMembersDaily(activeRoomId) },
                onPlayMiniGame = joyoViewModel::playMiniGame,
                onMinimizeRoom = joyoViewModel::minimizeVoiceRoom,
                onLeaveRoom = joyoViewModel::leaveVoiceRoom,
                liveAudioConnected = joyoState.liveAudioConnected,
                liveAudioMicEnabled = joyoState.liveAudioMicEnabled,
                modifier = modifier
            )
            return
        }
    }

    // 3) Encrypted actor-reference chat; no peer UUID is passed to this screen.
    val actorChatRef = joyoState.activeActorChatRef
    if (actorChatRef != null) {
        ActorReferenceChatScreen(
            profile = joyoState.actorChatProfile,
            messages = joyoState.actorChatMessages,
            isLoading = joyoState.actorChatLoading,
            error = joyoState.actorChatError,
            onRefresh = joyoViewModel::refreshActorChat,
            onSendMessage = joyoViewModel::sendActorChatMessage,
            onBack = joyoViewModel::closeChat,
            modifier = modifier
        )
        return
    }

    // 4) Legacy friend conversation retained for existing friend-list flows.
    val chatPeer = joyoState.activeChatPeer
    if (chatPeer != null) {
        val conversation by joyoViewModel.observeConversation(chatPeer.id)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        DirectChatScreen(
            currentUserId = profile.id,
            peer = chatPeer,
            messages = conversation,
            onSendMessage = { body -> joyoViewModel.sendDirectMessage(chatPeer.id, body) },
            onCallFriend = { joyoViewModel.startDirectAudioCallWithFriend(chatPeer) },
            onBack = joyoViewModel::closeChat,
            modifier = modifier
        )
        return
    }

    // 4) Alt modül ekranları (Market/Çantam, Parıltı & İhtişam, Görevler, Mini Oyunlar, Biyometri, Ajans, Cüzdan, Moderatör)
    if (activeSubScreen != ShellSubScreen.NONE) {
        BackHandler { activeSubScreen = ShellSubScreen.NONE }
    }
    when (activeSubScreen) {
        ShellSubScreen.STORE -> {
            StoreAndBagScreen(
                wallet = wallet,
                economy = economy,
                inventory = inventory,
                bannerMessage = joyoState.bannerMessage,
                bannerIsError = joyoState.bannerIsError,
                onPurchaseItem = joyoViewModel::purchaseStoreItem,
                onEquipItem = joyoViewModel::equipInventoryItem,
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier
            )
            return
        }
        ShellSubScreen.RICH_CLUB -> {
            RichClubAndLevelsScreen(
                economy = economy,
                bannerMessage = joyoState.bannerMessage,
                bannerIsError = joyoState.bannerIsError,
                onToggleInvisibleEntry = joyoViewModel::toggleInvisibleRoomEntry,
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier,
                isVip = wallet.isVip,
                vipExpiresAtMillis = wallet.vipExpiresAtMillis
            )
            return
        }
        ShellSubScreen.MISSIONS -> {
            MissionCenterScreen(
                missions = missions,
                bannerMessage = joyoState.bannerMessage,
                bannerIsError = joyoState.bannerIsError,
                onClaimMission = joyoViewModel::claimMission,
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier
            )
            return
        }
        ShellSubScreen.MINI_GAMES -> {
            MiniGamesHubScreen(
                economy = economy,
                lastResult = joyoState.lastMiniGameResult,
                onPlayGame = joyoViewModel::playMiniGame,
                onOpenPointStore = { activeSubScreen = ShellSubScreen.STORE },
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier
            )
            return
        }
        ShellSubScreen.BIOMETRIC -> {
            BiometricVerificationScreen(
                status = biometricStatus,
                isRecordingVoiceprint = joyoState.isRecordingVoiceprint,
                lastVoiceRmsPeak = joyoState.lastVoiceRmsPeak,
                bannerMessage = joyoState.bannerMessage,
                bannerIsError = joyoState.bannerIsError,
                onDeviceBiometricPassed = joyoViewModel::markDeviceBiometricPassed,
                onCaptureVoiceprint = joyoViewModel::captureAndSaveVoiceprint,
                onSaveLivenessSelfie = joyoViewModel::saveLivenessSelfie,
                onOpenAgencyHub = { activeSubScreen = ShellSubScreen.AGENCY },
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier
            )
            return
        }
        ShellSubScreen.AGENCY -> {
            AgencyHubScreen(
                currentUser = profile,
                wallet = wallet,
                agencies = agencies,
                applications = hostApplications,
                payouts = diamondPayouts,
                bannerMessage = joyoState.bannerMessage,
                bannerIsError = joyoState.bannerIsError,
                onOpenBiometricCenter = { activeSubScreen = ShellSubScreen.BIOMETRIC },
                onApplyToAgency = joyoViewModel::applyToAgency,
                onCreateAgency = joyoViewModel::createAgency,
                onReviewApplication = joyoViewModel::reviewHostApplication,
                onRequestPayout = joyoViewModel::requestDiamondPayout,
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier,
                agencyTiers = joyoState.agencyTiers,
                weeklyHostBonus = joyoState.weeklyHostBonus,
                agencyMembers = agencyMembers,
                onClaimWeeklyBonus = joyoViewModel::claimWeeklyHostBonus,
                onRefreshPolicy = joyoViewModel::refreshAgencyAndBonusPolicy,
                commissionReport = agencyCommissionReport,
                coinBankReport = coinBankReport,
                reportLoading = joyoState.isAgencyReportLoading,
                reportError = joyoState.agencyReportError,
                onRefreshFinancialReports = { profile.agencyId?.let { agencyId -> joyoViewModel.refreshAgencyFinancialReports(agencyId) } },
                publisherQuota = joyoState.publisherQuota,
                publisherQuotaHistory = joyoState.publisherQuotaHistory,
                publisherQuotaLoading = joyoState.publisherQuotaLoading,
                publisherQuotaError = joyoState.publisherQuotaError,
                publisherQuotaClaimingPlanId = joyoState.publisherQuotaClaimingPlanId,
                onRefreshPublisherQuota = joyoViewModel::refreshPublisherQuota,
                onClaimPublisherQuota = joyoViewModel::claimPublisherQuota,
                agencyIncentiveSnapshot = joyoState.agencyIncentiveSnapshot,
                agencyIncentiveLoading = joyoState.agencyIncentiveLoading,
                agencyIncentiveError = joyoState.agencyIncentiveError,
                onRefreshAgencyIncentives = { profile.agencyId?.let { agencyId -> joyoViewModel.refreshAgencyMonthlyIncentives(agencyId) } }
            )
            return
        }
        ShellSubScreen.WALLET -> {
            WalletAndVipScreen(
                wallet = wallet,
                transactions = transactions,
                onPurchasePackage = { pack -> joyoViewModel.purchaseCoinPackage(pack, billingActivity) },
                onUpgradeVip = joyoViewModel::upgradeToVip,
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier,
                giftHistory = userGiftHistory,
                billingAvailability = joyoState.billingAvailability,
                storePriceDisplays = joyoState.billingPriceDisplays,
                bannerMessage = joyoState.bannerMessage,
                bannerIsError = joyoState.bannerIsError,
                onDismissBanner = joyoViewModel::clearBanner,
                onRequestPlayProduct = { product -> joyoViewModel.requestPlayProductPurchase(product, billingActivity) }
            )
            return
        }
        ShellSubScreen.MODERATOR -> {
            ModeratorPanelScreen(
                stats = joyoState.moderationStats,
                reports = allReports,
                searchedUsers = joyoState.searchedUsers,
                auditEntries = moderationAudit,
                onRefresh = joyoViewModel::refreshModerationData,
                onApplyAction = joyoViewModel::applyModerationAction,
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier
            )
            return
        }
        ShellSubScreen.BLOCKED_USERS -> {
            BlockedUsersScreen(
                blockedUsers = blockedUsers,
                onUnblock = joyoViewModel::unblockUser,
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier
            )
            return
        }
        ShellSubScreen.NONE -> Unit
    }

    // 5) Ana 5 sekmeli kabuk (Eşleş / Odalar / Momentler / Mesajlar / Profil) + Floating Mini-Player
    val minimizedRoom = voiceRooms.firstOrNull { it.id == joyoState.minimizedVoiceRoomId }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val tabContent: @Composable () -> Unit = {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (activeTab) {
                    MainTab.MATCH -> HomeMatchTab(
                        profile = profile,
                        joyoState = joyoState,
                        economy = economy,
                        onlineCount = onlineCount,
                        liveRoomsCount = voiceRooms.size,
                        unreadNotificationsCount = unreadNotificationsCount,
                        wallet = wallet,
                        onSelectEntryMode = joyoViewModel::setMatchEntryMode,
                        onSelectVibe = joyoViewModel::setVoiceVibe,
                        onUpdateFilter = joyoViewModel::updateFilter,
                        onStartMatch = { joyoViewModel.startSearch(profile) },
                        onOpenVoiceRooms = { activeTab = MainTab.ROOMS },
                        onOpenBiometricCenter = { activeSubScreen = ShellSubScreen.BIOMETRIC },
                        onOpenAgencyHub = { activeSubScreen = ShellSubScreen.AGENCY },
                        onOpenWallet = { activeSubScreen = ShellSubScreen.WALLET },
                        onOpenNotifications = { showNotificationsDialog = true }
                    )
                    MainTab.DISCOVER -> DiscoveryTab(
                        users = joyoState.discoveryUsers,
                        matches = joyoState.discoveryMatches,
                        isLoading = joyoState.discoveryLoading,
                        error = joyoState.discoveryError,
                        matchedActorRef = joyoState.discoveryMatchedActorRef,
                        matchedName = joyoState.discoveryMatchedName,
                        onRefresh = joyoViewModel::refreshDiscovery,
                        onLike = { actorRef -> joyoViewModel.swipeDiscovery(actorRef, true) },
                        onPass = { actorRef -> joyoViewModel.swipeDiscovery(actorRef, false) },
                        onBlock = joyoViewModel::blockActorByReference,
                        onReport = { actorRef, reason -> joyoViewModel.reportActorByReference(actorRef, reason, "") },
                        onDismissMatch = joyoViewModel::dismissDiscoveryMatch,
                        onOpenChat = joyoViewModel::openDiscoveryMatchChat
                    )
                    MainTab.ROOMS -> VoiceRoomsLobbyTab(
                        currentUserId = profile.id,
                        rooms = voiceRooms,
                        followedRoomIds = followedRoomIds,
                        onEnterRoom = { roomId, pin -> joyoViewModel.enterVoiceRoom(roomId, pin) },
                        onToggleFollowRoom = joyoViewModel::toggleFollowRoom,
                        onCreateRoom = { title, topic, cat, mode, pin ->
                            joyoViewModel.createVoiceRoom(title, topic, cat, mode, pin)
                        }
                    )
                    MainTab.MOMENTS -> MomentsTab(
                        currentUser = profile,
                        posts = momentPosts,
                        friends = friends,
                        selectedFilter = joyoState.momentFilter,
                        onSelectFilter = joyoViewModel::setMomentFilter,
                        onPublishMoment = joyoViewModel::publishMoment,
                        onToggleLike = joyoViewModel::toggleLikeMoment,
                        onAddComment = joyoViewModel::addMomentComment,
                        comments = momentComments,
                        onLoadComments = joyoViewModel::loadMomentComments,
                        onDeleteMoment = joyoViewModel::deleteMomentPost,
                        onReportMoment = joyoViewModel::reportMomentPost,
                        onRefreshMoments = joyoViewModel::refreshMoments,
                        onOpenChatWithReference = joyoViewModel::openChatByReference,
                        onAddFriendByReference = joyoViewModel::sendFriendRequestByReference,
                        onBlockActorByReference = joyoViewModel::blockActorByReference,
                        onReportActorByReference = joyoViewModel::reportActorByReference,
                        publicProfile = publicProfile,
                        publicProfileLoading = publicProfileLoading,
                        onOpenPublicProfile = joyoViewModel::openPublicProfileReference,
                        onDismissPublicProfile = joyoViewModel::dismissPublicProfile,
                        onEnterRoom = { roomId -> joyoViewModel.enterVoiceRoom(roomId) }
                    )
                    MainTab.MESSAGES -> MessagesTab(
                        friends = friends,
                        liveRooms = voiceRooms,
                        notificationsCount = unreadNotificationsCount,
                        onEnterRoom = { roomId -> joyoViewModel.enterVoiceRoom(roomId) },
                        onOpenNotifications = { showNotificationsDialog = true },
                        onRespondRequest = joyoViewModel::respondToFriendRequest,
                        onCallFriend = joyoViewModel::startDirectAudioCallWithFriend,
                        onOpenConversation = joyoViewModel::openChatWith
                    )
                    MainTab.PROFILE -> ProfileAndSettingsTab(
                        profile = profile,
                        sessionState = sessionState,
                        uiState = uiState,
                        settings = settings,
                        wallet = wallet,
                        economy = economy,
                        blockedCount = blockedUsers.size,
                        onEditProfile = onEditProfile,
                        onOpenEmailVerification = onOpenEmailVerification,
                        onUpdateSettings = joyoViewModel::updateSettings,
                        onToggleHiddenIdentity = joyoViewModel::toggleInvisibleRoomEntry,
                        onOpenBiometricCenter = { activeSubScreen = ShellSubScreen.BIOMETRIC },
                        onOpenAgencyHub = { activeSubScreen = ShellSubScreen.AGENCY },
                        onOpenVoiceRooms = { activeTab = MainTab.ROOMS },
                        onOpenWallet = { activeSubScreen = ShellSubScreen.WALLET },
                        onOpenStore = { activeSubScreen = ShellSubScreen.STORE },
                        onOpenRichClub = { activeSubScreen = ShellSubScreen.RICH_CLUB },
                        onOpenMissions = { activeSubScreen = ShellSubScreen.MISSIONS },
                        onOpenMiniGames = { activeSubScreen = ShellSubScreen.MINI_GAMES },
                        onOpenBlockedUsers = { activeSubScreen = ShellSubScreen.BLOCKED_USERS },
                        onOpenModeratorPanel = { activeSubScreen = ShellSubScreen.MODERATOR },
                        onOpenNotifications = { showNotificationsDialog = true },
                        onRefreshSessionToken = onRefreshSessionToken,
                        onFreezeAccount = onFreezeAccount,
                        onDeleteAccount = onDeleteAccount,
                        onLogout = onLogout,
                        friendsCount = acceptedFriendsCount,
                        pendingRequestsCount = pendingFriendRequests,
                        onClearCache = joyoViewModel::clearAppCache,
                        giftHistory = userGiftHistory,
                        isAgencyLeader = agencies.any { it.ownerId == profile.id }
                    )
                }

                // Floating Mini-Player (Küçültülmüş Sesli Oda Çubuğu)
                if (minimizedRoom != null) {
                    Surface(
                        onClick = joyoViewModel::restoreMinimizedVoiceRoom,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("floating_room_mini_player")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(minimizedRoom.title, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Canlı oda devam ediyor • Dokunarak dön",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row {
                                IconButton(onClick = joyoViewModel::restoreMinimizedVoiceRoom) {
                                    Icon(Icons.Outlined.OpenInFull, contentDescription = "Odayı büyüt")
                                }
                                IconButton(onClick = joyoViewModel::leaveVoiceRoom) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Odadan çık")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = JoyoNavigationBackground,
                    contentColor = JoyoNavigationContent,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    MainTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = {
                                TabIconWithBadge(
                                    tab = tab,
                                    liveRoomsCount = voiceRooms.size,
                                    pendingFriendRequests = pendingFriendRequests,
                                    unreadMessagesCount = unreadMessagesCount
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = JoyoNavigationSelected,
                                selectedTextColor = JoyoNavigationSelected,
                                indicatorColor = JoyoNavigationIndicator,
                                unselectedIconColor = JoyoNavigationMuted,
                                unselectedTextColor = JoyoNavigationMuted
                            ),
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    tabContent()
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    NavigationBar(
                        containerColor = JoyoNavigationBackground,
                        contentColor = JoyoNavigationContent
                    ) {
                        MainTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        liveRoomsCount = voiceRooms.size,
                                        pendingFriendRequests = pendingFriendRequests,
                                        unreadMessagesCount = unreadMessagesCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = JoyoNavigationSelected,
                                    selectedTextColor = JoyoNavigationSelected,
                                    indicatorColor = JoyoNavigationIndicator,
                                    unselectedIconColor = JoyoNavigationMuted,
                                    unselectedTextColor = JoyoNavigationMuted
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    tabContent()
                }
            }
        }
    }

    if (firstIncomingDirectCall != null && joyoState.activeDirectCallInviteId == null) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Gelen sesli arama") },
            text = { Text("${firstIncomingDirectCall.displayName?.takeIf { it.isNotBlank() } ?: "JOYO üyesi"} seni sesli görüşmeye davet ediyor.") },
            confirmButton = {
                Button(onClick = {
                    joyoViewModel.acceptIncomingDirectCall(
                        firstIncomingDirectCall.id,
                        firstIncomingDirectCall.displayName?.takeIf { it.isNotBlank() } ?: "JOYO üyesi"
                    )
                }) { Text("Kabul et") }
            },
            dismissButton = {
                TextButton(onClick = { joyoViewModel.declineIncomingDirectCall(firstIncomingDirectCall.id) }) { Text("Reddet") }
            }
        )
    }

    if (joyoState.activeDirectCallInviteId != null) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text(if (joyoState.directCallConnected) "JOYO sesli görüşme" else "Sesli arama") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(joyoState.directCallPeerLabel ?: "Arkadaş")
                    Text(
                        when {
                            joyoState.directCallConnected -> "Bağlantı kuruldu"
                            joyoState.directCallConnecting -> "Bağlantı kuruluyor…"
                            else -> "Karşı tarafın yanıtı bekleniyor…"
                        }
                    )
                    joyoState.directCallError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (joyoState.directCallConnected) {
                        Text(if (joyoState.isMicMuted) "Mikrofon kapalı" else "Mikrofon açık")
                    }
                }
            },
            confirmButton = {
                if (joyoState.directCallConnected) {
                    Button(onClick = { joyoViewModel.setDirectCallMicrophoneEnabled(joyoState.isMicMuted) }) {
                        Text(if (joyoState.isMicMuted) "Mikrofonu aç" else "Mikrofonu kapat")
                    }
                } else {
                    TextButton(onClick = joyoViewModel::cancelPendingDirectCall) { Text("İptal et") }
                }
            },
            dismissButton = {
                if (joyoState.directCallConnected) {
                    TextButton(onClick = joyoViewModel::toggleAudioRoute) { Text("Ses çıkışını değiştir") }
                    TextButton(onClick = joyoViewModel::endActiveDirectCall) { Text("Görüşmeyi bitir") }
                }
            }
        )
    }

    if (showNotificationsDialog) {
        NotificationsDialog(
            notifications = notifications,
            onMarkAllRead = joyoViewModel::markAllNotificationsRead,
            onDismiss = { showNotificationsDialog = false }
        )
    }
}

@Composable
private fun TabIconWithBadge(
    tab: MainTab,
    liveRoomsCount: Int,
    pendingFriendRequests: Int,
    unreadMessagesCount: Int
) {
    val icon = when (tab) {
        MainTab.MATCH -> Icons.Outlined.GraphicEq
        MainTab.DISCOVER -> Icons.Outlined.FavoriteBorder
        MainTab.ROOMS -> Icons.Outlined.MeetingRoom
        MainTab.MOMENTS -> Icons.Outlined.DynamicFeed
        MainTab.MESSAGES -> Icons.Outlined.ChatBubbleOutline
        MainTab.PROFILE -> Icons.Outlined.Person
    }
    val badgeCount = when (tab) {
        MainTab.ROOMS -> liveRoomsCount
        MainTab.MESSAGES -> unreadMessagesCount + pendingFriendRequests
        else -> 0
    }
    BadgedBox(
        badge = {
            if (badgeCount > 0) {
                Badge { Text(badgeCount.toString()) }
            }
        }
    ) {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
