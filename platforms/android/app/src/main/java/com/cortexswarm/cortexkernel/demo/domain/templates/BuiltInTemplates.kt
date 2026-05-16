package com.cortexswarm.cortexkernel.demo.domain.templates

import com.cortexswarm.cortexkernel.demo.domain.models.PromptTemplateSummary
import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate

object BuiltInTemplates {
    private val ordered: List<KernelPromptTemplate> = listOf(
        KernelPromptTemplate(
            name = "Summarize",
            template = "Summarize the following text in a few sentences:\n\n{{text}}",
        ),
        KernelPromptTemplate(
            name = "Translate",
            template = "Translate the following text to {{language}}:\n\n{{text}}",
        ),
        KernelPromptTemplate(
            name = "Explain Code",
            template = "Explain what the following {{language}} code does:\n\n```\n{{code}}\n```",
        ),
        KernelPromptTemplate(
            name = "Rewrite",
            template = "Rewrite the following text in a {{style}} style:\n\n{{text}}",
        ),
    )

    private val templatesById: Map<String, KernelPromptTemplate> =
        ordered.associateBy { templateId(it.name) }

    val all: List<PromptTemplateSummary> = ordered.map { template ->
        val id = templateId(template.name)
        PromptTemplateSummary(
            id = id,
            name = template.name,
            variableNames = template.variables,
        )
    }

    fun kernelTemplate(id: String): KernelPromptTemplate? = templatesById[id]

    fun templateId(name: String): String = name.lowercase().replace(' ', '-')
}
