package io.github.bgaurav7.edgekernel.sample.presentation.util

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.github.bgaurav7.edgekernel.sample.di.AppContainer
import io.github.bgaurav7.edgekernel.sample.presentation.chat.ChatViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.groupchat.GroupChatViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.info.InfoViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.lab.AccuracyViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.lab.BackendsViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.lab.EdgeEvalViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.lab.PerformanceViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.media.MediaViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.planner.PlannerViewModel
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
                PerformanceViewModel(connector = container.chatConnector, context = container.appContext, history = container.history) as T
            }
            modelClass.isAssignableFrom(AccuracyViewModel::class.java) -> {
                AccuracyViewModel(container.chatConnector, container.appContext, container.history) as T
            }
            modelClass.isAssignableFrom(BackendsViewModel::class.java) -> {
                BackendsViewModel(container::connectorFor, container.appContext, container.history) as T
            }
            modelClass.isAssignableFrom(EdgeEvalViewModel::class.java) -> {
                EdgeEvalViewModel({ container.mediaConnector }, container.appContext, container.evalDir, container.history) as T
            }
            modelClass.isAssignableFrom(PlannerViewModel::class.java) -> {
                PlannerViewModel(connector = container.chatConnector) as T
            }
            modelClass.isAssignableFrom(GroupChatViewModel::class.java) -> {
                GroupChatViewModel(connector = container.chatConnector) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
