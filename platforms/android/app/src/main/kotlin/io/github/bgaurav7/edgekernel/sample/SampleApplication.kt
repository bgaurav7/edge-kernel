package io.github.bgaurav7.edgekernel.sample

import android.app.Application
import io.github.bgaurav7.edgekernel.sample.data.connector.ModelNotStagedException
import io.github.bgaurav7.edgekernel.sample.di.AppContainer

class SampleApplication : Application() {
    /** Null when the model is not staged; [startupError] says where to put it. */
    var appContainer: AppContainer? = null
        private set
    var startupError: String? = null
        private set

    override fun onCreate() {
        super.onCreate()
        try {
            appContainer = AppContainer(this)
        } catch (e: ModelNotStagedException) {
            startupError = e.message
        }
    }
}
