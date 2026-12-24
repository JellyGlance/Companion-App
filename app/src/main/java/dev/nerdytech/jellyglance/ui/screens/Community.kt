package dev.nerdytech.jellyglance.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.nerdytech.jellyglance.BuildConfig
import dev.nerdytech.jellyglance.R
import dev.nerdytech.jellyglance.data.ServerUpdate
import dev.nerdytech.jellyglance.ui.AppViewModel
import dev.nerdytech.jellyglance.ui.Links
import dev.nerdytech.jellyglance.ui.theme.Good
import dev.nerdytech.jellyglance.ui.theme.LocalBrand

/** The JellyGlance project's public places. */
object Project {
    const val WEBSITE = "https://jellyglance.com"
    const val DOCS = "https://docs.jellyglance.com/"
    const val GETTING_STARTED = "https://docs.jellyglance.com/guide/getting-started/"
    const val TROUBLESHOOTING = "https://docs.jellyglance.com/guide/troubleshooting/"
    const val DISCORD = "https://discord.gg/dMGhv8j2kx"
    const val GITHUB = "https://github.com/JellyGlance/Server"
    const val RELEASES = "https://github.com/JellyGlance/Server/releases"
    const val ISSUES = "https://github.com/JellyGlance/Server/issues/new/choose"
    const val DISCUSSIONS = "https://github.com/JellyGlance/Server/discussions"
    const val DEMO = "https://demo.jellyglance.com/"
    const val JELLYSTAT = "https://github.com/CyferShepard/Jellystat"
}

/** The Companion app's own places (its repository, releases and bug reports). */
object Companion {
    val GITHUB = "https://github.com/${BuildConfig.UPDATE_REPO}"
    val RELEASES = "$GITHUB/releases"
    val BUG = "$GITHUB/issues/new?template=bug_report.yml"
    val FEATURE = "$GITHUB/issues/new?template=feature_request.yml"
}

private val Discord = Color(0xFF5865F2)
private val GitHubInk = Color(0xFF24292F)
// JellyGlance's own purple and teal, fixed so the buttons stay readable in any theme.
private val JgPurple = Color(0xFF8B5CC8)
private val JgTeal = Color(0xFF2F8FA6)

/** Loads the server's version / update state once per screen. */
@Composable
fun rememberServerUpdate(vm: AppViewModel): ServerUpdate? {
    var u by remember { mutableStateOf<ServerUpdate?>(null) }
    LaunchedEffect(Unit) { u = runCatching { vm.extras.updates() }.getOrNull() }
    return u
}

