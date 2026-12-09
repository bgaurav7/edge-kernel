# Prompt Templates

`KernelPromptTemplate` provides lightweight `{{variable}}` interpolation for reusable,
parameterised prompts. Templates keep prompt engineering out of your application logic
and make prompts easy to swap, test, and iterate on.

---

## Basic usage

### Android (Kotlin)

```kotlin
val template = KernelPromptTemplate(
    name = "Translate",
    template = "Translate the following text to {{language}}:\n\n{{input}}",
)

// Render to a string
val prompt = template.render(
    mapOf("language" to "French", "input" to "Hello, world!")
)
println(prompt)
// → "Translate the following text to French:\n\nHello, world!"
```

### iOS (Swift)

```swift
let template = KernelPromptTemplate(
    name: "Translate",
    template: "Translate the following text to {{language}}:\n\n{{input}}"
)

let prompt = template.render(["language": "French", "input": "Hello, world!"])
print(prompt)
// → "Translate the following text to French:\n\nHello, world!"
```

---

## Using templates with ChatCompletionAgent

Pass the template and a variable map directly to `invoke`. For streaming, render first then call `invokeStreaming`:

### Android

```kotlin
val agent = ChatCompletionAgent(kernel = kernel)

val response = agent.invoke(
    template = template,
    variables = mapOf("language" to "Spanish", "input" to "Good morning!"),
)
println(response.text)
```

### iOS

```swift
let agent = ChatCompletionAgent(kernel: kernel)

let response = try agent.invoke(
    template: template,
    variables: ["language": "Spanish", "input": "Good morning!"]
)
print(response.text)
```

This is equivalent to calling `invoke(template.render(variables))`.

---

## Inspecting declared variables

`KernelPromptTemplate.variables` returns the list of placeholders in order of first
appearance:

```kotlin
// Android
val template = KernelPromptTemplate(
    name = "Summary",
    template = "Summarise {{content}} in {{style}} style using no more than {{words}} words.",
)
println(template.variables)   // → [content, style, words]
```

```swift
// iOS
let template = KernelPromptTemplate(
    name: "Summary",
    template: "Summarise {{content}} in {{style}} style using no more than {{words}} words."
)
print(template.variables)   // → ["content", "style", "words"]
```

Use this to build dynamic UI — render a text field for each variable in `template.variables`.

---

## Partial renders

Missing keys are left as-is. You can chain partial renders or use this to detect unfilled
variables:

```kotlin
// Android
val partial = template.render(mapOf("language" to "French"))
// → "Translate the following text to French:\n\n{{input}}"

val full = KernelPromptTemplate(name = "t", template = partial)
    .render(mapOf("input" to "Hello!"))
// → "Translate the following text to French:\n\nHello!"
```

---

## Common template examples

### Code review

```kotlin
KernelPromptTemplate(
    name = "CodeReview",
    template = """
        Review the following {{language}} code for bugs, style issues, and performance:

        ```{{language}}
        {{code}}
        ```

        Focus on: {{focus}}
    """.trimIndent(),
)
```

### Persona roleplay

```kotlin
KernelPromptTemplate(
    name = "Persona",
    template = "You are {{persona}}. Respond to the following question in character:\n\n{{question}}",
)
```

### Structured data extraction

```kotlin
KernelPromptTemplate(
    name = "Extract",
    template = """
        Extract the following fields from the text below and return them as JSON:
        Fields: {{fields}}

        Text:
        {{text}}
    """.trimIndent(),
)
```

### Summarisation

```kotlin
KernelPromptTemplate(
    name = "Summarise",
    template = "Summarise the following text in {{length}} sentences:\n\n{{text}}",
)
```

---

## Using templates with streaming

```kotlin
// Android
val template = KernelPromptTemplate(
    name = "Story",
    template = "Write a short story about {{topic}} in {{genre}} style.",
)

viewModelScope.launch(Dispatchers.IO) {
    val rendered = template.render(mapOf("topic" to "robots", "genre" to "noir"))
    agent.invokeStreaming(rendered).collect { chunk ->
        if (!chunk.isFinal) {
            withContext(Dispatchers.Main) { uiText += chunk.textDelta }
        }
    }
}
```

```swift
// iOS
let template = KernelPromptTemplate(
    name: "Story",
    template: "Write a short story about {{topic}} in {{genre}} style."
)

let rendered = template.render(["topic": "robots", "genre": "noir"])
let stream = try agent.invokeStreaming(rendered)
for try await chunk in stream where !chunk.isFinal {
    await MainActor.run { uiText += chunk.textDelta }
}
```

---

## Sample app — template picker

The sample app includes a built-in template picker (Settings tab → Template). Built-in
templates are defined in:

- Android: `domain/templates/BuiltInTemplates.kt`
- iOS: `Domain/Templates/BuiltInTemplates.swift`

Selecting a template exposes variable fields in the Settings panel; filling them in
renders the prompt before sending.

---

## Best practices

- **Name templates meaningfully** — the `name` field surfaces in UI pickers and logs.
- **Keep variables minimal** — every unfilled variable is a source of bugs. Prefer
  fewer, more descriptive variables over many fine-grained ones.
- **Validate before render** — check `template.variables` against your inputs and surface
  unfilled variables to the user before calling `render`.
- **Store templates outside code** — load them from assets, a config file, or a remote
  store so they can be updated without a release.
- **Trim surrounding whitespace** — use `.trimIndent()` (Kotlin) or a multi-line string
  literal (Swift) to keep templates readable without leading indentation leaking into prompts.
