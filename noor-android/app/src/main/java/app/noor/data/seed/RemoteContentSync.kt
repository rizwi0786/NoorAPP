package app.noor.data.seed

import app.noor.BuildConfig
import app.noor.data.db.NoorDatabase
import app.noor.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads reviewed content published by the Review Portal's GitHub Action (GitHub Pages), so
 * newly approved records reach users without an app update.
 *
 * Safety:
 *  - Only the HTTPS feed configured at build time (gradle property `noor.contentFeedUrl`).
 *  - version.json first; the full file is downloaded only if its contentVersion is newer than
 *    what is installed, and must match the SHA-256 and size published in version.json.
 *  - Each record is hash-checked by [ContentSeeder] (mismatch → never displayed), and release
 *    builds still show VERIFIED records only.
 *  - A feed with far fewer records than installed is refused (a broken feed can't wipe content).
 */
@Singleton
class RemoteContentSync @Inject constructor(
    private val seeder: ContentSeeder,
    private val settings: SettingsRepository,
    private val db: NoorDatabase,
) {
    enum class Result { DISABLED, UP_TO_DATE, UPDATED, FAILED }

    @Serializable
    private data class Version(val schema: Int, val contentVersion: Int, val sha256: String, val bytes: Long)

    private val json = Json { ignoreUnknownKeys = true }

    val feedUrl: String get() = BuildConfig.CONTENT_FEED_URL.trimEnd('/')
    val enabled: Boolean get() = feedUrl.startsWith("https://")

    suspend fun sync(): Result = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext Result.DISABLED
        runCatching {
            seeder.seedIfNeeded() // bundled content first, so versions compare correctly
            val v = json.decodeFromString<Version>(fetch("$feedUrl/version.json", 64 * 1024) ?: return@runCatching Result.FAILED)
            if (v.schema != 1) return@runCatching Result.FAILED
            if (v.contentVersion <= settings.seededContentVersion()) return@runCatching Result.UP_TO_DATE
            if (v.bytes > MAX_BYTES) return@runCatching Result.FAILED
            val body = fetch("$feedUrl/noor_content.json", MAX_BYTES) ?: return@runCatching Result.FAILED
            val bytes = body.toByteArray(Charsets.UTF_8)
            if (bytes.size.toLong() != v.bytes || sha256Hex(bytes) != v.sha256) return@runCatching Result.FAILED
            val file = json.decodeFromString<AssetContentFile>(body)
            if (file.schema != 1 || file.contentVersion != v.contentVersion) return@runCatching Result.FAILED
            val installed = db.contentDao().count()
            if (file.items.size < installed * 9 / 10) return@runCatching Result.FAILED
            if (seeder.importRemote(file)) Result.UPDATED else Result.UP_TO_DATE
        }.getOrDefault(Result.FAILED)
    }

    private fun fetch(url: String, limit: Long): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 30_000
        c.instanceFollowRedirects = true
        c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-cache")
        return try {
            if (c.responseCode != 200) return null
            val out = java.io.ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > limit) return null
                }
            }
            out.toString(Charsets.UTF_8.name())
        } finally {
            c.disconnect()
        }
    }

    private fun sha256Hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private companion object { const val MAX_BYTES = 12L * 1024 * 1024 }
}
