package io.github.bgaurav7.edgekernel.sample.data.connector

class ModelNotStagedException(
    val relativePath: String,
) : IllegalStateException(
    "Model not found.\n\nStage the Gemma model in:\nfilesDir/$relativePath\n\nThen restart the application.",
)
