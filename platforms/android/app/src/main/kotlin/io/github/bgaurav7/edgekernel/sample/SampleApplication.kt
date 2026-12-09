package io.github.bgaurav7.edgekernel.sample

import android.app.Application
import io.github.bgaurav7.edgekernel.sample.di.AppContainer

class SampleApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }
}
