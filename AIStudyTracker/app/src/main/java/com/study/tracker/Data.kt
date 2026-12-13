package com.study.tracker

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

val categories = listOf("Other", "Study", "Productive", "Communication", "Entertainment", "Social")

data class AppUse(val pkg: String, val name: String, val ms: Long, val cat: String)
data class Task(val title: String, val start: Int, val mins: Int, val done: Boolean)

fun prefs(c: Context) = c.getSharedPreferences("data", Context.MODE_PRIVATE)

fun usage(c: Context): List<AppUse> {
    val manager = c.getSystemService(UsageStatsManager::class.java)
    val now = System.currentTimeMillis()
    val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val events = manager.queryEvents(midnight, now)
    val e = android.app.usage.UsageEvents.Event()
    val open = HashMap<String, Long>()
    val total = HashMap<String, Long>()
    while (events.hasNextEvent()) {
        events.getNextEvent(e)
        val key = e.packageName + "/" + e.className
        if (e.eventType == 1) open[key] = e.timeStamp
        if (e.eventType == 2 || e.eventType == 23) open.remove(key)?.let {
            total[e.packageName] = (total[e.packageName] ?: 0L) + e.timeStamp - it
        }
    }
    open.forEach { (k, t) -> val p = k.substringBefore("/"); total[p] = (total[p] ?: 0L) + now - t }
    val pm = c.packageManager
    val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launch, 0).distinctBy { it.activityInfo.packageName }.map {
        val p = it.activityInfo.packageName
        AppUse(p, it.loadLabel(pm).toString(), total[p] ?: 0L, prefs(c).getString("cat:$p", "Other")!!)
    }.sortedByDescending { it.ms }
}

/** Saves today's totals, then returns garden health (0-100) from the whole history. */
fun health(c: Context, apps: List<AppUse>): Int {
    val history = JSONObject(prefs(c).getString("history", "{}")!!)
    if (apps.any { it.ms > 0 }) {
        fun mins(vararg cats: String) = apps.filter { it.cat in cats }.sumOf { it.ms } / 60000
        history.put(LocalDate.now().toString(), JSONArray().put(mins("Study", "Productive")).put(mins("Entertainment", "Social")))
        prefs(c).edit().putString("history", history.toString()).apply()
    }
    var h = 80.0
    history.keys().asSequence().sorted().forEach {
        val day = history.getJSONArray(it)
        h = (h + ((day.getLong(0) - day.getLong(1)) / 30.0).coerceIn(-5.0, 5.0)).coerceIn(0.0, 100.0)
    }
    return h.toInt()
}

fun loadTasks(c: Context): List<Task> {
    val a = JSONArray(prefs(c).getString("tasks", "[]")!!)
    return (0 until a.length()).map { val o = a.getJSONObject(it); Task(o.getString("t"), o.getInt("s"), o.getInt("m"), o.getBoolean("d")) }
}

fun saveTasks(c: Context, tasks: List<Task>) {
    val a = JSONArray()
    tasks.forEach { a.put(JSONObject().put("t", it.title).put("s", it.start).put("m", it.mins).put("d", it.done)) }
    prefs(c).edit().putString("tasks", a.toString()).apply()
}

/** Places tasks one after another with 10 minute breaks. */
fun schedule(tasks: List<Task>, from: Int): List<Task> {
    var time = from
    return tasks.map { it.copy(start = time).also { t -> time += t.mins + 10 } }
}
