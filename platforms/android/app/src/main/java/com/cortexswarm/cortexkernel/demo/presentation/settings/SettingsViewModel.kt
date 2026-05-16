package com.cortexswarm.cortexkernel.demo.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.usecases.UpdateInstructionsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

class SettingsViewModel(
    private val updateInstructions: UpdateInstructionsUseCase,
    repository: ChatRepository,
) : ViewModel() {

    private val showConfirmation = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.instructions,
        showConfirmation,
    ) { instructions, confirmed ->
        SettingsUiState(
            instructions = instructions,
            showAppliedConfirmation = confirmed,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun applyInstructions(text: String) {
        updateInstructions(text)
        showConfirmation.update { true }
    }

    fun dismissConfirmation() {
        showConfirmation.update { false }
    }
}
