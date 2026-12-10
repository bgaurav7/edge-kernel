package io.github.bgaurav7.edgekernel.sample.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bgaurav7.edgekernel.sample.SampleApplication
import io.github.bgaurav7.edgekernel.sample.presentation.navigation.AppNav
import io.github.bgaurav7.edgekernel.sample.presentation.theme.EdgeKernelTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A Lab run takes minutes; the screen locking would stop it.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as SampleApplication
        setContent {
            EdgeKernelTheme {
                val container = app.appContainer
                if (container != null) {
                    AppNav(container = container)
                } else {
                    // A Surface sets the text colour; without it night mode shows black text on dark.
                    Surface(Modifier.fillMaxSize()) {
                        Box(Modifier.padding(24.dp)) { Text(app.startupError.orEmpty()) }
                    }
                }
            }
        }
    }
}
