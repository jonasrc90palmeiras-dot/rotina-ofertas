package app.rotina

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Routine(val id: String, val name: String, val platform: String,
                   val times: List<String>, val days: Set<Int>, val interval: Int)
data class Pending(val key: String, val name: String, val at: Long)
data class Done(val name: String, val at: Long, val doneAt: Long, val status: String)

class Store(c: Context) {
    private val p = c.getSharedPreferences("dados", Context.MODE_PRIVATE)
    private fun read(k: String): List<JSONObject> {
        val a = JSONArray(p.getString(k, "[]"))
        return List(a.length()) { a.getJSONObject(it) }
    }
    private fun write(k: String, l: List<JSONObject>) { p.edit().putString(k, JSONArray(l).toString()).commit() }

    var routines: List<Routine>
        get() = read("routines").map { o ->
            Routine(o.getString("id"), o.getString("name"), o.getString("platform"),
                o.getString("times").split(","), o.getString("days").split(",").map { it.toInt() }.toSet(), o.getInt("interval"))
        }
        set(v) = write("routines", v.map {
            JSONObject().put("id", it.id).put("name", it.name).put("platform", it.platform)
                .put("times", it.times.joinToString(",")).put("days", it.days.joinToString(",")).put("interval", it.interval)
        })
    var pending: List<Pending>
        get() = read("pending").map { Pending(it.getString("key"), it.getString("name"), it.getLong("at")) }
        set(v) = write("pending", v.map { JSONObject().put("key", it.key).put("name", it.name).put("at", it.at) })
    var history: List<Done>
        get() = read("history").map { Done(it.getString("name"), it.getLong("at"), it.getLong("doneAt"), it.getString("status")) }
        set(v) = write("history", v.take(500).map {
            JSONObject().put("name", it.name).put("at", it.at).put("doneAt", it.doneAt).put("status", it.status)
        })
}
