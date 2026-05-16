enum ChatIntent: Sendable {
    case send(String)
    case clear
    case stopGeneration
    case dismissError
}
