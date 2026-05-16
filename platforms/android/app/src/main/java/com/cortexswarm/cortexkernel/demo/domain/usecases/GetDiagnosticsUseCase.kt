package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.TurnDiagnostics

class GetDiagnosticsUseCase(private val repository: ChatRepository) {
    operator fun invoke(): TurnDiagnostics? = repository.getLatestDiagnostics()
}
