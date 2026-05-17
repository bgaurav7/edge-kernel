# Multimodal Content

CortexKernel supports multimodal inputs (images and audio) through the internal use of `CortexKernelCore.ContentPart`.

## ChatHistory APIs

The easiest way to send multimodal content is via `ChatHistory`.

### Android

```kotlin
val history = ChatHistory()

// Add an image from bytes
history.addUserImage(imageBytes, "image/jpeg", ImageDetail.HIGH)

// Add an image from a URL
history.addUserImage("https://example.com/photo.jpg")

// Add audio from bytes (WAV)
history.addUserAudio(wavBytes)
```

### iOS

```swift
let history = ChatHistory()

// Add an image from Data
history.addUserImage(imageData: data, mimeType: "image/jpeg", detail: .high)

// Add an image from a URL
history.addUserImage(imageUrl: "https://example.com/photo.jpg")

// Add audio from Data (WAV)
history.addUserAudio(audioData: data)
```

## Agent Invocations

You can pass images or audio as part of the initial turn using `ChatHistory` before calling `invoke`:

```kotlin
val agent = ChatCompletionAgent(kernel)
agent.history.addUserImage(imageBytes, "image/png")
val response = agent.invoke("What is in this image?")
```

## Capability Validation

Models vary in their support for vision and audio. Use `validateCapabilities()` to ensure the current model can handle the content in your history.

```kotlin
try {
    agent.validateCapabilities()
} catch (e: Exception) {
    println("Model does not support the provided media: ${e.message}")
}
```

## Prompt Templates

Prompt templates in CortexKernel are currently text-only. If you need to combine a template with an image, render the template first, then add it to history alongside the image:

```kotlin
val text = template.render(mapOf("input" to "Explain this"))
history.addUserMessage(text)
history.addUserImage(bytes, "image/jpeg")
```
