package dev.nerdytech.jellyglance.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.MediaDetail
import dev.nerdytech.jellyglance.data.MediaItem
import dev.nerdytech.jellyglance.data.Quota
import dev.nerdytech.jellyglance.data.Season
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.components.Pill
import dev.nerdytech.jellyglance.ui.components.Poster
import dev.nerdytech.jellyglance.ui.theme.Good
import dev.nerdytech.jellyglance.ui.theme.Warn
import dev.nerdytech.jellyglance.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch

/** A Seerr title: details, ratings, cast, trailer, and the request button (with a season picker for TV). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaScreen(
    vm: AppViewModel, item: MediaItem, openItem: (String, String) -> Unit, onBack: () -> Unit,
    openMedia: (MediaItem) -> Unit = {}, openPerson: (dev.nerdytech.jellyglance.data.PersonRef) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var detail by remember { mutableStateOf<MediaDetail?>(null) }
    var quota by remember { mutableStateOf<Quota?>(null) }
    var trailer by remember { mutableStateOf<String?>(null) }
    var seasons by remember { mutableStateOf<List<Season>?>(null) }
    var picking by remember { mutableStateOf(false) }
    var requesting by remember { mutableStateOf(false) }
    var requested by remember { mutableStateOf(item.requested || item.inLibrary) }
    var status by remember { mutableStateOf(item.badge) }
    var similar by remember { mutableStateOf<List<MediaItem>>(emptyList()) }

    LaunchedEffect(item.mediaId) {
        launch { runCatching { vm.discover.detail(item.sourceId, item.mediaType, item.mediaId) }.onSuccess { detail = it } }
        launch { runCatching { vm.discover.trailerKey(item.sourceId, item.mediaType, item.mediaId) }.onSuccess { trailer = it } }
        launch { runCatching { vm.discover.quota() }.onSuccess { quota = it } }
        launch { similar = vm.discover.recommendations(item.sourceId, item.mediaType, item.mediaId) }
    }

    fun send(selected: List<Int>) {
        requesting = true
        picking = false
        scope.launch {
            runCatching { vm.discover.request(item, selected) }
                .onSuccess { r ->
                    requested = true
                    status = ctx.getString(if (r == "approved") R.string.item_status_approved else R.string.item_status_requested)
                    vm.requestsChanged()
                    snackbar.showSnackbar(
                        if (r == "approved") ctx.getString(R.string.item_requested_and_approved, item.title)
                        else ctx.getString(R.string.item_requested_waiting, item.title),
                    )
                }
                .onFailure { e -> snackbar.showSnackbar((e as? ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: ctx.getString(R.string.item_request_failed)) }
            requesting = false
        }
    }

    fun startRequest() {
        if (item.mediaType != "tv") { send(emptyList()); return }
        picking = true
        // The title's own details list every season; the old title search is only a fallback (it often had none).
        detail?.seasons?.takeIf { it.isNotEmpty() }?.let { seasons = it; return }
        if (seasons == null) scope.launch {
            seasons = runCatching { vm.discover.detail(item.sourceId, item.mediaType, item.mediaId).seasons }.getOrNull()?.takeIf { it.isNotEmpty() }
                ?: runCatching { vm.discover.seasons(item.title, item.mediaId) }.getOrDefault(emptyList())
        }
    }

    val d = detail
    val libraryId = d?.jellyfinItemId ?: item.jellyfinItemId
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(250.dp)) {
                AsyncImage(item.backdropUrl ?: item.posterUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent, MaterialTheme.colorScheme.background))))
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)),
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.item_back), tint = Color.White) }
            }
            Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 16.dp).offset(y = (-70).dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Poster(item.posterUrl, 112.dp, title = item.title)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d?.title?.ifBlank { null } ?: item.title, style = MaterialTheme.typography.headlineSmall)
                        d?.tagline?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            listOfNotNull(
                                (d?.year ?: item.year).takeIf { it.isNotBlank() },
                                if (item.mediaType == "tv") stringResource(R.string.item_type_series) else stringResource(R.string.item_type_movie),
                                d?.runtime?.takeIf { it > 0 }?.let { stringResource(R.string.item_runtime_minutes, it) },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        status?.let { Spacer(Modifier.height(6.dp)); Pill(it, if (item.inLibrary || it.startsWith("In library")) Good else StatusColors.Requested) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        libraryId != null && (item.inLibrary || d?.availability == "Available") ->
                            Button(onClick = { openItem(libraryId, item.title) }) { Icon(Icons.Rounded.Movie, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.item_in_your_library)) }
                        requested -> FilledTonalButton(onClick = {}, enabled = false) { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(status ?: stringResource(R.string.item_status_requested)) }
                        else -> Button(onClick = ::startRequest, enabled = !requesting) {
                            if (requesting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.item_request_action))
                        }
                    }
                    trailer?.let { key ->
                        OutlinedButton(onClick = { dev.nerdytech.jellyglance.ui.Links.youtube(ctx, key) }) {
                            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.item_trailer))
                        }
                    }
                }
                quota?.takeIf { it.enabled && !it.unlimited }?.let { q ->
                    val use = if (item.mediaType == "tv") q.tv else q.movie
                    use?.limit?.let { limit ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            pluralStringResource(if (item.mediaType == "tv") R.plurals.item_quota_tv else R.plurals.item_quota_movie, limit, use.used, limit, use.days),
                            style = MaterialTheme.typography.labelMedium, color = if (use.used >= limit) Warn else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (d != null && d.ratings.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        d.ratings.forEach { (k, v) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Star, null, tint = Warn, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                val label = when (k) { "tmdb" -> "TMDB"; "imdb" -> "IMDb"; "rottenTomatoes" -> "RT"; else -> k }
                                val value = if (k == "rottenTomatoes" || v > 10) "${v.toInt()}%" else String.format("%.1f", v)
                                Text("$label $value", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (d != null && d.genres.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(d.genres.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (d != null) MediaFacts(item, d)
                val overview = d?.overview?.ifBlank { null } ?: item.overview
                if (overview.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(overview, style = MaterialTheme.typography.bodyMedium)
                }
                if (d != null) MediaDetails(item.mediaType, d)
                if (d != null && d.cast.isNotEmpty()) CastRow(d.cast) { c -> openPerson(dev.nerdytech.jellyglance.data.PersonRef(item.sourceId, c.id, c.name, c.imageUrl)) }
                MoreLikeThis(similar, openMedia)
            }
        }
        dev.nerdytech.jellyglance.ui.components.StatusBarScrim(Modifier.align(Alignment.TopCenter))
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (picking) {
        ModalBottomSheet(onDismissRequest = { picking = false }) {
            val list = seasons
            // A long-running show starts with just its latest season picked; a short one with all of them.
            val chosen = remember(list) {
                mutableStateOf(list?.let { l -> if (l.size > 5) setOfNotNull(l.filterNot { it.upcoming }.maxOfOrNull { it.number } ?: l.maxOfOrNull { it.number }) else l.map { it.number }.toSet() } ?: emptySet())
            }
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text(stringResource(R.string.item_request_title, item.title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.item_choose_seasons), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                when {
                    list == null -> dev.nerdytech.jellyglance.ui.components.JellyLoading(Modifier.padding(16.dp))
                    list.isEmpty() -> Text(stringResource(R.string.item_seasons_load_failed), color = MaterialTheme.colorScheme.error)
                    else -> {
                        // Quick picks, then every season; the list scrolls so a 40-season show still fits.
                        val latest = list.filterNot { it.upcoming }.maxOfOrNull { it.number } ?: list.maxOf { it.number }
                        val upcoming = list.filter { it.upcoming }.map { it.number }.toSet()
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.FilterChip(chosen.value == setOf(latest), { chosen.value = setOf(latest) }, { Text(stringResource(R.string.request_pick_latest)) })
                            if (upcoming.isNotEmpty()) androidx.compose.material3.FilterChip(chosen.value == upcoming, { chosen.value = upcoming }, { Text(stringResource(R.string.request_pick_upcoming)) })
                            androidx.compose.material3.FilterChip(chosen.value.size == list.size, {
                                chosen.value = if (chosen.value.size == list.size) emptySet() else list.map { it.number }.toSet()
                            }, { Text(stringResource(R.string.item_all_seasons)) })
                        }
                        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                            // Newest first on a long-running show, so the season you most likely want is on top.
                            (if (list.size > 5) list.sortedByDescending { it.number } else list).forEach { s ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                                    chosen.value = if (s.number in chosen.value) chosen.value - s.number else chosen.value + s.number
                                }) {
                                    Checkbox(checked = s.number in chosen.value, onCheckedChange = null)
                                    Column(Modifier.weight(1f)) {
                                        Text(s.title, style = MaterialTheme.typography.bodyLarge)
                                        val sub = listOfNotNull(
                                            s.year, s.episodes.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.item_episodes_count, it, it) },
                                            stringResource(R.string.request_season_upcoming).takeIf { s.upcoming },
                                        ).joinToString(" · ")
                                        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    TextButton(onClick = { picking = false }) { Text(stringResource(R.string.item_cancel)) }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { send(chosen.value.sorted()) }, enabled = chosen.value.isNotEmpty()) {
                        Text(pluralStringResource(R.plurals.item_request_seasons, chosen.value.size, chosen.value.size))
                    }
                }
            }
        }
    }
}

/** Seasons and episodes (series) or release date (movies), when it first aired, and links out. */
@Composable
private fun MediaFacts(item: MediaItem, d: MediaDetail) {
    val ctx = LocalContext.current
    val facts = listOfNotNull(
        d.seasons.takeIf { it.isNotEmpty() }?.let { s ->
            val eps = s.sumOf { it.episodes }
            pluralStringResource(R.plurals.request_seasons_count, s.size, s.size) +
                (if (eps > 0) " · " + pluralStringResource(R.plurals.item_episodes_count, eps, eps) else "")
        },
        d.releaseDate.takeIf { it.length >= 10 }?.let { date ->
            runCatching { java.time.LocalDate.parse(date.take(10)) }.getOrNull()?.let {
                stringResource(
                    if (item.mediaType == "tv") R.string.request_first_aired else R.string.request_released,
                    it.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)),
                )
            }
        },
    )
    if (facts.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val links = listOfNotNull(
        d.imdbId?.let { "IMDb" to "https://www.imdb.com/title/$it/" },
        d.tvdbId?.takeIf { item.mediaType == "tv" }?.let { "TVDB" to "https://www.thetvdb.com/dereferrer/series/$it" },
        d.openUrl?.let { stringResource(R.string.request_open_in_seerr) to it },
    )
    if (links.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        links.forEach { (label, url) ->
            TextButton(onClick = { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) } }) { Text(label) }
        }
    }
}


