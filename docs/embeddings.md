# Embeddings

CortexKernel exposes dense vector generation through an optional `EmbeddingConnector` registered on the kernel.

---

## Register a connector

### Android

```kotlin
val kernel = CortexKernel.builder()
    .withChatCompletion(chatConnector)
    .withEmbeddings(embeddingConnector)
    .build()
```

### iOS

```swift
let kernel = CortexKernel.builder()
    .withChatCompletion(chatConnector)
    .withEmbeddings(embeddingConnector)
    .build()
```

---

## Generate vectors

### Single text

```kotlin
val vector: List<Float> = kernel.generateEmbedding("Semantic search query")
```

```swift
let vector: [Float] = try await kernel.generateEmbedding(text: "Semantic search query")
```

### Batch

```kotlin
val vectors = kernel.generateEmbeddings(listOf("first", "second", "third"))
```

```swift
let vectors = try await kernel.generateEmbeddings(texts: ["first", "second", "third"])
```

---

## Retrieval

Use `getRequiredService<EmbeddingConnector>()` (Kotlin) or `getRequiredService(EmbeddingConnector.self)` (Swift) when you need direct connector access (for example `fetchModelInfo()` on the embedding model).

---

## Notes

- Embeddings are optional; chat-only apps can omit `withEmbeddings`.
- Vector dimension and normalization depend on the connector implementation (on-device model, remote API, or stub for tests).
