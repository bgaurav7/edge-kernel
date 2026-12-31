package io.github.bgaurav7.edgekernel.lab

import java.io.File
import org.json.JSONObject

/** One saved run, newest first in a listing. [json] is the report exactly as it was shared. */
data class SavedRun(val name: String, val kind: String, val timestamp: Long, val headline: String, val json: String)

/** Past runs on the device: one JSON file per run in [dir]. */
class RunHistory(private val dir: File) {
    /**
     * Writes the report and returns its file name. [headline] is the one-line result shown in the list.
     * [kind] becomes part of the file name, so only letters, digits, `_` and `-` are allowed.
     */
    fun save(kind: String, timestamp: Long, headline: String, report: String): String {
        require(kind.matches(Regex("[A-Za-z0-9_-]+"))) { "kind must match [a-zA-Z0-9_-]+: '$kind'" }
        dir.mkdirs()
        val name = "$kind-$timestamp.json"
        File(dir, name).writeText(JSONObject().put("kind", kind).put("timestamp", timestamp).put("headline", headline).put("report", JSONObject(report)).toString())
        return name
    }

    /** All saved runs, newest first. A file that cannot be read is left out, not fatal. */
    fun list(): List<SavedRun> = (dir.listFiles { f -> f.extension == "json" } ?: emptyArray()).mapNotNull { f ->
        runCatching {
            val o = JSONObject(f.readText())
            SavedRun(f.name, o.getString("kind"), o.getLong("timestamp"), o.getString("headline"), o.getJSONObject("report").toString(2))
        }.getOrNull()
    }.sortedByDescending { it.timestamp }

    fun delete(name: String) {
        File(dir, name).takeIf { it.parentFile == dir }?.delete()
    }
}
