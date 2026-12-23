package com.mazmk.sleepstory.data

import android.util.JsonWriter
import com.mazmk.sleepstory.engine.EventType
import java.io.OutputStream

/** Streams everything the app knows as JSON, so a long history does not have to fit in memory. */
internal class Exporter(private val dao: ActivityDao) {
    suspend fun write(output: OutputStream) {
        JsonWriter(output.bufferedWriter()).use { json ->
            json.setIndent(" ")
            json.beginObject()
            json.name("format").value("offline-wellbeing-android")
            json.name("version").value(1)
            json.name("timesAre").value("milliseconds since 1970-01-01T00:00:00Z")

            json.name("monitored").beginArray()
            dao.coverage().forEach { json.beginArray().value(it.start).value(it.end).endArray() }
            json.endArray()

            json.name("nights").beginArray()
            dao.nights().forEach {
                json.beginObject()
                json.name("date").value(it.date).name("zone").value(it.zone)
                json.name("bedtime").value(it.bedtime).name("wakeTime").value(it.wakeTime)
                json.name("sleepDuration").value(it.sleepDuration)
                json.name("score").value(it.score).name("confidence").value(it.confidence)
                json.name("reason").value(it.reason).name("factors").value(it.factors)
                json.endObject()
            }
            json.endArray()

            json.name("corrections").beginArray()
            dao.corrections().forEach {
                json.beginObject()
                json.name("date").value(it.date).name("zone").value(it.zone)
                json.name("bedtime").value(it.bedtime).name("wakeTime").value(it.wakeTime)
                json.endObject()
            }
            json.endArray()

            json.name("apps").beginObject()
            dao.apps().forEach { json.name(it.packageName).value(it.label) }
            json.endObject()

            json.name("events").beginArray()
            var offset = 0
            do {
                val page = dao.eventPage(PAGE, offset)
                page.forEach {
                    json.beginObject()
                    json.name("time").value(it.timestamp)
                    json.name("type").value(EventType.fromCode(it.type)?.name ?: it.type.toString())
                    if (it.packageName.isNotEmpty()) json.name("app").value(it.packageName)
                    json.endObject()
                }
                offset += page.size
            } while (page.size == PAGE)
            json.endArray()
            json.endObject()
        }
    }

    private companion object {
        const val PAGE = 2000
    }
}
