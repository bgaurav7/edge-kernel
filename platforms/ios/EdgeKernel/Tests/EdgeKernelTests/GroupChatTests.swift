import EdgeKernelCoreKit
import Testing
@testable import EdgeKernel

private final class Seats: @unchecked Sendable {
    var open = 0
    var maxOpen = 0
    var seenByLast = ""
}

private func member(_ name: String, _ seats: Seats, record: Bool = false) -> GroupChatMember {
    GroupChatMember(name: name) {
        seats.open += 1
        seats.maxOpen = max(seats.maxOpen, seats.open)
        let kernel = try Kernel.builder()
            .withChatCompletion(ScriptedChatConnector(makeInferenceResult(text: "\(name) speaks")))
            .build()
        let agent = ChatCompletionAgent(kernel: kernel, name: name)
        return GroupChatSeat(agent: agent, close: {
            seats.open -= 1
            if record { seats.seenByLast = agent.history.messages.first?.parts.first?.text ?? "" }
        })
    }
}

@Suite("Group chat")
struct GroupChatTests {

    @Test("speakers rotate and the chat stops at the turn cap")
    func rotates() throws {
        let seats = Seats()
        let chat = GroupChat(members: ["A", "B", "C"].map { member($0, seats) }, maxTurns: 6)

        let turns = try chat.run(topic: "topic")

        #expect(turns.map(\.speaker) == ["A", "B", "C", "A", "B", "C"])
        #expect(seats.maxOpen == 1)
        #expect(seats.open == 0)
    }

    @Test("a stop predicate ends the chat")
    func stops() throws {
        let seats = Seats()
        let chat = GroupChat(members: ["A", "B", "C"].map { member($0, seats) }, maxTurns: 6, stopWhen: { $0.index == 4 })

        #expect(try chat.run(topic: "topic").count == 4)
    }

    @Test("cancel stops the chat after the active turn")
    func cancels() throws {
        let seats = Seats()
        let chat = GroupChat(members: ["A", "B", "C"].map { member($0, seats) }, maxTurns: 6)

        let turns = try chat.run(topic: "topic") { if $0.index == 2 { chat.cancel() } }

        #expect(turns.count == 2)
        #expect(seats.open == 0)
    }

    @Test("later speakers see the earlier replies")
    func transcript() throws {
        let seats = Seats()
        let chat = GroupChat(members: [member("A", seats), member("B", seats, record: true)], maxTurns: 2)

        _ = try chat.run(topic: "topic")

        #expect(seats.seenByLast.contains("A: A speaks"))
        #expect(seats.seenByLast.contains("Reply as B."))
    }
}
