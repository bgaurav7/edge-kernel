package com.cortexswarm.cortexkernel.demo.presentation.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cortexswarm.cortexkernel.demo.di.AppContainer
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatScreen
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatViewModel
import com.cortexswarm.cortexkernel.demo.presentation.info.InfoScreen
import com.cortexswarm.cortexkernel.demo.presentation.info.InfoViewModel
import com.cortexswarm.cortexkernel.demo.presentation.plugins.PluginsScreen
import com.cortexswarm.cortexkernel.demo.presentation.plugins.PluginsViewModel
import com.cortexswarm.cortexkernel.demo.presentation.settings.SettingsScreen
import com.cortexswarm.cortexkernel.demo.presentation.settings.SettingsViewModel

private enum class AppTab(val label: String) {
    Chat("Chat"),
    Settings("Settings"),
    Plugins("Plugins"),
    Info("Info"),
}

@Composable
fun AppNav(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = AppTab.entries

    val chatViewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModelFactory(container))
    val infoViewModel: InfoViewModel = viewModel(factory = InfoViewModelFactory(container))
    val pluginsViewModel: PluginsViewModel = viewModel(factory = PluginsViewModelFactory(container))

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                imageVector = when (tab) {
                                    AppTab.Chat -> Icons.AutoMirrored.Filled.Chat
                                    AppTab.Settings -> Icons.Filled.Settings
                                    AppTab.Plugins -> Icons.Filled.Build
                                    AppTab.Info -> Icons.Filled.Info
                                },
                                contentDescription = tab.label,
                            )
                        },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        when (tabs[selectedTab]) {
            AppTab.Chat -> ChatScreen(
                viewModel = chatViewModel,
                modifier = Modifier.padding(padding),
            )
            AppTab.Settings -> SettingsScreen(
                viewModel = settingsViewModel,
                modifier = Modifier.padding(padding),
            )
            AppTab.Plugins -> PluginsScreen(
                viewModel = pluginsViewModel,
                modifier = Modifier.padding(padding),
            )
            AppTab.Info -> InfoScreen(
                viewModel = infoViewModel,
                modifier = Modifier.padding(padding),
            )
        }
    }
}
