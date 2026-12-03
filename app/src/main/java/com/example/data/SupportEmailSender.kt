package com.example.data

import android.os.Build
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class SupportCategory(val label: String) {
    GENERAL("General"),
    BUG("Bug Report"),
    FEATURE("Feature Request"),
    WIDGETS_SYNC("Widgets & Sync")
}

data class SupportRequest(
    val appName: String,
    val category: SupportCategory,
    val subject: String,
    val message: String,
    val senderName: String?,
    val contactInfo: String?,
    val isCloudSynced: Boolean
)

object SupportEmailSender {
    // Destination is kept internal and never displayed in the UI or error messages.
    private const val SUPPORT_ENDPOINT = "https://formsubmit.co/ajax/sahir01ahmed@gmail.com"
    private const val APP_ORIGIN = "https://countdown-support.app"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

    suspend fun sendSupportEmail(request: SupportRequest): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanAppName = request.appName.trim().ifBlank { "Countdown" }
        val cleanSubject = request.subject.trim()
        val cleanMessage = request.message.trim()
        val cleanName = request.senderName?.trim()?.take(80)?.takeIf { it.isNotEmpty() }
        val cleanContact = request.contactInfo?.trim()?.take(120)?.takeIf { it.isNotEmpty() }

        if (cleanSubject.isEmpty() || cleanSubject.length > 120) {
            return@withContext Result.failure(
                IllegalArgumentException("Please enter a subject (1–120 characters).")
            )
        }
        if (cleanMessage.length < 5 || cleanMessage.length > 2000) {
            return@withContext Result.failure(
                IllegalArgumentException("Please enter a message (5–2000 characters).")
            )
        }

        val formattedSubject = "[$cleanAppName] ${request.category.label}: $cleanSubject"
        val storageModeLabel = if (request.isCloudSynced) "Cloud Sync" else "Local Only (This Device)"
        val deviceSummary = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}"

        val payload = JSONObject().apply {
            put("_subject", formattedSubject)
            put("_template", "table")
            put("_captcha", "false")
            put("_honey", "")
            if (cleanContact != null && EMAIL_REGEX.matches(cleanContact)) {
                put("_replyto", cleanContact)
            }
            put("App", "$cleanAppName (v${BuildConfig.VERSION_NAME})")
            put("Category", request.category.label)
            put("Subject", cleanSubject)
            put("Message", cleanMessage)
            put("User Name", cleanName ?: "Not provided")
            put("User Contact Information", cleanContact ?: "Not provided")
            put("Storage Mode", storageModeLabel)
            put("Device", deviceSummary)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val httpRequest = Request.Builder()
            .url(SUPPORT_ENDPOINT)
            .post(payload.toString().toRequestBody(mediaType))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("Origin", APP_ORIGIN)
            .header("Referer", "$APP_ORIGIN/support")
            .build()

        try {
            client.newCall(httpRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Unable to send your message right now. Please try again shortly.")
                    )
                }
                val parsedSuccess = runCatching {
                    val json = JSONObject(rawBody)
                    val successVal = json.opt("success")
                    successVal == true || successVal?.toString()?.equals("true", ignoreCase = true) == true
                }.getOrDefault(true)

                if (!parsedSuccess) {
                    return@withContext Result.failure(
                        IOException("Your message could not be delivered right now. Please try again later.")
                    )
                }
                Result.success(Unit)
            }
        } catch (_: Exception) {
            Result.failure(
                IOException("Could not reach the support service. Check your internet connection and try again.")
            )
        }
    }
}
