package dev.streamforge.feature.devtools

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.analytics.QoeAggregate
import dev.streamforge.core.analytics.QoeRepository
import dev.streamforge.core.analytics.QoeSessionRecord
import dev.streamforge.core.designsystem.component.SfSecondaryButton
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.domain.repository.BackendFaultConfig
import dev.streamforge.core.domain.repository.DevControls
import dev.streamforge.core.domain.repository.MediaFaultConfig
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.playback.DeviceMediaInfo
import dev.streamforge.core.playback.DrmCapabilities
import java.util.Locale
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DevToolsUiState(
    val available: Boolean = false,
    val backend: BackendFaultConfig = BackendFaultConfig(),
    val media: MediaFaultConfig = MediaFaultConfig(),
    val refreshCount: Int = 0,
    val sessions: List<QoeSessionRecord> = emptyList(),
    val drm: DrmCapabilities? = null,
) {
    /** Dashboard aggregates exclude emulator and fault-injected sessions unless that's all we have. */
    val realDeviceAggregate: QoeAggregate get() = QoeAggregate.of(sessions.filter { !it.context.isEmulator && !it.context.faultInjectionActive }.mapNotNull { it.summary })
    val allAggregate: QoeAggregate get() = QoeAggregate.of(sessions.mapNotNull { it.summary })
}

