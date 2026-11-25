package dev.streamforge.core.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.streamforge.core.designsystem.component.SfProgressBar
import dev.streamforge.core.designsystem.component.SkeletonBlock
import dev.streamforge.core.model.ContinueWatchingItem
import dev.streamforge.core.model.TitleSummary

@Composable
fun PosterCard(title: TitleSummary, onClick: (String) -> Unit, modifier: Modifier = Modifier, width: Dp = 120.dp) {
    Column(
        modifier
            .width(width)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = "Open ${title.name}") { onClick(title.id) }
            .semantics(mergeDescendants = true) { contentDescription = "${title.name}, ${title.year}, rated ${title.maturity.label}" },
    ) {
        SfImage(
            url = title.artwork.posterUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(MaterialTheme.shapes.small),
        )
    }
}

@Composable
fun ContinueWatchingCard(item: ContinueWatchingItem, onClick: (ContinueWatchingItem) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .width(220.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = "Resume ${item.title.name}") { onClick(item) }
            .semantics(mergeDescendants = true) {
                contentDescription = "Resume ${item.title.name}${item.episodeLabel?.let { ", $it" }.orEmpty()}, ${(item.progress * 100).toInt()} percent watched"
            },
    ) {
        Box {
            SfImage(item.title.artwork.backdropUrl, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small))
            SfProgressBar(item.progress, Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 6.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
        item.episodeLabel?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RailHeader(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { contentDescription = "$label row" },
    )
}

/** Horizontal rail with stable keys and content types so Compose can reuse item compositions. */
@Composable
fun TitleRail(label: String, items: List<TitleSummary>, onTitleClick: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        RailHeader(label)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }, contentType = { "poster" }) { title -> PosterCard(title, onTitleClick) }
        }
    }
}

@Composable
fun RailSkeleton(modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 8.dp)) {
        SkeletonBlock(Modifier.padding(horizontal = 16.dp).width(140.dp).height(18.dp))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(4) { SkeletonBlock(Modifier.width(120.dp).aspectRatio(2f / 3f)) }
        }
    }
}
