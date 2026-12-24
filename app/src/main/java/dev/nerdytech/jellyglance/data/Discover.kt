package dev.nerdytech.jellyglance.data

import org.json.JSONArray
import org.json.JSONObject

/*
 * Seerr search, discover and requesting through JellyGlance (the /requests routes in routes/api.js,
 * classes/request-discover.js). These routes need a signed-in session.
 */

data class MediaItem(
    val sourceId: String, val mediaId: Int, val mediaType: String, val title: String, val year: String,
    val overview: String, val posterUrl: String?, val backdropUrl: String?, val rating: Double?,
    val availability: String, val requested: Boolean, val jellyfinItemId: String?,
) {
    val inLibrary: Boolean get() = availability == "Available"
    val badge: String? get() = when (availability) {
        "Available" -> "In library"; "Partially available" -> "Partly in library"
        "Pending" -> "Requested"; "Processing" -> "Processing"; else -> if (requested) "Requested" else null
    }
}

data class DiscoverRow(val key: String, val title: String, val kind: String, val mediaType: String)
data class Chip(val id: String, val name: String)
data class RowPage(val items: List<MediaItem>, val chips: List<Chip>, val hasMore: Boolean)
data class CastMember(val name: String, val character: String, val imageUrl: String?, val id: Int = 0)

/** A person's page (newer servers): who they are and what they've been in, each with their role. */
data class PersonDetail(
    val id: Int, val name: String, val biography: String, val birthday: String, val deathday: String,
    val placeOfBirth: String, val knownFor: String, val profileUrl: String?,
    val cast: List<Pair<MediaItem, String>>, val crew: List<Pair<MediaItem, String>>,
)

/** Who to open on a person page: enough to show a header before (or without) the full lookup. */
data class PersonRef(val sourceId: String, val id: Int, val name: String, val imageUrl: String?)
data class Season(val number: Int, val title: String, val episodes: Int, val airDate: String? = null) {
    /** "2026", or null when Seerr doesn't know. */
    val year: String? get() = airDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
    /** Hasn't aired yet (or has no date at all). */
    val upcoming: Boolean get() = airDate?.let { runCatching { java.time.LocalDate.parse(it.take(10)).isAfter(java.time.LocalDate.now()) }.getOrDefault(false) } ?: false
}

data class MediaDetail(
    val title: String, val year: String, val overview: String, val genres: List<String>, val runtime: Int,
    val ratings: Map<String, Double>, val cast: List<CastMember>, val availability: String, val jellyfinItemId: String?,
    val seasons: List<Season> = emptyList(), val releaseDate: String = "",
    val imdbId: String? = null, val tvdbId: String? = null, val openUrl: String? = null,
    // Newer servers only; empty otherwise.
    val tagline: String = "", val status: String = "", val networks: List<String> = emptyList(), val studios: List<String> = emptyList(),
    val creators: List<String> = emptyList(), val directors: List<String> = emptyList(), val writers: List<String> = emptyList(),
    val contentRating: String = "", val budget: Double? = null, val revenue: Double? = null,
    val nextAirDate: String = "", val lastAirDate: String = "", val keywords: List<String> = emptyList(), val collection: String = "",
)

data class Quota(val enabled: Boolean, val unlimited: Boolean, val movie: Use?, val tv: Use?) {
    data class Use(val used: Int, val limit: Int?, val days: Int)
}

class Discover(private val api: JellyGlanceApi) {
    private fun Map<*, *>.s(k: String) = when (val v = this[k]) { is String -> v; is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString(); else -> "" }
    private fun Map<*, *>.d(k: String) = (this[k] as? Double) ?: (this[k] as? String)?.toDoubleOrNull()
    private fun Map<*, *>.maps(k: String) = (this[k] as? List<*>)?.filterIsInstance<Map<*, *>>() ?: emptyList()

