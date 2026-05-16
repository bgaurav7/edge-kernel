import Foundation

struct PromptTemplateSummary: Equatable, Identifiable {
    var id: String { templateId }
    let templateId: String
    let name: String
    let variableNames: [String]
}
