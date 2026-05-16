package com.cortexswarm.cortexkernel.demo.domain.templates

import com.cortexswarm.cortexkernel.templates.KernelPromptTemplate

object BuiltInTemplates {
    val all: List<KernelPromptTemplate> = listOf(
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
}
