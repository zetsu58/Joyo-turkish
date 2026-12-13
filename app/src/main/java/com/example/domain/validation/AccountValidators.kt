package com.example.domain.validation

import com.example.domain.model.InterestCatalog
import com.example.domain.model.UserProfile
import java.util.Calendar
import java.util.Locale

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val message: String) : ValidationResult
}

object AccountValidators {
    const val MIN_AGE = 18
    const val MAX_BIO_LENGTH = 150
    const val MIN_USERNAME_LENGTH = 3
    const val MAX_USERNAME_LENGTH = 20
    const val MIN_PASSWORD_LENGTH = 8

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9_çğıöşüÇĞİÖŞÜ]{3,20}$")
    private val BIRTH_DATE_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

    fun validateEmail(email: String): ValidationResult {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.Invalid("E-posta adresi boş bırakılamaz.")
            !EMAIL_REGEX.matches(trimmed) -> ValidationResult.Invalid("Geçerli bir e-posta adresi girin.")
            else -> ValidationResult.Valid
        }
    }

    fun validatePassword(password: String): ValidationResult {
        return when {
            password.length < MIN_PASSWORD_LENGTH ->
                ValidationResult.Invalid("Şifre en az $MIN_PASSWORD_LENGTH karakter olmalıdır.")
            !password.any { it.isLetter() } || !password.any { it.isDigit() } ->
                ValidationResult.Invalid("Şifre en az bir harf ve bir rakam içermelidir.")
            else -> ValidationResult.Valid
        }
    }

    fun validateBirthDateAndAge(
        birthDateIso: String,
        referenceCalendar: Calendar = Calendar.getInstance()
    ): ValidationResult {
        val parsed = parseBirthDate(birthDateIso)
            ?: return ValidationResult.Invalid("Doğum tarihini GG.AA.YYYY veya YYYY-AA-GG biçiminde seçin.")

        val (year, month, day) = parsed
        val age = calculateAgeYears(year, month, day, referenceCalendar)
        return when {
            age < 0 -> ValidationResult.Invalid("Doğum tarihi bugünden ileri olamaz.")
            age < MIN_AGE -> ValidationResult.Invalid("Joyo yalnızca 18 yaş ve üzeri kullanıcılar içindir.")
            age > 110 -> ValidationResult.Invalid("Lütfen geçerli bir doğum tarihi girin.")
            else -> ValidationResult.Valid
        }
    }

    fun isAdult(
        birthDateIso: String,
        referenceCalendar: Calendar = Calendar.getInstance()
    ): Boolean = validateBirthDateAndAge(birthDateIso, referenceCalendar) is ValidationResult.Valid

    fun calculateAgeYears(
        birthYear: Int,
        birthMonthOneBased: Int,
        birthDay: Int,
        referenceCalendar: Calendar = Calendar.getInstance()
    ): Int {
        val currentYear = referenceCalendar.get(Calendar.YEAR)
        val currentMonth = referenceCalendar.get(Calendar.MONTH) + 1
        val currentDay = referenceCalendar.get(Calendar.DAY_OF_MONTH)

        var age = currentYear - birthYear
        if (currentMonth < birthMonthOneBased || (currentMonth == birthMonthOneBased && currentDay < birthDay)) {
            age -= 1
        }
        return age
    }

    fun parseBirthDate(birthDateIso: String): Triple<Int, Int, Int>? {
        val trimmed = birthDateIso.trim()
        val match = BIRTH_DATE_REGEX.matchEntire(trimmed) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null

        if (month !in 1..12 || day !in 1..31 || year < 1900) return null
        val cal = Calendar.getInstance().apply {
            isLenient = false
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
        }
        return try {
            cal.timeInMillis
            Triple(year, month, day)
        } catch (_: Exception) {
            null
        }
    }

    fun formatMillisToIsoDate(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun formatIsoToDisplayDate(birthDateIso: String): String {
        val parsed = parseBirthDate(birthDateIso) ?: return ""
        return String.format(Locale.US, "%02d.%02d.%04d", parsed.third, parsed.second, parsed.first)
    }

    fun validateUsername(username: String): ValidationResult {
        val trimmed = username.trim()
        return when {
            trimmed.length < MIN_USERNAME_LENGTH ->
                ValidationResult.Invalid("Kullanıcı adı en az $MIN_USERNAME_LENGTH karakter olmalıdır.")
            trimmed.length > MAX_USERNAME_LENGTH ->
                ValidationResult.Invalid("Kullanıcı adı en fazla $MAX_USERNAME_LENGTH karakter olabilir.")
            !USERNAME_REGEX.matches(trimmed) ->
                ValidationResult.Invalid("Kullanıcı adı yalnızca harf, rakam ve alt çizgi (_) içerebilir.")
            else -> ValidationResult.Valid
        }
    }

    fun validateBio(bio: String): ValidationResult {
        return if (bio.length > MAX_BIO_LENGTH) {
            ValidationResult.Invalid("Biyografi en fazla $MAX_BIO_LENGTH karakter olabilir.")
        } else {
            ValidationResult.Valid
        }
    }

    fun validateInterests(interests: List<String>): ValidationResult {
        return if (interests.size > InterestCatalog.MAX_INTERESTS) {
            ValidationResult.Invalid("En fazla ${InterestCatalog.MAX_INTERESTS} ilgi alanı seçebilirsiniz.")
        } else {
            ValidationResult.Valid
        }
    }

    fun validatePhoneNumber(phone: String): ValidationResult {
        val digits = phone.filter { it.isDigit() }
        return if (digits.length in 10..13) {
            ValidationResult.Valid
        } else {
            ValidationResult.Invalid("Geçerli bir telefon numarası girin (ör. +90 5XX XXX XX XX).")
        }
    }

    fun maskPhoneNumber(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        if (digits.length < 4) return "***"
        val lastFour = digits.takeLast(4)
        return "•••• $lastFour"
    }

    fun validateProfileForSave(profile: UserProfile): ValidationResult {
        val usernameCheck = validateUsername(profile.username)
        if (usernameCheck is ValidationResult.Invalid) return usernameCheck

        val ageCheck = validateBirthDateAndAge(profile.birthDateIso)
        if (ageCheck is ValidationResult.Invalid) return ageCheck

        if (profile.country.isBlank() || profile.city.isBlank()) {
            return ValidationResult.Invalid("Ülke ve şehir seçimi zorunludur.")
        }

        val bioCheck = validateBio(profile.bio)
        if (bioCheck is ValidationResult.Invalid) return bioCheck

        val interestsCheck = validateInterests(profile.interests)
        if (interestsCheck is ValidationResult.Invalid) return interestsCheck

        return ValidationResult.Valid
    }
}
