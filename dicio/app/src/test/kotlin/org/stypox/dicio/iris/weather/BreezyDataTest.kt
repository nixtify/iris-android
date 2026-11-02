package org.stypox.dicio.iris.weather

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.assertions.throwables.shouldThrow
import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

private val NOW = Instant.parse("2026-11-02T12:00:00Z")
private fun fixture(name: String = "Paris") = JSONObject().put("location", name).put("timestamp", NOW.epochSecond)
    .put("currentTemp", 287).put("currentConditionCode", 800).put("sunRise", Instant.parse("2026-11-02T06:30:00Z").epochSecond)
    .put("todayMinTemp", 278).put("todayMaxTemp", 288)
    .put("forecasts", JSONArray().put(JSONObject().put("sunRise", Instant.parse("2026-11-03T06:31:00Z").epochSecond)
        .put("minTemp", 279).put("maxTemp", 289).put("conditionCode", 500).put("precipProbability", 75)))
private fun gzip(raw: String): ByteArray { val out=ByteArrayOutputStream(); GZIPOutputStream(out).use { it.write(raw.toByteArray()) }; return out.toByteArray() }

class BreezyDataTest : StringSpec({
    "WeatherGz can contain several configured places" {
        val raw = JSONArray().put(fixture()).put(fixture("Hamburg")).toString()
        BreezyData.parse(BreezyData.decompress(gzip(raw))).map { it.name } shouldBe listOf("Paris","Hamburg")
    }
    "legacy WeatherJson contains a single place" { BreezyData.parse(fixture().toString()).single().name shouldBe "Paris" }
    "temperature values remain Kelvin until explicitly converted" {
        BreezyData.parse(fixture().toString()).single().currentKelvin shouldBe 287.0
    }
    "Celsius values in a Kelvin field are rejected rather than silently reinterpreted" {
        BreezyData.parse(fixture().put("currentTemp",14).toString()).single().currentKelvin shouldBe null
    }
    "missing location or timestamp is not usable weather" {
        BreezyData.parse(JSONObject().put("location","Paris").toString()).isEmpty() shouldBe true
        BreezyData.parse(JSONObject().put("timestamp",NOW.epochSecond).toString()).isEmpty() shouldBe true
    }
    "tomorrow is selected by actual day timestamp rather than forecast index" {
        val p = BreezyData.parse(fixture().toString()).single()
        val day = BreezyData.day(p, LocalDate.of(2026,11,3), ZoneId.of("Europe/Paris"))!!
        day.minKelvin shouldBe 279.0; day.maxKelvin shouldBe 289.0; day.rain shouldBe 75
    }
    "today and tomorrow never exchange values" {
        val p = BreezyData.parse(fixture().toString()).single()
        BreezyData.day(p, LocalDate.of(2026,11,2), ZoneId.of("Europe/Paris"))!!.minKelvin shouldBe 278.0
    }
    "a forecast row without a date-bearing timestamp is never assumed to be tomorrow" {
        val f=fixture().put("forecasts",JSONArray().put(JSONObject().put("minTemp",279).put("maxTemp",289)))
        BreezyData.day(BreezyData.parse(f.toString()).single(),LocalDate.of(2026,11,3),ZoneId.of("Europe/Paris")) shouldBe null
    }
    "unknown dates have no invented forecast" {
        BreezyData.day(BreezyData.parse(fixture().toString()).single(),LocalDate.of(2026,11,8),ZoneId.of("Europe/Paris")) shouldBe null
    }
    "stale and future-dated snapshots cannot be presented as fresh" {
        val p=BreezyData.parse(fixture().toString()).single()
        BreezyData.fresh(p,NOW) shouldBe true
        BreezyData.fresh(p,NOW.plusSeconds(21600)) shouldBe true
        BreezyData.fresh(p,NOW.plusSeconds(21601)) shouldBe false
        BreezyData.fresh(p,NOW.minusSeconds(601)) shouldBe false
    }
    "only exact or unambiguous qualified cities match" {
        val p=BreezyData.parse(JSONArray().put(fixture("Paris, France")).put(fixture("London")).toString())
        BreezyData.match(p,"PARIS")!!.name shouldBe "Paris, France"
        BreezyData.match(p,"Berlin") shouldBe null
    }
    "an ambiguous city does not silently pick the first country" {
        val p=BreezyData.parse(JSONArray().put(fixture("Paris, France")).put(fixture("Paris, USA")).toString())
        BreezyData.match(p,"Paris") shouldBe null
    }
    "out-of-range rain probabilities are missing data, not zero rain" {
        val f=fixture().put("forecasts",JSONArray().put(JSONObject().put("precipProbability",200)))
        BreezyData.parse(f.toString()).single().days.last().rain shouldBe null
    }
    "compressed bombs are bounded before JSON parsing" {
        shouldThrow<IllegalArgumentException> { BreezyData.decompress(gzip("x".repeat(BreezyData.MAX_JSON_BYTES+1))) }
    }
    "malformed weather cannot become a successful snapshot" { shouldThrow<Exception> { BreezyData.parse("not json") } }
    "unknown condition code does not claim clear skies" { BreezyData.condition(3200,true) shouldBe "No weather condition provided." }
})
