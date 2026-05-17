package com.cortexswarm.cortexkernel.demo.presentation.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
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
import com.cortexswarm.cortexkernel.demo.di.AppContainer
import com.cortexswarm.cortexkernel.demo.presentation.chat.ChatScreen
import com.cortexswarm.cortexkernel.demo.presentation.info.InfoScreen
import com.cortexswarm.cortexkernel.demo.presentation.settings.SettingsScreen

private enum class AppTab(val label: String) {
    Chat("Chat"),
    Settings("Settings"),
    Info("Info"),
}

@Composable
fun AppNav(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = AppTab.entries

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
                viewModel = container.chatViewModel,
                modifier = Modifier.padding(padding),
            )
            AppTab.Settings -> SettingsScreen(
                viewModel = container.settingsViewModel,
                modifier = Modifier.padding(padding),
            )
            AppTab.Info -> InfoScreen(
                viewModel = container.infoViewModel,
                modifier = Modifier.padding(padding),
            )
        }
    }
}
