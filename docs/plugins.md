# Plugins

Plugins let you expose native functions to the model. When plugins are registered on the
kernel, `ChatCompletionAgent` automatically drives the tool-call loop — the model decides
when to call your functions and assembles the final answer from their results.

---

## Concepts

| Term | Description |
|---|---|
| `Plugin` | A named group of related functions (e.g. `Weather`, `Calendar`, `Search`) |
| `KernelFunctionDefinition` | A single callable function with a name, description, parameters, and handler |
| `KernelFunctionMetadata` | Sent to the LLM as the tool schema (name, description, parameters) |
| `KernelParameterMetadata` | Name and description of one function argument |
| `FunctionResult` | Return type from a handler — `Success(value)` / `Error(message)` (Kotlin) or `.success(value)` / `.failure(message)` (Swift) |
| `PluginRegistry` | Internal index; populated by `KernelBuilder.withPlugin(…)` |
| `AutoFunctionCalling` | Drives the model ↔ tool loop inside `ChatCompletionAgent` |

---

## Defining a plugin

### Android (Kotlin)

```kotlin
val weatherPlugin = Plugin.builder("Weather", "Provides current weather data")
    .addFunction(kernelFunction(
        name = "getForecast",
        description = "Returns the current weather forecast for a city",
        parameters = listOf(
            KernelParameterMetadata("city", "Name of the city, e.g. 'Mumbai'"),
        ),
    ) { args ->
        val city = args["city"] ?: return@kernelFunction FunctionResult.Error("city is required")
        FunctionResult.Success("Sunny, 28°C in $city")
    })
    .build()
```

### iOS (Swift)

```swift
let weatherPlugin = Plugin(name: "Weather", description: "Provides current weather data")
    .addFunction(KernelFunctionDefinition(
        metadata: KernelFunctionMetadata(
            pluginName: "Weather",
            name: "getForecast",
            description: "Returns the current weather forecast for a city",
            parameters: [
                KernelParameterMetadata(name: "city", description: "Name of the city, e.g. 'Mumbai'")
            ]
        ),
        handler: { args in
            guard let city = args["city"] else { return .failure("city is required") }
            return .success("Sunny, 28°C in \(city)")
        }
    ))
```

---

## Rich tool schemas

Plugin metadata can enrich the Core `ToolDefinition` sent to the model:

| Metadata field | Maps to |
|----------------|---------|
| `KernelParameterMetadata.enumValues` | `ToolParameter.enumValues` |

### Example with enum parameter (Android)

```kotlin
kernelFunction(
    name = "setMode",
    description = "Sets display mode",
    parameters = listOf(
        KernelParameterMetadata(
            name = "mode",
            description = "Display mode",
            enumValues = listOf("light", "dark", "auto"),
        ),
    ),
) { args -> FunctionResult.Success("Mode set") }
```

---

## Registering plugins with the kernel

### Android

```kotlin
val kernel = Kernel.builder()
    .withChatCompletion(connector)
    .withPlugin(weatherPlugin)
    .withPlugin(calendarPlugin)
    .build()
```

### iOS

```swift
let kernel = try Kernel.builder()
    .withChatCompletion(connector)
    .withPlugin(weatherPlugin)
    .withPlugin(calendarPlugin)
    .build()
```

---

## Automatic tool calling

Once plugins are registered, `ChatCompletionAgent.invoke` drives the loop automatically:

```kotlin
// Android
val agent = ChatCompletionAgent(
    kernel = kernel,
    instructions = "You are a helpful assistant with weather and calendar access.",
)

val response = agent.invoke("Is it a good day for a picnic in Bangalore tomorrow?")
println(response.text)

// Every function the model called is recorded in toolCallLog
response.toolCallLog.forEach { record ->
    println("${record.call.name}(${record.call.arguments}) → ${record.result}")
}
```

```swift
// iOS
let agent = ChatCompletionAgent(
    kernel: kernel,
    instructions: "You are a helpful assistant with weather and calendar access."
)

let response = try agent.invoke("Is it a good day for a picnic in Bangalore tomorrow?")
print(response.text)

for record in response.toolCallLog {
    print("\(record.call.name)(\(record.call.arguments)) → \(record.result)")
}
```

---

## Function filters

Register a `FunctionFilter` to approve, block, log or rewrite a tool call before
the model's requested function runs. The first registered filter is the outermost.
A filter that never calls `next` blocks the function; a filter that throws fails
closed with an error result. History and `ToolCallRecord` keep the original call
(id, name) with the final result. Filters also guard streaming invokes.

```kotlin
// Android — approval gate
val approvalFilter = FunctionFilter { call, next ->
    if (!userApproved(call)) {
        return@FunctionFilter FunctionResult.Error("not approved by user")
    }
    next(call)
}

val kernel = Kernel.builder()
    .withChatCompletion(connector)
    .withPlugin(mailPlugin)
    .withFunctionFilter(approvalFilter)
    .build()
```

