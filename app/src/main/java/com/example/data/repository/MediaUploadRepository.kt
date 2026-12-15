package com.example.data.repository

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.data.remote.KarsimaApiService
import com.example.data.remote.MediaCompleteResponseDto
import com.example.data.remote.MediaPresignRequestDto
import com.example.data.remote.MediaAssetAttachRequestDto
import com.example.data.remote.MomentCreateRequestDto
import com.example.data.remote.MomentPostDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UploadedMedia(
    val assetId: String,
    val mimeType: String,
    val sizeBytes: Long,
    val temporaryReadUrl: String,
    val readUrlExpiresInSeconds: Int
)

data class UploadedProfileAvatar(val assetId: String, val displayUrl: String)
data class UploadedMoment(val post: MomentPostDto, val displayUrl: String?)

/**
 * Authenticated control-plane calls use KarsimaApiService.
 * The presigned object PUT uses a separate client and never forwards app credentials to storage.
 *
 * The returned read URL is temporary (currently 5 minutes). Callers must not persist it as
 * a permanent avatar/post URL; persist the asset ID and resolve a fresh URL when rendering.
 */
class MediaUploadRepository(
    private val contentResolver: ContentResolver,
    private val api: KarsimaApiService,
    private val storageClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()
) {
    suspend fun uploadAndAttachProfileAvatar(uri: Uri, bearerToken: String): UploadedProfileAvatar {
        val uploaded = uploadImage(uri, bearerToken)
        val attached = api.attachProfileAvatar(
            bearerToken,
            MediaAssetAttachRequestDto(uploaded.assetId)
        )
        if (!attached.isSuccessful) {
            throw IOException("Profil fotoğrafı ilişkilendirilemedi (HTTP ${attached.code()}).")
        }
        val urlResponse = api.getMediaUrl(bearerToken, uploaded.assetId)
        if (!urlResponse.isSuccessful) {
            throw IOException("Profil fotoğrafı görüntüleme bağlantısı alınamadı (HTTP ${urlResponse.code()}).")
        }
        val url = urlResponse.body()?.url ?: throw IOException("Sunucu profil fotoğrafı bağlantısı döndürmedi.")
        return UploadedProfileAvatar(uploaded.assetId, url)
    }

    suspend fun uploadAndCreateMoment(uri: Uri, bearerToken: String, caption: String, activeRoomId: String? = null): UploadedMoment {
        val uploaded = uploadImage(uri, bearerToken)
        val created = api.createMoment(bearerToken, MomentCreateRequestDto(body = caption, mediaAssetId = uploaded.assetId, activeRoomId = activeRoomId))
        if (!created.isSuccessful) {
            throw IOException("Moments gönderisi oluşturulamadı (HTTP ${created.code()}).")
        }
        val post = created.body() ?: throw IOException("Sunucu Moments gönderisi döndürmedi.")
        val urlResponse = api.getMediaUrl(bearerToken, uploaded.assetId)
        if (!urlResponse.isSuccessful) {
            throw IOException("Moments görseli görüntüleme bağlantısı alınamadı (HTTP ${urlResponse.code()}).")
        }
        val url = urlResponse.body()?.url ?: throw IOException("Sunucu Moments görseli bağlantısı döndürmedi.")
        return UploadedMoment(post, url)
    }

    suspend fun uploadImage(uri: Uri, bearerToken: String): UploadedMedia = withContext(Dispatchers.IO) {
        require(bearerToken.startsWith("Bearer ") && bearerToken.length > 7) { "Geçerli oturum belirteci gerekli." }
        val extensionMime = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
            .takeIf { it.isNotBlank() }
            ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase()) }
        val mimeType = (contentResolver.getType(uri) ?: extensionMime)
            ?.substringBefore(';')
            ?.lowercase()
            ?: throw IllegalArgumentException("Fotoğrafın dosya türü belirlenemedi.")

        if (mimeType !in setOf("image/jpeg", "image/png", "image/webp")) {
            throw IllegalArgumentException("Yalnızca JPEG, PNG veya WebP fotoğraf yüklenebilir.")
        }

        val bytes = contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > 10 * 1024 * 1024) {
                    throw IllegalArgumentException("Fotoğraf en fazla 10 MB olabilir.")
                }
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        } ?: throw IOException("Seçilen fotoğraf okunamadı.")

        if (bytes.isEmpty()) throw IllegalArgumentException("Fotoğraf dosyası boş.")
        val presignResponse = api.createMediaUpload(
            bearerToken = bearerToken,
            body = MediaPresignRequestDto(mimeType = mimeType, sizeBytes = bytes.size.toLong())
        )
        if (!presignResponse.isSuccessful) {
            throw IOException("Medya yükleme izni alınamadı (HTTP ${presignResponse.code()}).")
        }
        val presign = presignResponse.body()
            ?: throw IOException("Sunucu yükleme bilgisi döndürmedi.")
        if (!presign.method.equals("PUT", ignoreCase = true)) {
            throw IOException("Sunucu desteklenmeyen yükleme yöntemi döndürdü.")
        }

        val requestBuilder = Request.Builder().url(presign.uploadUrl)
            .put(bytes.toRequestBody(mimeType.toMediaType()))
        presign.requiredHeaders.forEach { (name, value) ->
            requestBuilder.header(name, value)
        }
        storageClient.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Dosya depolamaya yüklenemedi (HTTP ${response.code}).")
            }
        }

        val completeResponse = api.completeMediaUpload(bearerToken, presign.assetId)
        if (!completeResponse.isSuccessful) {
            throw IOException("Yüklenen dosya sunucuda doğrulanamadı (HTTP ${completeResponse.code()}).")
        }
        val complete: MediaCompleteResponseDto = completeResponse.body()
            ?: throw IOException("Sunucu medya doğrulama sonucu döndürmedi.")
        if (complete.status != "READY") {
            throw IOException("Medya dosyası kullanıma hazır olarak onaylanmadı.")
        }

        val urlResponse = api.getMediaUrl(bearerToken, presign.assetId)
        if (!urlResponse.isSuccessful) {
            throw IOException("Medya görüntüleme bağlantısı alınamadı (HTTP ${urlResponse.code()}).")
        }
        val readUrl = urlResponse.body()
            ?: throw IOException("Sunucu medya görüntüleme bağlantısı döndürmedi.")

        UploadedMedia(
            assetId = complete.assetId,
            mimeType = mimeType,
            sizeBytes = bytes.size.toLong(),
            temporaryReadUrl = readUrl.url,
            readUrlExpiresInSeconds = readUrl.expiresInSeconds
        )
    }
}
