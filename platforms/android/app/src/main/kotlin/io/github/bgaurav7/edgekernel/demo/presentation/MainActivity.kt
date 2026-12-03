package io.github.bgaurav7.edgekernel.demo.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.bgaurav7.edgekernel.demo.DemoApplication
import io.github.bgaurav7.edgekernel.demo.presentation.navigation.AppNav
import io.github.bgaurav7.edgekernel.demo.presentation.theme.EdgeKernelTheme

class MainActivity : ComponentActivity() {

    private val container by lazy { (application as DemoApplication).appContainer }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EdgeKernelTheme {
                AppNav(container = container)
            }
        }
    }
}
