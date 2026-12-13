package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.Gender
import com.example.domain.model.InterestCatalog
import com.example.domain.model.LocationCatalog
import com.example.domain.model.UserProfile
import com.example.domain.validation.AccountValidators
import com.example.ui.components.BirthDateField
import com.example.ui.components.KarsimaInfoCallout
import com.example.ui.components.KarsimaMessageBanner
import com.example.ui.components.KarsimaPrimaryButton
import com.example.ui.components.KarsimaSecondaryButton
import com.example.ui.components.KarsimaTextField
import com.example.ui.state.AccountUiState

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    currentProfile: UserProfile,
    uiState: AccountUiState,
    isEditingExisting: Boolean,
    onBack: (() -> Unit)?,
    onImportAvatar: (Uri, onCopied: (String) -> Unit) -> Unit,
    onRequestPhoneCode: (String) -> Unit,
    onConfirmPhoneCode: (String, String) -> Unit,
    onSaveProfile: (
        username: String,
        birthDateIso: String,
        gender: Gender,
        country: String,
        city: String,
        bio: String,
        avatarUri: String?,
        interests: List<String>
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var username by rememberSaveable(currentProfile.id) { mutableStateOf(currentProfile.username) }
    var birthDateIso by rememberSaveable(currentProfile.id) { mutableStateOf(currentProfile.birthDateIso) }
    var selectedGender by rememberSaveable(currentProfile.id) { mutableStateOf(currentProfile.gender) }
    var selectedCountry by rememberSaveable(currentProfile.id) {
        mutableStateOf(currentProfile.country.ifBlank { "Türkiye" })
    }
    var selectedCity by rememberSaveable(currentProfile.id) {
        mutableStateOf(currentProfile.city.ifBlank { "İstanbul" })
    }
    var bio by rememberSaveable(currentProfile.id) { mutableStateOf(currentProfile.bio) }
    var avatarUri by rememberSaveable(currentProfile.id) { mutableStateOf(currentProfile.avatarUri) }
    var selectedInterests by rememberSaveable(currentProfile.id) { mutableStateOf(currentProfile.interests) }

    var countryExpanded by remember { mutableStateOf(false) }
    var cityExpanded by remember { mutableStateOf(false) }

    var showPhoneSection by rememberSaveable { mutableStateOf(false) }
    var phoneNumber by rememberSaveable { mutableStateOf("") }
    var phoneCode by rememberSaveable { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportAvatar(uri) { storedUri ->
                avatarUri = storedUri
            }
        }
    }

    if (onBack != null) {
        BackHandler { onBack() }
    }

    val citiesForCountry = LocationCatalog.countryCities[selectedCountry] ?: listOf("İstanbul")

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Geri"
                        )
                    }
                }
                Column {
                    Text(
                        text = if (isEditingExisting) "Profili düzenle" else "Profilini oluştur",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Sohbete başlamadan önce kendini kısaca tanıt.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uiState.errorMessage != null) {
                KarsimaMessageBanner(message = uiState.errorMessage, isError = true, testTag = "profile_error_banner")
            } else if (uiState.infoMessage != null) {
                KarsimaMessageBanner(message = uiState.infoMessage, isError = false)
            }

            // Profil Fotoğrafı (Android Photo Picker - sıfır izinli)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("profile_avatar_picker")
                ) {
                    if (!avatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUri,
                            contentDescription = "Seçilen profil fotoğrafı",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = "Varsayılan profil simgesi",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Profil fotoğrafı",
                        style = MaterialTheme.typography.titleMedium
                    )
                    KarsimaSecondaryButton(
                        text = if (avatarUri == null) "Fotoğraf seç" else "Fotoğrafı değiştir",
                        leadingIcon = Icons.Outlined.AddAPhoto,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        testTag = "profile_pick_photo_button"
                    )
                }
            }

            KarsimaTextField(
                value = username,
                onValueChange = { username = it },
                label = "Kullanıcı adı",
                placeholder = "ornek_kullanici",
                supportingText = "3–20 karakter, harf, rakam veya alt çizgi (_)",
                testTag = "profile_username_input"
            )

            BirthDateField(
                birthDateIso = birthDateIso,
                onBirthDateIsoChange = { birthDateIso = it },
                testTag = "profile_birthdate_input"
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cinsiyet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Gender.entries.forEach { gender ->
                        FilterChip(
                            selected = selectedGender == gender,
                            onClick = { selectedGender = gender },
                            label = { Text(gender.labelTr) },
                            leadingIcon = if (selectedGender == gender) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            modifier = Modifier.testTag("gender_chip_${gender.name.lowercase()}")
                        )
                    }
                }
            }

            // Ülke ve Şehir Seçimi
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = countryExpanded,
                    onExpandedChange = { countryExpanded = !countryExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedCountry,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Ülke") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryExpanded) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = countryExpanded,
                        onDismissRequest = { countryExpanded = false }
                    ) {
                        LocationCatalog.countryCities.keys.forEach { country ->
                            DropdownMenuItem(
                                text = { Text(country) },
                                onClick = {
                                    selectedCountry = country
                                    selectedCity = LocationCatalog.countryCities[country]?.firstOrNull() ?: ""
                                    countryExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = cityExpanded,
                    onExpandedChange = { cityExpanded = !cityExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedCity,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Şehir") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityExpanded) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = cityExpanded,
                        onDismissRequest = { cityExpanded = false }
                    ) {
                        citiesForCountry.forEach { city ->
                            DropdownMenuItem(
                                text = { Text(city) },
                                onClick = {
                                    selectedCity = city
                                    cityExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Biyografi (en çok 150 karakter)
            KarsimaTextField(
                value = bio,
                onValueChange = { if (it.length <= AccountValidators.MAX_BIO_LENGTH) bio = it },
                label = "Biyografi",
                placeholder = "Kafede hangi konulardan konuşmayı seversin?",
                supportingText = "${bio.length} / ${AccountValidators.MAX_BIO_LENGTH} karakter",
                singleLine = false,
                minLines = 3,
                maxLines = 4,
                testTag = "profile_bio_input"
            )

            // İlgi alanları (en çok 5 etiket)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "İlgi alanları",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${selectedInterests.size} / ${InterestCatalog.MAX_INTERESTS} seçildi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InterestCatalog.allTags.forEach { tag ->
                        val isSelected = selectedInterests.contains(tag)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedInterests = if (isSelected) {
                                    selectedInterests - tag
                                } else if (selectedInterests.size < InterestCatalog.MAX_INTERESTS) {
                                    selectedInterests + tag
                                } else {
                                    selectedInterests
                                }
                            },
                            label = { Text(tag) },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            modifier = Modifier.testTag("interest_chip_$tag")
                        )
                    }
                }
            }

            // İsteğe Bağlı Telefon Doğrulaması (Doğrulanmış rozet ve eşleşme önceliği)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (currentProfile.phoneVerified) Icons.Outlined.Verified else Icons.Outlined.PhoneAndroid,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentProfile.phoneVerified) {
                                    "Telefon doğrulandı (${currentProfile.phoneNumberMasked ?: ""})"
                                } else {
                                    "Telefon doğrulama (isteğe bağlı)"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Doğrulanmış hesaplar rozet alır ve eşleşmede öncelik kazanır.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!currentProfile.phoneVerified) {
                        if (!showPhoneSection) {
                            KarsimaSecondaryButton(
                                text = "Telefon numarası doğrula",
                                onClick = { showPhoneSection = true },
                                testTag = "open_phone_verify_button"
                            )
                        } else {
                            KarsimaTextField(
                                value = phoneNumber,
                                onValueChange = { phoneNumber = it },
                                label = "Telefon numarası",
                                placeholder = "+90 555 123 45 67",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                testTag = "phone_number_input"
                            )
                            if (uiState.devPhoneCode != null) {
                                KarsimaInfoCallout(
                                    title = "Yerel SMS doğrulama kodu",
                                    body = "Harici SMS sağlayıcı bağlı olmadığında test kodun: ${uiState.devPhoneCode}"
                                )
                                KarsimaTextField(
                                    value = phoneCode,
                                    onValueChange = { if (it.length <= 6) phoneCode = it },
                                    label = "6 haneli SMS kodu",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    testTag = "phone_code_input"
                                )
                                KarsimaPrimaryButton(
                                    text = "Telefonu onayla",
                                    isLoading = uiState.isLoading,
                                    onClick = { onConfirmPhoneCode(phoneNumber, phoneCode) },
                                    testTag = "phone_confirm_button"
                                )
                            } else {
                                KarsimaSecondaryButton(
                                    text = "Doğrulama kodu gönder",
                                    onClick = { onRequestPhoneCode(phoneNumber) },
                                    testTag = "phone_request_code_button"
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            KarsimaPrimaryButton(
                text = stringResource(R.string.action_save_profile),
                isLoading = uiState.isLoading,
                onClick = {
                    onSaveProfile(
                        username,
                        birthDateIso,
                        selectedGender,
                        selectedCountry,
                        selectedCity,
                        bio,
                        avatarUri,
                        selectedInterests
                    )
                },
                testTag = "profile_save_button"
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
