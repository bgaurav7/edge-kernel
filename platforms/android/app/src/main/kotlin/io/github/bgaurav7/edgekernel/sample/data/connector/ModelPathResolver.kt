package io.github.bgaurav7.edgekernel.sample.data.connector

import android.content.Context
import java.io.File

object ModelPathResolver {
    const val DEFAULT_MODEL_RELATIVE = "litertlm/gemma-4-E2B-it.litertlm"

    fun resolve(context: Context, relativePath: String = DEFAULT_MODEL_RELATIVE): String =
        File(context.filesDir, relativePath).absolutePath

    fun exists(context: Context, relativePath: String = DEFAULT_MODEL_RELATIVE): Boolean =
        File(context.filesDir, relativePath).isFile

    fun listModels(context: Context): List<String> {
        val dir = File(context.filesDir, "litertlm")
        val found = dir.listFiles { f -> f.isFile && f.name.endsWith(".litertlm") }
            ?.map { "litertlm/${it.name}" }
            ?.sorted()
            ?: emptyList()
        return found.ifEmpty { listOf(DEFAULT_MODEL_RELATIVE) }
    }
}
