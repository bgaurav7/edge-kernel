import CortexKernel
import CortexKernelCore

struct FetchModelInfoUseCase: Sendable {
    private let repository: ChatRepository

    init(repository: ChatRepository) {
        self.repository = repository
    }

    func callAsFunction() -> CortexKernelCore.ModelInfo {
        repository.getModelInfo()
    }
}
