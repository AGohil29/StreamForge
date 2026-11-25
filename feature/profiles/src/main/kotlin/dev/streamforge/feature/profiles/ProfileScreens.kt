package dev.streamforge.feature.profiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.streamforge.core.designsystem.component.SfPrimaryButton
import dev.streamforge.core.designsystem.component.SfTag
import dev.streamforge.core.designsystem.component.SfTextButton
import dev.streamforge.core.designsystem.component.Wordmark
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.navigation.EditProfileKey
import dev.streamforge.core.navigation.HomeKey
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.ui.ProfileAvatar

@Composable
fun ProfilePickerRoute(viewModel: ProfilePickerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Wordmark()
        Spacer(Modifier.height(32.dp))
        Text(if (state.isManaging) "Manage profiles" else "Who's watching?", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(24.dp))
        if (state.loading) {
            CircularProgressIndicator()
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(120.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.widthIn(max = 640.dp),
            ) {
                items(state.profiles, key = { it.id }) { p ->
                    Column(
                        Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(role = Role.Button) {
                                if (state.isManaging) {
                                    navigator.navigate(EditProfileKey(p.id))
                                } else {
                                    viewModel.select(p.id)
                                    navigator.replaceAll(HomeKey)
                                }
                            }
                            .padding(8.dp)
                            .testTag("profile_${p.name}")
                            .semantics(mergeDescendants = true) { contentDescription = if (state.isManaging) "Edit ${p.name}" else "Watch as ${p.name}" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            ProfileAvatar(p.name, p.avatarSeed)
                            if (state.isManaging) {
                                Icon(SfIcons.Tune, null, tint = ForgeColors.Bone, modifier = Modifier.align(Alignment.Center).size(32.dp))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(p.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        if (p.isKids) SfTag("KIDS")
                    }
                }
                if (state.canAdd) {
                    item(key = "add") {
                        Column(
                            Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { navigator.navigate(EditProfileKey(null)) }.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                                Icon(SfIcons.Add, contentDescription = "Add profile", tint = ForgeColors.Fog, modifier = Modifier.size(40.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Add", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            SfTextButton(if (state.isManaging) "Done" else "Manage profiles", onClick = viewModel::toggleManage)
        }
    }
}

@Composable
fun EditProfileRoute(key: EditProfileKey) {
    val viewModel = hiltViewModel<EditProfileViewModel, EditProfileViewModel.Factory>(key = key.toString()) { it.create(key.profileId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    LaunchedEffect(state.done) { if (state.done) navigator.back() }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).widthIn(max = 480.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(if (state.isNew) "Add profile" else "Edit profile", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        OutlinedTextField(
            value = state.name,
            onValueChange = viewModel::onName,
            label = { Text("Name") },
            singleLine = true,
            isError = state.error != null,
            supportingText = { Text(state.error ?: "${state.name.length}/20") },
            modifier = Modifier.fillMaxWidth().testTag("profile_name"),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Kids profile", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("Only titles rated 7+ and under, enforced by the server and this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = state.isKids, onCheckedChange = viewModel::onKids, modifier = Modifier.semantics { contentDescription = "Kids profile" })
        }
        SfPrimaryButton("Save", onClick = viewModel::save, loading = state.saving, modifier = Modifier.fillMaxWidth())
        if (state.canDelete) SfTextButton("Delete profile", onClick = viewModel::delete)
        Text(
            "Profiles have no PIN in this version, so a kids profile can switch to another profile.",
            style = MaterialTheme.typography.bodySmall,
            color = ForgeColors.Smoke,
            textAlign = TextAlign.Start,
        )
    }
}
