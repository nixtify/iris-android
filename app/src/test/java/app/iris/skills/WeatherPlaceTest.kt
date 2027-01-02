package app.iris.skills

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.weather.BreezyData
import org.stypox.dicio.iris.weather.BreezyPlace

/** Which of the places Breezy Weather shared is meant. */
class WeatherPlaceTest : StringSpec({
    fun place(name: String) = BreezyPlace(name, 0, null, null, null, emptyList(), emptyList())
    val places = listOf("Linz, Österreich", "St. Pölten", "Musterstadt a. M.", "Musterstadt").map(::place)
    fun match(city: String) = BreezyData.match(places, city)?.name

    "the end of the sentence is no part of the name" {
        for (city in listOf("Linz", "Linz.", "linz?", " Linz! ", "Linz. ")) match(city) shouldBe "Linz, Österreich"
        match("St. Pölten.") shouldBe "St. Pölten"
    }

    "a name that ends with a full stop keeps it" {
        match("Musterstadt a. M.") shouldBe "Musterstadt a. M."
        match("Musterstadt.") shouldBe "Musterstadt"
    }

    "a mark alone names nothing" {
        for (city in listOf("", ".", "?")) match(city) shouldBe null
    }
})
