import Foundation

/// One reply in a `GroupChat`: who spoke (`speaker`), in which turn (from 1), and what.
public struct GroupChatTurn: Equatable, Sendable {
    public let index: Int
    public let speaker: String
    public let text: String
}

/// A group chat was built with no members or a non-positive turn cap, like Android's
/// `IllegalArgumentException` for the same misuse.
public struct GroupChatConfigurationError: Error, LocalizedError, Equatable {
    public let message: String
    public var errorDescription: String? { message }
}

/// A speaker's turn failed in the runtime (the reply was empty and carried an error note).
public struct GroupChatError: Error, LocalizedError, Equatable {
    public let speaker: String
    public let turn: Int
    public let message: String
    /// The turns that succeeded before this one.
    public let transcript: [GroupChatTurn]
    public var errorDescription: String? { "\(speaker) could not reply in turn \(turn): \(message)" }
}

/// One agent's seat in a `GroupChat`.
public struct GroupChatSeat {
    public let agent: ChatCompletionAgent
    public let cancel: () -> Void
    public let close: () -> Void

    public init(agent: ChatCompletionAgent, cancel: @escaping () -> Void = {}, close: @escaping () -> Void = {}) {
        self.agent = agent
        self.cancel = cancel
        self.close = close
    }
}

/// A member of a `GroupChat`. `open` is called when it is the agent's turn and must give an agent
/// whose connector is ready (for example a new `AgentThread`); the seat's `close` is called when
/// the turn ends, so only one runtime session is open at a time.
public struct GroupChatMember {
    public let name: String
    public let open: () throws -> GroupChatSeat

    public init(name: String, open: @escaping () throws -> GroupChatSeat) {
        self.name = name
        self.open = open
    }
}

/// Agents take turns, round-robin, on one shared transcript. Each turn the speaker is shown the
/// transcript so far and replies as itself. The chat ends after `maxTurns`, when `stopWhen` is
/// true for a turn, or on `cancel()`. Only `cancel()` may be called from another thread.
public final class GroupChat: @unchecked Sendable {
    /// At most this many trailing turns are shown to the next speaker.
    public static let maxTurnsInPrompt = 12
    public let maxTurns: Int
    private let members: [GroupChatMember]
    private let stopWhen: (GroupChatTurn) -> Bool
    private let lock = NSLock()
    private var cancelled = false
    private var cancelActive: () -> Void = {}

    public init(members: [GroupChatMember], maxTurns: Int, stopWhen: @escaping (GroupChatTurn) -> Bool = { _ in false }) throws {
        guard !members.isEmpty else {
            throw GroupChatConfigurationError(message: "A group chat needs at least one member.")
        }
        guard maxTurns > 0 else {
            throw GroupChatConfigurationError(message: "maxTurns must be positive.")
        }
        self.members = members
        self.maxTurns = maxTurns
        self.stopWhen = stopWhen
    }

    public func cancel() {
        let active: () -> Void = lock.withLock {
            cancelled = true
            return cancelActive
        }
        active()
    }

    /// Runs the chat; `onTurn` is called after each reply. Returns the transcript.
    public func run(topic: String, onTurn: (GroupChatTurn) -> Void = { _ in }) throws -> [GroupChatTurn] {
        lock.withLock { cancelled = false }
        var transcript: [GroupChatTurn] = []
        for turn in 1...maxTurns {
            if lock.withLock({ cancelled }) { break }
            let member = members[(turn - 1) % members.count]
            let seat = try member.open()
            let reply: String
            do {
                defer {
                    lock.withLock { cancelActive = {} }
                    seat.close()
                }
                lock.withLock { cancelActive = seat.cancel }
                if lock.withLock({ cancelled }) { break }
                let r = try seat.agent.invoke(userMessage: prompt(name: member.name, topic: topic, transcript: transcript))
                // The runtime reports a failed generation as an empty reply with an error note, not as a throw.
                if r.text.isEmpty, let note = r.result.metadata["error"] {
                    throw GroupChatError(speaker: member.name, turn: turn, message: note, transcript: transcript)
                }
                reply = r.text
            }
            let spoken = GroupChatTurn(index: turn, speaker: member.name, text: reply)
            transcript.append(spoken)
            onTurn(spoken)
            if stopWhen(spoken) { break }
        }
        return transcript
    }

    // The prompt shows the topic and at most the last 12 turns. Newlines inside a speaker
    // name or reply are indented, so a turn cannot forge a new "Name:" line.
    private func prompt(name: String, topic: String, transcript: [GroupChatTurn]) -> String {
        var text = "Topic: \(topic)\n"
        for t in transcript.suffix(Self.maxTurnsInPrompt) { text += "\(sanitize(t.speaker)): \(sanitize(t.text))\n" }
        return text + "Reply as \(name)."
    }

    private func sanitize(_ value: String) -> String {
        value.replacingOccurrences(of: "\r\n", with: "\n").replacingOccurrences(of: "\r", with: "\n")
            .replacingOccurrences(of: "\n", with: "\n  ")
    }
}
