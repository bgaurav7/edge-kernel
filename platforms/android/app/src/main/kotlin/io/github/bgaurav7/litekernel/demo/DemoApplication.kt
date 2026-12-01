package io.github.bgaurav7.litekernel.demo

import android.app.Application
import io.github.bgaurav7.litekernel.demo.di.AppContainer

class DemoApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }
}
