package com.cortexswarm.cortexkernel.demo.presentation.info

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.usecases.FetchModelInfoUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class InfoViewModel(
    fetchModelInfo: FetchModelInfoUseCase,
    repository: ChatRepository,
) : ViewModel() {

    val uiState: StateFlow<InfoUiState> = combine(
        repository.messages,
        repository.instructions,
    ) { _, _ ->
        val info = fetchModelInfo()
        InfoUiState(
            connectorName = info.connectorName,
            modelId = info.modelId,
            turnCount = info.turnCount,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InfoUiState(),
    )
}
