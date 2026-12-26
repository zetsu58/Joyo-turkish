package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddBusiness
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.data.remote.AgencyCommissionListDto
import com.example.data.remote.CoinBankMovementsResponseDto
import com.example.domain.model.AgencySummary
import com.example.domain.model.AgencyTierConfig
import com.example.domain.model.CoinCatalog
import com.example.domain.model.DiamondPayoutRequest
import com.example.domain.model.HostApplicationItem
import com.example.domain.model.HostSpecialty
import com.example.domain.model.HostStatus
import com.example.domain.model.UserProfile
import com.example.domain.model.WalletSummary
import com.example.domain.model.WeeklyHostBonusState
import com.example.security.BiometricAuthHelper
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.components.KarsimaTextField
import com.example.ui.theme.KarsimaSuccess
import com.example.ui.theme.KarsimaSuccessContainer

private enum class AgencyTab(val label: String) {
    DIRECTORY("Ajansa Katıl"),
    CREATE("Ajans Kur"),
    DASHBOARD("Yayıncı & Kazanç"),
    WEEKLY_BONUS("Haftalık Bonus"),
    FINANCIAL_REPORTS("Komisyon & Kasa"),
    AGENCY_INCENTIVES("Ajans Teşvikleri"),
    PUBLISHER_QUOTA("Yayıncı Kotası")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgencyHubScreen(
    currentUser: UserProfile,
    wallet: WalletSummary,
    agencies: List<AgencySummary>,
    applications: List<HostApplicationItem>,
    payouts: List<DiamondPayoutRequest>,
    bannerMessage: String?,
    bannerIsError: Boolean,
    onOpenBiometricCenter: () -> Unit,
    onApplyToAgency: (String, HostSpecialty, String) -> Unit,
    onCreateAgency: (String, String, String, String, Int) -> Unit,
    onReviewApplication: (String, Boolean, String) -> Unit,
    onRequestPayout: (String, Long, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    agencyTiers: List<AgencyTierConfig> = emptyList(),
    weeklyHostBonus: WeeklyHostBonusState = WeeklyHostBonusState(),
    agencyMembers: List<UserProfile> = emptyList(),
    onClaimWeeklyBonus: () -> Unit = {},
    onRefreshPolicy: () -> Unit = {},
    commissionReport: AgencyCommissionListDto? = null,
    coinBankReport: CoinBankMovementsResponseDto? = null,
    reportLoading: Boolean = false,
    reportError: String? = null,
    onRefreshFinancialReports: () -> Unit = {},
    publisherQuota: com.example.data.remote.PublisherQuotaSnapshotDto? = null,
    publisherQuotaHistory: com.example.data.remote.PublisherQuotaHistoryResponseDto? = null,
    publisherQuotaLoading: Boolean = false,
    publisherQuotaError: String? = null,
    publisherQuotaClaimingPlanId: String? = null,
    onRefreshPublisherQuota: () -> Unit = {},
    onClaimPublisherQuota: (String) -> Unit = {},
    agencyIncentiveSnapshot: com.example.data.remote.AgencyIncentiveSnapshotDto? = null,
    agencyIncentiveLoading: Boolean = false,
    agencyIncentiveError: String? = null,
    onRefreshAgencyIncentives: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    var selectedTab by rememberSaveable { mutableStateOf(AgencyTab.DIRECTORY) }
    val context = LocalContext.current
    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            AgencyTab.PUBLISHER_QUOTA -> onRefreshPublisherQuota()
            AgencyTab.AGENCY_INCENTIVES -> onRefreshAgencyIncentives()
            else -> Unit
        }
    }

    // Başvuru form durumları
    var inviteCodeOrId by rememberSaveable { mutableStateOf("") }
    var selectedSpecialty by rememberSaveable { mutableStateOf(HostSpecialty.SOHBET_HOSTU) }
    var pitch by rememberSaveable { mutableStateOf("") }

    // Ajans kurulum form durumları
    var newAgencyName by rememberSaveable { mutableStateOf("") }
    var newInviteCode by rememberSaveable { mutableStateOf("") }
    var newAgencyCity by rememberSaveable { mutableStateOf(currentUser.city) }
    var newAgencyDesc by rememberSaveable { mutableStateOf("") }
    var commissionSlider by remember { mutableIntStateOf(15) }

