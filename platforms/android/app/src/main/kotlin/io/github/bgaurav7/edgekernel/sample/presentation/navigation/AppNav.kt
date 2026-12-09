package io.github.bgaurav7.edgekernel.sample.presentation.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Science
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
import io.github.bgaurav7.edgekernel.sample.di.AppContainer
import io.github.bgaurav7.edgekernel.sample.presentation.chat.ChatScreen
import io.github.bgaurav7.edgekernel.sample.presentation.chat.ChatViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.examples.ExamplesScreen
import io.github.bgaurav7.edgekernel.sample.presentation.info.InfoScreen
import io.github.bgaurav7.edgekernel.sample.presentation.info.InfoViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.lab.LabScreen
import io.github.bgaurav7.edgekernel.sample.presentation.settings.SettingsScreen
import io.github.bgaurav7.edgekernel.sample.presentation.settings.SettingsViewModel
import io.github.bgaurav7.edgekernel.sample.presentation.util.ViewModelFactory

private enum class AppTab(val label: String) {
    Chat("Chat"),
    Examples("Examples"),
    Lab("Lab"),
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
    val factory = ViewModelFactory(container)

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
                                    AppTab.Examples -> Icons.Filled.Build
                                    AppTab.Lab -> Icons.Filled.Science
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
                viewModel = viewModel(factory = factory),
                modifier = Modifier.padding(padding),
            )
            AppTab.Examples -> ExamplesScreen(
                factory = factory,
                modifier = Modifier.padding(padding),
            )
            AppTab.Lab -> LabScreen(
                factory = factory,
                history = container.history,
                modifier = Modifier.padding(padding),
            )
            AppTab.Settings -> SettingsScreen(
                viewModel = viewModel(factory = factory),
                modifier = Modifier.padding(padding),
            )
            AppTab.Info -> InfoScreen(
                viewModel = viewModel(factory = factory),
                modifier = Modifier.padding(padding),
            )
        }
    }
}
