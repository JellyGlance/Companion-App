package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.nerdytech.jellyglance.data.EpisodeRow
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.data.HistoryRow
import dev.nerdytech.jellyglance.data.ItemStats
import dev.nerdytech.jellyglance.data.Models
import dev.nerdytech.jellyglance.data.SeasonRow
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.components.Avatar
import dev.nerdytech.jellyglance.ui.components.Pill
import dev.nerdytech.jellyglance.ui.theme.Warn
import dev.nerdytech.jellyglance.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch

/** Library stats, seasons/episodes and play history for an item; needs a signed-in session. */
@Composable
fun ItemLibrarySections(
    vm: AppViewModel, itemId: String, jellyGlanceUrl: String = "", onRefresh: () -> Unit = {},
    openPerson: (dev.nerdytech.jellyglance.data.PersonRef) -> Unit = {}, openMedia: (dev.nerdytech.jellyglance.data.MediaItem) -> Unit = {},
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var stats by remember { mutableStateOf<ItemStats?>(null) }
    var seasons by remember { mutableStateOf<List<SeasonRow>>(emptyList()) }
    var history by remember { mutableStateOf<List<HistoryRow>?>(null) }
    LaunchedEffect(itemId) {
        launch { runCatching { vm.library.item(itemId) }.onSuccess { stats = it } }
        launch { runCatching { vm.library.seasons(itemId) }.onSuccess { seasons = it } }
        launch { runCatching { vm.library.itemHistory(itemId).items }.onSuccess { history = it }.onFailure { history = emptyList() } }
    }
    val s = stats
    // Seerr knows the cast, crew and facts the library doesn't keep; looked up by the title's TMDB id.
    var seerrPage by remember { mutableStateOf<Pair<String, dev.nerdytech.jellyglance.data.MediaDetail>?>(null) }
    var similar by remember { mutableStateOf<List<dev.nerdytech.jellyglance.data.MediaItem>>(emptyList()) }
    val mediaType = if (s?.type == "Movie") "movie" else "tv"
    LaunchedEffect(s?.tmdb) {
        val tmdb = s?.tmdb ?: return@LaunchedEffect
        // One more try after a moment: a failed lookup would otherwise leave the page without its cast.
        seerrPage = vm.seerrDetail(mediaType, tmdb) ?: run { kotlinx.coroutines.delay(1500); vm.seerrDetail(mediaType, tmdb) }
        seerrPage?.let { (src, _) -> tmdb.toIntOrNull()?.let { similar = vm.discover.recommendations(src, mediaType, it) } }
    }
    val seerr = seerrPage?.second?.ratings ?: emptyMap()
    if (s != null) {
        ActionBar(vm, itemId, s, jellyGlanceUrl, onRefresh)
        RatingsRow(s, seerr)
        seerrPage?.second?.tagline?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (s.overview.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(s.overview, style = MaterialTheme.typography.bodyMedium)
        }
        seerrPage?.let { (src, d) ->
            MediaDetails(mediaType, d)
            if (d.cast.isNotEmpty()) CastRow(d.cast) { c -> openPerson(dev.nerdytech.jellyglance.data.PersonRef(src, c.id, c.name, c.imageUrl)) }
            MoreLikeThis(similar, openMedia)
        }
        Spacer(Modifier.height(12.dp))
        Block(stringResource(R.string.item_in_your_library)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat(Fields.fmtNum(s.plays.toDouble()), stringResource(R.string.item_plays), Modifier.weight(1f))
                Stat(if (s.playSeconds > 0) Fields.fmtDuration(s.playSeconds) else "0m", stringResource(R.string.item_stat_watched), Modifier.weight(1f))
                Stat(if (s.size > 0) Fields.fmtBytes(s.size) else "–", stringResource(R.string.item_on_disk), Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            listOf(
                stringResource(R.string.item_last_played) to (s.lastPlayed?.let { Fields.formatString(it) } ?: stringResource(R.string.item_never)),
                stringResource(R.string.item_runtime) to (if (s.runtimeTicks > 0) Models.ticksToClock(s.runtimeTicks) else ""),
                stringResource(R.string.item_rating) to listOfNotNull(s.rating?.let { String.format("%.1f", it) }, s.officialRating.takeIf { it.isNotBlank() }).joinToString(" · "),
                stringResource(R.string.item_genres) to s.genres.joinToString(", "),
                stringResource(R.string.item_video) to s.video, stringResource(R.string.item_audio) to s.audio,
            ).filter { it.second.isNotBlank() }.forEach { (k, v) -> KV(k, v) }
            if (s.path.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(s.path, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (seasons.isNotEmpty()) {
        Block(stringResource(R.string.seasons)) {
            val open = remember { mutableStateMapOf<String, List<EpisodeRow>?>() }
            // Episode lists, fetched up front so season counts are real (the server's counts include duplicates).
            val loaded = remember { mutableStateMapOf<String, List<EpisodeRow>>() }
            LaunchedEffect(seasons) {
                seasons.forEach { season -> launch { runCatching { vm.library.episodes(season) }.onSuccess { loaded[season.id] = it } } }
            }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var episode by remember { mutableStateOf<EpisodeRow?>(null) }
            episode?.let { e -> EpisodeSheet(vm, e, s?.name.orEmpty(), s?.jellyfinUrl.orEmpty()) { episode = null } }
            var seasonMenu by remember { mutableStateOf<SeasonRow?>(null) }
            var gaps by remember { mutableStateOf<dev.nerdytech.jellyglance.data.SeriesGaps?>(null) }
            LaunchedEffect(s?.name) { s?.let { st -> gaps = runCatching { vm.parity.gapsFor(st.name, st.year) }.getOrNull() } }
            seasonMenu?.let { sn ->
                SeasonSheet(vm, sn, s, gaps?.seasons?.firstOrNull { it.season == sn.number }, gaps, loaded[sn.id]) { seasonMenu = null }
            }
            seasons.forEachIndexed { i, season ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                val expanded = open.containsKey(season.id)
                Row(
                    Modifier.fillMaxWidth().clickable {
                        if (expanded) open.remove(season.id) else {
                            open[season.id] = loaded[season.id]
                            if (loaded[season.id] == null) scope.launch { open[season.id] = runCatching { vm.library.episodes(season) }.getOrDefault(emptyList()) }
                        }
                    }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(season.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            listOfNotNull(
                                (loaded[season.id] ?: open[season.id])?.size?.let { pluralStringResource(R.plurals.item_episodes_count, it, it) } ?: stringResource(R.string.item_counting_episodes),
                                season.size.takeIf { it > 0 }?.let { Fields.fmtBytes(it) },
                                gaps?.seasons?.firstOrNull { it.season == season.number }?.missing?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.item_missing_count, it, it) },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (gaps?.seasons?.any { it.season == season.number && it.missing > 0 } == true) Warn else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { seasonMenu = season }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.item_season_options)) }
                    Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                }
                AnimatedVisibility(expanded) {
                    Column(Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                        val eps = open[season.id]
                        if (eps == null) CircularProgressIndicator(Modifier.size(20.dp).padding(4.dp), strokeWidth = 2.dp)
                        eps?.forEach { e ->
                            Row(Modifier.fillMaxWidth().clickable { episode = e }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("E${e.number}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(40.dp))
                                Text(e.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(e.aired?.take(10) ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    history?.let { h ->
        Block(stringResource(R.string.item_play_history)) {
            if (h.isEmpty()) Text(stringResource(R.string.item_no_plays), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // The latest few, then the rest on request: a busy show's history would otherwise bury everything below it.
            var all by remember(itemId) { mutableStateOf(false) }
            (if (all) h else h.take(8)).forEach { HistoryLine(it, showTitle = seasons.isNotEmpty(), baseUrl = settings.baseUrl) }
            if (!all && h.size > 8) androidx.compose.material3.TextButton(onClick = { all = true }) {
                Text(pluralStringResource(R.plurals.item_show_all_plays, h.size, h.size))
            }
        }
    }
}

@Composable
fun HistoryLine(r: HistoryRow, showTitle: Boolean = true, showUser: Boolean = true, baseUrl: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showUser) { Avatar(r.user, 30.dp, dev.nerdytech.jellyglance.data.Models.userImageUrl(baseUrl, r.userId)); Spacer(Modifier.width(10.dp)) }
        else { dev.nerdytech.jellyglance.ui.components.DeviceIcon(r.client, r.device, 24.dp); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f)) {
            Text(
                if (showTitle) r.display else r.user, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(if (showTitle && showUser) r.user else "", r.client, r.device, if (r.seconds > 0) Fields.fmtDuration(r.seconds) else "")
                    .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(r.at?.let { Fields.formatString(it) } ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.method.isNotBlank()) {
                val trans = r.method.contains("transcode", true)
                Pill(if (trans) stringResource(R.string.item_transcode) else stringResource(R.string.item_direct), if (trans) Warn else StatusColors.Direct)
            }
        }
    }
}

@Composable
private fun Block(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun KV(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(96.dp))
        Text(v, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

/** Score pills like the web title page; each opens the matching site. Seerr's numbers win when present. */
@Composable
private fun RatingsRow(s: ItemStats, seerr: Map<String, Double>) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val isTv = s.type in setOf("Series", "Season", "Episode")
    data class Pill(val label: String, val value: String, val color: androidx.compose.ui.graphics.Color, val url: String?)
    val openLabel = stringResource(R.string.item_rating_open)
    val searchLabel = stringResource(R.string.search)
    val rtAudience = stringResource(R.string.item_rt_audience)
    val pills = buildList {
        // Seerr: community = TMDB vote average, rottenTomatoes/critic = RT critics; imdb only with an OMDb key.
        val tmdb = seerr["tmdb"] ?: seerr["community"]
        if (s.tmdb != null || tmdb != null) add(Pill("TMDB", tmdb?.let { "${(it * 10).toInt()}%" } ?: openLabel, androidx.compose.ui.graphics.Color(0xFF01B4E4),
            s.tmdb?.let { "https://www.themoviedb.org/${if (isTv) "tv" else "movie"}/$it" }))
        val imdb = seerr["imdb"]
        if (s.imdb != null || imdb != null) add(Pill("IMDb", imdb?.let { String.format("%.1f", it) } ?: (s.rating?.let { String.format("%.1f", it) } ?: openLabel),
            androidx.compose.ui.graphics.Color(0xFFF5C518), s.imdb?.let { "https://www.imdb.com/title/$it/" }))
        val rt = seerr["rottenTomatoes"] ?: seerr["critic"] ?: s.criticRating
        add(Pill("RT", rt?.let { "${it.toInt()}%" } ?: searchLabel, androidx.compose.ui.graphics.Color(0xFFFA320A),
            "https://www.rottentomatoes.com/search?search=" + android.net.Uri.encode(s.name + if (s.year > 0) " ${s.year}" else "")))
        (seerr["rottenTomatoesAudience"] ?: seerr["audienceScore"])?.let { add(Pill(rtAudience, "${it.toInt()}%", androidx.compose.ui.graphics.Color(0xFFFA6A0A), null)) }
        seerr["metacritic"]?.let { add(Pill("Metacritic", it.toInt().toString(), androidx.compose.ui.graphics.Color(0xFF66CC33), null)) }
        if (isTv && s.tvdb != null) add(Pill("TVDB", openLabel, androidx.compose.ui.graphics.Color(0xFF6CD491), "https://thetvdb.com/dereferrer/series/${s.tvdb}"))
    }
    if (pills.isEmpty()) return
    Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pills.forEach { p ->
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(p.color.copy(alpha = 0.16f))
                    .clickable(enabled = p.url != null) { p.url?.let { dev.nerdytech.jellyglance.ui.Links.open(ctx, it) } }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(p.label, style = MaterialTheme.typography.labelMedium, color = p.color, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Text(p.value, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * One clear primary action plus a "more" menu, instead of a wall of buttons.
 *
 * The Jellyfin Android apps can't be sent a link to a title, so when one is installed and Jellyfin is
 * linked, the app is launched and then told to show the title through Jellyfin's remote-control
 * "Viewing" command. Without a Jellyfin app the title opens on the Jellyfin web UI.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ActionBar(vm: AppViewModel, itemId: String, s: ItemStats, jellyGlanceUrl: String, onRefresh: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val app = remember { dev.nerdytech.jellyglance.ui.Links.jellyfinApp(ctx) }
    var more by remember { mutableStateOf(false) }
    var playOn by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }
    LaunchedEffect(s.jellyfinUrl) { if (s.jellyfinUrl.isNotBlank()) vm.rememberJellyfinUrl(s.jellyfinUrl) }

    fun toast(msg: String) = android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()

    fun openInApp() {
        val pkg = app ?: return
        ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
            // Restart its screen: a Jellyfin app left in the background can hold a dead server connection, and the jump needs a live one.
            ctx.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
        opening = true
        scope.launch {
            runCatching { vm.jellyfin.showOnThisPhone(itemId, s.type.ifBlank { "Movie" }, s.name) }
                .onSuccess { toast(ctx.getString(R.string.item_opening_in_jellyfin, s.name)) }
                .onFailure { e -> toast((e as? dev.nerdytech.jellyglance.data.ApiException)?.detail?.ifBlank { null } ?: ctx.getString(R.string.item_jump_title_failed, e.message.orEmpty())) }
            opening = false
        }
    }

    fun primary() = when {
        app != null && settings.jellyfinLinked -> openInApp()
        app != null -> linking = true
        else -> dev.nerdytech.jellyglance.ui.Links.browser(ctx, s.jellyfinUrl)
    }

    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (s.jellyfinUrl.isNotBlank()) {
            androidx.compose.material3.Button(onClick = ::primary, enabled = !opening, modifier = Modifier.weight(1f).height(48.dp)) {
                if (opening) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (app != null) stringResource(R.string.item_open_in_jellyfin_app) else stringResource(R.string.item_open_in_jellyfin))
            }
        } else Spacer(Modifier.weight(1f))
        androidx.compose.material3.FilledTonalIconButton(onClick = { more = true }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.item_more_actions))
        }
    }
    if (linking) JellyfinLinkSheet(vm, onDone = { ok -> linking = false; if (ok) openInApp() })
    if (playOn) PlayOnSheet(vm, itemId, s.name) { playOn = false }
    if (more) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { more = false }) {
        @Composable
        fun Item(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String = "", run: () -> Unit) {
            androidx.compose.material3.ListItem(
                headlineContent = { Text(title) },
                supportingContent = sub.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                leadingContent = { Icon(icon, null) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                modifier = Modifier.clickable { more = false; run() },
            )
        }
        Text(s.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        if (s.jellyfinUrl.isNotBlank() && app != null) {
            Item(Icons.Rounded.Language, stringResource(R.string.item_jellyfin_web), stringResource(R.string.item_jellyfin_web_sub)) { dev.nerdytech.jellyglance.ui.Links.browser(ctx, s.jellyfinUrl) }
        }
        s.arrLinks.forEach { (label, url) -> Item(Icons.Rounded.Dns, label) { dev.nerdytech.jellyglance.ui.Links.open(ctx, url) } }
        if (jellyGlanceUrl.isNotBlank()) Item(Icons.Rounded.Dashboard, stringResource(R.string.item_open_in_jellyglance), stringResource(R.string.item_open_in_jellyglance_sub)) {
            dev.nerdytech.jellyglance.ui.Links.browser(ctx, jellyGlanceUrl)
        }
        Item(Icons.Rounded.Cast, stringResource(R.string.item_play_on_another_device), stringResource(R.string.item_play_on_another_device_sub)) { playOn = true }
        Item(Icons.Rounded.Refresh, stringResource(R.string.item_refresh_metadata), stringResource(R.string.item_refresh_metadata_sub)) { onRefresh() }
        if (app != null) {
            if (settings.jellyfinLinked) Item(Icons.Rounded.LinkOff, stringResource(R.string.item_unlink_jellyfin), stringResource(R.string.item_unlink_jellyfin_sub)) {
                vm.updateSettings { it.copy(jellyfinToken = "", jellyfinUserId = "") }
            } else Item(Icons.Rounded.Link, stringResource(R.string.item_link_jellyfin), stringResource(R.string.item_link_jellyfin_sub)) { linking = true }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** One-time Quick Connect against Jellyfin itself; only Jellyfin's access token is kept. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun JellyfinLinkSheet(vm: AppViewModel, onDone: (Boolean) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var url by remember { mutableStateOf(settings.jellyfinUrl) }
    var qc by remember { mutableStateOf<dev.nerdytech.jellyglance.data.JellyfinRemote.QuickConnect?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(qc) {
        val code = qc ?: return@LaunchedEffect
        repeat(100) {
            kotlinx.coroutines.delay(3000)
            if (runCatching { vm.jellyfin.quickConnectApproved(url, code.secret) }.getOrDefault(false)) {
                runCatching { vm.jellyfin.quickConnectFinish(url, code.secret) }
                    .onSuccess { l -> vm.updateSettings { it.copy(jellyfinUrl = url.trimEnd('/'), jellyfinToken = l.token, jellyfinUserId = l.userId) }; onDone(true) }
                    .onFailure { error = it.message; qc = null }
                return@LaunchedEffect
            }
        }
        qc = null
        error = ctx.getString(R.string.item_code_expired)
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = { onDone(false) }) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.item_link_jellyfin), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.item_link_jellyfin_explain),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp),
            )
            androidx.compose.material3.OutlinedTextField(
                url, { url = it.trim() }, label = { Text(stringResource(R.string.item_jellyfin_address)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            dev.nerdytech.jellyglance.ui.components.PlainHttpWarning(url, Modifier.fillMaxWidth(), what = stringResource(R.string.item_your_jellyfin_sign_in))
            Spacer(Modifier.height(12.dp))
            val code = qc
            if (code == null) {
                androidx.compose.material3.Button(onClick = {
                    busy = true; error = null
                    scope.launch {
                        runCatching { vm.jellyfin.quickConnectStart(url) }.onSuccess { qc = it }
                            .onFailure { error = (it as? dev.nerdytech.jellyglance.data.ApiException)?.detail?.ifBlank { null } ?: it.message }
                        busy = false
                    }
                }, enabled = !busy && url.startsWith("http"), modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.item_get_quick_connect_code)) }
            } else {
                Text(
                    code.code.chunked(3).joinToString(" "), style = MaterialTheme.typography.displaySmall,
                    fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    stringResource(R.string.item_quick_connect_steps),
                    style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.item_waiting_for_approval), style = MaterialTheme.typography.labelMedium)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 10.dp)) }
        }
    }
}

/**
 * One episode's details and actions: open it in the Jellyfin app (or web), mark it watched or
 * unwatched, favourite it, see who played it, and (admins) refresh its metadata.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun EpisodeSheet(vm: AppViewModel, e: EpisodeRow, series: String, seriesUrl: String, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var details by remember(e.id) { mutableStateOf<ItemStats?>(null) }
    var history by remember(e.id) { mutableStateOf<List<HistoryRow>?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var linking by remember { mutableStateOf(false) }
    var playOnEp by remember { mutableStateOf(false) }
    LaunchedEffect(e.id) {
        launch { runCatching { vm.library.item(e.id) }.onSuccess { details = it } }
        launch { runCatching { vm.library.itemHistory(e.id).items }.onSuccess { history = it }.onFailure { history = emptyList() } }
    }
    val app = remember { dev.nerdytech.jellyglance.ui.Links.jellyfinApp(ctx) }
    val code = "S${e.season}E${e.number}"
    val title = "$series $code · ${e.name}"
    fun toast(msg: String) = android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
    // Jellyfin web links look like .../web/#/details?id=<id>&serverId=...; swap in the episode.
    val webUrl = details?.jellyfinUrl?.ifBlank { null }
        ?: seriesUrl.takeIf { it.contains("id=") }?.replace(Regex("id=[0-9a-fA-F-]+"), "id=${e.id}")
        ?: settings.jellyfinUrl.takeIf { it.isNotBlank() }?.let { "$it/web/#/details?id=${e.id}" }

    fun openInApp() {
        val pkg = app ?: return
        ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
            // Restart its screen: a Jellyfin app left in the background can hold a dead server connection, and the jump needs a live one.
            ctx.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
        scope.launch {
            runCatching { vm.jellyfin.showOnThisPhone(e.id, "Episode", e.name) }
                .onSuccess { toast(ctx.getString(R.string.item_opening_in_jellyfin, code)) }
                .onFailure { err -> toast((err as? dev.nerdytech.jellyglance.data.ApiException)?.detail?.ifBlank { null } ?: ctx.getString(R.string.item_jump_episode_failed, err.message.orEmpty())) }
        }
    }
    fun open() = when {
        app != null && settings.jellyfinLinked -> openInApp()
        app != null -> linking = true
        webUrl != null -> dev.nerdytech.jellyglance.ui.Links.browser(ctx, webUrl)
        else -> toast(ctx.getString(R.string.item_jellyfin_address_unknown))
    }
    fun act(label: String, block: suspend () -> Unit) {
        busy = label
        scope.launch {
            runCatching { block() }.onSuccess { toast(ctx.getString(R.string.item_action_done, label, code)) }
                .onFailure { err -> toast((err as? dev.nerdytech.jellyglance.data.ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: ctx.getString(R.string.item_action_failed)) }
            busy = null
        }
    }
    val userId = settings.sessionUserId
    val isAdmin = settings.signedIn && settings.access.isAdmin

    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                coil.compose.AsyncImage(
                    dev.nerdytech.jellyglance.data.Models.posterUrl(settings.baseUrl, e.id, 640), null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.matchParentSize(),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(code, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(e.name, style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(
                    series.ifBlank { null }, e.aired?.take(10),
                    e.runtimeTicks.takeIf { it > 0 }?.let { Fields.fmtDuration(it / 10_000_000.0) },
                    e.size.takeIf { it > 0 }?.let { Fields.fmtBytes(it) },
                    details?.rating?.let { String.format(java.util.Locale.US, "★ %.1f", it) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            details?.overview?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Button(onClick = { open() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(8.dp))
                Text(if (app != null) stringResource(R.string.item_open_in_jellyfin_app) else stringResource(R.string.item_open_in_jellyfin))
            }
            androidx.compose.material3.OutlinedButton(onClick = { playOnEp = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Icon(Icons.Rounded.Cast, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.item_play_on_another_device))
            }
            if (userId.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { act(ctx.getString(R.string.item_marked_watched)) { vm.me.action(userId, e.id, "markWatched") } },
                        enabled = busy == null, modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.watched), maxLines = 1) }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { act(ctx.getString(R.string.item_marked_unwatched)) { vm.me.action(userId, e.id, "markUnwatched") } },
                        enabled = busy == null, modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.item_unwatched), maxLines = 1) }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { act(ctx.getString(R.string.item_added_to_favourites)) { vm.me.action(userId, e.id, "favourite") } },
                        enabled = busy == null, modifier = Modifier.weight(1f),
                    ) { Icon(Icons.Rounded.Favorite, stringResource(R.string.item_favourite), Modifier.size(18.dp)) }
                }
            }
            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isAdmin) TextButton(onClick = { act(ctx.getString(R.string.item_metadata_refresh_started)) { vm.refreshItem(e.id).getOrThrow() } }, enabled = busy == null) { Text(stringResource(R.string.item_refresh_metadata)) }
                if (webUrl != null && app != null) TextButton(onClick = { dev.nerdytech.jellyglance.ui.Links.browser(ctx, webUrl) }) { Text(stringResource(R.string.item_jellyfin_web)) }
                details?.imdb?.let { id -> TextButton(onClick = { dev.nerdytech.jellyglance.ui.Links.imdb(ctx, id) }) { Text("IMDb") } }
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.item_play_history), style = MaterialTheme.typography.titleSmall)
            when {
                history == null -> Text(stringResource(R.string.item_loading), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                history!!.isEmpty() -> Text(stringResource(R.string.item_no_plays_episode), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> history!!.take(10).forEach { HistoryLine(it, showTitle = false, baseUrl = settings.baseUrl) }
            }
        }
    }
    if (linking) JellyfinLinkSheet(vm, onDone = { ok -> linking = false; if (ok) openInApp() })
    if (playOnEp) PlayOnSheet(vm, e.id, "$series $code") { playOnEp = false }
}

/**
 * "Play on…": pick a Jellyfin device that accepts remote control (TV app, browser, another
 * phone) and start [itemId] there. Needs the Jellyfin link; offers to set it up if missing.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayOnSheet(vm: AppViewModel, itemId: String, title: String, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var targets by remember { mutableStateOf<List<dev.nerdytech.jellyglance.data.JellyfinRemote.Session>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var linking by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(settings.jellyfinLinked, reload) {
        if (!settings.jellyfinLinked) return@LaunchedEffect
        targets = null; error = null
        runCatching { vm.jellyfin.playTargets() }.onSuccess { targets = it }.onFailure { error = it.message ?: ctx.getString(R.string.item_cant_reach_jellyfin) }
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.item_play_on), style = MaterialTheme.typography.titleLarge)
            Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            when {
                !settings.jellyfinLinked -> {
                    Text(stringResource(R.string.item_link_for_play_on), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Button(onClick = { linking = true }, modifier = Modifier.padding(top = 10.dp)) { Text(stringResource(R.string.item_link_jellyfin)) }
                }
                error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                targets == null -> CircularProgressIndicator(Modifier.size(24.dp))
                targets!!.isEmpty() -> Text(
                    stringResource(R.string.item_no_devices),
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> targets!!.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                            scope.launch {
                                runCatching { vm.jellyfin.playOn(t.id, listOf(itemId)) }
                                    .onSuccess { android.widget.Toast.makeText(ctx, ctx.getString(R.string.item_playing_on, t.deviceName.ifBlank { t.client }), android.widget.Toast.LENGTH_SHORT).show(); onDismiss() }
                                    .onFailure { error = ctx.getString(R.string.item_device_refused, t.deviceName, it.message.orEmpty()) }
                            }
                        }.padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        dev.nerdytech.jellyglance.ui.components.DeviceIcon(t.client, t.deviceName, 28.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(dev.nerdytech.jellyglance.ui.components.cleanDeviceName(t.deviceName).ifBlank { t.client }, style = MaterialTheme.typography.bodyLarge)
                            Text(t.client, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.PlayArrow, null)
                    }
                }
            }
            if (settings.jellyfinLinked) TextButton(onClick = { reload++ }, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.item_refresh_devices)) }
        }
    }
    if (linking) JellyfinLinkSheet(vm, onDone = { linking = false })
}

/** Whole-season actions: watched / unwatched, play it elsewhere, and what's missing (search Sonarr). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SeasonSheet(
    vm: AppViewModel, season: SeasonRow, series: ItemStats?, gap: dev.nerdytech.jellyglance.data.SeasonGap?,
    gaps: dev.nerdytech.jellyglance.data.SeriesGaps?, episodes: List<EpisodeRow>?, onDismiss: () -> Unit,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var playOn by remember { mutableStateOf(false) }
    fun toast(msg: String) = android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
    fun act(label: String, block: suspend () -> Unit) {
        busy = true
        scope.launch {
            runCatching { block() }.onSuccess { toast(ctx.getString(R.string.item_action_done, label, season.name)) }
                .onFailure { e -> toast((e as? dev.nerdytech.jellyglance.data.ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: ctx.getString(R.string.item_action_failed)) }
            busy = false
        }
    }
    val userId = settings.sessionUserId
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(series?.name.orEmpty(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(season.name, style = MaterialTheme.typography.titleLarge)
            Text(
                listOfNotNull(episodes?.size?.let { pluralStringResource(R.plurals.item_episodes_count, it, it) }, season.size.takeIf { it > 0 }?.let { Fields.fmtBytes(it) }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            if (userId.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Marking the season item marks its episodes too; every stored copy is covered.
                androidx.compose.material3.OutlinedButton(
                    onClick = { act(ctx.getString(R.string.item_marked_watched)) { season.ids.forEach { vm.me.action(userId, it, "markWatched") } } },
                    enabled = !busy, modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.item_mark_watched), maxLines = 1) }
                androidx.compose.material3.OutlinedButton(
                    onClick = { act(ctx.getString(R.string.item_marked_unwatched)) { season.ids.forEach { vm.me.action(userId, it, "markUnwatched") } } },
                    enabled = !busy, modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.item_mark_unwatched), maxLines = 1) }
            }
            androidx.compose.material3.OutlinedButton(onClick = { playOn = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Icon(Icons.Rounded.Cast, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.item_play_season_on_another_device))
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.item_missing_episodes), style = MaterialTheme.typography.titleSmall)
            when {
                gap == null || gap.missing == 0 -> Text(
                    if (gaps == null) stringResource(R.string.item_no_gaps_flagged) else stringResource(R.string.item_nothing_missing_season),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    val missingList = gap.missingNumbers.takeIf { it.isNotEmpty() }?.joinToString(", ") { "E$it" } ?: "${gap.missing}"
                    val gapLine = gap.expected?.let { stringResource(R.string.item_gap_have_of, gap.have, it, missingList) }
                        ?: stringResource(R.string.item_gap_have, gap.have, missingList)
                    Text(
                        if (gap.fromNumbering) stringResource(R.string.item_gap_from_numbering, gapLine) else gapLine,
                        style = MaterialTheme.typography.bodyMedium, color = Warn,
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (settings.signedIn && settings.access.isAdmin) androidx.compose.material3.Button(
                            onClick = { act(ctx.getString(R.string.item_asked_sonarr_search)) { vm.parity.searchAgain(series?.name.orEmpty(), "tv", series?.tmdb, series?.tvdb) } },
                            enabled = !busy && series != null,
                        ) { Text(stringResource(R.string.item_search_in_sonarr)) }
                        (gaps?.sonarrUrl ?: gaps?.sonarrSearchUrl)?.let { url ->
                            TextButton(onClick = { dev.nerdytech.jellyglance.ui.Links.open(ctx, url) }) { Text(if (gaps?.sonarrUrl != null) stringResource(R.string.item_open_in_sonarr) else stringResource(R.string.item_add_to_sonarr)) }
                        }
                    }
                }
            }
        }
    }
    if (playOn) PlayOnSheet(vm, season.id, "${series?.name.orEmpty()} ${season.name}") { playOn = false }
}
