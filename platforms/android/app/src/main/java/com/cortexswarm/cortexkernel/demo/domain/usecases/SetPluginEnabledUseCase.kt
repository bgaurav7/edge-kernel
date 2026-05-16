package com.cortexswarm.cortexkernel.demo.domain.usecases

import com.cortexswarm.cortexkernel.demo.data.repository.ChatRepository

class SetPluginEnabledUseCase(
    private val repository: ChatRepository,
) {
    operator fun invoke(pluginName: String, enabled: Boolean) {
        repository.setPluginEnabled(pluginName, enabled)
    }
}