    private fun item(m: Map<*, *>) = MediaItem(
        sourceId = m.s("sourceId"), mediaId = m.d("mediaId")?.toInt() ?: 0, mediaType = m.s("mediaType"), title = m.s("title"),
        year = m.s("year"), overview = m.s("overview"), posterUrl = m.s("posterUrl").ifBlank { null },
        backdropUrl = m.s("backdropUrl").ifBlank { null }, rating = m.d("rating")?.takeIf { it > 0 },
        availability = m.s("availability"), requested = m["requested"] == true,
        jellyfinItemId = m.s("jellyfinItemId").ifBlank { null },
    )

    suspend fun search(query: String): List<MediaItem> =
        ((api.get("/api/requests/search?query=" + enc(query)) as? Map<*, *>)?.maps("results") ?: emptyList()).map(::item)

    /** Raw search hits keep TV season lists, which a TV request needs. */
    suspend fun seasons(title: String, mediaId: Int): List<Season> {
        val hit = ((api.get("/api/requests/search?query=" + enc(title)) as? Map<*, *>)?.maps("results") ?: emptyList())
            .firstOrNull { it.d("mediaId")?.toInt() == mediaId && it.s("mediaType") == "tv" } ?: return emptyList()
        return hit.maps("seasons").map { Season(it.d("seasonNumber")?.toInt() ?: 0, it.s("title"), it.d("episodeCount")?.toInt() ?: 0, it.s("airDate").ifBlank { null }) }
            .filter { it.number > 0 }
    }

    suspend fun rows(): Pair<String, List<DiscoverRow>> {
        val m = api.get("/api/requests/discover") as? Map<*, *> ?: return "" to emptyList()
        return m.s("sourceId") to m.maps("rows").map { DiscoverRow(it.s("key"), it.s("title"), it.s("kind"), it.s("mediaType")) }
    }

    suspend fun row(sourceId: String, key: String, page: Int = 1, chipId: String? = null): RowPage {
        val q = "/api/requests/discover/row?sourceId=${enc(sourceId)}&key=${enc(key)}&page=$page" + (chipId?.let { "&chipId=" + enc(it) } ?: "")
        val m = api.get(q) as? Map<*, *> ?: return RowPage(emptyList(), emptyList(), false)
        return RowPage(m.maps("items").map(::item), m.maps("chips").map { Chip(it.s("id"), it.s("name")) }, m["hasMore"] == true)
    }

    suspend fun detail(sourceId: String, mediaType: String, mediaId: Int): MediaDetail {
        val m = api.get("/api/requests/media-detail?sourceId=${enc(sourceId)}&mediaType=$mediaType&mediaId=$mediaId") as? Map<*, *>
            ?: throw ApiException(ApiException.Kind.NOT_JSON)
        val ratings = (m["ratings"] as? Map<*, *>)?.mapNotNull { (k, v) -> (v as? Double)?.takeIf { it > 0 }?.let { k.toString() to it } }?.toMap() ?: emptyMap()
        val avail = m["availability"] as? Map<*, *>
        return MediaDetail(
            title = m.s("title"), year = m.s("year"), overview = m.s("overview"),
            genres = (m["genres"] as? List<*>)?.map { it.toString() } ?: emptyList(), runtime = m.d("runtime")?.toInt() ?: 0,
            ratings = ratings, cast = m.maps("cast").map { CastMember(it.s("name"), it.s("character"), it.s("imageUrl").ifBlank { null }, it.d("id")?.toInt() ?: 0) },
            availability = avail?.s("status").orEmpty(), jellyfinItemId = avail?.s("jellyfinItemId")?.ifBlank { null },
            seasons = m.maps("seasons").map { Season(it.d("seasonNumber")?.toInt() ?: 0, it.s("title"), it.d("episodeCount")?.toInt() ?: 0, it.s("airDate").ifBlank { null }) }
                .filter { it.number > 0 }.sortedBy { it.number },
            releaseDate = m.s("releaseDate"),
            imdbId = (m["externalIds"] as? Map<*, *>)?.s("imdbId")?.ifBlank { null },
            tvdbId = (m["externalIds"] as? Map<*, *>)?.s("tvdbId")?.ifBlank { null },
            openUrl = m.s("openUrl").ifBlank { null },
            tagline = m.s("tagline"), status = m.s("status"), networks = m.strings("networks"), studios = m.strings("studios"),
            creators = m.strings("creators"), directors = m.strings("directors"), writers = m.strings("writers"),
            contentRating = m.s("contentRating"), budget = m.d("budget")?.takeIf { it > 0 }, revenue = m.d("revenue")?.takeIf { it > 0 },
            nextAirDate = m.s("nextAirDate"), lastAirDate = m.s("lastAirDate"), keywords = m.strings("keywords"), collection = m.s("collection"),
        )
    }

