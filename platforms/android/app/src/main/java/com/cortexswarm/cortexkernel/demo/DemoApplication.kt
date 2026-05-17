package com.cortexswarm.cortexkernel.demo

import android.app.Application

/**
 * Loads native libraries before JNI. Names match CMake `OUTPUT_NAME` for Android.
 */
class DemoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("CortexKernelCore")
        System.loadLibrary("CortexKernelAiLiteRtLm")
    }
}
