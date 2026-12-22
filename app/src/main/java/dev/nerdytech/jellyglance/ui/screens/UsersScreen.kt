package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.Fields
import dev.nerdytech.jellyglance.data.HistoryRow
import dev.nerdytech.jellyglance.data.UserRow
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.components.Pill
import kotlinx.coroutines.launch

@Composable
fun UserAvatar(vm: AppViewModel, id: String, name: String, size: Dp) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        AsyncImage(vm.library.userImage(settings.baseUrl, id), null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
    }
}

/** Every Jellyfin user with their plays, watch time and when they were last around. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(vm: AppViewModel, openUser: (UserRow) -> Unit, onBack: () -> Unit) {
    var users by remember { mutableStateOf<List<UserRow>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { vm.library.users() }.onSuccess { users = it }
            .onFailure { error = (it as? ApiException)?.let { e -> e.detail.ifBlank { e.kind.message } } ?: it.message }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.users)) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.common_back)) } })
    }) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            val col = Modifier.widthIn(max = 640.dp).fillMaxWidth()
            error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, modifier = col) } }
            if (users == null && error == null) item { dev.nerdytech.jellyglance.ui.components.JellyLoading(Modifier.padding(32.dp)) }
            items(users ?: emptyList(), key = { it.id }) { u ->
                Card(
                    onClick = { openUser(u) }, modifier = col, shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(vm, u.id, u.name, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(u.name, style = MaterialTheme.typography.titleSmall)
                                if (u.admin) { Spacer(Modifier.width(8.dp)); Pill(stringResource(R.string.tab_admin), MaterialTheme.colorScheme.primary) }
                            }
                            Text(
                                pluralStringResource(R.plurals.users_plays_watched, u.plays.toInt(), Fields.fmtNum(u.plays.toDouble()), Fields.fmtDuration(u.watchSeconds)),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (u.lastWatched.isNotBlank()) Text(
                                stringResource(R.string.users_last_watched, u.lastWatched) + if (u.lastClient.isNotBlank()) " · ${u.lastClient}" else "",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        u.lastSeen?.let { Text(Fields.formatString(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

/** One user's totals and their full play history. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserScreen(vm: AppViewModel, user: UserRow, onBack: () -> Unit) {
    val rows = remember { mutableStateListOf<HistoryRow>() }
    var page by remember { mutableIntStateOf(0) }
    var pages by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun load() {
        if (loading || page >= pages) return
        loading = true
        runCatching { vm.library.userHistory(user.id, page + 1) }.onSuccess { r -> page += 1; pages = r.pages; rows.addAll(r.items) }.onFailure { pages = 0 }
        loading = false
    }
    fun more() { scope.launch { load() } }
    // Two pages up front, so the devices and favourites below have something to go on.
    LaunchedEffect(user.id) { load(); load() }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val routes by vm.routes.collectAsStateWithLifecycle()
    val live = vm.nowPlaying(routes)?.streams.orEmpty().filter { it.viewer.equals(user.name, true) }
    var messaging by remember { mutableStateOf<dev.nerdytech.jellyglance.data.Stream?>(null) }
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    Scaffold(snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) }, topBar = {
        TopAppBar(title = { Text(user.name) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.common_back)) } })
    }) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
        ) {
            val col = Modifier.widthIn(max = 640.dp).fillMaxWidth()
            item {
                Column(col, horizontalAlignment = Alignment.CenterHorizontally) {
                    UserAvatar(vm, user.id, user.name, 88.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(user.name, style = MaterialTheme.typography.headlineSmall)
                    if (user.admin) Pill(stringResource(R.string.tab_admin), MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Fields.fmtNum(user.plays.toDouble()), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.home_plays), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Fields.fmtDuration(user.watchSeconds), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.watched), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(user.lastSeen?.let { Fields.formatString(it) } ?: "–", style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.users_last_seen), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            // What they're watching right now, with Message for admins.
            live.forEach { s ->
                item(key = "live-${s.sessionId}") {
                    androidx.compose.material3.Card(
                        col.padding(top = 16.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(stringResource(R.string.profile_watching_now), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(listOf(s.device, s.client).filter { it.isNotBlank() }.distinct().joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (settings.signedIn && settings.access.isAdmin && !settings.readOnly && s.sessionId.isNotBlank() && s.canMessage != false) {
                                androidx.compose.material3.FilledTonalButton(onClick = { messaging = s }, modifier = Modifier.padding(top = 8.dp)) {
                                    Text(stringResource(R.string.streams_message))
                                }
                            }
                        }
                    }
                }
            }
            // Habits from the history loaded so far: where they watch and what they come back to.
            if (rows.isNotEmpty()) item {
                val zone = java.time.ZoneId.systemDefault()
                val weekStart = java.time.LocalDate.now(zone).minusDays(6).atStartOfDay(zone).toInstant()
                fun at(r: HistoryRow) = r.at?.let { t -> runCatching { java.time.Instant.parse(t) }.recoverCatching { java.time.OffsetDateTime.parse(t).toInstant() }.getOrNull() }
                val week = rows.filter { at(it)?.isAfter(weekStart) == true }
                val devices = rows.groupingBy { it.device.ifBlank { it.client } }.eachCount().filterKeys { it.isNotBlank() }.entries.sortedByDescending { it.value }.take(3)
                val favourites = rows.groupingBy { it.series.ifBlank { it.title } }.eachCount().filterKeys { it.isNotBlank() }.entries.sortedByDescending { it.value }.take(3)
                Column(col.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileFacts(stringResource(R.string.profile_this_week), listOf(
                        pluralStringResource(R.plurals.stats_plays_count, week.size, week.size) + " · " + Fields.fmtDuration(week.sumOf { it.seconds }),
                    ))
                    if (devices.isNotEmpty()) ProfileFacts(stringResource(R.string.profile_devices), devices.map { "${it.key} · ${pluralStringResource(R.plurals.stats_plays_count, it.value, it.value)}" })
                    if (favourites.isNotEmpty()) ProfileFacts(stringResource(R.string.profile_most_watched), favourites.map { "${it.key} · ${pluralStringResource(R.plurals.stats_plays_count, it.value, it.value)}" })
                    Text(pluralStringResource(R.plurals.profile_based_on, rows.size, rows.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Text(stringResource(R.string.users_watch_history), style = MaterialTheme.typography.titleMedium, modifier = col.padding(top = 18.dp))
            }
            items(rows.size) { i -> Box(col) { HistoryLine(rows[i], showTitle = true, showUser = false) } }
            item {
                when {
                    loading -> dev.nerdytech.jellyglance.ui.components.JellyLoading(Modifier.padding(16.dp))
                    page < pages -> TextButton(onClick = ::more) { Text(stringResource(R.string.common_load_more)) }
                    rows.isEmpty() -> Text(stringResource(R.string.users_no_plays), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
    messaging?.let { s ->
        MessageSheet(vm, s, onDismiss = { messaging = null }) { msg -> messaging = null; scope.launch { snackbar.showSnackbar(msg) } }
    }
}

@Composable
private fun ProfileFacts(title: String, lines: List<String>) {
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
    }
}
