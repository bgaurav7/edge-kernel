package io.github.bgaurav7.edgekernel.demo

import android.app.Application
import io.github.bgaurav7.edgekernel.demo.di.AppContainer

class DemoApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }
}
