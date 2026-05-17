package com.cortexswarm.cortexkernel.demo

import android.app.Application

/**
 * Loads native libraries before JNI. Demo uses Core + LiteRT-LM only (same scope as iOS CortexKernelDemo).
 */
class DemoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("CortexKernelCore")
        System.loadLibrary("CortexKernelAiLiteRtLm")
    }
}
