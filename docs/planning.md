# Invoke filters, planner and group chat

## Invoke filter

An `InvokeFilter` wraps one `ChatCompletionAgent.invoke`: it runs before the model and sees the answer after. It can rewrite the prompt, block, cap or log. Register it on the kernel; the first one registered is the outermost.

- Call `next` to continue, with the same or a changed context.
- Return without calling `next` to block: the model is not called and the history is not touched. Build the reply with `InvokeFilter.blocked(reason)` (Kotlin) or `blockedResponse(reason)` (Swift).
- A filter that throws stops the invoke and the error reaches the caller.
- Streaming invokes cannot be filtered, so `invokeStreaming` refuses a kernel that has invoke filters. Tool calls have their own hook: [`FunctionFilter`](plugins.md).

```kotlin
val kernel = Kernel.builder()
    .withChatCompletion(connector)
    .withInvokeFilter(InvokeFilter { ctx, next -> next(InvokeContext(ctx.prompt + " Be brief.", ctx.options)) })
    .build()
```

```swift
let kernel = try Kernel.builder()
    .withChatCompletion(connector)
    .withInvokeFilter { ctx, next in var c = ctx; c.prompt += " Be brief."; return try next(c) }
    .build()
```

## Sequential planner

`SequentialPlanner` asks the model for a plan as JSON (ordered steps, each a tool name and arguments), checks the whole plan, then runs the steps through the normal tool path, so function filters apply. You must pass an `approve` callback: it is asked before each step, and a refused step does not run.

- `createPlan(goal)` throws `PlanningException` (Kotlin) / `PlanningError` (Swift) for broken JSON, no steps, more than `maxSteps` (default 5) or a tool that is not registered. Nothing runs then.
- `run(plan)` stops at the first error; `PlanOutcome.failed` says so.
- A step is one tool call. There are no nested plans.
- The model's plan is only as good as the model. Check `PlanOutcome` and keep an approval filter on tools that change things.

```kotlin
val outcome = SequentialPlanner(kernel) { step -> askUser(step) }.createAndRun("Reverse the word edge, then count its words")
```

```swift
let outcome = try SequentialPlanner(kernel: kernel) { step in askUser(step) }.createAndRun(goal: "Reverse the word edge, then count its words")
```

## Group chat

`GroupChat` lets agents take turns, round-robin, on one shared transcript. Each turn the speaker sees the topic and the replies so far and answers as itself. It ends after `maxTurns`, when `stopWhen` is true for a turn, or on `cancel()` (after the reply being written). The prompt shows the topic and at most the last 12 turns; newlines inside a speaker name or reply are indented two spaces, so a turn cannot forge a new `Name:` line.

A `GroupChatMember` opens a seat when its turn comes (`Seat(agent, cancel, close)`) and the seat is closed when the turn ends, so only one runtime session has to be open at a time. A seat can wrap a new `AgentThread`, or all members can share one connector, as the sample does.

```kotlin
val chat = GroupChat(listOf(optimist, skeptic), maxTurns = 4)
val transcript = chat.run("Should apps run their AI on the phone?") { turn -> println("${turn.speaker}: ${turn.text}") }
```

```swift
let chat = GroupChat(members: [optimist, skeptic], maxTurns: 4)
let transcript = try chat.run(topic: "Should apps run their AI on the phone?") { print("\($0.speaker): \($0.text)") }
```

Who speaks next is fixed (round-robin). A model-chosen speaker needs a memory measurement on a phone first (roadmap M8).
