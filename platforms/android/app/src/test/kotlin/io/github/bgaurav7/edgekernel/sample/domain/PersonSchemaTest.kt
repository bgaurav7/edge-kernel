package io.github.bgaurav7.edgekernel.sample.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonSchemaTest {
    @Test fun readsAValidCard() {
        val card = PersonSchema.parse("""{"name":"Ada","age":36,"city":"London"}""").getOrThrow()
        assertEquals(PersonCard("Ada", 36, "London"), card)
    }

    @Test fun ignoresSurroundingWhitespace() {
        assertTrue(PersonSchema.parse("  {\"name\":\"A\",\"age\":1,\"city\":\"B\"}\n").isSuccess)
    }

    @Test fun rejectsTextThatIsNotJson() {
        assertEquals("Not a JSON object.", PersonSchema.parse("Ada is 36").exceptionOrNull()?.message)
    }

    @Test fun rejectsAMissingField() {
        assertEquals("city must be text.", PersonSchema.parse("""{"name":"Ada","age":36}""").exceptionOrNull()?.message)
    }

    @Test fun rejectsAgeThatIsNotWhole() {
        assertEquals("age must be a whole number.", PersonSchema.parse("""{"name":"Ada","age":36.5,"city":"X"}""").exceptionOrNull()?.message)
        assertEquals("age must be a whole number.", PersonSchema.parse("""{"name":"Ada","age":"36","city":"X"}""").exceptionOrNull()?.message)
    }

    @Test fun rejectsNameThatIsNotText() {
        assertEquals("name must be text.", PersonSchema.parse("""{"name":7,"age":3,"city":"X"}""").exceptionOrNull()?.message)
    }
}
