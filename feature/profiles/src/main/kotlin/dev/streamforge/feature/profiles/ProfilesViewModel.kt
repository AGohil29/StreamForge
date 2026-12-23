package dev.streamforge.feature.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.model.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfilePickerUiState(val profiles: List<Profile> = emptyList(), val isManaging: Boolean = false, val loading: Boolean = true) {
    val canAdd: Boolean get() = profiles.size < Profile.MAX_PROFILES
}

@HiltViewModel
class ProfilePickerViewModel @Inject constructor(private val repo: ProfileRepository) : ViewModel() {
    private val managing = MutableStateFlow(false)
    private val loaded = MutableStateFlow(false)

    val state: StateFlow<ProfilePickerUiState> = combine(repo.profiles, managing, loaded) { p, m, l ->
        ProfilePickerUiState(p, m, loading = !l && p.isEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfilePickerUiState())

    init {
        viewModelScope.launch {
            repo.refresh()
            loaded.value = true
        }
    }

    fun toggleManage() = managing.update { !it }

    /**
     * [onSelected] runs only once the choice is stored. Leaving the picker clears this ViewModel and
     * cancels its scope, so navigating first could drop the write and strand Home without a profile.
     */
    fun select(id: String, onSelected: () -> Unit) = viewModelScope.launch {
        repo.select(id)
        onSelected()
    }
}

data class EditProfileUiState(
    val name: String = "",
    val isKids: Boolean = false,
    val isNew: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
    val canDelete: Boolean = false,
)

@HiltViewModel(assistedFactory = EditProfileViewModel.Factory::class)
class EditProfileViewModel @AssistedInject constructor(
    private val repo: ProfileRepository,
    @Assisted private val profileId: String?,
) : ViewModel() {
    @AssistedFactory interface Factory {
        fun create(profileId: String?): EditProfileViewModel
    }

    private val _state = MutableStateFlow(EditProfileUiState(isNew = profileId == null))
    val state: StateFlow<EditProfileUiState> = _state.asStateFlow()
    private var original: Profile? = null

    init {
        if (profileId != null) {
            viewModelScope.launch {
                val all = repo.profiles.first()
                original = all.firstOrNull { it.id == profileId }
                original?.let { p -> _state.update { it.copy(name = p.name, isKids = p.isKids, canDelete = all.size > 1) } }
            }
        }
    }

    fun onName(value: String) = _state.update { it.copy(name = value.take(20), error = null) }
    fun onKids(value: Boolean) = _state.update { it.copy(isKids = value) }

    fun save() {
        val s = _state.value
        if (s.name.isBlank()) {
            _state.update { it.copy(error = "Enter a name") }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val result = original?.let { repo.update(it.copy(name = s.name.trim(), isKids = s.isKids, maxMaturityRank = if (s.isKids) 1 else 4)) }
                ?: repo.create(s.name, s.isKids)
            _state.update { st ->
                when (result) {
                    is DataResult.Success -> st.copy(saving = false, done = true)
                    is DataResult.Failure -> st.copy(saving = false, error = result.error.message())
                }
            }
        }
    }

    fun delete() {
        val id = profileId ?: return
        viewModelScope.launch {
            when (val r = repo.delete(id)) {
                is DataResult.Success -> _state.update { it.copy(done = true) }
                is DataResult.Failure -> _state.update { it.copy(error = r.error.message()) }
            }
        }
    }

    private fun DomainError.message() = when (this) {
        is DomainError.Validation -> message
        DomainError.Offline -> "You're offline. Profiles can be changed when you reconnect."
        else -> "Couldn't save the profile. Try again."
    }
}
