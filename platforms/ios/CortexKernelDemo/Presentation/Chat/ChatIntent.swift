import Foundation

enum ChatIntent: Sendable {
    case send(String)
    case sendImage(Data, String, String)
    case clear
    case stopGeneration
    case dismissError
}
