package io.github.bgaurav7.edgekernel.templates

/**
 * Thrown when [KernelPromptTemplate.renderStrict] or [KernelPromptTemplate.validate] fails.
 */
class TemplateValidationException(message: String) : IllegalArgumentException(message)
