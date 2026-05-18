package com.cortexswarm.cortexkernel.templates

/**
 * Thrown when [KernelPromptTemplate.renderStrict] or [KernelPromptTemplate.validate] fails.
 */
class TemplateValidationException(message: String) : IllegalArgumentException(message)
