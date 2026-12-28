# Capability Checks

EdgeKernel allows you to adapt your application behavior based on the specific capabilities reported by the underlying AI model.

## ModelInfo

Every connector provides a `ModelInfo` object containing identity and capability metadata.

### Common Capability Helpers

The SDK provides extension properties/methods to check for common capabilities:

- `supportsVision()`: True if the model accepts image inputs.
- `supportsAudio()`: True if the model accepts audio inputs.
- `supportsToolCalling()`: True if the model can perform function calling.
- `supportsStructuredOutput()`: True if the model supports constrained decoding (JSON Mode/Schema).

## Usage Examples

### UI Adaptation

Disable features that the model doesn't support:

#### Android (Compose)

```kotlin
val modelInfo = kernel.getService<ChatCompletionConnector>()?.fetchModelInfo()
val visionSupported = modelInfo?.supportsVision() ?: false

if (visionSupported) {
    AttachmentButton(onClick = { /* launch picker */ })
}
```

#### iOS (SwiftUI)

```swift
let modelInfo = kernel.getService(ChatCompletionConnector.self)?.fetchModelInfo()
let visionSupported = modelInfo?.supportsVision() ?? false

if visionSupported {
    PhotosPicker(...)
}
```

### Runtime Validation

The `ChatCompletionAgent` includes a `validateCapabilities()` method that checks if the current `ChatHistory` contains content types (like images) that the model cannot handle.

```kotlin
try {
    agent.validateCapabilities()
    val response = agent.invoke(prompt)
} catch (e: Exception) {
    // Handle model limitation (e.g. show "Vision not supported" error)
}
```

### Audio validation

`validateCapabilities()` also rejects histories that contain audio parts when `supportsAudio()` is false:

```kotlin
agent.history.addUserAudio(audioBytes, "audio/wav")
try {
    agent.validateCapabilities()
    agent.invoke("Summarize this clip")
} catch (e: IllegalStateException) {
    // Model does not support audio
}
```

```swift
agent.history.addUserAudio(audioData: clipData)
try agent.validateCapabilities()
let response = try agent.invoke(userMessage: "Summarize this clip")
```
