package io.github.bgaurav7.edgekernel.sample.domain

import org.json.JSONException
import org.json.JSONObject

data class PersonCard(val name: String, val age: Int, val city: String)

/** The one schema the Structured screen asks the model for, and the check on what comes back. */
object PersonSchema {
    const val JSON_SCHEMA = """{"type":"object","properties":{"name":{"type":"string"},"age":{"type":"integer"},"city":{"type":"string"}},"required":["name","age","city"],"additionalProperties":false}"""

    /** Returns the card, or the reason the text is not one. Decoding is constrained, but never trusted. */
    fun parse(text: String): Result<PersonCard> {
        val obj = try {
            JSONObject(text.trim())
        } catch (e: JSONException) {
            return Result.failure(IllegalArgumentException("Not a JSON object."))
        }
        val name = obj.opt("name") as? String ?: return fail("name must be text.")
        val age = (obj.opt("age") as? Int) ?: return fail("age must be a whole number.")
        val city = obj.opt("city") as? String ?: return fail("city must be text.")
        return Result.success(PersonCard(name, age, city))
    }

    private fun fail(reason: String) = Result.failure<PersonCard>(IllegalArgumentException(reason))
}
