package io.github.bgaurav7.litekernel.demo.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.bgaurav7.litekernel.demo.DemoApplication
import io.github.bgaurav7.litekernel.demo.presentation.navigation.AppNav
import io.github.bgaurav7.litekernel.demo.presentation.theme.LiteKernelTheme

class MainActivity : ComponentActivity() {

    private val container by lazy { (application as DemoApplication).appContainer }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiteKernelTheme {
                AppNav(container = container)
            }
        }
    }
}
