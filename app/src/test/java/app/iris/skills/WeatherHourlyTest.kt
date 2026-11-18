package app.iris.skills

import app.iris.assistant.WeatherKind
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class WeatherHourlyTest : StringSpec({
    "the backdrop is the weather that holds on most days" {
        WeatherKind.dominant(listOf(WeatherKind.RAIN, WeatherKind.RAIN, WeatherKind.SUN, WeatherKind.RAIN, WeatherKind.RAIN, WeatherKind.CLOUD, WeatherKind.RAIN)) shouldBe WeatherKind.RAIN
        WeatherKind.dominant(emptyList()) shouldBe null
    }
    "a tie goes to the more eventful weather" {
        WeatherKind.dominant(listOf(WeatherKind.SUN, WeatherKind.RAIN)) shouldBe WeatherKind.RAIN
        WeatherKind.dominant(listOf(WeatherKind.CLOUD, WeatherKind.SUN, WeatherKind.STORM, WeatherKind.CLOUD, WeatherKind.STORM)) shouldBe WeatherKind.STORM
    }
})
