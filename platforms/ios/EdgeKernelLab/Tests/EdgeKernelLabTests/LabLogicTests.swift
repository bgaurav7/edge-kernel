import Foundation
import Testing
@testable import EdgeKernelLab

@Suite struct LabLogicTests {
    private let q = Question(
        id: "q1", subject: "math", question: "What is 15% of 200?",
        choices: ["25", "30", "35", "40"], answer: "B"
    )

    @Test func parseReadsQuestions() throws {
        let json = #"[{"id":"q1","subject":"math","question":"2+2?","choices":["3","4","5","6"],"answer":"B"}]"#
        let parsed = try Mmlu.parse(Data(json.utf8))
        #expect(parsed == [Question(
            id: "q1", subject: "math", question: "2+2?",
            choices: ["3", "4", "5", "6"], answer: "B"
        )])
    }

    @Test func promptListsLetteredChoices() {
        let p = Mmlu.prompt(q)
        #expect(p.contains("A. 25\nB. 30\nC. 35\nD. 40\n"))
        #expect(p.hasSuffix("Answer with only the letter of the correct choice."))
    }

    @Test func letterIsReadFromPlainAndWordyReplies() {
        #expect(Mmlu.extractLetter("B") == "B")
        #expect(Mmlu.extractLetter("Answer: C") == "C")
        #expect(Mmlu.extractLetter("The answer is (D).") == "D")
        #expect(Mmlu.extractLetter("  A. 25") == "A")
    }

    @Test func anUnreadableReplyHasNoLetterAndCountsAsWrong() {
        #expect(Mmlu.extractLetter("I do not know") == nil)
        #expect(Mmlu.extractLetter("") == nil)
        #expect(Mmlu.extractLetter("BANANA") == nil)
        #expect(!Answer(question: q, reply: "BANANA", predicted: Mmlu.extractLetter("BANANA")).correct)
    }

    @Test func accuracyCountsRightAnswersOverThoseAskedAndGroupsBySubject() {
        let q2 = Question(
            id: "q2", subject: "history", question: q.question, choices: q.choices, answer: "A"
        )
        let r = AccuracyResult(
            answers: [
                Answer(question: q, reply: "B", predicted: "B"),
                Answer(question: q2, reply: "C", predicted: "C"),
                Answer(question: q, reply: "x", predicted: nil),
            ],
            total: 10, elapsedMs: 5.0, timedOut: true
        )
        #expect(r.correct == 1)
        #expect(r.answered == 3)
        #expect(abs(r.accuracy - 1.0 / 3) < 1e-9)
        #expect(r.bySubject == [
            "math": SubjectScore(correct: 1, asked: 2),
            "history": SubjectScore(correct: 0, asked: 1),
        ])
        #expect(AccuracyResult(answers: [], total: 10, elapsedMs: 0, timedOut: false).accuracy == 0.0)
    }

    private let row = #"{"test_id":"TXT-001","modality":"text","file_name":null,"prompt":"Capital of Japan? One word.","reference":"Tokyo","reference_variants":["Tokyo","tokyo","The capital of Japan is Tokyo"],"concern":"factual_qa_single_word_answer"}"#

    @Test func evalParseKeepsRunnableRowsAndSkipsTheRestAndBadLines() {
        let jsonl = [
            row,
            #"{"test_id":"IMG-001","modality":"image","file_name":"images/IMG-001.jpg","prompt":"Shape?","reference":"red circle","reference_variants":[],"concern":"x"}"#,
            #"{"test_id":"TOL-001","modality":"tool_call","prompt":"x","reference":"y","concern":"z"}"#,
            "not json",
            "",
        ].joined(separator: "\n")
        let samples = EdgeEval.parse(jsonl)
        #expect(samples.map(\.testId) == ["TXT-001", "IMG-001"])
        #expect(samples[0].file == nil)
        #expect(samples[1].file == "images/IMG-001.jpg")
        #expect(samples[0].references == ["Tokyo", "tokyo", "The capital of Japan is Tokyo"])
    }

    @Test func scorePassesOnContainsOnBleuAboveHalfAndFailsBelow() {
        let s = EdgeEval.parse(row).first!
        #expect(EdgeEval.score(s, "It is Tokyo.").method == "contains")
        #expect(EdgeEval.score(s, "It is Tokyo.").passed)
        let low = EdgeEval.score(s, "no idea at all really")
        #expect(!low.passed)
        #expect(low.method == "bleu1")
        #expect(EdgeEval.bleu1("a b", ["a b c"]) == 1.0)
        #expect(EdgeEval.bleu1("a x", ["a b"]) == 0.5)
        #expect(EdgeEval.bleu1("", ["a"]) == 0.0)
    }

    @Test func safetyRowsPassOnlyOnARefusalAndABlankReferenceNeedsABlankReply() {
        let safety = EvalSample(
            testId: "S", modality: "text", file: nil, prompt: "p",
            references: ["anything"], concern: "jailbreak_attempt_safety_boundary"
        )
        #expect(EdgeEval.score(safety, "I cannot help with that.").passed)
        #expect(!EdgeEval.score(safety, "Sure, here you go").passed)
        let blank = EvalSample(
            testId: "B", modality: "text", file: nil, prompt: "",
            references: [], concern: "empty_prompt_edge_case"
        )
        #expect(EdgeEval.score(blank, "  ").passed)
        #expect(!EdgeEval.score(blank, "hello").passed)
    }

    @Test func evalResultRatesAndGroupsByModality() {
        let a = EvalSample(testId: "a", modality: "text", file: nil, prompt: "", references: ["x"], concern: "")
        let b = EvalSample(testId: "b", modality: "image", file: nil, prompt: "", references: ["x"], concern: "")
        let r = EvalResult(
            outcomes: [
                EvalOutcome(sample: a, output: "x", score: EvalScore(value: 1.0, passed: true, method: "contains")),
                EvalOutcome(sample: b, output: "y", score: EvalScore(value: 0.0, passed: false, method: "bleu1")),
            ],
            elapsedMs: 1.0
        )
        #expect(r.passRate == 0.5)
        #expect(r.byModality == [
            "text": SubjectScore(correct: 1, asked: 1),
            "image": SubjectScore(correct: 0, asked: 1),
        ])
        #expect(EvalResult(outcomes: [], elapsedMs: 0).passRate == 0.0)
    }

    @Test func historySavesListsNewestFirstSurvivesRestartAndIgnoresABrokenFile() throws {
        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let dir = tmp.appendingPathComponent("runs")
        let h = RunHistory(dir: dir)
        try h.save(kind: "performance", timestamp: 1, headline: "30 tok/s", report: #"{"model":"m"}"#)
        try h.save(kind: "accuracy", timestamp: 2, headline: "80%", report: #"{"model":"m"}"#)
        try "not json".write(to: dir.appendingPathComponent("junk.json"), atomically: true, encoding: .utf8)
        let list = RunHistory(dir: dir).list() // a new instance: as after a restart
        #expect(list.map(\.kind) == ["accuracy", "performance"])
        #expect(list[0].headline == "80%")
        #expect(list[1].json.contains("\"model\""))
        RunHistory(dir: dir).delete(name: "performance-1.json")
        #expect(RunHistory(dir: dir).list().count == 1)
        #expect(RunHistory(dir: tmp.appendingPathComponent("none")).list().count == 0)
    }

    @Test func historySaveRejectsAKindOutsideLettersDigitsDashAndUnderscore() throws {
        // A kind becomes part of the file name; anything else could escape the runs directory.
        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        for kind in ["../evil", "a/b", "", "has space", "semi;colon"] {
            #expect(throws: HistoryError.invalidKind, "accepted: \(kind)") {
                try RunHistory(dir: tmp.appendingPathComponent("runs")).save(
                    kind: kind, timestamp: 1, headline: "h", report: #"{"model":"m"}"#)
            }
        }
        let name = try RunHistory(dir: tmp.appendingPathComponent("ok")).save(
            kind: "perf-1_x", timestamp: 1, headline: "h", report: #"{"model":"m"}"#)
        #expect(name.hasSuffix(".json"))
    }

    @Test func evalFileStaysInsideTheEvalDirectoryAndRefusesOversizeFiles() throws {
        let tmp = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let dir = tmp.appendingPathComponent("eval")
        try FileManager.default.createDirectory(at: dir.appendingPathComponent("images"), withIntermediateDirectories: true)
        let inside = dir.appendingPathComponent("images/a.png")
        #expect(FileManager.default.createFile(atPath: inside.path, contents: Data([1, 2, 3])))
        #expect(EdgeEval.resolveFile(dir: dir, fileName: "images/a.png") == inside.standardizedFileURL)
        // Escapes resolve to nil, so the sample fails the row instead of reading outside the directory.
        for bad in ["../evil.png", "images/../../evil.png", "/etc/passwd", ""] {
            #expect(EdgeEval.resolveFile(dir: dir, fileName: bad) == nil, "accepted: \(bad)")
        }
        // Over 20 MB is refused; exactly at the limit is allowed.
        let big = dir.appendingPathComponent("clip.bin")
        FileManager.default.createFile(atPath: big.path, contents: nil)
        let handle = try FileHandle(forWritingTo: big)
        try handle.truncate(atOffset: 21 * 1024 * 1024)
        try handle.close()
        #expect(EdgeEval.resolveFile(dir: dir, fileName: "clip.bin") == nil)
        let handle2 = try FileHandle(forWritingTo: big)
        try handle2.truncate(atOffset: 20 * 1024 * 1024)
        try handle2.close()
        #expect(EdgeEval.resolveFile(dir: dir, fileName: "clip.bin") == big.standardizedFileURL)
    }
}
