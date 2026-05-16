package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository
import com.cortexswarm.cortexkernel.demo.domain.models.PluginSummary

class GetPluginsUseCase(
    private val repository: ChatRepository,
) {
    operator fun invoke(): List<PluginSummary> = repository.getPlugins()
}
