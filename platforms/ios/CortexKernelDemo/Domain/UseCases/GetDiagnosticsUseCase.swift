import CortexKernel
import CortexKernelCore

import Foundation

struct GetDiagnosticsUseCase {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction() -> AgentDiagnostics? {
        repository.getLatestDiagnostics()
    }
}
