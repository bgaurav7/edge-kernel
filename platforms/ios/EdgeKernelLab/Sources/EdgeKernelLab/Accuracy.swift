import Foundation

/// One multiple-choice question. `answer` is the letter of the right choice.
public struct Question: Sendable, Equatable {
    public let id: String
    public let subject: String
    public let question: String
    public let choices: [String]
    public let answer: Character

    public init(id: String, subject: String, question: String, choices: [String], answer: Character) {
        self.id = id; self.subject = subject; self.question = question; self.choices = choices; self.answer = answer
    }
}

/// Failure to decode the questions array (missing keys or wrong shapes).
public enum MmluError: Error, Equatable {
    case invalidFormat
}

public enum Mmlu {
    /// Reads the questions array. Throws when the data is not a JSON array of questions.
    public static func parse(_ data: Data) throws -> [Question] {
        let top = try JSONSerialization.jsonObject(with: data)
        guard let array = top as? [[String: Any]] else { throw MmluError.invalidFormat }
        return try array.map { dict in
            guard let id = dict["id"] as? String,
                  let subject = dict["subject"] as? String,
                  let question = dict["question"] as? String,
                  let choices = dict["choices"] as? [String],
                  let answerText = dict["answer"] as? String,
                  answerText.count == 1, let answer = answerText.first
            else { throw MmluError.invalidFormat }
            return Question(id: id, subject: subject, question: question, choices: choices, answer: answer)
        }
    }

    public static func prompt(_ q: Question) -> String {
        var s = q.question + "\n"
        for (i, c) in q.choices.enumerated() {
            let scalar = UnicodeScalar(UInt32(65 + i))!
            s += "\(Character(scalar)). \(c)\n"
        }
        s += "Answer with only the letter of the correct choice."
        return s
    }

    // shortcut: the first standalone capital A to D wins; "A" starting a sentence can fool it. Upgrade if replies get wordy.
    private static let letter: NSRegularExpression = {
        // The pattern is a fixed literal, so it always compiles.
        try! NSRegularExpression(pattern: "(?<![A-Za-z])([A-D])(?![A-Za-z])")
    }()

    /// The letter the reply chose, or nil when it names none (that counts as wrong).
    public static func extractLetter(_ reply: String) -> Character? {
        let range = NSRange(reply.startIndex..., in: reply)
        guard let match = letter.firstMatch(in: reply, range: range),
              let group = Range(match.range(at: 1), in: reply)
        else { return nil }
        return reply[group].first
    }
}

public struct Answer: Sendable, Equatable {
    public let question: Question
    public let reply: String
    public let predicted: Character?

    public init(question: Question, reply: String, predicted: Character?) {
        self.question = question; self.reply = reply; self.predicted = predicted
    }

    public var correct: Bool { predicted == question.answer }
}

/// Per-subject score: right answers over questions asked.
public struct SubjectScore: Sendable, Equatable {
    public let correct: Int
    public let asked: Int

    public init(correct: Int, asked: Int) {
        self.correct = correct; self.asked = asked
    }
}

/// Score of an MMLU run. `total` is how many questions were planned; the run may stop early.
public struct AccuracyResult: Sendable, Equatable {
    public let answers: [Answer]
    public let total: Int
    public let elapsedMs: Double
    public let timedOut: Bool

    public init(answers: [Answer], total: Int, elapsedMs: Double, timedOut: Bool) {
        self.answers = answers; self.total = total; self.elapsedMs = elapsedMs; self.timedOut = timedOut
    }

    public var correct: Int { answers.count { $0.correct } }
    public var answered: Int { answers.count }

    /// Right answers over questions asked so far; 0 when none were asked.
    public var accuracy: Double { answers.isEmpty ? 0 : Double(correct) / Double(answers.count) }

    /// Per subject: right and asked.
    public var bySubject: [String: SubjectScore] {
        Dictionary(grouping: answers, by: \.question.subject).mapValues { a in
            SubjectScore(correct: a.count { $0.correct }, asked: a.count)
        }
    }
}
