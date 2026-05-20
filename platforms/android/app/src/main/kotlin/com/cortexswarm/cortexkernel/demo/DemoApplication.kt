package com.cortexswarm.cortexkernel.demo

import android.app.Application
import com.cortexswarm.cortexkernel.demo.di.AppContainer

class DemoApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }
}
