package com.nuvio.tv.livetv.data

import com.nuvio.tv.livetv.model.PlaylistSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * Network boundary for user-configured M3U / Xtream sources.
 * The channel parser and database remain separate. Never include request URLs or
 * provider response bodies in UI errors, since they can contain account credentials.
 */
internal class IptvProviderClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .build()
) {
    internal data class ImportResult(
        val channelList: M3uPlaylist,
        val guideUrls: List<String>,
        val serverTimezone: String? = null,
    )

    internal class ProviderError(message: String) : Exception(message)
    private class LoginError(message: String) : Exception(message)

    suspend fun load(source: PlaylistSource, scratchDir: File): ImportResult =
        withContext(Dispatchers.IO) {
            require(!source.isStalker && !source.isAddon) { "Unsupported source type for this client" }
            try {
                if (source.isXtream) {
                    try {
                        loadXtream(source, scratchDir)
                    } catch (e: LoginError) {
                        throw e
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        loadM3u(source)
                    }
                } else loadM3u(source)
            } catch (e: CancellationException) {
                throw e
            } catch (e: LoginError) {
                throw ProviderError(e.message ?: "Provider login failed")
            } catch (e: ProviderError) {
                throw e
            } catch (_: Exception) {
                throw ProviderError("Unable to read the provider's channel list")
            }
        }

    /**
     * A bounded current/next guide preview using the imported XMLTV parser.
     * Only exact playlist tvg-ids are matched; never guess by channel name.
     */
    suspend fun loadGuide(source: PlaylistSource, urls: List<String>, ids: Set<String>,
                          now: Long = System.currentTimeMillis()): Map<String, List<com.nuvio.tv.livetv.model.EpgProgram>> =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty() || urls.isEmpty()) return@withContext emptyMap()
            val result = LinkedHashMap<String, List<com.nuvio.tv.livetv.model.EpgProgram>>()
            var successful = false
            for (link in urls.distinct().take(8)) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                try {
                    val parsed = request(source, url(link)) { body ->
                        decoded(body.byteStream()).use { stream ->
                            XmltvParser.parse(stream, now, now + 12 * 3_600_000L,
                                keepUnlisted = { it in ids }) { ids }
                        }
                    }
                    if (parsed.error == null || parsed.programs.isNotEmpty()) {
                        successful = true
                        for ((id, programs) in parsed.programs) {
                            if (id !in result && programs.isNotEmpty()) {
                                result[id] = programs.take(64)
                            }
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Try the next supplied guide without logging credentials. */ }
            }
            if (!successful) throw ProviderError("Unable to read the programme guide")
            result
        }

    private fun loadM3u(source: PlaylistSource): ImportResult {
        val list = request(source, url(source.resolvedUrl())) { body ->
            decoded(body.byteStream()).bufferedReader().use(::readLive)
        }
        return ImportResult(list, (list.epgUrls + listOfNotNull(source.xtreamEpgUrl())).distinct())
    }

    private fun loadXtream(source: PlaylistSource, scratchDir: File): ImportResult {
        if (source.xtreamUsername.isBlank() || source.xtreamPassword.isBlank()) {
            throw LoginError("Username and password are required")
        }
        val api = url(source.xtreamApiUrl())
        fun action(name: String) = api.newBuilder().addQueryParameter("action", name).build()
        val info = request(source, api) { JSONObject(it.string()) }
        val user = info.optJSONObject("user_info") ?: throw ProviderError("Invalid provider account response")
        if (user.optString("auth") in setOf("0", "false")) throw LoginError("Provider rejected the login")
        if (user.optString("status").let { it.isNotBlank() && !it.equals("Active", true) }) {
            throw LoginError("Provider account is not active")
        }
        val expires = user.optString("exp_date").toLongOrNull()
        if (expires != null && expires > 0 && expires < System.currentTimeMillis() / 1000) {
            throw LoginError("Provider account has expired")
        }
        val allowed = user.optJSONArray("allowed_output_formats")?.let { arr ->
            (0 until arr.length()).map { arr.optString(it).lowercase() }.toSet()
        }.orEmpty()
        val categories: Map<String, String> = try {
            request(source, action("get_live_categories")) { body ->
                val arr = JSONArray(body.string())
                buildMap<String, String> {
                    for (i in 0 until arr.length()) {
                        val row = arr.optJSONObject(i) ?: continue
                        put(row.optString("category_id"), row.optString("category_name"))
                    }
                }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyMap<String, String>() }

        scratchDir.mkdirs()
        val temp = File.createTempFile("iptv-", ".m3u", scratchDir)
        try {
            request(source, action("get_live_streams")) { body ->
                temp.bufferedWriter().use { writer ->
                    XtreamPlaylistReader.write(source, body.charStream(), writer, categories, allowed)
                }
            }
            val list = temp.bufferedReader().use(::readLive)
            return ImportResult(list, listOfNotNull(source.xtreamEpgUrl()),
                ZoneFinder.fromServerInfo(info.optJSONObject("server_info"))?.first)
        } finally { temp.delete() }
    }

    private fun readLive(reader: java.io.BufferedReader): M3uPlaylist {
        val list = M3uParser.parse(reader) { PlaylistLinks.classify(it) == PlaylistLinks.Kind.VOD }
        if (list.entries.isEmpty()) throw ProviderError("No live channels found in the playlist")
        return list
    }

    private fun url(raw: String): HttpUrl = raw.toHttpUrlOrNull()
        ?: throw ProviderError("Enter a valid HTTP or HTTPS provider address")

    private fun <T> request(source: PlaylistSource, url: HttpUrl, consume: (ResponseBody) -> T): T {
        val req = Request.Builder().url(url)
            .header("User-Agent", source.effectiveUserAgent.ifBlank { "NuvioArcIPTV" }).build()
        return http.newCall(req).execute().use { response ->
            if (!response.isSuccessful) throw ProviderError("Provider request failed (HTTP ${response.code})")
            consume(response.body ?: throw ProviderError("Empty provider response"))
        }
    }

    private fun decoded(input: InputStream): InputStream {
        val buffered = BufferedInputStream(input)
        buffered.mark(2)
        val first = buffered.read()
        val second = buffered.read()
        buffered.reset()
        return if (first == 0x1f && second == 0x8b) GZIPInputStream(buffered) else buffered
    }
}
