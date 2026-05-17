package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.diagnostics.AgentDiagnostics

class GetDiagnosticsUseCase(private val repository: ChatRepository) {
    operator fun invoke(): AgentDiagnostics? = repository.getLatestDiagnostics()
}
