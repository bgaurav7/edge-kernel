import Foundation

/// One saved run, newest first in a listing. `json` is the report exactly as it was shared.
public struct SavedRun: Sendable, Equatable {
    public let name: String
    public let kind: String
    public let timestamp: Int64
    public let headline: String
    public let json: String

    public init(name: String, kind: String, timestamp: Int64, headline: String, json: String) {
        self.name = name; self.kind = kind; self.timestamp = timestamp; self.headline = headline; self.json = json
    }
}

/// A history file that cannot be decoded; the file is left out of the listing.
public enum HistoryError: Error, Equatable {
    case invalidFile
    /// A `kind` outside `[a-zA-Z0-9_-]+`; it becomes part of the file name, so it is rejected.
    case invalidKind
}

/// Past runs on the device: one JSON file per run in `dir`.
public struct RunHistory: Sendable {
    public let dir: URL

    public init(dir: URL) {
        self.dir = dir
    }

    /// Writes the report and returns its file name. `headline` is the one-line result shown in the list.
    /// `kind` becomes part of the file name, so only letters, digits, `_` and `-` are allowed.
    @discardableResult
    public func save(kind: String, timestamp: Int64, headline: String, report: String) throws -> String {
        guard kind.range(of: "^[A-Za-z0-9_-]+$", options: .regularExpression) != nil else {
            throw HistoryError.invalidKind
        }
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let name = "\(kind)-\(timestamp).json"
        guard let reportData = report.data(using: .utf8),
              let reportObject = try JSONSerialization.jsonObject(with: reportData) as? [String: Any]
        else { throw HistoryError.invalidFile }
        let payload: [String: Any] = [
            "kind": kind, "timestamp": timestamp, "headline": headline, "report": reportObject,
        ]
        let data = try JSONSerialization.data(withJSONObject: payload, options: [.prettyPrinted, .sortedKeys])
        try data.write(to: dir.appendingPathComponent(name), options: .atomic)
        return name
    }

    /// All saved runs, newest first. A file that cannot be read is left out, not fatal.
    public func list() -> [SavedRun] {
        guard let files = try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) else {
            return []
        }
        var runs: [SavedRun] = []
        for f in files where f.pathExtension == "json" {
            do {
                let data = try Data(contentsOf: f)
                guard let o = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                      let kind = o["kind"] as? String,
                      let timestamp = (o["timestamp"] as? NSNumber)?.int64Value,
                      let headline = o["headline"] as? String,
                      let report = o["report"] as? [String: Any],
                      let reportData = try? JSONSerialization.data(
                          withJSONObject: report, options: [.prettyPrinted, .sortedKeys]),
                      let json = String(data: reportData, encoding: .utf8)
                else { continue }
                runs.append(SavedRun(name: f.lastPathComponent, kind: kind, timestamp: timestamp, headline: headline, json: json))
            } catch {
                continue
            }
        }
        return runs.sorted { $0.timestamp > $1.timestamp }
    }

    /// Removes one saved file. Only a file directly inside `dir` can be removed.
    public func delete(name: String) {
        let target = dir.appendingPathComponent(name).standardizedFileURL
        guard target.deletingLastPathComponent() == dir.standardizedFileURL else { return }
        // Mirrors File.delete(): a missing file is a silent no-op.
        try? FileManager.default.removeItem(at: target)
    }
}
