package com.cortexswarm.cortexkernel.demo.data.connector

class ModelNotStagedException(
    val relativePath: String,
) : IllegalStateException(
    "LiteRT-LM model not found at filesDir/$relativePath. " +
        "Run `make dev a` from the cortexkernel repo to stage the model, " +
        "or push the .litertlm file into the app files directory.",
)