/** The longer facts newer servers send: status, who made it, where it airs, rating, money, keywords. */
@Composable
internal fun MediaDetails(mediaType: String, d: MediaDetail) {
    val money = { v: Double -> java.text.NumberFormat.getCurrencyInstance(java.util.Locale.US).apply { maximumFractionDigits = 0 }.format(v) }
    fun date(s: String) = runCatching { java.time.LocalDate.parse(s.take(10)).format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)) }.getOrNull()
    val rows = listOfNotNull(
        d.status.takeIf { it.isNotBlank() }?.let { stringResource(R.string.detail_status) to mediaStatusText(it) },
        d.nextAirDate.takeIf { it.isNotBlank() }?.let { s -> date(s)?.let { stringResource(R.string.detail_next_episode) to it } },
        d.networks.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.detail_network) to it.joinToString(", ") },
        d.creators.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.detail_created_by) to it.joinToString(", ") },
        d.directors.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.detail_directed_by) to it.joinToString(", ") },
        d.writers.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.detail_written_by) to it.joinToString(", ") },
        d.studios.takeIf { it.isNotEmpty() && mediaType == "movie" }?.let { stringResource(R.string.detail_studio) to it.joinToString(", ") },
        d.contentRating.takeIf { it.isNotBlank() }?.let { stringResource(R.string.detail_rated) to it },
        d.collection.takeIf { it.isNotBlank() }?.let { stringResource(R.string.detail_collection) to it },
        d.budget?.let { stringResource(R.string.detail_budget) to money(it) },
        d.revenue?.let { stringResource(R.string.detail_box_office) to money(it) },
    )
    if (rows.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            rows.forEach { (label, value) ->
                Row {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(112.dp))
                    Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (d.keywords.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            d.keywords.forEach { Pill(it, MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** Seerr's show and film status words, in the app's language. */
@Composable
internal fun mediaStatusText(status: String): String = when (status.lowercase()) {
    "returning series" -> stringResource(R.string.detail_status_returning)
    "ended" -> stringResource(R.string.detail_status_ended)
    "canceled", "cancelled" -> stringResource(R.string.detail_status_canceled)
    "in production" -> stringResource(R.string.detail_status_in_production)
    "released" -> stringResource(R.string.detail_status_released)
    "post production" -> stringResource(R.string.detail_status_post_production)
    "planned" -> stringResource(R.string.detail_status_planned)
    else -> status
}

/** The cast as round photos (initials when there's none); tap someone to open their page. */
@Composable
internal fun CastRow(cast: List<dev.nerdytech.jellyglance.data.CastMember>, onPerson: (dev.nerdytech.jellyglance.data.CastMember) -> Unit) {
    Spacer(Modifier.height(18.dp))
    Text(stringResource(R.string.item_cast), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(end = 16.dp)) {
        items(cast) { c ->
            Column(
                Modifier.width(76.dp).clip(RoundedCornerShape(12.dp)).clickable { onPerson(c) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                    Text(
                        c.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase(),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (c.imageUrl != null) AsyncImage(c.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                }
                Text(c.name, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(c.character, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** A row of posters for similar titles; tap one to open it. */
@Composable
internal fun MoreLikeThis(similar: List<MediaItem>, openMedia: (MediaItem) -> Unit) {
    if (similar.isEmpty()) return
    Spacer(Modifier.height(18.dp))
    Text(stringResource(R.string.detail_more_like_this), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 16.dp)) {
        items(similar) { m -> PosterCard(m) { openMedia(m) } }
    }
}
