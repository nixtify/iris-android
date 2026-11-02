package org.stypox.dicio.iris.weather

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.nlu.*
import org.stypox.dicio.iris.nlu.Period
import java.time.*
import java.util.Locale

private val ZONE = ZoneId.of("Europe/Paris")
private val CLOCK = ZonedDateTime.of(2026,11,2,13,20,0,0,ZONE)
private val TOMORROW = LocalDate.of(2026,11,3)
private fun hour(date: LocalDate, h: Int, temp: Double? = 285.0, rain: Int? = 20) =
    BreezyHour(date.atTime(h,0).atZone(ZONE).toEpochSecond(),temp,if (rain != null && rain >= 40) 500 else 800,rain)
private fun place(hours: List<BreezyHour>) = BreezyPlace("Paris",CLOCK.toEpochSecond(),287.0,800,null,emptyList(),hours)
private fun request(period: Period, date: LocalDate = TOMORROW, n: Int? = null, time: LocalTime? = null,
                    advice: Set<WeatherAdvice> = emptySet()) = RoutedIntent(IntentKind.WEATHER,DateSlot(date,period,n),"Paris",time,advice=advice)
private fun reply(p: BreezyPlace, r: RoutedIntent, now: ZonedDateTime = CLOCK, language: String = "de",
                  scale: TemperatureScale = TemperatureScale.CELSIUS) = WeatherForecast.answer(p,r,now,ZONE,Locale(language),scale)

