package com.example.notifications

import android.content.Context
import com.example.data.local.SessionDataStore
import com.example.data.remote.NetworkClient
import com.example.data.remote.PushDeviceTokenRequestDto
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.flow.first
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object JoyoPushRegistration {
    suspend fun sync(context: Context): Boolean {
        return try {
            val token = suspendCancellableCoroutine<String> { continuation ->
                FirebaseMessaging.getInstance().token
                    .addOnSuccessListener { value ->
                        if (continuation.isActive) continuation.resume(value)
                    }
                    .addOnFailureListener { error ->
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
            }
            register(context, token)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun register(context: Context, token: String): Boolean {
        if (token.isBlank()) return false
        return try {
            val sessionStore = SessionDataStore(context.applicationContext)
            val session = sessionStore.sessionFlow.first()
            if (session.userId.isNullOrBlank() || session.accessToken.isNullOrBlank()) return false
            val api = NetworkClient.createApiService(sessionStore) ?: return false
            api.registerPushDevice(PushDeviceTokenRequestDto(token)).isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    suspend fun unregister(context: Context, token: String): Boolean {
        if (token.isBlank()) return false
        return try {
            val sessionStore = SessionDataStore(context.applicationContext)
            val session = sessionStore.sessionFlow.first()
            if (session.userId.isNullOrBlank() || session.accessToken.isNullOrBlank()) return false
            val api = NetworkClient.createApiService(sessionStore) ?: return false
            api.unregisterPushDevice(PushDeviceTokenRequestDto(token)).isSuccessful
        } catch (_: Exception) {
            false
        }
    }
}
