package com.mazmk.sleepstory.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(Parameterized::class)
class SleepFixturesTest(private val name: String, private val case: JsonObject) {
    private val zone = ZoneId.of(case.text("zone"))

    @Test
    fun matchesExpectation() {
        val expected = case.getValue("expect").jsonObject
        val result = SleepEstimator.estimate(input())
        println("$name: $result")
        if (expected.text("status") == "INSUFFICIENT") {
            assertEquals(SleepResult.Insufficient(InsufficientReason.valueOf(expected.text("reason"))), result)
            return
        }
        assertTrue("$name: expected an estimate, got $result", result is SleepResult.Estimated)
        result as SleepResult.Estimated
        assertEquals("bedtime", expected.text("bedtime").millis(), result.bedtime)
        assertEquals("wake", expected.text("wake").millis(), result.wakeTime)
        assertEquals("duration", expected.getValue("sleepMinutes").jsonPrimitive.int.toLong(), result.sleepDuration / MINUTE_MS)
        assertEquals("interruptions", expected.getValue("interruptions").jsonPrimitive.int, result.interruptions.size)
        assertEquals("score", expected.getValue("score").jsonPrimitive.int, result.score)
        assertEquals("confidence", Confidence.valueOf(expected.text("confidence")), result.confidence)
        assertEquals("the factors must explain the score", result.score, result.factors.sumOf { it.points }.coerceIn(0, 100))
        val codes = result.factors.map { it.code.name }
        expected["has"]?.jsonArray?.forEach { assertTrue("$it in $codes", it.jsonPrimitive.content in codes) }
    }

    private fun input(): SleepInput {
        val now = case.text("now").millis()
        fun interval(e: JsonElement): Interval {
            val (start, end) = e.jsonArray
            return Interval(start.jsonPrimitive.content.millis(), if (end is JsonNull) now else end.jsonPrimitive.content.millis())
        }
        return SleepInput(
            night = LocalDate.parse(case.text("night")),
            zone = zone,
            now = now,
            source = SignalSource.valueOf(case.text("source")),
            hasScreenEvents = case.getValue("screenEvents").jsonPrimitive.boolean,
            coverage = case.list("coverage").map(::interval),
            usage = case.list("usage").map { UsagePeriod(interval(it), it.jsonArray[2].jsonPrimitive.content == "strong") },
            deviceOff = case.list("deviceOff").map(::interval),
            clockChanges = case.list("clockChanges").map { it.jsonPrimitive.content.millis() },
            chargingSamples = case.list("charging").map { it.jsonPrimitive.content.millis() },
            history = case.list("history").map { (bed, wake) -> HistoryNight(bed.minute(), wake.minute()) },
        )
    }

    private operator fun JsonElement.component1() = jsonArray[0]
    private operator fun JsonElement.component2() = jsonArray[1]
    private fun JsonElement.minute() = jsonPrimitive.content.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
    private fun JsonObject.list(key: String): JsonArray = getValue(key).jsonArray
    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content
    private fun String.millis(): Long = LocalDateTime.parse(this).atZone(zone).toInstant().toEpochMilli()

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> =
            Json.parseToJsonElement(File(System.getProperty("fixtures"), "nights.json").readText())
                .jsonArray.map { arrayOf(it.jsonObject.getValue("name").jsonPrimitive.content, it.jsonObject) }
    }
}