@HiltViewModel
class DevToolsViewModel @Inject constructor(
    private val controls: Optional<DevControls>,
    private val qoe: QoeRepository,
    private val deviceInfo: DeviceMediaInfo,
) : ViewModel() {
    private val drm = MutableStateFlow<DrmCapabilities?>(null)
    private val dev = controls.orElse(null)

    val state: StateFlow<DevToolsUiState> = combine(
        dev?.backendFaults ?: flowOf(BackendFaultConfig()),
        dev?.mediaFaults ?: flowOf(MediaFaultConfig()),
        dev?.tokenRefreshCount ?: flowOf(0),
        qoe.sessions(100),
        drm,
    ) { b, m, r, s, d -> DevToolsUiState(dev != null, b, m, r, s, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DevToolsUiState())

    init {
        viewModelScope.launch { drm.value = withContext(Dispatchers.IO) { deviceInfo.drmCapabilities() } }
    }

    fun backend(transform: (BackendFaultConfig) -> BackendFaultConfig) = dev?.updateBackend(transform)
    fun media(transform: (MediaFaultConfig) -> MediaFaultConfig) = dev?.updateMedia(transform)
    fun expireToken() = dev?.expireAccessTokenNow()
    suspend fun export(): String = qoe.exportJson()
}

@Composable
fun DevToolsRoute(viewModel: DevToolsViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().testTag("devtools"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                IconButton(onClick = navigator::back) { Icon(SfIcons.Back, "Back", tint = ForgeColors.Bone) }
                Text("Developer tools", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        item {
            Card("Simulated backend (mock flavour)") {
                Note("Everything here is simulated. Sessions run while a fault is active are flagged and excluded from real-device aggregates.")
                Labeled("API latency: ${s.backend.latencyMs} ms") { Slider(s.backend.latencyMs.toFloat(), { v -> viewModel.backend { it.copy(latencyMs = v.toLong()) } }, valueRange = 0f..5_000f) }
                Labeled("API error rate: ${s.backend.errorRatePercent}%") { Slider(s.backend.errorRatePercent.toFloat(), { v -> viewModel.backend { it.copy(errorRatePercent = v.toInt()) } }, valueRange = 0f..100f) }
                Toggle("API offline", s.backend.offline) { v -> viewModel.backend { it.copy(offline = v) } }
                Toggle("Malformed JSON on GET", s.backend.malformedJson) { v -> viewModel.backend { it.copy(malformedJson = v) } }
                Labeled("Access token TTL (new logins/refreshes): ${s.backend.accessTokenTtlSeconds} s") {
                    Slider(s.backend.accessTokenTtlSeconds.toFloat(), { v -> viewModel.backend { it.copy(accessTokenTtlSeconds = v.toLong().coerceAtLeast(30)) } }, valueRange = 30f..900f)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SfSecondaryButton("Revoke next 20 calls (401 storm)", onClick = { viewModel.backend { it.copy(forceUnauthorizedNext = 20) } })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SfSecondaryButton("Expire access token now", onClick = viewModel::expireToken)
                    Text("Refreshes: ${s.refreshCount}", style = MaterialTheme.typography.bodyMedium, color = ForgeColors.Bone, modifier = Modifier.testTag("refresh_count"))
                }
            }
        }
        item {
            Card("Simulated media network") {
                Toggle("Fail all media requests (drop network mid-playback)", s.media.failMediaRequests) { v -> viewModel.media { it.copy(failMediaRequests = v) } }
                Note("Turn on during playback to watch rebuffer → recovery → wait-for-network; turn off and playback resumes.")
            }
        }
        item {
            Card("Device DRM") {
                val d = s.drm
                Mono(
                    if (d == null) {
                        "Querying…"
                    } else {
                        "Widevine: ${if (d.widevineSupported) "yes" else "no"}\nSecurity level: ${d.widevineSecurityLevel ?: "—"}\nHDCP: ${d.hdcpLevel ?: "—"} (max ${d.maxHdcpLevel ?: "—"})\nCDM version: ${d.widevineVersion ?: "—"}\nClearKey: ${if (d.clearKeySupported) "yes" else "no"}" + (d.error?.let { "\nError: $it" } ?: "")
                    },
                )
            }
        }
        item {
            Card("QoE dashboard") {
                val real = s.realDeviceAggregate
                val all = s.allAggregate
                Mono(
                    "Physical device, no faults (${real.sessions} sessions)\n" + aggregateText(real) +
                        "\n\nAll sessions incl. emulator/faults (${all.sessions})\n" + aggregateText(all),
                )
                SfSecondaryButton("Export sessions as JSON", onClick = {
                    scope.launch {
                        val json = viewModel.export()
                        val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_TEXT, json).putExtra(Intent.EXTRA_SUBJECT, "StreamForge QoE export")
                        context.startActivity(Intent.createChooser(send, "Export QoE sessions"))
                    }
                })
            }
        }
        items(s.sessions, key = { it.context.sessionId }) { r ->
            val sm = r.summary
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).background(ForgeColors.Coal, MaterialTheme.shapes.small).padding(10.dp)) {
                Text(
                    "${r.context.contentId} · ${r.context.drmScheme} · ${r.context.networkAtStart}" + (if (r.context.isEmulator) " · EMULATOR" else "") + (if (r.context.faultInjectionActive) " · FAULTS" else ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = ForgeColors.Ember,
                )
                Mono(
                    if (sm == null) {
                        "in progress…"
                    } else {
                        "TTFF ${sm.ttffMs ?: "—"} ms · rebuffers ${sm.rebufferCount} (${pct(sm.rebufferRatio)}) · avg ${sm.timeWeightedBitrate?.div(1000) ?: "—"} kbps · " +
                            "switches ↑${sm.upSwitches}/↓${sm.downSwitches} · dropped ${sm.droppedFrames} · recoveries ${sm.recoveryAttempts} · end ${sm.endReason ?: "—"}" +
                            (if (sm.exitedBeforeStart) " · EBVS" else "") + (if (sm.startFailure) " · VSF" else "") + (if (sm.playbackFailure) " · VPF" else "")
                    },
                )
            }
        }
    }
}

private fun aggregateText(a: QoeAggregate) =
    "TTFF p50 ${a.ttffP50Ms ?: "—"} ms · p90 ${a.ttffP90Ms ?: "—"} ms\nEBVS ${pct(a.ebvsRate)} · VSF ${pct(a.startFailureRate)} · VPF ${pct(a.playbackFailureRate)}\nMean rebuffer ratio ${pct(a.meanRebufferRatio)} · mean bitrate ${a.meanBitrate?.div(1000) ?: "—"} kbps"

private fun pct(v: Double) = String.format(Locale.US, "%.1f%%", v * 100)

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).background(ForgeColors.Coal, MaterialTheme.shapes.medium).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = ForgeColors.Ember)
        content()
        HorizontalDivider(color = ForgeColors.Iron)
    }
}

@Composable private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = ForgeColors.Fog)
@Composable private fun Mono(text: String) = Text(text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = ForgeColors.Bone)

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = ForgeColors.Bone)
    content()
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = ForgeColors.Bone, modifier = Modifier.weight(1f))
        Switch(checked, onChange, modifier = Modifier.semantics { contentDescription = label })
    }
}