```swift
// iOS — approval gate
let approvalFilter: FunctionFilter = { call, next in
    guard userApproved(call) else { return .failure("not approved by user") }
    return try next(call)
}

let kernel = try Kernel.builder()
    .withChatCompletion(connector)
    .withPlugin(mailPlugin)
    .withFunctionFilter(approvalFilter)
    .build()
```

---

## Controlling the tool loop

Use `AgentInvokeOptions` to limit iterations (default: 10):

```kotlin
// Android
val response = agent.invoke(
    userMessage = "Plan my entire week",
    options = AgentInvokeOptions(maxToolIterations = 3),
)
```

```swift
// iOS
let response = try agent.invoke(
    "Plan my entire week",
    options: AgentInvokeOptions(maxToolIterations: 3)
)
```

When the cap is reached, the agent returns the model's last partial response.

---

## Passing an override plugin registry per call

You can supply a different registry for a single invocation without modifying the kernel:

```kotlin
// Android
val tempRegistry = PluginRegistry()
tempRegistry.add(debugPlugin)

val response = agent.invoke("Debug mode test", plugins = tempRegistry)
```

```swift
// iOS
let tempRegistry = PluginRegistry()
tempRegistry.add(debugPlugin)

let response = try agent.invoke("Debug mode test", plugins: tempRegistry)
```

---

## Invoking functions directly

You can call a registered function without the model loop:

```kotlin
// Android
val result = kernel.invokeFunction(
    pluginName = "Weather",
    functionName = "getForecast",
    arguments = mapOf("city" to "Delhi"),
)
when (result) {
    is FunctionResult.Success -> println(result.value)
    is FunctionResult.Error -> println("Error: ${result.message}")
}
```

```swift
// iOS
let result = try kernel.invokeFunction("Weather", "getForecast", arguments: ["city": "Delhi"])
switch result {
case .success(let value): print(value)
case .failure(let message): print("Error: \(message)")
}
```

---

## Multi-function plugins

Group related functions in one plugin to keep the tool registry clean:

```kotlin
// Android
val calendarPlugin = Plugin.builder("Calendar", "Manages calendar events")
    .addFunction(kernelFunction(
        name = "getEvents",
        description = "Returns events for a given date",
        parameters = listOf(KernelParameterMetadata("date", "ISO date string, e.g. '2025-06-01'")),
    ) { args ->
        FunctionResult.Success("Meeting at 10:00, Lunch at 13:00 on ${args["date"]}")
    })
    .addFunction(kernelFunction(
        name = "createEvent",
        description = "Creates a new calendar event",
        parameters = listOf(
            KernelParameterMetadata("title", "Event title"),
            KernelParameterMetadata("date", "ISO date string"),
            KernelParameterMetadata("time", "24-hour time string, e.g. '14:30'"),
        ),
    ) { args ->
        FunctionResult.Success("Created: '${args["title"]}' on ${args["date"]} at ${args["time"]}")
    })
    .build()
```

---

## Error handling

Return `FunctionResult.Error` (Kotlin) / `.failure` (Swift) for expected errors (bad input, API errors).
Throw only for unexpected conditions — the kernel catches exceptions and wraps them in
`FunctionInvocationException` (Android) / `FunctionInvocationError` (iOS).

```kotlin
// Android — handler
{ args ->
    val city = args["city"]?.trim()
    if (city.isNullOrBlank()) {
        FunctionResult.Error("Parameter 'city' is required and must not be blank")
    } else {
        FunctionResult.Success(fetchWeather(city))
    }
}
```

```swift
// iOS — handler
{ args in
    guard let city = args["city"]?.trimmingCharacters(in: .whitespaces), !city.isEmpty else {
        return .failure("Parameter 'city' is required and must not be blank")
    }
    return .success(fetchWeather(city))
}
```

---

## Best practices

- **Name and describe precisely.** The model uses function names and descriptions to
  decide which tool to call. Be specific: `"getForecastForCity"` with
  `"Returns the 3-day weather forecast for a specific city"` outperforms `"weather"` with
  no description.
- **Keep parameters minimal.** Each parameter adds noise to the tool schema. Only include
  what the model needs to provide.
- **Return structured text.** The model reads function results as plain text. Return
  concise, factual strings rather than JSON blobs unless you expect the model to parse them.
- **One concern per plugin.** Group functions by domain (`Weather`, `Calendar`, `Search`).
  Avoid mega-plugins with 20+ functions — this inflates the context and confuses routing.
- **Handle missing parameters gracefully.** The model may omit optional arguments;
  always check `args["key"]` before use.

## Tool Choice

You can control how the model uses registered tools:

- **AUTO** (Default): Model decides whether to call a tool or reply with text.
- **REQUIRED**: Model *must* call a tool. You can also specify which tool.
- **NONE**: Model is forbidden from calling tools (even if registered).

### Android

```kotlin
val options = AgentInvokeOptions().withSpecificTool("weather")
agent.invoke("What is the weather?", options)
```

### iOS

```swift
let options = AgentInvokeOptions().withSpecificTool("weather")
try agent.invoke("What is the weather?", options: options)
```
