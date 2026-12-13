package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.StoredSessionState
import com.example.domain.model.FriendshipStatus
import com.example.domain.model.UserProfile
import com.example.ui.state.AccountUiState
import com.example.ui.state.JoyoViewModel
import com.example.ui.state.MatchFlowStage

private enum class MainTab(val label: String) {
    MATCH("Eşleş"),
    FRIENDS("Arkadaşlar"),
    MESSAGES("Mesajlar"),
    PROFILE("Profil")
}

private enum class ShellSubScreen {
    NONE,
    WALLET,
    MODERATOR,
    BLOCKED_USERS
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
    val settings by joyoViewModel.settings.collectAsStateWithLifecycle()
    val onlineCount by joyoViewModel.onlineCount.collectAsStateWithLifecycle()
    val friends by joyoViewModel.friends.collectAsStateWithLifecycle()
    val notifications by joyoViewModel.notifications.collectAsStateWithLifecycle()
    val blockedUsers by joyoViewModel.blockedUsers.collectAsStateWithLifecycle()
    val wallet by joyoViewModel.wallet.collectAsStateWithLifecycle()
    val transactions by joyoViewModel.transactions.collectAsStateWithLifecycle()
    val allReports by joyoViewModel.allReports.collectAsStateWithLifecycle()
    val moderationAudit by joyoViewModel.moderationAudit.collectAsStateWithLifecycle()

    val unreadNotificationsCount = remember(notifications) { notifications.count { !it.isRead } }
    val pendingFriendRequests = remember(friends) {
        friends.count { it.status == FriendshipStatus.PENDING_INCOMING }
    }
    val unreadMessagesCount = remember(friends) { friends.sumOf { it.unreadCount } }

    // Tam ekran arama, görüşme ve görüşme sonu akışı
    when (joyoState.stage) {
        MatchFlowStage.SEARCHING -> {
            SearchingOverlayScreen(
                elapsedSeconds = joyoState.searchElapsedSeconds,
                mode = joyoState.activeFilter.mode,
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
                    onToggleCamera = joyoViewModel::toggleCamera,
                    onSwitchCamera = joyoViewModel::switchCameraFacing,
                    onToggleAudioRoute = joyoViewModel::toggleAudioRoute,
                    onCycleConnectionQuality = joyoViewModel::cycleConnectionQualityForTest,
                    onSimulateReconnectDrop = { joyoViewModel.simulateConnectionDropAndReconnect(profile) },
                    onTriggerSafetyInspection = joyoViewModel::runSafetyFrameInspection,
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

    // Tam ekran birebir sohbet ekranı
    val chatPeer = joyoState.activeChatPeer
    if (chatPeer != null) {
        val conversation by joyoViewModel.observeConversation(chatPeer.id)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        DirectChatScreen(
            currentUserId = profile.id,
            peer = chatPeer,
            messages = conversation,
            onSendMessage = { body -> joyoViewModel.sendDirectMessage(chatPeer.id, body) },
            onCallFriend = { mode -> joyoViewModel.startDirectCallWithFriend(chatPeer, mode) },
            onBack = joyoViewModel::closeChat,
            modifier = modifier
        )
        return
    }

    // Tam ekran alt modüller (Cüzdan/VIP, Moderatör Paneli, Engellenenler)
    when (activeSubScreen) {
        ShellSubScreen.WALLET -> {
            WalletAndVipScreen(
                wallet = wallet,
                transactions = transactions,
                onPurchasePackage = joyoViewModel::purchaseCoinPackage,
                onUpgradeVip = joyoViewModel::upgradeToVip,
                onBack = { activeSubScreen = ShellSubScreen.NONE },
                modifier = modifier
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

    // Ana 4 sekmeli kabuk (uyarlanabilir NavigationBar / NavigationRail)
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
                        onlineCount = onlineCount,
                        unreadNotificationsCount = unreadNotificationsCount,
                        wallet = wallet,
                        onSelectMode = joyoViewModel::setCallMode,
                        onUpdateFilter = joyoViewModel::updateFilter,
                        onStartMatch = { joyoViewModel.startSearch(profile) },
                        onOpenWallet = { activeSubScreen = ShellSubScreen.WALLET },
                        onOpenNotifications = { showNotificationsDialog = true }
                    )
                    MainTab.FRIENDS -> FriendsTab(
                        friends = friends,
                        onRespondRequest = joyoViewModel::respondToFriendRequest,
                        onStartChat = joyoViewModel::openChatWith,
                        onCallFriend = joyoViewModel::startDirectCallWithFriend
                    )
                    MainTab.MESSAGES -> MessagesTab(
                        friends = friends,
                        onOpenConversation = joyoViewModel::openChatWith
                    )
                    MainTab.PROFILE -> ProfileAndSettingsTab(
                        profile = profile,
                        sessionState = sessionState,
                        uiState = uiState,
                        settings = settings,
                        wallet = wallet,
                        blockedCount = blockedUsers.size,
                        onEditProfile = onEditProfile,
                        onOpenEmailVerification = onOpenEmailVerification,
                        onUpdateSettings = joyoViewModel::updateSettings,
                        onOpenWallet = { activeSubScreen = ShellSubScreen.WALLET },
                        onOpenBlockedUsers = { activeSubScreen = ShellSubScreen.BLOCKED_USERS },
                        onOpenModeratorPanel = { activeSubScreen = ShellSubScreen.MODERATOR },
                        onOpenNotifications = { showNotificationsDialog = true },
                        onRefreshSessionToken = onRefreshSessionToken,
                        onFreezeAccount = onFreezeAccount,
                        onDeleteAccount = onDeleteAccount,
                        onLogout = onLogout
                    )
                }
            }
        }

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    MainTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { TabIconWithBadge(tab, pendingFriendRequests, unreadMessagesCount) },
                            label = { Text(tab.label) },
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
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { TabIconWithBadge(tab, pendingFriendRequests, unreadMessagesCount) },
                                label = { Text(tab.label) },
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
    pendingFriendRequests: Int,
    unreadMessagesCount: Int
) {
    val icon = when (tab) {
        MainTab.MATCH -> Icons.Outlined.Forum
        MainTab.FRIENDS -> Icons.Outlined.Group
        MainTab.MESSAGES -> Icons.Outlined.ChatBubbleOutline
        MainTab.PROFILE -> Icons.Outlined.Person
    }
    val badgeCount = when (tab) {
        MainTab.FRIENDS -> pendingFriendRequests
        MainTab.MESSAGES -> unreadMessagesCount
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
