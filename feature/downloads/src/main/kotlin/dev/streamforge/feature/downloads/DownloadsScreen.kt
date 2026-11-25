package dev.streamforge.feature.downloads

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.designsystem.component.SfMessageState
import dev.streamforge.core.designsystem.component.SfProgressBar
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.domain.repository.AppSettings
import dev.streamforge.core.domain.repository.DownloadRepository
import dev.streamforge.core.domain.repository.SettingsRepository
import dev.streamforge.core.model.DownloadItem
import dev.streamforge.core.model.DownloadState
import dev.streamforge.core.model.StorageInfo
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.navigation.PlayerKey
import dev.streamforge.core.ui.SfImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

data class DownloadsUiState(val items: List<DownloadItem> = emptyList(), val settings: AppSettings = AppSettings(), val storage: StorageInfo? = null)

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val repo: DownloadRepository,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {
    private val storage = MutableStateFlow<StorageInfo?>(null)
    val state: StateFlow<DownloadsUiState> = combine(repo.downloads, settingsRepo.settings, storage, ::DownloadsUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadsUiState())

    init {
        refreshStorage()
    }

    fun refreshStorage() = viewModelScope.launch { storage.value = repo.storageInfo() }
    fun pause(id: String) = viewModelScope.launch { repo.pause(id) }
    fun resume(id: String) = viewModelScope.launch { repo.resume(id) }
    fun retry(id: String) = viewModelScope.launch { repo.retry(id) }
    fun remove(id: String) = viewModelScope.launch {
        repo.remove(id)
        refreshStorage()
    }
    fun setWifiOnly(v: Boolean) = viewModelScope.launch { settingsRepo.setDownloadOnWifiOnly(v) }
}

@Composable
fun DownloadsRoute(viewModel: DownloadsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Text("Downloads", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Download on Wi-Fi only", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                state.storage?.let {
                    Text(
                        "Using ${Formatter.formatShortFileSize(context, it.usedByDownloadsBytes)} · ${Formatter.formatShortFileSize(context, it.availableBytes)} free",
                        style = MaterialTheme.typography.bodySmall,
                        color = ForgeColors.Fog,
                    )
                }
            }
            Switch(checked = state.settings.downloadOnWifiOnly, onCheckedChange = viewModel::setWifiOnly, modifier = Modifier.semantics { contentDescription = "Download on Wi-Fi only" })
        }
        if (state.items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SfMessageState("No downloads yet", "Download movies and episodes from their details page to watch offline.", icon = SfIcons.Download)
            }
        } else {
            LazyColumn(Modifier.testTag("downloads_list"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.items, key = { it.contentId }) { item ->
                    DownloadRow(
                        item = item,
                        onPlay = { navigator.navigate(PlayerKey(item.contentId)) },
                        onPause = { viewModel.pause(item.contentId) },
                        onResume = { viewModel.resume(item.contentId) },
                        onRetry = { viewModel.retry(item.contentId) },
                        onRemove = { viewModel.remove(item.contentId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(item: DownloadItem, onPlay: () -> Unit, onPause: () -> Unit, onResume: () -> Unit, onRetry: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = item.state == DownloadState.COMPLETED, onClick = onPlay)
            .semantics(mergeDescendants = true) { contentDescription = "${item.title}, ${label(item)}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfImage(item.artworkUrl, null, Modifier.width(120.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            item.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ForgeColors.Fog) }
            Text(label(item), style = MaterialTheme.typography.bodySmall, color = if (item.state == DownloadState.FAILED) MaterialTheme.colorScheme.error else ForgeColors.Fog)
            item.failureReason?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ForgeColors.EmberBright) }
            if (item.state == DownloadState.DOWNLOADING || item.state == DownloadState.PAUSED) {
                Spacer(Modifier.height(4.dp))
                SfProgressBar(item.percent / 100f)
            }
        }
        when (item.state) {
            DownloadState.DOWNLOADING, DownloadState.QUEUED, DownloadState.WAITING_FOR_REQUIREMENTS ->
                IconButton(onClick = onPause) { Icon(SfIcons.Pause, "Pause download", tint = ForgeColors.Bone) }

            DownloadState.PAUSED -> IconButton(onClick = onResume) { Icon(SfIcons.Play, "Resume download", tint = ForgeColors.Bone) }

            DownloadState.FAILED -> IconButton(onClick = onRetry) { Icon(SfIcons.Replay, "Retry download", tint = ForgeColors.Bone) }

            DownloadState.COMPLETED -> IconButton(onClick = onPlay) { Icon(SfIcons.Play, "Play offline", tint = ForgeColors.Ember) }

            else -> Unit
        }
        IconButton(onClick = onRemove) { Icon(SfIcons.Delete, "Delete download", tint = ForgeColors.Fog) }
    }
}

private fun label(item: DownloadItem): String = when (item.state) {
    DownloadState.QUEUED -> "Queued"
    DownloadState.WAITING_FOR_REQUIREMENTS -> "Waiting for Wi-Fi"
    DownloadState.DOWNLOADING -> "Downloading ${item.percent.toInt()}% · ${item.quality.label}"
    DownloadState.PAUSED -> "Paused at ${item.percent.toInt()}%"
    DownloadState.COMPLETED -> "Downloaded · ${item.quality.label}" + (item.expiresAtEpochMs?.let { " · expires ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))}" } ?: "")
    DownloadState.FAILED -> "Failed"
    DownloadState.REMOVING -> "Removing"
    DownloadState.EXPIRED -> "Expired — remove and download again"
}
