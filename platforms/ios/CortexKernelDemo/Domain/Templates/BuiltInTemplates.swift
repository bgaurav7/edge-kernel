import CortexKernel
import Foundation

enum BuiltInTemplates {
    private static let ordered: [KernelPromptTemplate] = [
        KernelPromptTemplate(
            name: "Summarize",
            template: "Summarize the following text in a few sentences:\n\n{{text}}"
        ),
        KernelPromptTemplate(
            name: "Translate",
            template: "Translate the following text to {{language}}:\n\n{{text}}"
        ),
        KernelPromptTemplate(
            name: "Explain Code",
            template: "Explain what the following {{language}} code does:\n\n```\n{{code}}\n```"
        ),
        KernelPromptTemplate(
            name: "Rewrite",
            template: "Rewrite the following text in a {{style}} style:\n\n{{text}}"
        ),
    ]

    private static let byId: [String: KernelPromptTemplate] = Dictionary(
        uniqueKeysWithValues: ordered.map { (templateId($0.name), $0) }
    )

    static let all: [PromptTemplateSummary] = ordered.map { template in
        PromptTemplateSummary(
            templateId: templateId(template.name),
            name: template.name,
            variableNames: template.variables
        )
    }

    static func kernelTemplate(id: String) -> KernelPromptTemplate? {
        byId[id]
    }

    static func templateId(_ name: String) -> String {
        name.lowercased().replacingOccurrences(of: " ", with: "-")
    }
}
