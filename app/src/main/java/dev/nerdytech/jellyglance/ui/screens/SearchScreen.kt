package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nerdytech.jellyglance.data.MediaItem
import dev.nerdytech.jellyglance.data.Models
import dev.nerdytech.jellyglance.data.UserRow
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.components.Avatar
import dev.nerdytech.jellyglance.ui.components.JellyLoading
import dev.nerdytech.jellyglance.ui.components.Pill
import dev.nerdytech.jellyglance.ui.components.Poster
import dev.nerdytech.jellyglance.ui.theme.Good
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.nerdytech.jellyglance.R

/** Places in the app you can jump to by name. */
private data class Place(@androidx.annotation.StringRes val title: Int, @androidx.annotation.StringRes val about: Int, val route: String, val admin: Boolean = false)

private val PLACES = listOf(
    Place(R.string.statistics, R.string.search_place_statistics_about, "statistics"),
    Place(R.string.timeline, R.string.search_place_timeline_about, "timeline"),
    Place(R.string.search_place_transcodes, R.string.search_place_transcodes_about, "transcodes"),
    Place(R.string.recently_added, R.string.search_place_recent_about, "recent"),
    Place(R.string.libraries, R.string.search_place_libraries_about, "libraries"),
    Place(R.string.users, R.string.search_place_users_about, "users"),
    Place(R.string.search_place_upcoming, R.string.search_place_upcoming_about, "upcoming"),
    Place(R.string.requests_issues, R.string.search_place_issues_about, "issues"),
    Place(R.string.requests_rules_title, R.string.search_place_rules_about, "request-rules", admin = true),
    Place(R.string.search_place_repair, R.string.search_place_repair_about, "admin/repair", admin = true),
    Place(R.string.search_place_reported, R.string.search_place_reported_about, "admin/issues", admin = true),
    Place(R.string.search_place_tasks, R.string.search_place_tasks_about, "admin/tasks", admin = true),
    Place(R.string.search_place_jobs, R.string.search_place_jobs_about, "admin/jobs", admin = true),
    Place(R.string.downloads, R.string.search_place_downloads_about, "admin/downloads", admin = true),
    Place(R.string.backups, R.string.search_place_backups_about, "admin/backups", admin = true),
    Place(R.string.webhooks, R.string.search_place_webhooks_about, "admin/webhooks", admin = true),
    Place(R.string.search_place_keys, R.string.search_place_keys_about, "admin/keys", admin = true),
    Place(R.string.search_place_logs, R.string.search_place_logs_about, "admin/logs", admin = true),
    Place(R.string.search_place_appearance, R.string.search_place_appearance_about, "settings/appearance"),
    Place(R.string.search_place_notifications, R.string.search_place_notifications_about, "settings/notifications"),
    Place(R.string.search_place_home, R.string.search_place_home_about, "settings/home"),
    Place(R.string.search_place_security, R.string.search_place_security_about, "settings/security"),
    Place(R.string.search_place_about, R.string.search_place_about_about, "settings/about"),
)