class WeatherForecastTest : StringSpec({
    "parses real Gadgetbridge hourly fields in Kelvin and seconds" {
        val raw=JSONObject().put("location","Paris").put("timestamp",CLOCK.toEpochSecond()).put("hourly",JSONArray().put(
            JSONObject().put("timestamp",hour(TOMORROW,17).timestamp).put("temp",285).put("conditionCode",500).put("precipProbability",71)))
        val parsed=BreezyData.parse(raw.toString()).single().hourly.single()
        parsed.kelvin shouldBe 285.0; parsed.rain shouldBe 71; parsed.timestamp shouldBe hour(TOMORROW,17).timestamp
    }
    "hourly timestamps and temperatures are not inferred from row order" {
        val raw=JSONObject().put("location","Paris").put("timestamp",CLOCK.toEpochSecond()).put("hourly",JSONArray().put(
            JSONObject().put("temp",285)).put(JSONObject().put("timestamp",-1).put("temp",285)))
        BreezyData.parse(raw.toString()).single().hourly.isEmpty() shouldBe true
    }
    "tomorrow at seventeen selects exactly that real timestamp" {
        val r=reply(place(listOf(hour(TOMORROW,17,279.0,71),hour(TOMORROW,18,295.0))),request(Period.DAY,time=LocalTime.of(17,0)))
        r.situation shouldBe Situation.WEATHER_IMPORTED
        r.slots.getValue("temperature") shouldBe "6 Grad Celsius"
        r.slots.getValue("period") shouldContain "morgen"
        r.slots.getValue("period") shouldContain "17:00"
        r.slots.getValue("advice") shouldContain "71"
    }
    "an explicit half hour does not silently round to a full hour" {
        reply(place(listOf(hour(TOMORROW,17))),request(Period.DAY,time=LocalTime.of(17,30))).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }
    "morning afternoon and evening use their own complete hourly rows" {
        for ((period, start) in listOf(Period.MORNING to 6,Period.AFTERNOON to 12,Period.EVENING to 18)) {
            val hours=(0..23).map { hour(TOMORROW,it,if (it in start..start+5) 279.0+it-start else 310.0) }
            val r=reply(place(hours),request(period))
            r.situation shouldBe Situation.WEATHER_IMPORTED
            r.slots.getValue("temperature") shouldBe "6 bis 11 Grad Celsius"
            r.slots.getValue("period") shouldContain "${start.toString().padStart(2,'0')}:00"
        }
    }
    "a hole in a requested interval is missing data rather than a mild forecast" {
        val hours=(6..11).filter { it != 8 }.map { hour(TOMORROW,it) }
        reply(place(hours),request(Period.MORNING)).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }
    "invalid temperatures cannot be skipped to make the interval look complete" {
        val hours=(6..11).map { hour(TOMORROW,it,if (it == 8) null else 285.0) }
        reply(place(hours),request(Period.MORNING)).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }
    "next hours select upcoming timestamps in order even from an unsorted payload" {
        val hours=(12..18).map { hour(CLOCK.toLocalDate(),it,273.15+it.toDouble(),it*4) }.reversed()
        val r=reply(place(hours),request(Period.NEXT_HOURS,CLOCK.toLocalDate(),3))
        r.situation shouldBe Situation.WEATHER_IMPORTED
        r.slots.getValue("temperature") shouldBe "14 bis 16 Grad Celsius"
        r.slots.getValue("period") shouldContain "14:00"
        r.slots.getValue("period") shouldContain "16:00"
        r.slots.getValue("advice") shouldContain "64"
    }
    "today's partly elapsed afternoon explicitly reports only remaining forecast hours" {
        val r=reply(place((14..17).map { hour(CLOCK.toLocalDate(),it) }),request(Period.AFTERNOON,CLOCK.toLocalDate()))
        r.situation shouldBe Situation.WEATHER_IMPORTED
        r.slots.getValue("period") shouldContain "14:00"
        r.slots.getValue("period") shouldContain "17:00"
    }
    "an elapsed period never advances to the next day" {
        reply(place((6..11).map { hour(TOMORROW,it) }),request(Period.MORNING,CLOCK.toLocalDate())).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }
    "duplicate hourly timestamps do not choose an arbitrary temperature" {
        val point=hour(TOMORROW,17)
        reply(place(listOf(point,point.copy(kelvin=300.0))),request(Period.DAY,time=LocalTime.of(17,0))).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }
    "an ambiguous daylight saving clock time is not silently disambiguated" {
        val date=LocalDate.of(2026,10,25)
        val time=date.atTime(2,0)
        val both=ZONE.rules.getValidOffsets(time).map { BreezyHour(time.toEpochSecond(it),285.0,800,20) }
        val now=date.minusDays(1).atTime(12,0).atZone(ZONE)
        reply(place(both).copy(timestamp=now.toEpochSecond()),request(Period.DAY,date,time=LocalTime.of(2,0)),now).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }
    "missing hourly rain values cannot turn into a low rain probability claim" {
        val hours=(6..11).map { hour(TOMORROW,it,rain=if(it==8) null else 5) }
        val r=reply(place(hours),request(Period.MORNING,advice=setOf(WeatherAdvice.UMBRELLA)))
        r.situation shouldBe Situation.WEATHER_IMPORTED
        r.slots.getValue("advice") shouldContain "unvollständig"
        r.slots.getValue("advice").contains("niedrig") shouldBe false
    }
    "jacket umbrella and temperature advice derive only from the selected interval" {
        val hours=(6..11).map { hour(TOMORROW,it,279.0,if(it==9) 70 else 5) }
        val r=reply(place(hours),request(Period.MORNING,advice=setOf(WeatherAdvice.UMBRELLA,WeatherAdvice.JACKET)))
        r.slots.getValue("advice") shouldContain "Jacke"
        r.slots.getValue("advice") shouldContain "Schirm"
        r.slots.getValue("advice") shouldContain "70"
    }
    "English answers name the actual requested period" {
        val r=reply(place((18..23).map { hour(TOMORROW,it) }),request(Period.EVENING),language="en")
        r.slots.getValue("period") shouldContain "tomorrow"
        r.slots.getValue("period") shouldContain "evening"
    }
    "configured temperature scales apply to hourly readings too" {
        val p=place(listOf(hour(TOMORROW,17,273.15)))
        val q=request(Period.DAY,time=LocalTime.of(17,0))
        reply(p,q,scale=TemperatureScale.FAHRENHEIT).slots.getValue("temperature") shouldBe "32 Grad Fahrenheit"
        reply(p,q,scale=TemperatureScale.KELVIN).slots.getValue("temperature") shouldBe "273 Kelvin"
    }
    "a stale snapshot refuses even a valid-looking future hourly point" {
        reply(place(listOf(hour(TOMORROW,17))).copy(timestamp=CLOCK.minusHours(7).toEpochSecond()),request(Period.DAY,time=LocalTime.of(17,0))).situation shouldBe Situation.WEATHER_STALE
    }
    "daily data cannot stand in for a requested hour" {
        val day=BreezyDay(TOMORROW.atTime(7,0).atZone(ZONE).toEpochSecond(),279.0,290.0,800,0)
        reply(place(emptyList()).copy(days=listOf(day)),request(Period.DAY,time=LocalTime.of(17,0))).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }
    "fractional hourly timestamps and probability values are not rounded into facts" {
        val raw=JSONObject().put("location","Paris").put("timestamp",CLOCK.toEpochSecond()).put("hourly",JSONArray()
            .put(JSONObject().put("timestamp",hour(TOMORROW,17).timestamp+0.5).put("temp",285))
            .put(JSONObject().put("timestamp",hour(TOMORROW,18).timestamp).put("temp",285).put("precipProbability",0.5)))
        val rows=BreezyData.parse(raw.toString()).single().hourly
        rows.size shouldBe 1; rows.single().rain shouldBe null
    }
    "hourly payloads are bounded independently of daily rows" {
        val list=JSONArray()
        repeat(BreezyData.MAX_HOURLY+10) { list.put(JSONObject().put("timestamp",CLOCK.toEpochSecond()+it*3600L).put("temp",285)) }
        val raw=JSONObject().put("location","Paris").put("timestamp",CLOCK.toEpochSecond()).put("hourly",list)
        BreezyData.parse(raw.toString()).single().hourly.size shouldBe BreezyData.MAX_HOURLY
    }
    "current temperature remains usable without hourly rain data" {
        val r=reply(place(emptyList()),request(Period.NOW,CLOCK.toLocalDate()))
        r.situation shouldBe Situation.WEATHER_IMPORTED
        r.slots.getValue("temperature") shouldBe "14 Grad Celsius"
        r.slots.getValue("advice") shouldBe ""
    }
    "daily min and max still come from the real date-bearing daily row" {
        val day=BreezyDay(TOMORROW.atTime(7,0).atZone(ZONE).toEpochSecond(),279.0,290.0,500,70)
        val r=reply(place(emptyList()).copy(days=listOf(day)),request(Period.DAY))
        r.situation shouldBe Situation.WEATHER_IMPORTED
        r.slots.getValue("temperature") shouldBe "6 bis 17 Grad Celsius"
    }
    "cross-midnight next-hour answers name both dates" {
        val now=CLOCK.withHour(22)
        val hours=listOf(hour(CLOCK.toLocalDate(),23),hour(TOMORROW,0),hour(TOMORROW,1))
        val r=reply(place(hours).copy(timestamp=now.toEpochSecond()),request(Period.NEXT_HOURS,CLOCK.toLocalDate(),3),now)
        r.situation shouldBe Situation.WEATHER_IMPORTED
        r.slots.getValue("period") shouldContain "02.11."
        r.slots.getValue("period") shouldContain "03.11."
    }
    "invalid next-hour counts cannot turn into an unbounded window or another period" {
        for (n in listOf(0,169,Int.MAX_VALUE)) reply(place(emptyList()),request(Period.NEXT_HOURS,CLOCK.toLocalDate(),n)).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }
    "missing hourly readings never substitute daily data for current clothing advice" {
        val day=BreezyDay(CLOCK.toLocalDate().atTime(7,0).atZone(ZONE).toEpochSecond(),279.0,290.0,800,0)
        reply(place(emptyList()).copy(days=listOf(day)),request(Period.NOW,CLOCK.toLocalDate(),advice=setOf(WeatherAdvice.JACKET))).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }

    "contradictory periods do not silently become a different hour or current weather" {
        val p=place((0..23).map { hour(TOMORROW,it) })
        for (r in listOf(request(Period.MORNING,time=LocalTime.of(17,0)),request(Period.AFTERNOON,time=LocalTime.of(7,0)),
                         request(Period.NEXT_HOURS,n=3,time=LocalTime.of(17,0)),request(Period.NOW),request(Period.WEEK,time=LocalTime.of(17,0))))
            reply(p,r).situation shouldBe Situation.WEATHER_PERIOD_MISSING
    }

})
