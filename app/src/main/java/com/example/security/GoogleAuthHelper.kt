package com.example.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import kotlinx.coroutines.CancellationException

data class GoogleCredentialAccount(
    val googleId: String,
    val email: String,
    val displayName: String?,
    val idToken: String
)

sealed interface GoogleSignInOutcome {
    data class Success(val account: GoogleCredentialAccount) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class NotConfigured(val message: String) : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

object GoogleAuthHelper {
    private tailrec fun Context?.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun isConfigured(): Boolean {
        val id = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        return id.isNotEmpty() && id != "MY_GOOGLE_WEB_CLIENT_ID"
    }

    suspend fun requestGoogleSignIn(context: Context): GoogleSignInOutcome {
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (clientId.isEmpty() || clientId == "MY_GOOGLE_WEB_CLIENT_ID") {
            return GoogleSignInOutcome.NotConfigured(
                "Google ile giriş için AI Studio Secrets panelinde GOOGLE_WEB_CLIENT_ID tanımlanmalıdır. Şimdilik e-posta ile kaydolabilir veya giriş yapabilirsiniz."
            )
        }

        val activity = context.findActivity()
            ?: return GoogleSignInOutcome.Error("Google giriş penceresi açılamadı.")

        return try {
            val credentialManager = CredentialManager.create(activity)
            val option = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()

            val result = credentialManager.getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val googleId = googleCred.uniqueId.trim()
                val email = googleCred.email?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return GoogleSignInOutcome.Error("Google hesabından e-posta bilgisi alınamadı.")
                if (googleId.isEmpty()) {
                    return GoogleSignInOutcome.Error("Google hesabının benzersiz kimliği alınamadı.")
                }
                GoogleSignInOutcome.Success(
                    GoogleCredentialAccount(
                        googleId = googleId,
                        email = email,
                        displayName = googleCred.displayName,
                        idToken = googleCred.idToken
                    )
                )
            } else {
                GoogleSignInOutcome.Error("Beklenmeyen Google kimlik doğrulama yanıtı.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("GoogleAuth", "Google Sign-In cancelled: ${e.message}")
            GoogleSignInOutcome.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            Log.e("GoogleAuth", "Google Sign-In failed", e)
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Google ile giriş başarısız oldu.")
        } catch (e: Exception) {
            Log.e("GoogleAuth", "Unexpected Google Sign-In error", e)
            GoogleSignInOutcome.Error(e.localizedMessage ?: "Google ile giriş sırasında hata oluştu.")
        }
    }
}