    // Ödeme çekim durumları
    var payoutIban by rememberSaveable { mutableStateOf("") }
    var payoutAmountText by rememberSaveable { mutableStateOf("100") }
    var localError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Ajanslar ve Yayıncı Merkezi") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("agency_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 680.dp)
        ) {
            TabRow(selectedTabIndex = selectedTab.ordinal) {
                AgencyTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = { Text(tab.label) },
                        modifier = Modifier.testTag("agency_tab_${tab.name.lowercase()}")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (localError != null) {
                    item { KarsimaMessageBanner(message = localError!!, isError = true) }
                } else if (bannerMessage != null) {
                    item { KarsimaMessageBanner(message = bannerMessage, isError = bannerIsError) }
                }

                if (!currentUser.biometricVerified) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Biyometrik doğrulama zorunlu",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Ajanslara kayıt olmak, yayıncı rozeti almak ve Elmas çekim talebi oluşturmak için 3 adımlı biyometrik doğrulamayı tamamlamalısın.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                KarsimaPrimaryButton(
                                    text = "Biyometrik doğrulamayı tamamla",
                                    leadingIcon = Icons.Outlined.Fingerprint,
                                    onClick = onOpenBiometricCenter,
                                    testTag = "agency_open_biometric_button"
                                )
                            }
                        }
                    }
                }

                when (selectedTab) {
                    AgencyTab.DIRECTORY -> {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Ajansa Başvur (Yayıncı Ol)", style = MaterialTheme.typography.titleMedium)
                                    KarsimaTextField(
                                        value = inviteCodeOrId,
                                        onValueChange = { inviteCodeOrId = it.uppercase() },
                                        label = "Ajans davet kodu",
                                        placeholder = "Örn: YILDIZ10 veya aşağıdan seç",
                                        testTag = "agency_invite_code_input"
                                    )
                                    Text("Uzmanlık alanı", style = MaterialTheme.typography.labelLarge)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        HostSpecialty.entries.forEach { sp ->
                                            FilterChip(
                                                selected = selectedSpecialty == sp,
                                                onClick = { selectedSpecialty = sp },
                                                label = { Text(sp.labelTr) }
                                            )
                                        }
                                    }
                                    KarsimaTextField(
                                        value = pitch,
                                        onValueChange = { if (it.length <= 250) pitch = it },
                                        label = "Kendini ve yayın tarzını anlat",
                                        placeholder = "Örn: Her akşam akustik müzik ve samimi sohbet odası açıyorum.",
                                        singleLine = false,
                                        minLines = 2,
                                        maxLines = 4,
                                        testTag = "agency_pitch_input"
                                    )
                                    KarsimaPrimaryButton(
                                        text = "Ajansa başvuruyu gönder",
                                        leadingIcon = Icons.Outlined.BusinessCenter,
                                        enabled = currentUser.biometricVerified,
                                        onClick = {
                                            localError = null
                                            onApplyToAgency(inviteCodeOrId, selectedSpecialty, pitch)
                                        },
                                        testTag = "agency_apply_submit_button"
                                    )
                                }
                            }
                        }

                        item {
                            Text("Onaylı Joyo Sesli Ajansları", style = MaterialTheme.typography.titleMedium)
                        }
                        items(agencies, key = { it.id }) { agency ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(agency.name, style = MaterialTheme.typography.titleSmall)
                                            if (agency.isVerifiedAgency) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Verified,
                                                    contentDescription = "Resmi ajans",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Kod: ${agency.inviteCode}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = agency.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${agency.city} • %${agency.commissionPercent} ajans payı • ${agency.totalDiamondsEarned} Elmas",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = { inviteCodeOrId = agency.inviteCode },
                                            modifier = Modifier.testTag("select_agency_${agency.inviteCode}")
                                        ) {
                                            Text("Kodu seç")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AgencyTab.CREATE -> {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Kendi Sesli Ajansını Kur", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Ajans sahibi olarak kendi yayıncı ekibini topla, başvuruları onayla ve oda hediyelerinden ajans payı takip et.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    KarsimaTextField(
                                        value = newAgencyName,
                                        onValueChange = { newAgencyName = it },
                                        label = "Ajans adı",
                                        placeholder = "Örn: Boğaz Ses Ajans",
                                        testTag = "create_agency_name_input"
                                    )
                                    KarsimaTextField(
                                        value = newInviteCode,
                                        onValueChange = { newInviteCode = it.uppercase() },
                                        label = "Özel davet kodu (4-12 karakter)",
                                        placeholder = "Örn: BOGAZ34",
                                        testTag = "create_agency_code_input"
                                    )
                                    KarsimaTextField(
                                        value = newAgencyCity,
                                        onValueChange = { newAgencyCity = it },
                                        label = "Şehir",
                                        placeholder = "İstanbul"
                                    )
                                    KarsimaTextField(
                                        value = newAgencyDesc,
                                        onValueChange = { newAgencyDesc = it },
                                        label = "Ajans tanıtımı",
                                        singleLine = false,
                                        minLines = 2
                                    )
                                    Text(
                                        text = "Ajans komisyon oranı: %$commissionSlider",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Slider(
                                        value = commissionSlider.toFloat(),
                                        onValueChange = { commissionSlider = it.toInt() },
                                        valueRange = 5f..25f
                                    )
                                    KarsimaPrimaryButton(
                                        text = "Ajansı kur ve yönetici ol",
                                        leadingIcon = Icons.Outlined.AddBusiness,
                                        enabled = currentUser.biometricVerified,
                                        onClick = {
                                            localError = null
                                            onCreateAgency(
                                                newAgencyName,
                                                newInviteCode,
                                                newAgencyCity,
                                                newAgencyDesc,
                                                commissionSlider
                                            )
                                        },
                                        testTag = "create_agency_submit_button"
                                    )
                                }
                            }
                        }
                    }

                    AgencyTab.DASHBOARD -> {
                        item {
                            Surface(
                                color = if (currentUser.hostStatus == HostStatus.APPROVED) {
                                    KarsimaSuccessContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Outlined.Diamond, contentDescription = null, tint = KarsimaSuccess)
                                        Text(
                                            text = "Yayıncı Durumu: ${currentUser.hostStatus.labelTr}",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    Text(
                                        text = "Kazanılan Elmas Bakiyesi: ${wallet.diamondBalance} Elmas",
                                        style = MaterialTheme.typography.headlineSmall,
                                        modifier = Modifier.testTag("agency_diamond_balance")
                                    )
                                    val linkedAgency = agencies.firstOrNull { it.id == currentUser.agencyId }
                                    if (linkedAgency != null) {
                                        Text(
                                            text = "Bağlı Ajans: ${linkedAgency.name} (${linkedAgency.inviteCode}) • Komisyon: %${linkedAgency.commissionPercent}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        // Biyometrik Onaylı Elmas Çekim Formu
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Elmas Ödeme / Çekim Talebi", style = MaterialTheme.typography.titleMedium)
                                    KarsimaTextField(
                                        value = payoutIban,
                                        onValueChange = { payoutIban = it },
                                        label = "IBAN veya ödeme hesabı",
                                        placeholder = "TR00 0000 ...",
                                        testTag = "payout_iban_input"
                                    )
                                    KarsimaTextField(
                                        value = payoutAmountText,
                                        onValueChange = { payoutAmountText = it.filter { ch -> ch.isDigit() } },
                                        label = "Çekilecek Elmas (Min ${CoinCatalog.MIN_DIAMOND_PAYOUT})",
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        testTag = "payout_amount_input"
                                    )
                                    KarsimaPrimaryButton(
                                        text = "Biyometrik onayla ödeme talep et",
                                        leadingIcon = Icons.Outlined.Fingerprint,
                                        enabled = currentUser.biometricVerified && wallet.diamondBalance >= CoinCatalog.MIN_DIAMOND_PAYOUT,
                                        onClick = {
                                            val amount = payoutAmountText.toLongOrNull() ?: 0L
                                            val activity = context as? FragmentActivity
                                            if (activity != null && BiometricAuthHelper.checkCapability(context).isAvailable) {
                                                BiometricAuthHelper.authenticate(
                                                    activity = activity,
                                                    title = "Elmas Çekim Onayı",
                                                    subtitle = "$amount Elmas çekim talebini onayla",
                                                    onSuccess = {
                                                        localError = null
                                                        onRequestPayout(payoutIban, amount, true)
                                                    },
                                                    onError = { err -> localError = err }
                                                )
                                            } else {
                                                // Cihaz donanım kilidi olmayan emülatörde profil biyometrisi doğrulanmışsa devam edilir
                                                onRequestPayout(payoutIban, amount, currentUser.biometricVerified)
                                            }
                                        },
                                        testTag = "payout_submit_button"
                                    )
                                }
                            }
                        }

                        if (payouts.isNotEmpty()) {
                            item { Text("Ödeme taleplerim", style = MaterialTheme.typography.titleMedium) }
                            items(payouts, key = { it.id }) { p ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Net ${p.netDiamonds} Elmas (${p.ibanMasked})", style = MaterialTheme.typography.titleSmall)
                                            Text("Ajans kesintisi: ${p.agencyCommissionDiamonds} Elmas", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(p.status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }

                        // Ajans Başvuruları İnceleme Listesi
                        if (applications.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Ajans Yayıncı Başvuruları", style = MaterialTheme.typography.titleMedium)
                            }
                            items(applications, key = { it.id }) { app ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("@${app.username} → ${app.agencyName}", style = MaterialTheme.typography.titleSmall)
                                            Text(app.status.labelTr, style = MaterialTheme.typography.labelMedium)
                                        }
                                        Text(
                                            text = "${app.specialty.labelTr} • Biyometrik: ${if (app.biometricVerifiedAtApply) "Onaylı" else "Yok"}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(app.pitch, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (app.status == HostStatus.PENDING) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                TextButton(
                                                    onClick = { onReviewApplication(app.id, true, "Ajansa kabul edildi.") },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("approve_host_${app.username}")
                                                ) {
                                                    Text("Onayla")
                                                }
                                                TextButton(
                                                    onClick = { onReviewApplication(app.id, false, "Şu an kriterler sağlanmadı.") },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("Reddet", color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (agencyTiers.isNotEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Ajans Katman Politikası (S – N)", style = MaterialTheme.typography.titleMedium)
                                            IconButton(onClick = onRefreshPolicy, modifier = Modifier.size(36.dp)) {
                                                Icon(Icons.Outlined.Refresh, contentDescription = "Yenile")
                                            }
                                        }
                                        agencyTiers.forEach { tier ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(tier.grade.labelTr, style = MaterialTheme.typography.labelLarge)
                                                Text(
                                                    text = if (tier.isServerConfigured && tier.commissionPercent != null) {
                                                        "%${tier.commissionPercent} pay • Min ${tier.minWeeklyDiamonds ?: 0} Elmas"
                                                    } else {
                                                        "Sunucu Politikası Bekleniyor"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (tier.isServerConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (agencyMembers.isNotEmpty()) {
                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Outlined.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Ajans Üye Kadrosu (${agencyMembers.size})", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            items(agencyMembers, key = { it.id }) { member ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("@${member.username}", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "${member.city} • ${member.hostStatus.labelTr}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (member.biometricVerified) {
                                            Icon(
                                                imageVector = Icons.Outlined.Verified,
                                                contentDescription = "Biyometrik onaylı",
                                                tint = KarsimaSuccess,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            KarsimaInfoCallout(
                                title = "Gelir paylaşımı ve Play Store uyumu",
                                body = "Sanal jeton alımları üretimde Google Play Billing üzerinden işlenir. Yayıncı Elmas çekimleri için vergi, KYC ve ajans sözleşmesi süreçleri sunucu tarafında doğrulanır."
                            )
                        }
                    }

                    AgencyTab.FINANCIAL_REPORTS -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Ajans finansal raporları", style = MaterialTheme.typography.titleMedium)
                                OutlinedButton(onClick = onRefreshFinancialReports, enabled = !reportLoading) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Yenile")
                                    Text("Yenile")
                                }
                            }
                        }
                        if (reportLoading) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
                        if (reportError != null) item { KarsimaMessageBanner(message = reportError, isError = true) }
                        item {
                            Text("Komisyon kayıtları", style = MaterialTheme.typography.titleSmall)
                            if (commissionReport?.commissions.isNullOrEmpty()) {
                                Text("Bu dönem için sunucudan komisyon kaydı gelmedi.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        items(commissionReport?.commissions.orEmpty(), key = { "commission_${it.id}" }) { row ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${row.sourceAgency.name} → ${row.beneficiaryAgency.name}", style = MaterialTheme.typography.titleSmall)
                                    Text("${row.kind} • ${row.periodKey} • %${row.rateBps / 100.0}", style = MaterialTheme.typography.bodySmall)
                                    Text("${row.commissionDiamonds} Elmas komisyon • ${row.status}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        item {
                            Text("Coin Bank hareketleri", style = MaterialTheme.typography.titleSmall)
                            if (coinBankReport == null) {
                                Text(
                                    "Coin Bank kasa hareketleri yalnızca ajans yöneticileri ve yetkili bayiler tarafından görüntülenebilir.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                Text("Güncel kasa: ${coinBankReport.coinBalance} Coin", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        items(coinBankReport?.movements.orEmpty(), key = { "movement_${it.id}" }) { movement ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${movement.type} • ${movement.direction}", style = MaterialTheme.typography.titleSmall)
                                    Text("${movement.amountCoins} Coin • ${movement.status}", style = MaterialTheme.typography.bodyMedium)
                                    Text(movement.createdAt, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    AgencyTab.AGENCY_INCENTIVES -> {
                        item {
                            AgencyIncentiveDashboard(
                                snapshot = agencyIncentiveSnapshot,
                                isLoading = agencyIncentiveLoading,
                                error = agencyIncentiveError,
                                onRefresh = onRefreshAgencyIncentives
                            )
                        }
                    }
                    AgencyTab.PUBLISHER_QUOTA -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Haftalık yayıncı kotası", style = MaterialTheme.typography.titleMedium)
                                    Text("Elmas kazancı ve mikrofon süresi birlikte değerlendirilir.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = onRefreshPublisherQuota, enabled = !publisherQuotaLoading) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Kotayı yenile")
                                }
                            }
                        }
                        if (publisherQuotaLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        if (publisherQuotaError != null) item { KarsimaMessageBanner(message = publisherQuotaError, isError = true) }
                        if (publisherQuota == null) {
                            item {
                                KarsimaInfoCallout(
                                    title = "Kota bilgisi bekleniyor",
                                    body = "Sunucudan güncel kota bilgilerini almak için yenile düğmesine dokun."
                                )
                            }
                        } else if (!publisherQuota.isActivePublisher) {
                            item {
                                KarsimaInfoCallout(
                                    title = "Aktif yayıncı üyeliği gerekli",
                                    body = "Haftalık kota ödülleri yalnızca aktif bir ajansa bağlı yayıncı hesapları içindir."
                                )
                            }
                        } else {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Bu haftanın ilerlemesi", style = MaterialTheme.typography.titleSmall)
                                        Text("Dönem: ${publisherQuota.weekStartsAt.take(10)} – ${publisherQuota.weekEndsAt.take(10)}", style = MaterialTheme.typography.bodySmall)
                                        Text("Kazanılan elmas: ${publisherQuota.diamonds}", style = MaterialTheme.typography.bodyMedium)
                                        Text("Mikrofon süresi: ${publisherQuota.micMinutes} dakika", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            items(publisherQuota.plans, key = { it.id }) { plan ->
                                val diamondTarget = plan.targetDiamonds.toLongOrNull() ?: Long.MAX_VALUE
                                val diamondCurrent = publisherQuota.diamonds.toLongOrNull() ?: 0L
                                val diamondProgress = if (diamondTarget <= 0L || diamondTarget == Long.MAX_VALUE) 0f else (diamondCurrent.toFloat() / diamondTarget.toFloat()).coerceIn(0f, 1f)
                                val micProgress = if (plan.targetMicMinutes <= 0) 1f else (publisherQuota.micMinutes.toFloat() / plan.targetMicMinutes.toFloat()).coerceIn(0f, 1f)
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(plan.name, style = MaterialTheme.typography.titleSmall)
                                        Text("Ödül: +${plan.rewardDiamonds} Elmas", style = MaterialTheme.typography.titleMedium, color = KarsimaSuccess)
                                        Text("Elmas: ${publisherQuota.diamonds} / ${plan.targetDiamonds}", style = MaterialTheme.typography.bodySmall)
                                        LinearProgressIndicator(progress = { diamondProgress }, modifier = Modifier.fillMaxWidth())
                                        Text("Mikrofon: ${publisherQuota.micMinutes} / ${plan.targetMicMinutes} dakika", style = MaterialTheme.typography.bodySmall)
                                        LinearProgressIndicator(progress = { micProgress }, modifier = Modifier.fillMaxWidth())
                                        when {
                                            plan.claimed -> Text("Bu haftanın ödülü alındı.", color = KarsimaSuccess, style = MaterialTheme.typography.labelLarge)
                                            plan.eligible -> KarsimaPrimaryButton(
                                                text = if (publisherQuotaClaimingPlanId == plan.id) "İşleniyor…" else "Ödülü al",
                                                leadingIcon = Icons.Outlined.Diamond,
                                                enabled = publisherQuotaClaimingPlanId == null,
                                                onClick = { onClaimPublisherQuota(plan.id) },
                                                testTag = "publisher_quota_claim_${plan.id}"
                                            )
                                            else -> Text("Her iki koşul da tamamlandığında ödül açılır.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        publisherQuotaHistory?.claims?.takeIf { it.isNotEmpty() }?.let { history ->
                            item { Text("Ödül geçmişi", style = MaterialTheme.typography.titleMedium) }
                            items(history, key = { it.id }) { claim ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text(claim.planName, style = MaterialTheme.typography.bodyMedium)
                                        Text(claim.createdAt.take(10), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("+${claim.rewardDiamonds} Elmas", color = KarsimaSuccess, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    AgencyTab.WEEKLY_BONUS -> {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(weeklyHostBonus.periodLabel, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Tavan: %${weeklyHostBonus.maxBonusPercent} • ${weeklyHostBonus.expectedThresholdsCount} Eşik",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "Haftalık Elmas Kazancı: ${weeklyHostBonus.currentWeekDiamonds} Elmas",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Text(
                                        text = "Talep Edilebilir Bonus: ${weeklyHostBonus.claimableBonusDiamonds} Elmas",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (weeklyHostBonus.claimableBonusDiamonds > 0L) KarsimaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        KarsimaPrimaryButton(
                                            text = "Haftalık Bonus Talep Et",
                                            enabled = weeklyHostBonus.isServerConfigured && weeklyHostBonus.claimableBonusDiamonds > 0L,
                                            onClick = onClaimWeeklyBonus,
                                            modifier = Modifier.weight(1f),
                                            testTag = "agency_claim_weekly_bonus_button"
                                        )
                                        OutlinedButton(
                                            onClick = onRefreshPolicy,
                                            modifier = Modifier.heightIn(min = 52.dp)
                                        ) {
                                            Icon(Icons.Outlined.Refresh, contentDescription = "Yenile")
                                        }
                                    }
                                }
                            }
                        }

                        if (!weeklyHostBonus.isServerConfigured || weeklyHostBonus.thresholds.isEmpty()) {
                            item {
                                KarsimaInfoCallout(
                                    title = "Sunucu Bonus Tablosu Bekleniyor",
                                    body = weeklyHostBonus.serverNoticeTr
                                )
                            }
                        } else {
                            item {
                                Text("Haftalık Elmas Eşikleri (${weeklyHostBonus.thresholds.size})", style = MaterialTheme.typography.titleMedium)
                            }
                            items(weeklyHostBonus.thresholds, key = { it.stepIndex }) { threshold ->
                                val target = threshold.requiredDiamonds ?: 1L
                                val ratio = (weeklyHostBonus.currentWeekDiamonds.toFloat() / target.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                Surface(
                                    color = if (threshold.isReached) KarsimaSuccessContainer else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Kademe ${threshold.stepIndex} • Hedef: ${threshold.requiredDiamonds ?: "Sunucu"} Elmas", style = MaterialTheme.typography.titleSmall)
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (threshold.isReached) {
                                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = KarsimaSuccess, modifier = Modifier.size(16.dp))
                                                }
                                                Text(
                                                    text = threshold.rewardDiamondsOrPercent ?: "-",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { ratio },
                                            modifier = Modifier.fillMaxWidth().height(6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (weeklyHostBonus.history.isNotEmpty()) {
                            item { Text("Önceki Haftalık Bonus Kayıtları", style = MaterialTheme.typography.titleMedium) }
                            items(weeklyHostBonus.history, key = { it.id }) { item ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(item.periodLabel, style = MaterialTheme.typography.titleSmall)
                                            Text("Kazanılan: ${item.earnedDiamonds} Elmas", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(
                                            text = "+${item.bonusDiamonds} Elmas (${item.status.labelTr})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = KarsimaSuccess
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
