package com.readen.reader.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class CatalogItem(
    val id: String,
    val title: String,
    val author: String?,
    val version: String,
    val downloadUrl: String,
    val sha256: String,
    val sizeBytes: Long,
)

data class ReleaseCheckResult(
    val currentVersion: String,
    val latestTag: String,
    val hasUpdate: Boolean,
    val htmlUrl: String,
)

object CatalogClient {
    const val BOOKS_CATALOG_URL =
        "https://raw.githubusercontent.com/MisterPlayer37/READEN/refs/heads/main/catalog/v1/books.json"
    const val THEMES_CATALOG_URL =
        "https://raw.githubusercontent.com/MisterPlayer37/READEN/refs/heads/main/catalog/v1/themes.json"
    const val RELEASES_LATEST_URL =
        "https://api.github.com/repos/MisterPlayer37/READEN/releases/latest"

    suspend fun fetchCatalog(url: String): List<CatalogItem> = withContext(Dispatchers.IO) {
        val raw = httpGetBytes(url).toString(Charsets.UTF_8)
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("items") ?: return@withContext emptyList()
        val out = mutableListOf<CatalogItem>()
        for (i in 0 until arr.length()) {
            val it = arr.getJSONObject(i)
            out.add(
                CatalogItem(
                    id = it.getString("id"),
                    title = it.getString("title"),
                    author = it.optString("author").takeIf { s -> s.isNotBlank() },
                    version = it.getString("version"),
                    downloadUrl = it.getString("download_url"),
                    sha256 = it.getString("sha256").lowercase(),
                    sizeBytes = it.getLong("size_bytes"),
                )
            )
        }
        out
    }

    suspend fun downloadVerified(url: String, expectedSha256: String): ByteArray =
        withContext(Dispatchers.IO) {
            val bytes = httpGetBytes(url)
            val actual = sha256Hex(bytes)
            if (!actual.equals(expectedSha256.trim(), ignoreCase = true)) {
                throw IllegalStateException(
                    "Falha na verificação SHA-256 (esperado ${expectedSha256.take(10)}..., obtido ${actual.take(10)}...)"
                )
            }
            bytes
        }

    suspend fun checkLatestRelease(currentVersion: String): ReleaseCheckResult =
        withContext(Dispatchers.IO) {
            val raw = httpGetBytes(
                RELEASES_LATEST_URL,
                accept = "application/vnd.github+json",
            ).toString(Charsets.UTF_8)
            val obj = JSONObject(raw)
            val latestTag = obj.optString("tag_name", "").ifBlank { "unknown" }
            val htmlUrl = obj.optString(
                "html_url",
                "https://github.com/MisterPlayer37/READEN/releases",
            )
            val normCur = currentVersion.trim().removePrefix("v")
            val normLat = latestTag.trim().removePrefix("v")
            val hasUpdate = normLat.isNotEmpty() && normLat != "unknown" && normLat != normCur
            ReleaseCheckResult(
                currentVersion = currentVersion,
                latestTag = latestTag,
                hasUpdate = hasUpdate,
                htmlUrl = htmlUrl,
            )
        }

    private fun httpGetBytes(urlStr: String, accept: String? = null): ByteArray {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "READEN-Android")
            if (accept != null) setRequestProperty("Accept", accept)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code ao acessar servidor")
            }
            val buf = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val chunk = ByteArray(8192)
                while (true) {
                    val n = input.read(chunk)
                    if (n <= 0) break
                    buf.write(chunk, 0, n)
                }
            }
            return buf.toByteArray()
        } finally {
            conn.disconnect()
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
