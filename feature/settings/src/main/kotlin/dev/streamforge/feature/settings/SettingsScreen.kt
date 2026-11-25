package dev.streamforge.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.designsystem.component.SfSecondaryButton
import dev.streamforge.core.designsystem.component.SfTextButton
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.domain.repository.AppSettings
import dev.streamforge.core.domain.repository.AuthRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.domain.repository.SettingsRepository
import dev.streamforge.core.model.DownloadQuality
import dev.streamforge.core.model.Profile
import dev.streamforge.core.model.ProfilePreferences
import dev.streamforge.core.navigation.CreditsKey
import dev.streamforge.core.navigation.LocalNavigator
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(val profile: Profile? = null, val app: AppSettings = AppSettings())

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    val state: StateFlow<SettingsUiState> = combine(profiles.activeProfile, settings.settings, ::SettingsUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun updatePrefs(transform: (ProfilePreferences) -> ProfilePreferences) {
        val p = state.value.profile ?: return
        viewModelScope.launch { profiles.updatePreferences(p.id, transform(p.preferences)) }
    }

    fun setQuality(q: DownloadQuality) = viewModelScope.launch { settings.setDefaultDownloadQuality(q) }
    fun setWifiOnly(v: Boolean) = viewModelScope.launch { settings.setDownloadOnWifiOnly(v) }
    fun signOut() = viewModelScope.launch { auth.logout() }
}

@Composable
fun SettingsRoute(viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val prefs = state.profile?.preferences ?: ProfilePreferences()
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = navigator::back) { Icon(SfIcons.Back, "Back", tint = ForgeColors.Bone) }
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        Section("Playback · ${state.profile?.name.orEmpty()}")
        Toggle("Autoplay next episode", prefs.autoplayNext) { v -> viewModel.updatePrefs { it.copy(autoplayNext = v) } }
        Toggle("Subtitles on by default", prefs.subtitlesEnabled) { v -> viewModel.updatePrefs { it.copy(subtitlesEnabled = v) } }
        Toggle("Data saver on mobile data", prefs.cellularDataSaver, "Caps video around 1.5 Mbps on cellular.") { v -> viewModel.updatePrefs { it.copy(cellularDataSaver = v) } }
        HorizontalDivider(color = ForgeColors.Iron)
        Section("Downloads")
        Toggle("Download on Wi-Fi only", state.app.downloadOnWifiOnly) { viewModel.setWifiOnly(it) }
        Text("Default download quality", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DownloadQuality.entries.forEach { q ->
                FilterChip(selected = state.app.defaultDownloadQuality == q, onClick = { viewModel.setQuality(q) }, label = { Text("${q.label} (up to ${q.maxVideoHeight}p)") })
            }
        }
        HorizontalDivider(color = ForgeColors.Iron)
        Section("About")
        SfTextButton("Credits & licences", onClick = { navigator.navigate(CreditsKey) })
        SfSecondaryButton("Sign out", onClick = viewModel::signOut, modifier = Modifier.fillMaxWidth())
    }
}

@Composable private fun Section(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = ForgeColors.Ember, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun Toggle(label: String, checked: Boolean, help: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            help?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ForgeColors.Fog) }
        }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = label })
    }
}

/** Attribution required by CC BY content and third-party test streams (docs/THIRD_PARTY_NOTICES.md). */
@Composable
fun CreditsRoute() {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = navigator::back) { Icon(SfIcons.Back, "Back", tint = ForgeColors.Bone) }
            Text("Credits & licences", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        listOf(
            "StreamForge" to "Original portfolio app. Source code licensed under Apache-2.0. All fictional titles, synopses and procedurally generated artwork are original to this project.",
            "Open movies" to "Big Buck Bunny (2008), Sintel (2010) and Tears of Steel (2012) © Blender Foundation, licensed CC BY 3.0. Elephants Dream (2006) © Blender Foundation / Netherlands Media Art Institute, CC BY 2.5. Artwork shown in the app is generated, not taken from the films.",
            "Test streams" to "Streams are played from their original hosts and never redistributed: Apple HLS examples, Unified Streaming demo (Tears of Steel), Shaka Player demo assets (Google), Mux test streams, DASH-IF test vectors (Akamai), ExoPlayer test media and Google's Widevine test content and UAT licence server. Titles marked \"Demo stream\" play test content, not their own film.",
            "Libraries" to "AndroidX (Jetpack Compose, Media3, Room, WorkManager, DataStore, Navigation 3), Kotlin, kotlinx.coroutines & serialization, Dagger/Hilt, OkHttp, Retrofit, Coil, Tink, Timber — Apache-2.0.",
            "Icons" to "Material Symbols by Google, Apache-2.0.",
        ).forEach { (title, body) ->
            Text(title, style = MaterialTheme.typography.titleMedium, color = ForgeColors.Ember)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
