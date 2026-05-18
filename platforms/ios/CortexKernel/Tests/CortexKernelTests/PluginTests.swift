import CortexKernelCore

import Testing
@testable import CortexKernel

@Suite("Plugin System")
struct PluginTests {

    private func echoPlugin(name: String = "Echo") -> Plugin {
        Plugin(name: name, description: "Test plugin")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(
                    pluginName: name, name: "echo",
                    description: "Echoes input",
                    parameters: [KernelParameterMetadata(name: "text", description: "Input")]
                ),
                handler: { args in .success(args["text"] ?? "") }
            ))
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: name, name: "reverse"),
                handler: { args in .success(String((args["text"] ?? "").reversed())) }
            ))
    }

    @Test("KernelParameterMetadata stores fields")
    func paramMetadataFields() {
        let p = KernelParameterMetadata(
            name: "text",
            description: "Some text",
            isRequired: false,
            enumValues: ["a", "b"]
        )
        #expect(p.name == "text")
        #expect(p.description == "Some text")
        #expect(p.isRequired == false)
        #expect(p.enumValues == ["a", "b"])
    }

    @Test("KernelParameterMetadata defaults isRequired to true")
    func paramMetadataDefaultRequired() {
        #expect(KernelParameterMetadata(name: "x").isRequired == true)
    }

    @Test("KernelFunctionMetadata builds fullyQualifiedName")
    func fullyQualifiedName() {
        let meta = KernelFunctionMetadata(pluginName: "Weather", name: "getForecast")
        #expect(meta.fullyQualifiedName == "Weather.getForecast")
    }

    @Test("Plugin stores name and description")
    func pluginFields() {
        let p = Plugin(name: "Weather", description: "Provides weather")
        #expect(p.name == "Weather")
        #expect(p.description == "Provides weather")
    }

    @Test("Plugin registers functions by name")
    func pluginFunctions() {
        let plugin = echoPlugin()
        #expect(plugin.functions["echo"] != nil)
        #expect(plugin.functions["reverse"] != nil)
    }

    @Test("addFunction stamps pluginName onto metadata")
    func addFunctionStampsPluginName() {
        let plugin = echoPlugin(name: "MyPlugin")
        #expect(plugin.functions["echo"]?.metadata.pluginName == "MyPlugin")
    }

    @Test("KernelFunctionDefinition invoke returns result")
    func fnInvoke() throws {
        let fn = KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(pluginName: "T", name: "greet"),
            handler: { args in .success("Hello, \(args["name"] ?? "World")!") }
        )
        let result = try fn.invoke(arguments: ["name": "Alice"])
        #expect(result.value == "Hello, Alice!")
    }

    @Test("FunctionResult success isSuccess and value")
    func resultSuccess() {
        let r = FunctionResult.success("ok")
        #expect(r.isSuccess == true)
        #expect(r.value == "ok")
    }

    @Test("FunctionResult failure isSuccess false and value nil")
    func resultFailure() {
        let r = FunctionResult.failure("oops")
        #expect(r.isSuccess == false)
        #expect(r.value == nil)
    }

    @Test("FunctionResult success getOrThrow returns value")
    func getOrThrowSuccess() throws {
        #expect(try FunctionResult.success("hi").getOrThrow() == "hi")
    }

    @Test("FunctionResult failure getOrThrow throws")
    func getOrThrowFailure() {
        #expect(throws: FunctionInvocationError.self) {
            _ = try FunctionResult.failure("bad").getOrThrow()
        }
    }

    @Test("PluginRegistry starts empty")
    func registryStartsEmpty() {
        #expect(PluginRegistry().isEmpty == true)
    }

    @Test("PluginRegistry add and getPlugin")
    func registryAddAndGet() {
        let registry = PluginRegistry()
        let plugin = echoPlugin()
        registry.add(plugin)
        #expect(registry.getPlugin(named: "Echo") === plugin)
    }

    @Test("PluginRegistry getPlugin returns nil for unknown name")
    func registryGetUnknown() {
        #expect(PluginRegistry().getPlugin(named: "Unknown") == nil)
    }

    @Test("PluginRegistry getFunction returns function")
    func registryGetFunction() {
        let registry = PluginRegistry()
        registry.add(echoPlugin())
        #expect(registry.getFunction(pluginName: "Echo", functionName: "echo") != nil)
    }

    @Test("PluginRegistry getFunction returns nil for unknown function")
    func registryGetUnknownFunction() {
        let registry = PluginRegistry()
        registry.add(echoPlugin())
        #expect(registry.getFunction(pluginName: "Echo", functionName: "nonexistent") == nil)
    }

    @Test("PluginRegistry allFunctions returns flat list")
    func registryAllFunctions() {
        let registry = PluginRegistry()
        registry.add(echoPlugin())
        #expect(registry.allFunctions.count == 2)
        #expect(registry.allFunctions.contains { $0.name == "echo" })
    }

    @Test("PluginRegistry allPlugins returns all added")
    func registryAllPlugins() {
        let registry = PluginRegistry()
        registry.add(echoPlugin(name: "A"))
        registry.add(echoPlugin(name: "B"))
        #expect(registry.allPlugins.count == 2)
    }

    @Test("PluginRegistry replaces plugin with same name on re-add")
    func registryReplacesSameName() {
        let registry = PluginRegistry()
        registry.add(echoPlugin(name: "Echo"))
        registry.add(echoPlugin(name: "Echo"))
        #expect(registry.allPlugins.count == 1)
    }

    @Test("KernelBuilder withPlugin makes plugin available on kernel")
    func builderWithPlugin() throws {
        let kernel = try CortexKernel.builder()
            .withPlugin(echoPlugin())
            .build(allowMissingChatCompletion: true)
        #expect(kernel.plugins.getPlugin(named: "Echo") != nil)
    }

    @Test("plugin function invoke returns success for valid call")
    func kernelInvokeSuccess() throws {
        let kernel = try CortexKernel.builder()
            .withPlugin(echoPlugin())
            .build(allowMissingChatCompletion: true)
        let result = try invokeFunctionForTest(on: kernel, pluginName: "Echo", functionName: "echo", arguments: ["text": "hello"])
        #expect(result.value == "hello")
    }

    @Test("plugin function invoke throws PluginNotFoundError for unknown plugin")
    func kernelInvokeUnknownPlugin() throws {
        let kernel = try CortexKernel.builder().build(allowMissingChatCompletion: true)
        #expect(throws: PluginNotFoundError.self) {
            _ = try invokeFunctionForTest(on: kernel, pluginName: "Ghost", functionName: "fn")
        }
    }

    @Test("plugin function invoke throws FunctionNotFoundError for unknown function")
    func kernelInvokeUnknownFunction() throws {
        let kernel = try CortexKernel.builder()
            .withPlugin(echoPlugin())
            .build(allowMissingChatCompletion: true)
        #expect(throws: FunctionNotFoundError.self) {
            _ = try invokeFunctionForTest(on: kernel, pluginName: "Echo", functionName: "nonexistent")
        }
    }

    @Test("plugin function invoke handler can return failure result")
    func kernelInvokeFailureResult() throws {
        let plugin = Plugin(name: "Test")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Test", name: "fail"),
                handler: { _ in .failure("deliberate") }
            ))
        let kernel = try CortexKernel.builder()
            .withPlugin(plugin)
            .build(allowMissingChatCompletion: true)
        let result = try invokeFunctionForTest(on: kernel, pluginName: "Test", functionName: "fail")
        #expect(result.isSuccess == false)
    }

    @Test("plugin function invoke wraps handler throw in FunctionInvocationError")
    func kernelInvokeHandlerThrows() throws {
        let plugin = Plugin(name: "Test")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(pluginName: "Test", name: "boom"),
                handler: { _ in throw FunctionInvocationError(message: "BOOM") }
            ))
        let kernel = try CortexKernel.builder()
            .withPlugin(plugin)
            .build(allowMissingChatCompletion: true)
        #expect(throws: FunctionInvocationError.self) {
            _ = try invokeFunctionForTest(on: kernel, pluginName: "Test", functionName: "boom")
        }
    }

    // MARK: - Convenience DSL

    @Test("Plugin.builder factory creates plugin with correct name")
    func builderFactoryName() {
        let plugin = Plugin.builder("Calc", "Simple arithmetic")
        #expect(plugin.name == "Calc")
        #expect(plugin.description == "Simple arithmetic")
    }

    @Test("kernelFunction DSL creates invokable definition")
    func kernelFunctionDSL() throws {
        let fn = kernelFunction(
            name: "greet",
            description: "Says hello",
            parameters: [KernelParameterMetadata(name: "name", description: "Target")]
        ) { args in .success("Hello, \(args["name"] ?? "World")!") }

        let result = try fn.invoke(arguments: ["name": "Alice"])
        #expect(result.value == "Hello, Alice!")
    }

    @Test("Plugin.builder with kernelFunction DSL end-to-end")
    func builderWithDSL() throws {
        let plugin = Plugin.builder("Greeter", "Greeting plugin")
            .addFunction(kernelFunction(
                name: "greet",
                description: "Greets a person",
                parameters: [KernelParameterMetadata(name: "name", description: "Name")]
            ) { args in .success("Hi \(args["name"] ?? "?")") })

        let kernel = try CortexKernel.builder()
            .withPlugin(plugin)
            .build(allowMissingChatCompletion: true)
        let result = try invokeFunctionForTest(on: kernel, pluginName: "Greeter", functionName: "greet", arguments: ["name": "Bob"])
        #expect(result.value == "Hi Bob")
    }

    @Test("register plugin and invoke function")
    func registerPluginAndInvoke() throws {
        let plugin = Plugin(name: "Calc", description: "Simple arithmetic")
            .addFunction(KernelFunctionDefinition(
                metadata: KernelFunctionMetadata(
                    pluginName: "Calc", name: "add",
                    description: "Adds two numbers",
                    parameters: [
                        KernelParameterMetadata(name: "a", description: "First number"),
                        KernelParameterMetadata(name: "b", description: "Second number"),
                    ]
                ),
                handler: { args in
                    let a = Double(args["a"] ?? "0") ?? 0
                    let b = Double(args["b"] ?? "0") ?? 0
                    return .success("\(a + b)")
                }
            ))

        let kernel = try CortexKernel.builder()
            .withPlugin(plugin)
            .build(allowMissingChatCompletion: true)
        let result = try invokeFunctionForTest(on: kernel, pluginName: "Calc", functionName: "add", arguments: ["a": "3", "b": "4"])
        #expect(result.value == "7.0")
    }
}

fileprivate func invokeFunctionForTest(
    on kernel: CortexKernel,
    pluginName: String,
    functionName: String,
    arguments: [String: String] = [:]
) throws -> FunctionResult {
    guard let fn = kernel.plugins.getFunction(pluginName: pluginName, functionName: functionName) else {
        if kernel.plugins.getPlugin(named: pluginName) == nil {
            throw PluginNotFoundError(pluginName: pluginName)
        }
        throw FunctionNotFoundError(pluginName: pluginName, functionName: functionName)
    }
    return try fn.invoke(arguments: arguments)
}
