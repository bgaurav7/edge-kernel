import Testing

@testable import SampleKit

struct PersonSchemaTests {
    private func reason(_ text: String) -> String? {
        do { _ = try PersonSchema.parse(text); return nil } catch let e as PersonSchema.Invalid { return e.reason } catch { return "other" }
    }

    @Test func readsAValidCard() throws {
        let card = try PersonSchema.parse(#"{"name":"Ada","age":36,"city":"London"}"#)
        #expect(card == PersonCard(name: "Ada", age: 36, city: "London"))
    }

    @Test func ignoresSurroundingWhitespace() throws {
        _ = try PersonSchema.parse("  {\"name\":\"A\",\"age\":1,\"city\":\"B\"}\n")
    }

    @Test func rejectsTextThatIsNotJson() {
        #expect(reason("Ada is 36") == "Not a JSON object.")
        #expect(reason("[1,2]") == "Not a JSON object.")
    }

    @Test func rejectsAMissingField() {
        #expect(reason(#"{"name":"Ada","age":36}"#) == "city must be text.")
    }

    @Test func rejectsAgeThatIsNotWhole() {
        #expect(reason(#"{"name":"Ada","age":36.5,"city":"X"}"#) == "age must be a whole number.")
        #expect(reason(#"{"name":"Ada","age":"36","city":"X"}"#) == "age must be a whole number.")
    }

    @Test func rejectsNameThatIsNotText() {
        #expect(reason(#"{"name":7,"age":3,"city":"X"}"#) == "name must be text.")
    }
}
