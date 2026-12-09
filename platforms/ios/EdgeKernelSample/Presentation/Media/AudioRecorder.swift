import AVFoundation

enum RecorderError: LocalizedError {
    case denied, failed

    var errorDescription: String? {
        switch self {
        case .denied: "Microphone access was denied. Allow it in Settings."
        case .failed: "Could not start recording."
        }
    }
}

/// Records the microphone as a 16 kHz mono 16-bit WAV file, the format the model reads.
final class AudioRecorder {
    // shortcut: 30 s cap; the longest clip the model takes is Unverified, so lower it if long clips fail.
    private static let maxSeconds: TimeInterval = 30
    private let url = FileManager.default.temporaryDirectory.appendingPathComponent("clip.wav")
    private var recorder: AVAudioRecorder?

    func start() async throws {
        guard await AVAudioApplication.requestRecordPermission() else { throw RecorderError.denied }
        let session = AVAudioSession.sharedInstance()
        try session.setCategory(.playAndRecord, mode: .default)
        try session.setActive(true)
        let settings: [String: Any] = [
            AVFormatIDKey: Int(kAudioFormatLinearPCM),
            AVSampleRateKey: 16_000,
            AVNumberOfChannelsKey: 1,
            AVLinearPCMBitDepthKey: 16,
            AVLinearPCMIsFloatKey: false,
            AVLinearPCMIsBigEndianKey: false,
        ]
        let r = try AVAudioRecorder(url: url, settings: settings)
        guard r.record(forDuration: Self.maxSeconds) else { throw RecorderError.failed }
        recorder = r
    }

    /// Stops and returns the WAV bytes.
    func stop() throws -> Data {
        recorder?.stop()
        recorder = nil
        return try Data(contentsOf: url)
    }
}
