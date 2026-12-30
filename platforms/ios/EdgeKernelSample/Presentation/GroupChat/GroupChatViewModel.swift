import EdgeKernel
import EdgeKernelCoreKit
import Foundation
import Observation

@MainActor
@Observable
final class GroupChatViewModel {
    var topic = "Should apps run their AI on the phone?"
    private(set) var transcript = ""
    private(set) var running = false

    private static let turns = 4
    private let connector: any ChatCompletionConnector
    private var chat: GroupChat?

    init(connector: any ChatCompletionConnector) {
        self.connector = connector
    }

    // An invoke filter on every turn: it rewrites the prompt to keep replies short.
    private static let shortReplies: InvokeFilter = { ctx, next in
        var changed = ctx
        changed.prompt += " Answer in at most two sentences."
        return try next(changed)
    }

    // One shared connector (one runtime session), so only one turn runs at a time.
    private static func member(_ name: String, _ role: String, _ connector: any ChatCompletionConnector) -> GroupChatMember {
        GroupChatMember(name: name) {
            let kernel = try Kernel.builder().withChatCompletion(connector).withInvokeFilter(shortReplies).build()
            return GroupChatSeat(agent: ChatCompletionAgent(kernel: kernel, name: name, instructions: "You are \(name). \(role)"))
        }
    }

    func stop() { chat?.cancel() }

    func start() {
        let topic = topic.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !topic.isEmpty, !running else { return }
        running = true
        transcript = ""
        let connector = connector
        let group: GroupChat
        do {
            group = try GroupChat(
                members: [Self.member("Optimist", "You see the upside.", connector),
                          Self.member("Skeptic", "You point out the risk.", connector)],
                maxTurns: Self.turns)
        } catch {
            transcript += "Error: \(error.localizedDescription)"
            running = false
            return
        }
        chat = group
        DispatchQueue.global(qos: .userInitiated).async {
            var failure: String?
            do {
                _ = try group.run(topic: topic) { turn in
                    Task { @MainActor in self.transcript += "\(turn.speaker): \(turn.text.trimmingCharacters(in: .whitespacesAndNewlines))\n\n" }
                }
            } catch {
                failure = "Error: \(error.localizedDescription)"
            }
            Task { @MainActor in
                if let failure { self.transcript += failure }
                self.chat = nil
                self.running = false
            }
        }
    }
}
