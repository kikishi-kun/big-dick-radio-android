package com.example.update

import android.content.Context
import com.example.auth.SupabaseAuthManager
import com.example.data.HttpAuthException
import com.example.data.SupabaseConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

object AppUpdateClient {
    const val DEFAULT_UPDATE_BASE_URL = "https://big-dick-radio.ai.studio"
    const val APK_INFO_PATH = "/api/apk/info"
    const val DEFAULT_APK_DOWNLOAD_PATH = "/api/apk/latest"

    private const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
    private val APK_ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val UNSAFE_FILENAME_CHARS = Regex("[^A-Za-z0-9._-]")

    private val infoHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val downloadHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.MINUTES)
            .build()
    }

    fun resolveUpdateBaseUrl(rawUrl: String?): String =
        SupabaseConfig.normalizeWebUrl(rawUrl) ?: DEFAULT_UPDATE_BASE_URL

    fun resolveUpdateBaseUrl(context: Context): String =
        resolveUpdateBaseUrl(SupabaseConfig.getSyncedWebUrl(context))

    internal fun resolveSafeDownloadUrl(baseUrl: String, rawDownloadUrl: String?): String? {
        val normalizedBase = baseUrl.trim().trimEnd('/')
        if (!SupabaseConfig.isSafeBaseUrl(normalizedBase)) return null
        val baseUri = runCatching { URI(normalizedBase) }.getOrNull() ?: return null
        val baseHost = baseUri.host?.lowercase(Locale.US) ?: return null
        val baseScheme = baseUri.scheme?.lowercase(Locale.US) ?: return null
        val basePort = effectivePort(baseScheme, baseUri.port)

        val candidate = rawDownloadUrl?.trim()?.takeIf { it.isNotBlank() } ?: DEFAULT_APK_DOWNLOAD_PATH
        if (candidate.contains("..") || candidate.contains("\\")) return null

        return when {
            candidate.startsWith("https://", ignoreCase = true) ||
                candidate.startsWith("http://", ignoreCase = true) -> {
                val targetUri = runCatching { URI(candidate) }.getOrNull() ?: return null
                if (targetUri.rawUserInfo != null) return null
                val targetHost = targetUri.host?.lowercase(Locale.US) ?: return null
                val targetScheme = targetUri.scheme?.lowercase(Locale.US) ?: return null
                val targetPort = effectivePort(targetScheme, targetUri.port)
                if (targetHost != baseHost || targetPort != basePort) return null
                if (targetScheme == "http" && !isLoopbackHost(targetHost)) return null
                if (targetScheme != "https" && targetScheme != "http") return null
                val rawPath = targetUri.rawPath?.takeIf { it.isNotBlank() } ?: DEFAULT_APK_DOWNLOAD_PATH
                if (rawPath.contains("..") || rawPath.contains("\\")) return null
                val querySuffix = targetUri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
                val authority = targetUri.rawAuthority ?: return null
                "$targetScheme://$authority$rawPath$querySuffix"
            }
            candidate.startsWith("//") || candidate.contains("://") -> null
            else -> {
                val path = if (candidate.startsWith("/")) candidate else "/$candidate"
                "$normalizedBase$path"
            }
        }
    }

    internal fun sanitizeApkFilename(raw: String?): String {
        val baseName = raw
            ?.replace('\\', '/')
            ?.substringAfterLast('/')
            ?.trim()
            .orEmpty()
        val cleaned = baseName
            .replace(UNSAFE_FILENAME_CHARS, "_")
            .trimStart('.')
            .take(120)
        if (cleaned.isBlank()) return "app-latest.apk"
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }

    fun parseManifest(json: JSONObject): ApkUpdateManifest = ApkUpdateManifest.fromJson(json)

    suspend fun fetchManifest(
        context: Context,
        baseUrl: String = resolveUpdateBaseUrl(context),
    ): Result<ApkUpdateManifest> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$baseUrl$APK_INFO_PATH"
                val raw = executeAuthenticatedGet(
                    context = context,
                    client = infoHttp,
                    url = url,
                    acceptHeader = "application/json",
                ) { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException("HTTP ${res.code}: ${body.ifBlank { res.message }}")
                    }
                    body
                }
                val json = if (raw.isBlank()) JSONObject() else JSONObject(raw)
                parseManifest(json)
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
        }

    suspend fun downloadApk(
        context: Context,
        manifest: ApkUpdateManifest,
        baseUrl: String = resolveUpdateBaseUrl(context),
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeUrl = resolveSafeDownloadUrl(baseUrl, manifest.downloadUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Refused unsafe APK download URL."))
        val updatesDir = ApkInstaller.updatesDir(context)
        val safeName = sanitizeApkFilename(manifest.filename)
        val targetFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.tmp")

        try {
            if (tempFile.exists()) tempFile.delete()
            val downloaded = executeAuthenticatedGet(
                context = context,
                client = downloadHttp,
                url = safeUrl,
                acceptHeader = "application/vnd.android.package-archive, application/octet-stream, */*",
            ) { res ->
                if (!res.isSuccessful) {
                    val errBody = res.body?.string().orEmpty()
                    throw IllegalStateException("HTTP ${res.code}: ${errBody.ifBlank { res.message }}")
                }
                val body = res.body ?: throw IllegalStateException("Empty APK response body.")
                val contentLength = body.contentLength()
                val totalBytes = when {
                    contentLength > 0L -> contentLength
                    manifest.sizeBytes != null && manifest.sizeBytes > 0L -> manifest.sizeBytes
                    else -> 0L
                }
                val headerBytes = ByteArray(APK_ZIP_MAGIC.size)
                var headerRead = 0
                var bytesReadTotal = 0L
                val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            if (headerRead < APK_ZIP_MAGIC.size) {
                                val toCopy = minOf(count, APK_ZIP_MAGIC.size - headerRead)
                                System.arraycopy(buffer, 0, headerBytes, headerRead, toCopy)
                                headerRead += toCopy
                            }
                            output.write(buffer, 0, count)
                            bytesReadTotal += count
                            onProgress(bytesReadTotal, totalBytes)
                        }
                        output.flush()
                    }
                }

                if (bytesReadTotal <= 0L || headerRead < APK_ZIP_MAGIC.size || !headerBytes.contentEquals(APK_ZIP_MAGIC)) {
                    throw IllegalStateException("Downloaded file is not a valid APK package.")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                ApkInstaller.cleanupCachedApks(context, keepFile = targetFile)
                targetFile
            }
            Result.success(downloaded)
        } catch (e: CancellationException) {
            runCatching { tempFile.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            Result.failure(e)
        }
    }

    private suspend fun <T> executeAuthenticatedGet(
        context: Context,
        client: OkHttpClient,
        url: String,
        acceptHeader: String,
        handleResponse: suspend (Response) -> T,
    ): T {
        fun buildCall(token: String) = client.newCall(
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", acceptHeader)
                .header("Cache-Control", "no-cache")
                .get()
                .build()
        )

        val token = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = false)
            ?: throw HttpAuthException(401, "Please sign in with Google first.")

        buildCall(token).execute().use { res ->
            if (res.code == 401) {
                val refreshed = SupabaseAuthManager.getFreshAccessToken(context, forceRefresh = true)
                    ?: throw HttpAuthException(401, "Session expired — please sign in again.")
                buildCall(refreshed).execute().use { retryRes ->
                    if (retryRes.code == 401 || retryRes.code == 403) {
                        throw HttpAuthException(retryRes.code, "Access denied.")
                    }
                    return handleResponse(retryRes)
                }
            }
            if (res.code == 403) {
                throw HttpAuthException(403, "Access denied.")
            }
            return handleResponse(res)
        }
    }

    private fun isLoopbackHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.US)
        return normalized == "localhost" || normalized == "127.0.0.1" || normalized == "10.0.2.2"
    }

    private fun effectivePort(scheme: String, port: Int): Int =
        if (port != -1) port else if (scheme == "https") 443 else 80
}
