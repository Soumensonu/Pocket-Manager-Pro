package com.example.domain.aiimport

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

sealed interface GeminiApiError {
    data object MissingApiKey : GeminiApiError
    data object MissingModel : GeminiApiError
    data object InvalidModelId : GeminiApiError
    data object RateLimited : GeminiApiError
    data object NetworkUnavailable : GeminiApiError
    data object Timeout : GeminiApiError
    data class HttpError(val code: Int, val serverMessage: String?) : GeminiApiError
    data class MaxTokens(val partialText: String) : GeminiApiError
    data class BlockedOrEmpty(val reason: String) : GeminiApiError
    data class Generic(val message: String) : GeminiApiError
}

sealed interface GeminiModelsResult {
    data class Success(val models: List<GeminiModelOption>) : GeminiModelsResult
    data class Failure(val error: GeminiApiError) : GeminiModelsResult
}

sealed interface GeminiGenerateResult {
    data class Success(val text: String) : GeminiGenerateResult
    data class Failure(val error: GeminiApiError) : GeminiGenerateResult
}

sealed interface GeminiTestResult {
    data class Success(val latencyMs: Long) : GeminiTestResult
    data class Failure(val error: GeminiApiError) : GeminiTestResult
}

/**
 * Lightweight zero-dependency HTTPS client for Gemini REST API.
 * - Uses x-goog-api-key header authentication only (never query strings).
 * - Never hardcodes any model ID.
 * - Never logs API keys, prompts, images, or user financial records.
 */
object GeminiApiClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    private const val CONNECT_TIMEOUT_MS = 60_000
    private const val READ_TIMEOUT_MS = 90_000
    private const val MAX_MODEL_PAGES = 5
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    private val SAFE_MODEL_ID_REGEX = Regex("^[A-Za-z0-9._-]+$")
    private val QUERY_KEY_REDACT_REGEX = Regex("(?i)(key=)[^&\\s\"']+")

    private data class RawHttpResponse(
        val code: Int,
        val body: String
    )

    suspend fun fetchAvailableModels(apiKey: String): GeminiModelsResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return GeminiModelsResult.Failure(GeminiApiError.MissingApiKey)

        return withContext(Dispatchers.IO) {
            val collected = linkedMapOf<String, GeminiModelOption>()
            var pageToken: String? = null
            var pages = 0

            while (pages < MAX_MODEL_PAGES) {
                pages++
                val urlStr = if (pageToken.isNullOrBlank()) {
                    "$BASE_URL/models"
                } else {
                    val encoded = URLEncoder.encode(pageToken, "UTF-8")
                    "$BASE_URL/models?pageToken=$encoded"
                }

                val response = try {
                    executeHttpRequest(
                        urlString = urlStr,
                        method = "GET",
                        apiKey = cleanKey,
                        jsonBody = null
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: UnknownHostException) {
                    return@withContext GeminiModelsResult.Failure(GeminiApiError.NetworkUnavailable)
                } catch (_: SocketTimeoutException) {
                    return@withContext GeminiModelsResult.Failure(GeminiApiError.Timeout)
                } catch (e: IOException) {
                    return@withContext GeminiModelsResult.Failure(
                        GeminiApiError.Generic(redactSecret(e.message ?: "Network error", cleanKey))
                    )
                } catch (e: Exception) {
                    return@withContext GeminiModelsResult.Failure(
                        GeminiApiError.Generic(redactSecret(e.message ?: "Unexpected error", cleanKey))
                    )
                }

                if (response.code !in 200..299) {
                    return@withContext GeminiModelsResult.Failure(mapHttpFailure(response.code, response.body, cleanKey))
                }

                val json = runCatching { JSONObject(response.body) }.getOrNull()
                    ?: return@withContext GeminiModelsResult.Failure(
                        GeminiApiError.Generic("Invalid model list response from server.")
                    )

                val modelsArr = json.optJSONArray("models")
                if (modelsArr != null) {
                    for (i in 0 until modelsArr.length()) {
                        val obj = modelsArr.optJSONObject(i) ?: continue
                        val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                        var supportsGenerateContent = false
                        for (m in 0 until methods.length()) {
                            if (methods.optString(m) == "generateContent") {
                                supportsGenerateContent = true
                                break
                            }
                        }
                        if (!supportsGenerateContent) continue
                        val rawName = obj.optString("name", "")
                        val cleanId = GeminiAiConfigStore.sanitizeModelId(rawName)
                        if (cleanId.isEmpty()) continue
                        val displayName = obj.optString("displayName", cleanId).trim().ifBlank { cleanId }
                        collected[cleanId] = GeminiModelOption(id = cleanId, displayName = displayName)
                    }
                }

                pageToken = json.optString("nextPageToken", "").takeIf { it.isNotBlank() }
                if (pageToken == null) break
            }

            val sorted = collected.values.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
            )
            GeminiModelsResult.Success(sorted)
        }
    }

    suspend fun generateImportJson(
        apiKey: String,
        modelId: String,
        promptText: String,
        attachedImageBase64: String? = null,
        attachedMimeType: String = "image/jpeg"
    ): GeminiGenerateResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return GeminiGenerateResult.Failure(GeminiApiError.MissingApiKey)
        val cleanModelId = GeminiAiConfigStore.sanitizeModelId(modelId)
        if (cleanModelId.isEmpty()) return GeminiGenerateResult.Failure(GeminiApiError.MissingModel)
        if (!SAFE_MODEL_ID_REGEX.matches(cleanModelId)) {
            return GeminiGenerateResult.Failure(GeminiApiError.InvalidModelId)
        }

        return withContext(Dispatchers.IO) {
            val firstResult = runGenerateCall(
                apiKey = cleanKey,
                cleanModelId = cleanModelId,
                promptText = promptText,
                attachedImageBase64 = attachedImageBase64,
                attachedMimeType = attachedMimeType,
                includeJsonMimeType = true
            )

            // Retry once without responseMimeType if the selected model rejects JSON mode with HTTP 400
            if (firstResult is GeminiGenerateResult.Failure) {
                val err = firstResult.error
                if (err is GeminiApiError.HttpError && err.code == 400 && isJsonModeUnsupportedError(err.serverMessage)) {
                    return@withContext runGenerateCall(
                        apiKey = cleanKey,
                        cleanModelId = cleanModelId,
                        promptText = promptText,
                        attachedImageBase64 = attachedImageBase64,
                        attachedMimeType = attachedMimeType,
                        includeJsonMimeType = false,
                        temperature = 0.1
                    )
                }
            }
            firstResult
        }
    }

    suspend fun generateAssistantReply(
        apiKey: String,
        modelId: String,
        promptText: String,
        attachedImageBase64: String? = null,
        attachedMimeType: String = "image/jpeg"
    ): GeminiGenerateResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return GeminiGenerateResult.Failure(GeminiApiError.MissingApiKey)
        val cleanModelId = GeminiAiConfigStore.sanitizeModelId(modelId)
        if (cleanModelId.isEmpty()) return GeminiGenerateResult.Failure(GeminiApiError.MissingModel)
        if (!SAFE_MODEL_ID_REGEX.matches(cleanModelId)) {
            return GeminiGenerateResult.Failure(GeminiApiError.InvalidModelId)
        }

        return withContext(Dispatchers.IO) {
            val firstResult = runGenerateCall(
                apiKey = cleanKey,
                cleanModelId = cleanModelId,
                promptText = promptText,
                attachedImageBase64 = attachedImageBase64,
                attachedMimeType = attachedMimeType,
                includeJsonMimeType = true,
                temperature = 0.2
            )

            // Retry once without responseMimeType if the selected model rejects JSON mode with HTTP 400
            if (firstResult is GeminiGenerateResult.Failure) {
                val err = firstResult.error
                if (err is GeminiApiError.HttpError && err.code == 400 && isJsonModeUnsupportedError(err.serverMessage)) {
                    return@withContext runGenerateCall(
                        apiKey = cleanKey,
                        cleanModelId = cleanModelId,
                        promptText = promptText,
                        attachedImageBase64 = attachedImageBase64,
                        attachedMimeType = attachedMimeType,
                        includeJsonMimeType = false,
                        temperature = 0.2
                    )
                }
            }
            firstResult
        }
    }

    suspend fun generateStatementJson(
        apiKey: String,
        modelId: String,
        promptText: String,
        attachedImages: List<Pair<String, String>> = emptyList(), // (base64, mimeType)
        fallbackModelId: String? = null
    ): GeminiGenerateResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return GeminiGenerateResult.Failure(GeminiApiError.MissingApiKey)
        val cleanModelId = GeminiAiConfigStore.sanitizeModelId(modelId)
        if (cleanModelId.isEmpty()) return GeminiGenerateResult.Failure(GeminiApiError.MissingModel)
        if (!SAFE_MODEL_ID_REGEX.matches(cleanModelId)) {
            return GeminiGenerateResult.Failure(GeminiApiError.InvalidModelId)
        }

        val firstImg = attachedImages.firstOrNull()
        val extraImgs = if (attachedImages.size > 1) attachedImages.drop(1) else emptyList()

        return withContext(Dispatchers.IO) {
            suspend fun callModel(targetModel: String): GeminiGenerateResult {
                val res = runGenerateCall(
                    apiKey = cleanKey,
                    cleanModelId = targetModel,
                    promptText = promptText,
                    attachedImageBase64 = firstImg?.first,
                    attachedMimeType = firstImg?.second ?: "image/jpeg",
                    additionalImages = extraImgs,
                    includeJsonMimeType = true,
                    temperature = 0.1
                )
                if (res is GeminiGenerateResult.Failure) {
                    val err = res.error
                    if (err is GeminiApiError.HttpError && err.code == 400 && isJsonModeUnsupportedError(err.serverMessage)) {
                        return runGenerateCall(
                            apiKey = cleanKey,
                            cleanModelId = targetModel,
                            promptText = promptText,
                            attachedImageBase64 = firstImg?.first,
                            attachedMimeType = firstImg?.second ?: "image/jpeg",
                            additionalImages = extraImgs,
                            includeJsonMimeType = false,
                            temperature = 0.1
                        )
                    }
                }
                return res
            }

            val firstResult = callModel(cleanModelId)
            val cleanFallback = fallbackModelId?.let(GeminiAiConfigStore::sanitizeModelId).orEmpty()
            if (firstResult is GeminiGenerateResult.Failure &&
                firstResult.error is GeminiApiError.HttpError &&
                firstResult.error.code == 503 &&
                cleanFallback.isNotEmpty() &&
                cleanFallback != cleanModelId &&
                SAFE_MODEL_ID_REGEX.matches(cleanFallback)
            ) {
                return@withContext callModel(cleanFallback)
            }
            firstResult
        }
    }

    suspend fun testConnection(
        apiKey: String,
        modelId: String
    ): GeminiTestResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return GeminiTestResult.Failure(GeminiApiError.MissingApiKey)
        val cleanModelId = GeminiAiConfigStore.sanitizeModelId(modelId)
        if (cleanModelId.isEmpty()) return GeminiTestResult.Failure(GeminiApiError.MissingModel)
        if (!SAFE_MODEL_ID_REGEX.matches(cleanModelId)) {
            return GeminiTestResult.Failure(GeminiApiError.InvalidModelId)
        }

        val startMs = System.currentTimeMillis()
        val result = generateImportJson(
            apiKey = cleanKey,
            modelId = cleanModelId,
            promptText = "Reply strictly with {\"ok\":true}"
        )
        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        return when (result) {
            is GeminiGenerateResult.Success -> GeminiTestResult.Success(elapsedMs)
            is GeminiGenerateResult.Failure -> GeminiTestResult.Failure(result.error)
        }
    }

    private suspend fun runGenerateCall(
        apiKey: String,
        cleanModelId: String,
        promptText: String,
        attachedImageBase64: String?,
        attachedMimeType: String,
        includeJsonMimeType: Boolean,
        temperature: Double = 0.1,
        additionalImages: List<Pair<String, String>> = emptyList()
    ): GeminiGenerateResult {
        val urlStr = "$BASE_URL/models/$cleanModelId:generateContent"
        val parts = JSONArray().apply {
            put(JSONObject().put("text", promptText))
            if (!attachedImageBase64.isNullOrBlank()) {
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", attachedMimeType.ifBlank { "image/jpeg" })
                            .put("data", attachedImageBase64)
                    )
                )
            }
            additionalImages.forEach { (b64, mime) ->
                if (b64.isNotBlank()) {
                    put(
                        JSONObject().put(
                            "inline_data",
                            JSONObject()
                                .put("mime_type", mime.ifBlank { "image/jpeg" })
                                .put("data", b64)
                        )
                    )
                }
            }
        }
        val genConfig = JSONObject().apply {
            put("temperature", temperature)
            if (includeJsonMimeType) {
                put("responseMimeType", "application/json")
            }
        }
        val payload = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", genConfig)

        val response = try {
            executeHttpRequest(
                urlString = urlStr,
                method = "POST",
                apiKey = apiKey,
                jsonBody = payload.toString()
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: UnknownHostException) {
            return GeminiGenerateResult.Failure(GeminiApiError.NetworkUnavailable)
        } catch (_: SocketTimeoutException) {
            return GeminiGenerateResult.Failure(GeminiApiError.Timeout)
        } catch (e: IOException) {
            return GeminiGenerateResult.Failure(
                GeminiApiError.Generic(redactSecret(e.message ?: "Network error", apiKey))
            )
        } catch (e: Exception) {
            return GeminiGenerateResult.Failure(
                GeminiApiError.Generic(redactSecret(e.message ?: "Unexpected error", apiKey))
            )
        }

        if (response.code !in 200..299) {
            return GeminiGenerateResult.Failure(mapHttpFailure(response.code, response.body, apiKey))
        }

        return parseGenerateResponse(response.body)
    }

    private fun parseGenerateResponse(body: String): GeminiGenerateResult {
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return GeminiGenerateResult.Failure(GeminiApiError.Generic("Invalid response format from server."))

        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val promptFeedback = json.optJSONObject("promptFeedback")
            val blockReason = promptFeedback?.optString("blockReason", "").orEmpty().ifBlank { "NO_CANDIDATES" }
            return GeminiGenerateResult.Failure(GeminiApiError.BlockedOrEmpty(blockReason))
        }

        val first = candidates.optJSONObject(0)
            ?: return GeminiGenerateResult.Failure(GeminiApiError.BlockedOrEmpty("EMPTY_CANDIDATE"))

        val finishReason = first.optString("finishReason", "").trim()
        val partsArr = first.optJSONObject("content")?.optJSONArray("parts")
        val combinedText = buildString {
            if (partsArr != null) {
                for (i in 0 until partsArr.length()) {
                    val part = partsArr.optJSONObject(i) ?: continue
                    val t = part.optString("text", "")
                    if (t.isNotEmpty()) append(t)
                }
            }
        }

        if (finishReason.equals("MAX_TOKENS", ignoreCase = true)) {
            return GeminiGenerateResult.Failure(GeminiApiError.MaxTokens(combinedText))
        }
        if (finishReason.equals("SAFETY", ignoreCase = true) ||
            finishReason.equals("BLOCKLIST", ignoreCase = true) ||
            finishReason.equals("RECITATION", ignoreCase = true) ||
            finishReason.equals("PROHIBITED_CONTENT", ignoreCase = true)
        ) {
            return GeminiGenerateResult.Failure(GeminiApiError.BlockedOrEmpty(finishReason))
        }
        if (combinedText.isBlank()) {
            val reason = finishReason.ifBlank { "EMPTY_RESPONSE" }
            return GeminiGenerateResult.Failure(GeminiApiError.BlockedOrEmpty(reason))
        }

        return GeminiGenerateResult.Success(combinedText)
    }

    private suspend fun executeHttpRequest(
        urlString: String,
        method: String,
        apiKey: String,
        jsonBody: String?
    ): RawHttpResponse {
        val connRef = AtomicReference<HttpURLConnection?>(null)
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                val active = connRef.getAndSet(null)
                if (active != null) {
                    Thread { runCatching { active.disconnect() } }.apply {
                        isDaemon = true
                        start()
                    }
                }
            }

            var conn: HttpURLConnection? = null
            try {
                conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    useCaches = false
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey)
                    if (jsonBody != null) {
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    }
                }
                connRef.set(conn)

                if (jsonBody != null) {
                    val bytes = jsonBody.toByteArray(Charsets.UTF_8)
                    conn.setFixedLengthStreamingMode(bytes.size)
                    conn.outputStream.use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.use { input ->
                    val buffer = ByteArray(8192)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (total < MAX_RESPONSE_BYTES) {
                        val read = input.read(buffer, 0, minOf(buffer.size, MAX_RESPONSE_BYTES - total))
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        total += read
                    }
                    out.toString(Charsets.UTF_8.name())
                }.orEmpty()

                if (cont.isActive) {
                    cont.resume(RawHttpResponse(code = code, body = body))
                }
            } catch (t: Throwable) {
                if (cont.isActive) {
                    cont.resumeWith(Result.failure(t))
                }
            } finally {
                connRef.set(null)
                runCatching { conn?.disconnect() }
            }
        }
    }

    private fun mapHttpFailure(code: Int, rawBody: String, apiKey: String): GeminiApiError {
        if (code == 429) return GeminiApiError.RateLimited
        val parsedMsg = extractServerErrorMessage(rawBody)
        val redacted = parsedMsg?.let { redactSecret(it, apiKey) }?.take(360)
        return GeminiApiError.HttpError(code = code, serverMessage = redacted)
    }

    private fun extractServerErrorMessage(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        return runCatching {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message", "")?.trim()?.takeIf { it.isNotEmpty() }
                ?: rawBody.trim().take(240).takeIf { it.isNotEmpty() }
        }.getOrElse {
            rawBody.trim().take(240).takeIf { it.isNotEmpty() }
        }
    }

    private fun isJsonModeUnsupportedError(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val lower = message.lowercase(Locale.ROOT)
        return lower.contains("responsemimetype") ||
            lower.contains("response_mime_type") ||
            lower.contains("json mode") ||
            lower.contains("application/json")
    }

    private fun redactSecret(input: String, apiKey: String): String {
        var out = input
        val cleanKey = apiKey.trim()
        if (cleanKey.length >= 6) {
            out = out.replace(cleanKey, "[redacted]")
        }
        out = QUERY_KEY_REDACT_REGEX.replace(out, "$1[redacted]")
        return out
    }
}
