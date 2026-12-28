package com.musiccli.android.sources

import com.musiccli.android.accounts.AccountProvider
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/** SoundCloud catalog and stream resolution adapted from the desktop client. */
internal class SoundCloudClient(
    private val token: () -> String?,
    private val http: OkHttpClient = SourceHttp.client,
) : StreamingSource {
    override val provider = AccountProvider.Soundcloud
    override val scheme = "sc"

    private val browserHttp = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Volatile private var userId: String? = null
    @Volatile private var userIdToken: String? = null

    private fun credential(): String? = token()?.trim()?.removePrefix("OAuth ")?.trim()?.takeIf { it.isNotEmpty() }

    private fun apiUrl(path: String, clientId: String, params: List<Pair<String, String>>): HttpUrl =
        API.toHttpUrl().newBuilder()
            .addPathSegments(path.trimStart('/'))
            .addQueryParameter("client_id", clientId)
            .apply { params.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build()

    private fun withClientId(url: HttpUrl, clientId: String): HttpUrl =
        if (url.queryParameterNames.any { it.equals("client_id", ignoreCase = true) }) url
        else url.newBuilder().addQueryParameter("client_id", clientId).build()

    private fun readBody(response: Response): String? {
        val source = response.body?.source() ?: return null
        return try {
            if (source.request(MAX_JSON + 1)) throw SourceException("SoundCloud прислал слишком большой ответ.")
            source.readUtf8()
        } catch (e: SourceException) {
            throw e
        } catch (_: IOException) {
            throw SourceException("Не удалось прочитать ответ SoundCloud.")
        }
    }

    private fun parseJson(body: String): Any? = try {
        JSONTokener(body.trimStart('\uFEFF')).nextValue()
    } catch (_: JSONException) {
        throw SourceException("Некорректный JSON-ответ SoundCloud.")
    }

    /** GETs an API path or trusted absolute URL, retrying once with a fresh client_id on 401/403. */
    private fun getValue(
        pathOrUrl: String,
        params: List<Pair<String, String>> = emptyList(),
        auth: Boolean = false,
        credential: String? = credential(),
    ): Any? {
        var attempt = 0
        while (attempt < 2) {
            val clientId = ensureClientId()
            val url = if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
                val parsed = pathOrUrl.toHttpUrlOrNull() ?: throw SourceException("Некорректная ссылка SoundCloud.")
                if (!trustedApi(parsed)) throw SourceException("Недоверенный адрес API SoundCloud.")
                withClientId(parsed, clientId)
            } else {
                apiUrl(pathOrUrl, clientId, params)
            }
            val builder = Request.Builder().url(url)
            if (auth && credential != null) builder.header("Authorization", "OAuth $credential")
            val response = try {
                http.newCall(builder.build()).execute()
            } catch (_: IOException) {
                throw SourceException("SoundCloud недоступен. Проверь интернет или VPN.")
            }
            try {
                val status = response.code
                if ((status == 401 || status == 403) && attempt == 0 && !auth) {
                    invalidateClientId()
                    attempt++
                    continue
                }
                if (status !in 200..299) throw SourceException(httpError(status))
                val body = readBody(response) ?: throw SourceException("SoundCloud прислал пустой ответ.")
                return parseJson(body)
            } finally {
                response.close()
            }
        }
        throw SourceException("SoundCloud отклонил запрос.")
    }

    private fun getJson(
        pathOrUrl: String,
        params: List<Pair<String, String>> = emptyList(),
        auth: Boolean = false,
        credential: String? = credential(),
    ): JSONObject = getValue(pathOrUrl, params, auth, credential) as? JSONObject
        ?: throw SourceException("Некорректный JSON-ответ SoundCloud.")

    private fun getWebText(url: String): String {
        val parsed = url.toHttpUrlOrNull()?.takeIf { it.scheme == "https" }
            ?: throw SourceException("Некорректная ссылка SoundCloud.")
        val request = Request.Builder().url(parsed)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val response = try {
            browserHttp.newCall(request).execute()
        } catch (_: IOException) {
            throw SourceException("SoundCloud недоступен. Проверь интернет или VPN.")
        }
        response.use {
            if (!it.isSuccessful) throw SourceException(httpError(it.code))
            val body = readBody(it) ?: throw SourceException("SoundCloud прислал пустой ответ.")
            return body.trimStart('\uFEFF')
        }
    }

    private fun ensureClientId(): String = sharedClientId ?: synchronized(LOCK) {
        sharedClientId ?: discoverClientId().also { sharedClientId = it }
    }

    private fun invalidateClientId() {
        synchronized(LOCK) { sharedClientId = null }
    }

    private fun discoverClientId(): String {
        val page = getWebText(WEB)
        findClientId(page)?.let { return it }
        var lastError: SourceException? = null
        for (script in extractAssetScripts(page).asReversed().take(16)) {
            try {
                findClientId(getWebText(script))?.let { return it }
            } catch (e: SourceException) {
                lastError = e
            }
        }
        throw lastError ?: SourceException("Не удалось получить client_id SoundCloud. Попробуй позже.")
    }

    private fun meId(credential: String): String {
        val value = getJson("/me", auth = true, credential = credential)
        return jsonId(value.opt("id")) ?: throw SourceException("SoundCloud вернул некорректный профиль.")
    }

    override fun validate(token: String) {
        val normalized = token.trim().removePrefix("OAuth ").trim()
        if (normalized.isEmpty()) throw SourceException("Вставь OAuth-токен SoundCloud.")
        val id = meId(normalized)
        userId = id
        userIdToken = normalized
    }

    private fun ensureUserId(): String {
        val cred = credential() ?: throw SourceException("SoundCloud: подключи аккаунт.")
        userId?.let { if (userIdToken == cred) return it }
        val id = meId(cred)
        userId = id
        userIdToken = cred
        return id
    }

    override fun search(query: String): List<SourceTrack> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        if (isSoundCloudUrl(q)) return resolveUrlTracks(q)
        val value = getJson(
            "/search/tracks",
            listOf("q" to q, "limit" to SEARCH_LIMIT.toString(), "linked_partitioning" to "1"),
        )
        return collectionTracks(value)
    }

    internal fun resolveUrlTracks(url: String): List<SourceTrack> {
        val value = getJson("/resolve", listOf("url" to url), auth = credential() != null)
        return parseResolved(value)
    }

    internal fun parseResolved(value: JSONObject): List<SourceTrack> = when (value.value("kind")) {
        "track" -> listOfNotNull(parseTrack(value))
        "playlist" -> extractPlaylistTracks(value)
        else -> throw SourceException("По этой ссылке SoundCloud не найдены треки.")
    }

    override fun collection(): List<SourceTrack> {
        if (credential() == null) throw SourceException("Для лайков SoundCloud войди в аккаунт.")
        val uid = ensureUserId()
        val tracks = mutableListOf<SourceTrack>()
        var href: String? = null
        for (page in 0 until MAX_PAGES) {
            val value = if (href == null) {
                getJson(
                    "/users/$uid/likes",
                    listOf("limit" to "200", "linked_partitioning" to "1"),
                    auth = true,
                )
            } else {
                getJson(href, auth = true)
            }
            tracks += parseLikeTracks(value)
            href = nextHref(value) ?: break
        }
        return dedupeTracks(tracks)
    }

    override fun playlists(): List<SourcePlaylist> {
        if (credential() == null) throw SourceException("Для коллекций SoundCloud войди в аккаунт.")
        val uid = ensureUserId()
        val params = listOf("limit" to "50", "linked_partitioning" to "1")
        val own = getJson("/users/$uid/playlists", params, auth = true).optJSONArray("collection").objects()
            .mapNotNull(::parsePlaylist)
        val liked = runCatching {
            getJson("/users/$uid/playlist_likes", params, auth = true).optJSONArray("collection").objects()
                .mapNotNull { entry -> entry.optJSONObject("playlist")?.let(::parsePlaylist) }
        }.getOrDefault(emptyList())
        return mergePlaylists(own, liked)
    }

    override fun playlist(id: String): List<SourceTrack> {
        if (!id.all { it in '0'..'9' } || id.isEmpty()) throw SourceException("Некорректный ID плейлиста SoundCloud.")
        val value = getJson("/playlists/$id", auth = credential() != null)
        return extractPlaylistTracks(value)
    }

    private fun extractPlaylistTracks(playlist: JSONObject): List<SourceTrack> {
        val rawTracks = playlist.optJSONArray("tracks").objects()
        val seen = HashSet<String>()
        val missing = mutableListOf<String>()
        for (entry in rawTracks) {
            if (isTrackStub(entry)) jsonId(entry.opt("id"))?.let { if (seen.add(it)) missing += it }
        }
        val hydrated = hydrateTracks(missing)
        return rawTracks.mapNotNull { entry ->
            jsonId(entry.opt("id"))?.let(hydrated::get) ?: parseTrack(entry)
        }
    }

    private fun hydrateTracks(ids: List<String>): Map<String, SourceTrack> {
        val map = HashMap<String, SourceTrack>()
        for (chunk in ids.chunked(50)) {
            val value = try {
                getValue("/tracks", listOf("ids" to chunk.joinToString(",")), auth = credential() != null)
            } catch (_: SourceException) {
                continue
            }
            for (entry in arrayOrCollection(value)) {
                parseTrack(entry)?.let { map[it.id] = it }
            }
        }
        return map
    }

    override fun recommendations(): List<SourceTrack> {
        val auth = credential() != null
        val mixed = runCatching { getJson("/mixed-selections", listOf("limit" to "20"), auth = auth) }.getOrNull()
        if (mixed != null) {
            val tracks = discoverTracks(mixed)
            if (tracks.isNotEmpty()) return tracks
        }
        val fallback = getJson(
            "/search/tracks",
            listOf(
                "q" to "music",
                "filter.created_at" to "last_month",
                "limit" to "40",
                "linked_partitioning" to "1",
            ),
        )
        return discoverTracks(fallback)
    }

    override fun resolve(id: String): ResolvedStream {
        val digits = id.filter { it in '0'..'9' }
        val trackId = digits.ifEmpty { id }
        if (trackId.isEmpty() || !trackId.all { it in '0'..'9' }) {
            throw SourceException("Некорректный ID трека SoundCloud.")
        }
        val track = getJson("/tracks/$trackId", auth = credential() != null)
        val trackAuth = track.value("track_authorization").orEmpty()
        val candidates = streamCandidates(track)
        if (candidates.isEmpty()) {
            throw SourceException("SoundCloud не отдал доступный поток для этого трека (возможно, DRM или Go+).")
        }
        var lastError: SourceException? = null
        for (candidate in candidates) {
            if (candidate.protocol != "progressive") continue
            try {
                val url = resolveTranscodingUrl(candidate.url, trackAuth)
                return ResolvedStream(url, mimeForExt(candidate.ext))
            } catch (e: SourceException) {
                lastError = e
            }
        }
        for (candidate in candidates) {
            if (candidate.protocol != "hls") continue
            try {
                val url = resolveTranscodingUrl(candidate.url, trackAuth)
                return ResolvedStream(url, HLS_MIME)
            } catch (e: SourceException) {
                lastError = e
            }
        }
        throw lastError ?: SourceException("Не удалось открыть поток SoundCloud.")
    }

    private fun resolveTranscodingUrl(transcodingUrl: String, trackAuth: String): String {
        val parsed = transcodingUrl.toHttpUrlOrNull() ?: throw SourceException("Некорректная ссылка потока SoundCloud.")
        if (!trustedApi(parsed)) throw SourceException("Недоверенный адрес потока SoundCloud.")
        val target = if (trackAuth.isNotEmpty()) {
            parsed.newBuilder().addQueryParameter("track_authorization", trackAuth).build()
        } else {
            parsed
        }
        val value = getJson(target.toString(), auth = credential() != null)
        return httpsUrl(value.value("url")) ?: throw SourceException("SoundCloud не вернул URL потока.")
    }

    internal data class Transcoding(val protocol: String, val url: String, val ext: String, val codec: String)

    companion object {
        private const val API = "https://api-v2.soundcloud.com"
        private const val WEB = "https://soundcloud.com/"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
        private const val SEARCH_LIMIT = 30
        private const val MAX_PAGES = 100
        private const val MAX_JSON = 8L * 1024 * 1024
        private val LOCK = Any()
        private val CLIENT_ID_RE = Regex("""client_id["']?\s*[:=]\s*["']([a-zA-Z0-9]{20,40})["']""")
        private val SCRIPT_SRC_RE = Regex("""https://a-v2\.sndcdn\.com/assets/[^\s"'<>]+\.js""")

        @Volatile private var sharedClientId: String? = null

        fun findClientId(source: String): String? =
            CLIENT_ID_RE.find(source)?.groupValues?.getOrNull(1)

        fun extractAssetScripts(html: String): List<String> =
            SCRIPT_SRC_RE.findAll(html).map { it.value }.toList()

        fun trustedApi(url: HttpUrl): Boolean =
            url.scheme == "https" &&
                url.host in setOf("api-v2.soundcloud.com", "api.soundcloud.com") &&
                url.port == 443 &&
                url.username.isEmpty() &&
                url.password.isEmpty()

        fun nextHref(value: JSONObject?): String? {
            val href = value?.value("next_href") ?: return null
            val url = href.toHttpUrlOrNull() ?: return null
            return if (trustedApi(url)) url.toString() else null
        }

        private fun jsonId(value: Any?): String? = when (value) {
            is Number -> value.toString()
            is String -> value.trim().takeIf { it.isNotEmpty() }
            else -> null
        }

        private fun durationMs(item: JSONObject): Long? {
            val raw = item.opt("full_duration") ?: item.opt("duration")
            val number = raw as? Number ?: return null
            val ms = number.toLong()
            return ms.takeIf { it >= 0 }
        }

        fun parseTrack(item: JSONObject?): SourceTrack? {
            if (item == null) return null
            val id = jsonId(item.opt("id")) ?: return null
            val title = item.value("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val user = item.optJSONObject("user")
            val artist = user?.value("username")?.trim()?.takeIf { it.isNotEmpty() } ?: "SoundCloud"
            val artworkRaw = item.value("artwork_url") ?: user?.value("avatar_url")
            val artwork = artworkRaw?.replace("-large.", "-t500x500.")?.let(::httpsUrl)
            val access = item.value("access")
            val blocked = item.optBoolean("blocked") || access == "blocked" || item.value("policy") == "BLOCK"
            return SourceTrack(
                id = id,
                title = title,
                artist = artist,
                artwork = artwork,
                durationMs = durationMs(item),
                available = !blocked,
            )
        }

        fun parsePlaylist(item: JSONObject?): SourcePlaylist? {
            if (item == null) return null
            val id = jsonId(item.opt("id")) ?: return null
            val title = item.value("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return SourcePlaylist(id, title)
        }

        fun mergePlaylists(own: List<SourcePlaylist>, liked: List<SourcePlaylist>): List<SourcePlaylist> {
            val seen = HashSet<String>()
            return (own + liked).filter { seen.add(it.id) }
        }

        fun dedupeTracks(tracks: List<SourceTrack>): List<SourceTrack> {
            val seen = HashSet<String>()
            return tracks.filter { seen.add(it.id) }
        }

        private val SOUNDCLOUD_HOSTS = setOf("soundcloud.com", "www.soundcloud.com", "m.soundcloud.com")

        fun isSoundCloudUrl(value: String): Boolean {
            val url = value.toHttpUrlOrNull() ?: return false
            return url.scheme in setOf("http", "https") && url.host in SOUNDCLOUD_HOSTS
        }

        fun parseLikeTracks(value: JSONObject?): List<SourceTrack> =
            value?.optJSONArray("collection").objects()
                .mapNotNull { entry -> entry.optJSONObject("track")?.let(::parseTrack) }

        private fun collectionTracks(value: JSONObject): List<SourceTrack> =
            value.optJSONArray("collection").objects().mapNotNull(::parseTrack)

        private fun arrayOrCollection(value: Any?): List<JSONObject> = when (value) {
            is JSONArray -> value.objects()
            is JSONObject -> value.optJSONArray("collection").objects()
            else -> emptyList()
        }

        private fun isTrackStub(entry: JSONObject): Boolean {
            val title = entry.value("title")?.trim()
            val artist = entry.optJSONObject("user")?.value("username")
            return title.isNullOrEmpty() || artist == null || durationMs(entry) == null
        }

        fun streamCandidates(track: JSONObject): List<Transcoding> {
            val transcodings = track.optJSONObject("media")?.optJSONArray("transcodings") ?: return emptyList()
            val out = mutableListOf<Transcoding>()
            for (entry in transcodings.objects()) {
                val url = entry.value("url") ?: continue
                val format = entry.optJSONObject("format")
                val protocol = format?.value("protocol").orEmpty()
                val mime = format?.value("mime_type").orEmpty().lowercase()
                if (entry.optBoolean("snipped") || "encrypted" in protocol) continue
                val (ext, codec) = when {
                    "mpeg" in mime -> "mp3" to "mp3"
                    "mp4" in mime || "aac" in mime -> "m4a" to "aac"
                    "ogg" in mime || "opus" in mime -> "ogg" to "opus"
                    else -> continue
                }
                if (protocol == "progressive" || protocol == "hls") {
                    out += Transcoding(protocol, url, ext, codec)
                }
            }
            return out.sortedBy { candidate ->
                when {
                    candidate.protocol == "progressive" && candidate.ext == "mp3" -> 0
                    candidate.protocol == "progressive" -> 1
                    candidate.protocol == "hls" && candidate.ext == "mp3" -> 2
                    candidate.protocol == "hls" && candidate.ext == "m4a" -> 3
                    else -> 4
                }
            }
        }

        fun discoverTracks(root: JSONObject?): List<SourceTrack> {
            val out = mutableListOf<SourceTrack>()
            fun collect(value: Any?, depth: Int) {
                if (depth == 0 || value == null) return
                when (value) {
                    is JSONArray -> for (index in 0 until value.length()) collect(value.opt(index), depth - 1)
                    is JSONObject -> {
                        val looksTrack = value.value("kind") == "track" || value.has("duration")
                        if (looksTrack) {
                            parseTrack(value)?.let {
                                out += it
                                return
                            }
                        }
                        for (key in listOf("collection", "track", "tracks", "playlist", "items")) {
                            value.opt(key)?.let { collect(it, depth - 1) }
                        }
                    }
                }
            }
            collect(root, 7)
            return dedupeTracks(out)
        }

        private fun mimeForExt(ext: String): String = when (ext) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            else -> "audio/mpeg"
        }

        private fun httpError(status: Int): String = when (status) {
            401, 403 -> "SoundCloud ограничил доступ. Проверь аккаунт или войди снова."
            404 -> "SoundCloud: трек или коллекция не найдены."
            429 -> "SoundCloud: слишком много запросов, попробуй чуть позже."
            else -> "SoundCloud: ошибка HTTP $status."
        }
    }
}
