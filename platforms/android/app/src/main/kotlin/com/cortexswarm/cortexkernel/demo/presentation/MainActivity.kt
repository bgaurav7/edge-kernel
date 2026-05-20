package com.cortexswarm.cortexkernel.demo.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.cortexswarm.cortexkernel.demo.DemoApplication
import com.cortexswarm.cortexkernel.demo.presentation.navigation.AppNav
import com.cortexswarm.cortexkernel.demo.presentation.theme.CortexKernelTheme

class MainActivity : ComponentActivity() {

    private val container by lazy { (application as DemoApplication).appContainer }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CortexKernelTheme {
                AppNav(container = container)
            }
        }
    }
}
