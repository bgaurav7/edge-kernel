# Structured Output (Constrained Decoding)

CortexKernel allows you to constrain model output to specific formats like JSON or a particular JSON Schema.

## JSON Mode

Force the model to produce valid JSON.

### Android

```kotlin
val response = agent.invokeJson("Generate a user profile for John Doe")
// response.text is guaranteed to be valid JSON
```

### iOS

```swift
let response = try await agent.invokeJson("Generate a user profile for John Doe")
```

## JSON Schema

Force the model to follow a specific schema.

### Android

```kotlin
val schema = """{"type":"object","properties":{"name":{"type":"string"}}}"""
val response = agent.invokeWithSchema("Generate a user profile", schema)
```

### iOS

```swift
let schema = """{"type":"object","properties":{"name":{"type":"string"}}}"""
let response = try await agent.invokeWithSchema("Generate a user profile", jsonSchema: schema)
```

## Manual Control

You can set `constrainedDecoding` manually in `AgentInvokeOptions`.

```kotlin
val options = AgentInvokeOptions(
    executionSettings = ExecutionSettings(
        constrainedDecoding = jsonDecoding()
    )
)
agent.invoke(prompt, options)
```

## Supported Constraints

- **JSON Mode**: `ConstrainedDecoding.json()`
- **JSON Schema**: `ConstrainedDecoding.schema(json)`
- **Regex**: `ConstrainedDecoding.regex(pattern)`