/**
 * The JellyGlance hero: logo, server version and update state, then the big community buttons
 * (Discord, GitHub, website, docs) and smaller links. [compact] drops the secondary links.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectCard(vm: AppViewModel, modifier: Modifier = Modifier, compact: Boolean = false) {
    val ctx = LocalContext.current
    val brand = LocalBrand.current
    val update = rememberServerUpdate(vm)
    fun go(url: String) = Links.browser(ctx, url)

    Column(
        modifier.clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(brand.primary.copy(alpha = 0.35f), brand.secondary.copy(alpha = 0.22f), MaterialTheme.colorScheme.surfaceContainer)))
            .border(1.dp, brand.primary.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("JellyGlance", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.about_tagline),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    update?.current?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.about_server_version, it), style = MaterialTheme.typography.labelMedium) }
                    update?.stars?.takeIf { it > 0 }?.let {
                        Icon(Icons.Rounded.Star, null, tint = Color(0xFFF5C518), modifier = Modifier.size(14.dp))
                        Text("$it", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 0.dp))
                    }
                }
            }
        }
        update?.let { u ->
            if (u.current.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                val color = if (u.available) brand.primary else Good
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.14f))
                        .clickable { go(u.releasesUrl) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.NewReleases, null, tint = color, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (u.available) stringResource(R.string.about_server_update_available, u.latest) else stringResource(R.string.about_server_up_to_date),
                        style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.weight(1f),
                    )
                    Text(stringResource(R.string.about_releases), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton("Discord", painterResource(R.drawable.brand_discord), Discord, Modifier.weight(1f)) { go(Project.DISCORD) }
            BrandButton("GitHub", painterResource(R.drawable.brand_github), GitHubInk, Modifier.weight(1f)) { go(Project.GITHUB) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton(stringResource(R.string.about_website), rememberVectorPainter(Icons.Rounded.Language), JgPurple, Modifier.weight(1f)) { go(Project.WEBSITE) }
            BrandButton(stringResource(R.string.about_docs), rememberVectorPainter(Icons.AutoMirrored.Rounded.MenuBook), JgTeal, Modifier.weight(1f)) { go(Project.DOCS) }
        }
        if (!compact) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LinkChip(stringResource(R.string.about_getting_started), Icons.Rounded.PlayCircle) { go(Project.GETTING_STARTED) }
                LinkChip(stringResource(R.string.about_troubleshooting), Icons.Rounded.SupportAgent) { go(Project.TROUBLESHOOTING) }
                LinkChip(stringResource(R.string.about_report_bug), Icons.Rounded.BugReport) { go(Project.ISSUES) }
                LinkChip(stringResource(R.string.about_discussions), Icons.Rounded.Forum) { go(Project.DISCUSSIONS) }
                LinkChip(stringResource(R.string.about_live_demo), Icons.AutoMirrored.Rounded.OpenInNew) { go(Project.DEMO) }
            }
        }
    }
}

/**
 * The About page's hero, about this app rather than the server: the app icon and version, whether
 * an app update is out, the shared community buttons (GitHub goes to the Companion repository), and
 * links for the app's releases, bug reports and feature requests.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppCard(vm: AppViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val brand = LocalBrand.current
    fun go(url: String) = Links.browser(ctx, url)
    val version = BuildConfig.VERSION_NAME.removeSuffix("-debug")
    // null while checking; the newer version, or "" when this is the latest.
    var latest by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        // Quiet: honours "Check for updates automatically" being off.
        latest = when (val r = runCatching { vm.checkForUpdate(quiet = true) }.getOrNull()) {
            is dev.nerdytech.jellyglance.data.Updater.Check.Available -> r.release.version
            is dev.nerdytech.jellyglance.data.Updater.Check.UpToDate -> ""
            else -> null
        }
    }

    Column(
        modifier.clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(brand.primary.copy(alpha = 0.35f), brand.secondary.copy(alpha = 0.22f), MaterialTheme.colorScheme.surfaceContainer)))
            .border(1.dp, brand.primary.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("JellyGlance Companion", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.about_app_tagline),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.about_app_version, version), style = MaterialTheme.typography.labelMedium)
            }
        }
        latest?.let { v ->
            Spacer(Modifier.height(12.dp))
            val color = if (v.isNotEmpty()) brand.primary else Good
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.14f))
                    .clickable { go(Companion.RELEASES) }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.NewReleases, null, tint = color, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (v.isNotEmpty()) stringResource(R.string.about_app_update_available, v) else stringResource(R.string.about_app_up_to_date),
                    style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.weight(1f),
                )
                Text(stringResource(R.string.about_releases), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton("Discord", painterResource(R.drawable.brand_discord), Discord, Modifier.weight(1f)) { go(Project.DISCORD) }
            BrandButton("GitHub", painterResource(R.drawable.brand_github), GitHubInk, Modifier.weight(1f)) { go(Companion.GITHUB) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandButton(stringResource(R.string.about_website), rememberVectorPainter(Icons.Rounded.Language), JgPurple, Modifier.weight(1f)) { go(Project.WEBSITE) }
            BrandButton(stringResource(R.string.about_docs), rememberVectorPainter(Icons.AutoMirrored.Rounded.MenuBook), JgTeal, Modifier.weight(1f)) { go(Project.DOCS) }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkChip(stringResource(R.string.about_report_app_bug), Icons.Rounded.BugReport) { go(Companion.BUG) }
            LinkChip(stringResource(R.string.about_request_feature), Icons.Rounded.Forum) { go(Companion.FEATURE) }
            LinkChip(stringResource(R.string.about_app_releases), Icons.Rounded.NewReleases) { go(Companion.RELEASES) }
        }
    }
}

@Composable
private fun BrandButton(label: String, icon: Painter, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(46.dp).clip(RoundedCornerShape(14.dp)).background(color).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LinkChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick, label = { Text(label) },
        leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
    )
}

/** A one-line community footer for the bottom of long pages. */
@Composable
fun CommunityFooter(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Column(modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            FooterLink(painterResource(R.drawable.brand_discord), "Discord", Discord) { Links.browser(ctx, Project.DISCORD) }
            FooterLink(painterResource(R.drawable.brand_github), "GitHub", MaterialTheme.colorScheme.onSurface) { Links.browser(ctx, Project.GITHUB) }
            FooterLink(rememberVectorPainter(Icons.AutoMirrored.Rounded.MenuBook), stringResource(R.string.about_docs), MaterialTheme.colorScheme.onSurface) { Links.browser(ctx, Project.DOCS) }
            FooterLink(rememberVectorPainter(Icons.Rounded.Language), stringResource(R.string.about_website), MaterialTheme.colorScheme.onSurface) { Links.browser(ctx, Project.WEBSITE) }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "JellyGlance Companion ${BuildConfig.VERSION_NAME} · jellyglance.com",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FooterLink(icon: Painter, label: String, tint: Color, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/**
 * The app's launcher icon exactly as Android draws it on the home screen (the phone's icon shape,
 * background and artwork), so it always matches.
 */
@Composable
fun AppIcon(size: androidx.compose.ui.unit.Dp) {
    val ctx = LocalContext.current
    val icon = remember {
        runCatching { ctx.packageManager.getApplicationIcon(ctx.packageName) }.getOrNull()
            ?.toBitmap(192, 192)?.asImageBitmap()
    }
    if (icon != null) Image(icon, null, Modifier.size(size))
    else Image(painterResource(R.drawable.jelly_logo), null, Modifier.size(size))
}

/** A screen title with the JellyGlance mark in front, for the main tabs. */
@Composable
fun BrandTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(30.dp)
        Spacer(Modifier.width(10.dp))
        // A compact bar (no tall collapsing header), with the title a touch bolder than a plain one.
        Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** Like the web sidebar's footer: JellyGlance version, Discord and GitHub stars. */
@Composable
fun BrandStrip(vm: AppViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val update = rememberServerUpdate(vm)
    val brand = LocalBrand.current
    Row(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(JgPurple.copy(alpha = 0.22f), JgTeal.copy(alpha = 0.12f))))
            .border(1.dp, JgPurple.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dev.nerdytech.jellyglance.ui.components.JellyMark(44.dp, animate = false)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            dev.nerdytech.jellyglance.ui.components.Wordmark(18.dp)
            Text(
                listOfNotNull(
                    update?.current?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.about_server_version, it) },
                    if (update?.available == true) stringResource(R.string.about_update_available_lower) else null,
                )
                    .joinToString(" · ").ifBlank { "Companion ${BuildConfig.VERSION_NAME}" },
                style = MaterialTheme.typography.labelMedium, color = if (update?.available == true) brand.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Discord).clickable { Links.browser(ctx, Project.DISCORD) }.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.brand_discord), null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.about_join_discord), color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable { Links.browser(ctx, Project.GITHUB) }.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Star, null, tint = Color(0xFFF5C518), modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(update?.stars?.takeIf { it > 0 }?.let { stringResource(R.string.about_stars_on_github, it) } ?: stringResource(R.string.about_star_on_github), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
