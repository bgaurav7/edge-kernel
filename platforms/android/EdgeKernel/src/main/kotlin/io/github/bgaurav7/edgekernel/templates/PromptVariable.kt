package io.github.bgaurav7.edgekernel.templates

/**
 * Metadata for a single variable declared in a [KernelPromptTemplate].
 *
 * Used by UI layers to render labelled input fields automatically from
 * `template.variables` without embedding display concerns in the SDK.
 *
 * @param name         Variable name matching the `{{name}}` placeholder.
 * @param description  Optional hint text for the input field.
 * @param defaultValue Pre-filled value shown in the UI on first render.
 * @param isRequired   When true, sample/SDK validation should require a non-blank value.
 */
data class PromptVariable(
    val name: String,
    val description: String = "",
    val defaultValue: String = "",
    val isRequired: Boolean = true,
)