    private fun Map<*, *>.strings(k: String) = (this[k] as? List<*>)?.mapNotNull { (it as? String)?.takeIf(String::isNotBlank) } ?: emptyList()

    /** Titles like this one. Empty on servers without the route. */
    suspend fun recommendations(sourceId: String, mediaType: String, mediaId: Int): List<MediaItem> = if (ServerCaps.lacks("requestsRecommendations")) emptyList() else runCatching {
        ((api.get("/api/requests/recommendations?sourceId=${enc(sourceId)}&mediaType=$mediaType&mediaId=$mediaId") as? Map<*, *>)?.maps("items") ?: emptyList()).map(::item)
    }.getOrDefault(emptyList())

    /** A person's page; null on servers that don't have the route yet. */
    suspend fun person(sourceId: String, personId: Int): PersonDetail? {
        if (ServerCaps.lacks("requestsPerson")) return null
        val m = try {
            api.get("/api/requests/person?sourceId=${enc(sourceId)}&personId=$personId") as? Map<*, *>
        } catch (e: ApiException) {
            if (e.kind == ApiException.Kind.MISSING) return null else throw e
        } ?: return null
        fun credits(k: String) = m.maps(k).map { item(it) to it.s("role") }.filter { it.first.mediaId > 0 }
        return PersonDetail(
            m.d("id")?.toInt() ?: personId, m.s("name"), m.s("biography"), m.s("birthday"), m.s("deathday"), m.s("placeOfBirth"),
            m.s("knownFor"), m.s("profileUrl").ifBlank { null }, credits("cast"), credits("crew"),
        )
    }

    suspend fun trailerKey(sourceId: String, mediaType: String, mediaId: Int): String? =
        ((api.get("/api/requests/trailer?sourceId=${enc(sourceId)}&mediaType=$mediaType&mediaId=$mediaId") as? Map<*, *>)?.get("trailer") as? Map<*, *>)
            ?.s("key")?.ifBlank { null }

    suspend fun quota(): Quota? {
        val m = api.get("/api/requests/quota") as? Map<*, *> ?: return null
        val u = m["usage"] as? Map<*, *> ?: emptyMap<String, Any?>()
        fun use(k: String) = (u[k] as? Map<*, *>)?.let { Quota.Use(it.d("used")?.toInt() ?: 0, it.d("limit")?.toInt(), it.d("days")?.toInt() ?: 0) }
        return Quota(m["enabled"] == true, u["unlimited"] == true, use("movie"), use("tv"))
    }

    /** Files a request in Seerr. Returns "approved", "pending" or "" when Seerr didn't say. */
    suspend fun request(item: MediaItem, seasons: List<Int>): String {
        val body = JSONObject().put("sourceId", item.sourceId).put("mediaType", item.mediaType).put("mediaId", item.mediaId)
        if (item.mediaType == "tv") body.put("seasons", JSONArray(seasons))
        val r = api.post("/api/requests/media", body) as? Map<*, *>
        val status = ((r?.get("request") as? Map<*, *>)?.get("status") as? Double)?.toInt()
        return when { r?.get("autoApproved") == true || status == 2 -> "approved"; status == 1 -> "pending"; else -> "" }
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
