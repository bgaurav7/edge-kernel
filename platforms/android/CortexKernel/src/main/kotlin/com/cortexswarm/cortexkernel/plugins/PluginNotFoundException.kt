package com.cortexswarm.cortexkernel.plugins

/** Thrown when a requested plugin name is not found in the [PluginRegistry]. */
class PluginNotFoundException(val pluginName: String) :
    Exception("Plugin '$pluginName' is not registered in the kernel.")
