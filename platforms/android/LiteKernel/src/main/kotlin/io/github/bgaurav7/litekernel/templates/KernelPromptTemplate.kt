package io.github.bgaurav7.litekernel.templates

/**
 * Lightweight prompt template supporting `{{variable}}` interpolation.
 *
 * Variables are supplied as a plain [Map] at render time. Missing keys are left
 * as-is (`{{key}}`), so callers can chain partial renders or detect unfilled vars.
 *
 * Prefer the shorthand factory for anonymous templates:
 * ```kotlin
 * val template = KernelPromptTemplate.from("Translate {{input}} to {{language}}.")
 * ```
 *
 * @param name     Human-readable label shown in template pickers.
 * @param template Raw template string, e.g. `"Translate {{input}} to {{language}}."`.
 */
class KernelPromptTemplate(
    val name: String = "Template",
    val template: String,
) {
    private val variableRegex = Regex("""\{\{(\w+)\}\}""")

    /** Distinct variable names declared in [template], in order of first appearance. */
    val variables: List<String>
        get() = variableRegex.findAll(template)
            .map { it.groupValues[1] }
            .distinct()
            .toList()

    /**
     * Substitutes all `{{key}}` placeholders with values from [variables].
     * Missing keys are left as-is so callers can chain partial renders.
     */
    fun render(variables: Map<String, Any> = emptyMap()): String {
        var result = template
        variables.forEach { (key, value) ->
            result = result.replace("{{$key}}", value.toString())
        }
        return result
    }

    /** Variable names in [template] still unresolved after [render]. */
    fun missingVariables(variables: Map<String, Any>): List<String> =
        this.variables.filter { name -> render(variables).contains("{{$name}}") }

    /** @throws TemplateValidationException when required variables are missing. */
    fun validate(variables: Map<String, Any>) {
        val missing = missingVariables(variables)
        if (missing.isNotEmpty()) {
            throw TemplateValidationException(
                "Missing required template variables: ${missing.joinToString(", ")}. " +
                    "Provide values for: ${missing.joinToString { "{{$it}}" }}."
            )
        }
    }

    /** Renders after [validate]; throws [TemplateValidationException] on missing keys. */
    fun renderStrict(variables: Map<String, Any>): String {
        validate(variables)
        return render(variables)
    }

    companion object {
        /**
         * Creates a [KernelPromptTemplate] from a raw template string with an auto-generated name.
         *
         * Equivalent to `KernelPromptTemplate(template = templateString)` but reads more naturally
         * in code that doesn't need a named template:
         * ```kotlin
         * val t = KernelPromptTemplate.from("Hello {{name}}, you are {{age}} years old.")
         * ```
         */
        fun from(template: String): KernelPromptTemplate = KernelPromptTemplate(template = template)
    }
}
