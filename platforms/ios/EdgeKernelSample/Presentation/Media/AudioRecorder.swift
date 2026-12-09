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
final class AudioRecorder: NSObject, AVAudioRecorderDelegate {
    // shortcut: 30 s cap; the longest clip the model takes is Unverified, so lower it if long clips fail.
    private static let maxSeconds: TimeInterval = 30
    private let url = FileManager.default.temporaryDirectory.appendingPathComponent("clip.wav")
    private var recorder: AVAudioRecorder?
    /// Called when recording ends by itself (length cap or encoder error). `true` means the file is usable.
    var onFinish: (@Sendable (Bool) -> Void)?

    func start() async throws {
        guard await AVAudioApplication.requestRecordPermission() else { throw RecorderError.denied }
        let session = AVAudioSession.sharedInstance()
        try session.setCategory(.playAndRecord, mode: .default)
        try session.setActive(true)
        do { try begin() } catch {
            deactivate()
            throw error
        }
    }

    private func begin() throws {
        let settings: [String: Any] = [
            AVFormatIDKey: Int(kAudioFormatLinearPCM),
            AVSampleRateKey: 16_000,
            AVNumberOfChannelsKey: 1,
            AVLinearPCMBitDepthKey: 16,
            AVLinearPCMIsFloatKey: false,
            AVLinearPCMIsBigEndianKey: false,
        ]
        let r = try AVAudioRecorder(url: url, settings: settings)
        r.delegate = self
        guard r.record(forDuration: Self.maxSeconds) else { throw RecorderError.failed }
        recorder = r
    }

    /// Stops and returns the WAV bytes.
    func stop() throws -> Data {
        cancel()
        return try Data(contentsOf: url)
    }

    /// Stops and releases the microphone. Safe to call twice.
    func cancel() {
        recorder?.stop()
        recorder = nil
        deactivate()
    }

    private func deactivate() {
        // Failing to hand the session back is not actionable here; the next start() sets it up again.
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    func audioRecorderDidFinishRecording(_ recorder: AVAudioRecorder, successfully flag: Bool) { onFinish?(flag) }

    func audioRecorderEncodeErrorDidOccur(_ recorder: AVAudioRecorder, error: Error?) { onFinish?(false) }
}
