package io.github.bgaurav7.edgekernel.sample.presentation.util

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.github.bgaurav7.edgekernel.sample.di.AppContainer
import io.github.bgaurav7.edgekernel.sample.presentation.chat.ChatViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.info.InfoViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.lab.PerformanceViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.media.MediaViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.settings.SettingsViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.structured.StructuredViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.tools.ToolsViewModel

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
            modelClass.isAssignableFrom(ToolsViewModel::class.java) -> {
                ToolsViewModel(connector = container.chatConnector) as T
            }
            modelClass.isAssignableFrom(StructuredViewModel::class.java) -> {
                StructuredViewModel(connector = container.chatConnector) as T
            }
            modelClass.isAssignableFrom(MediaViewModel::class.java) -> {
                MediaViewModel(connector = { container.mediaConnector }) as T
            }
            modelClass.isAssignableFrom(PerformanceViewModel::class.java) -> {
                PerformanceViewModel(connector = container.chatConnector, context = container.appContext) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
