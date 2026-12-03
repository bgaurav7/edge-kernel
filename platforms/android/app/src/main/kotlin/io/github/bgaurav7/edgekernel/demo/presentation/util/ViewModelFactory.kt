package io.github.bgaurav7.edgekernel.demo.presentation.util

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.github.bgaurav7.edgekernel.demo.di.AppContainer
import io.github.bgaurav7.edgekernel.demo.presentation.chat.ChatViewModel
import io.github.bgaurav7.edgekernel.demo.presentation.info.InfoViewModel
import io.github.bgaurav7.edgekernel.demo.presentation.settings.SettingsViewModel

class ViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(ChatViewModel::class.java) -> {
                ChatViewModel(repository = container.chatRepository) as T
            }
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                SettingsViewModel(repository = container.chatRepository) as T
            }
            modelClass.isAssignableFrom(InfoViewModel::class.java) -> {
                InfoViewModel(repository = container.chatRepository) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
