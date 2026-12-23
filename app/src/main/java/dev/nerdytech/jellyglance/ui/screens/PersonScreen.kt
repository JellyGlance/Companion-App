package dev.nerdytech.jellyglance.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ApiException
import dev.nerdytech.jellyglance.data.MediaItem
import dev.nerdytech.jellyglance.data.PersonDetail
import dev.nerdytech.jellyglance.data.PersonRef
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.components.JellyLoading
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Someone from a title's cast: photo, what they're known for, born / died, bio, and what else they've
 * been in (tap a title to open it). Servers without the person route still get the photo, name, a
 * search for their titles and a TMDB link.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(vm: AppViewModel, ref: PersonRef, openMedia: (MediaItem) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var person by remember(ref.id) { mutableStateOf<PersonDetail?>(null) }
    var loaded by remember(ref.id) { mutableStateOf(false) }
    var error by remember(ref.id) { mutableStateOf<String?>(null) }
    var bioOpen by remember(ref.id) { mutableStateOf(false) }
    // Older servers: the person's titles from a plain search on their name.
    var searched by remember(ref.id) { mutableStateOf<List<MediaItem>?>(null) }
    LaunchedEffect(ref.id) {
        if (ref.id > 0) runCatching { vm.discover.person(ref.sourceId, ref.id) }
            .onSuccess { person = it }
            .onFailure { e -> error = (e as? ApiException)?.let { it.detail.ifBlank { it.kind.message } } ?: e.message }
        loaded = true
    }
    fun open(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(person?.name?.ifBlank { null } ?: ref.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.common_back)) } },
        )
    }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()), contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val col = Modifier.widthIn(max = 680.dp).fillMaxWidth()
            val p = person
            item {
                Row(col, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(112.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                        Text(ref.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase(), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        (p?.profileUrl ?: ref.imageUrl)?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p?.name?.ifBlank { null } ?: ref.name, style = MaterialTheme.typography.headlineSmall)
                        p?.knownFor?.takeIf { it.isNotBlank() }?.let { Text(departmentText(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
                        p?.let { lifeLine(it) }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            if (!loaded) item { JellyLoading(Modifier.padding(24.dp)) }
            error?.let { e -> item { Text(e, color = MaterialTheme.colorScheme.error, modifier = col) } }
            p?.biography?.takeIf { it.isNotBlank() }?.let { bio ->
                item {
                    Column(col.clickable { bioOpen = !bioOpen }) {
                        Text(bio, style = MaterialTheme.typography.bodyMedium, maxLines = if (bioOpen) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis)
                        if (!bioOpen) Text(stringResource(R.string.person_read_more), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            if (p != null) {
                if (p.cast.isNotEmpty()) item { CreditRow(stringResource(R.string.person_known_for), p.cast, col, openMedia) }
                if (p.crew.isNotEmpty()) item { CreditRow(stringResource(R.string.person_behind_camera), p.crew, col, openMedia) }
            } else if (loaded) {
                // No person route on this server: offer what we can.
                item {
                    Row(col, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            scope.launch { searched = runCatching { vm.discover.search(ref.name) }.getOrDefault(emptyList()) }
                        }) { Text(stringResource(R.string.person_search_titles)) }
                        if (ref.id > 0) TextButton(onClick = { open("https://www.themoviedb.org/person/${ref.id}") }) { Text(stringResource(R.string.person_open_tmdb)) }
                    }
                }
                searched?.takeIf { it.isNotEmpty() }?.let { list ->
                    item { CreditRow(stringResource(R.string.person_known_for), list.map { it to "" }, col, openMedia) }
                }
            }
            if (p != null && ref.id > 0) item {
                TextButton(onClick = { open("https://www.themoviedb.org/person/${ref.id}") }, modifier = col) { Text(stringResource(R.string.person_open_tmdb)) }
            }
        }
    }
}

@Composable
private fun CreditRow(title: String, credits: List<Pair<MediaItem, String>>, modifier: Modifier, openMedia: (MediaItem) -> Unit) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(credits, key = { it.first.mediaType + it.first.mediaId }) { (m, role) ->
                Column(Modifier.width(108.dp)) {
                    PosterCard(m) { openMedia(m) }
                    if (role.isNotBlank()) Text(role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** "Born 12 Mar 1961 (64) · London, England", or with the death date and age at death. */
@Composable
private fun lifeLine(p: PersonDetail): String? {
    fun parse(s: String) = runCatching { LocalDate.parse(s.take(10)) }.getOrNull()
    val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val born = parse(p.birthday) ?: return p.placeOfBirth.ifBlank { null }
    val died = parse(p.deathday)
    val age = Period.between(born, died ?: LocalDate.now()).years
    val dates = if (died != null) stringResource(R.string.person_born_died, born.format(fmt), died.format(fmt), age)
    else stringResource(R.string.person_born, born.format(fmt), age)
    return listOf(dates, p.placeOfBirth).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
private fun departmentText(d: String): String = when (d.lowercase()) {
    "acting" -> stringResource(R.string.person_dept_acting)
    "directing" -> stringResource(R.string.person_dept_directing)
    "writing" -> stringResource(R.string.person_dept_writing)
    "production" -> stringResource(R.string.person_dept_production)
    else -> d
}