/**
 * One search for everything: titles (in your library, or to request), people, and the app's
 * own screens and settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    vm: AppViewModel, openItem: (String, String) -> Unit, openMedia: (MediaItem) -> Unit,
    openUser: (UserRow) -> Unit, openRoute: (String) -> Unit, onBack: () -> Unit,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val isAdmin = settings.signedIn && settings.access.adminTools
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var titles by remember { mutableStateOf<List<MediaItem>?>(emptyList()) }
    // A failed title search is shown as such (with Retry), never as "Nothing found".
    var searchError by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    var people by remember { mutableStateOf<List<UserRow>>(emptyList()) }
    var everyone by remember { mutableStateOf<List<UserRow>?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(Unit) { everyone = runCatching { vm.library.users() }.getOrNull() }

    val q = query.trim()
    LaunchedEffect(q, retry) {
        searchError = null
        if (q.length < 2) { titles = emptyList(); return@LaunchedEffect }
        delay(350)
        titles = null
        try {
            titles = vm.discover.search(q)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e  // a newer query replaced this one; it reports its own result
        } catch (e: Exception) {
            titles = emptyList()
            searchError = (e as? dev.nerdytech.jellyglance.data.ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: e.message ?: ctx.getString(R.string.search_failed)
        }
    }
    people = if (q.length < 2) emptyList() else everyone.orEmpty().filter { it.name.contains(q, true) }.take(6)
    val places = if (q.isEmpty()) emptyList() else PLACES.filter { (isAdmin || !it.admin) && (ctx.getString(it.title).contains(q, true) || ctx.getString(it.about).contains(q, true)) }
    // Seerr's search knows what's in Jellyfin but doesn't always say which item it is.
    val owned = { m: MediaItem -> m.jellyfinItemId != null || m.inLibrary || m.availability.startsWith("Partially", true) }
    val inLibrary = titles.orEmpty().filter(owned)
    val toRequest = titles.orEmpty().filterNot(owned)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun openOwned(m: MediaItem) {
        m.jellyfinItemId?.let { openItem(it, m.title); return }
        scope.launch {
            val hit = runCatching { vm.library.findInLibrary(m.title, m.year.toIntOrNull() ?: 0, m.mediaType == "tv") }.getOrNull()
            if (hit != null) openItem(hit.id, hit.name) else openMedia(m)
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                OutlinedTextField(
                    query, { query = it }, singleLine = true, shape = RoundedCornerShape(16.dp),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) Row {
                            if (q.length >= 2) SaveSearchButton(vm.searchHistory, q)
                            IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.requests_clear)) }
                        }
                    },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { vm.searchHistory.record(q) }),
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp).focusRequester(focus),
                )
            },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.requests_back)) } },
        )
    }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val col = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            if (q.length < 2) item {
                Text(
                    stringResource(R.string.search_intro),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = col.padding(top = 8.dp),
                )
            }
            if (q.length < 2) item { SearchHistoryChips(vm.searchHistory, col) { query = it } }
            if (places.isNotEmpty()) {
                item { Header(stringResource(R.string.search_in_app), col) }
                items(places, key = { "p" + it.route }) { p -> Row(col.clip(RoundedCornerShape(12.dp)).clickable { vm.searchHistory.record(q); openRoute(p.route) }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(p.title), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(p.about), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                } }
            }
            if (people.isNotEmpty()) {
                item { Header(stringResource(R.string.search_people), col) }
                items(people, key = { "u" + it.id }) { u -> Row(col.clip(RoundedCornerShape(12.dp)).clickable { vm.searchHistory.record(q); openUser(u) }.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(u.name, 34.dp, Models.userImageUrl(settings.baseUrl, u.id))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.name, style = MaterialTheme.typography.bodyLarge)
                        Text(pluralStringResource(R.plurals.search_plays, u.plays, u.plays), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } }
            }
            if (titles == null) item { JellyLoading(Modifier.padding(24.dp), stringResource(R.string.search_searching), 56.dp) }
            if (inLibrary.isNotEmpty()) {
                item { Header(stringResource(R.string.search_in_library), col) }
                items(inLibrary, key = { "l" + it.mediaType + it.mediaId }) { m -> TitleRow(m, col) { vm.searchHistory.record(q); openOwned(m) } }
            }
            if (toRequest.isNotEmpty() && settings.signedIn) {
                item { Header(stringResource(R.string.requests_request), col) }
                items(toRequest.take(15), key = { "r" + it.mediaType + it.mediaId }) { m -> TitleRow(m, col) { vm.searchHistory.record(q); openMedia(m) } }
            }
            searchError?.let { err ->
                item {
                    Row(col.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.search_titles_failed, err), color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        androidx.compose.material3.TextButton(onClick = { retry++ }) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
            if (q.length >= 2 && searchError == null && titles?.isEmpty() == true && people.isEmpty() && places.isEmpty()) item {
                Text(stringResource(R.string.search_nothing_found, q), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = col.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun Header(text: String, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = modifier.padding(top = 14.dp, bottom = 2.dp))
}

@Composable
private fun TitleRow(m: MediaItem, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Poster(m.posterUrl, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.title + if (m.year.isNotBlank()) " (${m.year})" else "", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(requestsKindText(m.mediaType == "tv"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        m.badge?.let { Pill(discoverBadgeText(it), if (m.inLibrary) Good else MaterialTheme.colorScheme.primary) }
    }
}
