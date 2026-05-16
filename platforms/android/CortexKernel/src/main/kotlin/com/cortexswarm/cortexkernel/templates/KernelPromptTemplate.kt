package com.cortexswarm.cortexkernel.templates

/**
 * Lightweight prompt template supporting `{{variable}}` interpolation.
 *
 * Variables are supplied as a plain [Map] at render time; no sandboxed scripting
 * or external template engine is required for the MVP scope.
 *
 * @param template Raw template string, e.g. `"Translate {{input}} to {{language}}."`.
 */
class KernelPromptTemplate(val template: String) {

    /**
     * Substitutes all `{{key}}` placeholders with values from [variables].
     * Missing keys are left as-is so callers can chain partial renders.
     */
    fun render(variables: Map<String, Any> = emptyMap()): String {
        // TODO(MVP): implement {{variable}} substitution + function call syntax
        return template
    }
}
