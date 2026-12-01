package io.github.bgaurav7.litekernel.templates

/**
 * Thrown when [KernelPromptTemplate.renderStrict] or [KernelPromptTemplate.validate] fails.
 */
class TemplateValidationException(message: String) : IllegalArgumentException(message)
