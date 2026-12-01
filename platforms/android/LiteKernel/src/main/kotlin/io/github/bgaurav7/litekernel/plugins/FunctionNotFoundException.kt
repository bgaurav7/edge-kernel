package io.github.bgaurav7.litekernel.plugins

/** Thrown when a requested function is not found within a registered plugin. */
class FunctionNotFoundException(val pluginName: String, val functionName: String) :
    Exception("Function '$functionName' not found in plugin '$pluginName'.")
