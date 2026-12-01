import Foundation
import LiteKernelCoreKit

/// Canonical source of truth for default `ExecutionSettings`.
public enum ExecutionSettingsDefaults {
    /// Returns the default execution settings: deterministic (0.0 temperature),
    /// backend-default token limit (0 maxTokens), and standard nucleus sampling (1.0 topP).
    public static func `default`() -> ExecutionSettings {
        ExecutionSettings(
            temperature: 0.0,
            maxTokens: 0,
            topP: 1.0,
            stopSequences: [],
            candidateCount: 1,
            tools: []
        )
    }
}
