package org.stypox.dicio.iris.alarm

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.*

class AlarmPlanTest : StringSpec({
    val berlin = ZoneId.of("Europe/Berlin")
    val now = ZonedDateTime.of(2026,11,2,9,0,0,0,berlin)
    "tomorrow at thirteen is not silently set for today before thirteen" {
        AlarmPlan.resolve(LocalDate.of(2026,11,3), LocalTime.of(13,0), now) shouldBe Instant.parse("2026-11-03T12:00:00Z")
    }
    "today at thirteen remains today when it is future" {
        AlarmPlan.resolve(LocalDate.of(2026,11,2), LocalTime.of(13,0), now) shouldBe Instant.parse("2026-11-02T12:00:00Z")
    }
    "past dates cannot roll forward to another day" {
        AlarmPlan.resolve(LocalDate.of(2026,11,1), LocalTime.of(13,0), now) shouldBe null
    }
    "nonexistent spring clock hour is refused" {
        AlarmPlan.resolve(LocalDate.of(2027,3,28), LocalTime.of(2,30), now) shouldBe null
    }
    "ambiguous autumn clock hour is refused rather than choosing an offset" {
        AlarmPlan.resolve(LocalDate.of(2027,10,31), LocalTime.of(2,30), now) shouldBe null
    }
    "midnight uses the explicitly requested calendar date" {
        AlarmPlan.resolve(LocalDate.of(2026,11,3), LocalTime.MIDNIGHT, now) shouldBe Instant.parse("2026-11-02T23:00:00Z")
    }
})
