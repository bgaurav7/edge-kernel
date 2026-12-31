# Save and restore a conversation

```kotlin
val json = agent.history.toJson()          // you store it: file, database, encrypted or not
val restored = ChatHistory.fromJson(json)  // throws HistoryFormatException if it is broken or too new
```

```swift
let json = try agent.history.toJson()
let restored = try ChatHistory(json: json) // throws HistoryFormatError
```

A saved file is treated as untrusted: system messages in it are dropped, and the agent puts its own instructions back. If nothing outside your app can change the file (and you added system messages of your own), pass `trustSystem = true` (Swift: `trustSystem: true`).

- Resume: create a new `AgentThread` with the same id and the restored history. The model reads the whole history again, so the first reply after a restore is slower.
- Images and audio are not saved. They return as a text marker.
- The file has a `version`. A newer version is refused, not guessed at.
- Not covered: the model's KV cache, traces, running in the background.
