package org.stypox.dicio.iris.dialog

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import java.io.File

class FeatureSpecTest : StringSpec({
    val labels = File("src/main/assets/nlu/intent-model.txt").bufferedReader().use { it.readLine(); it.readLine() }.split(',')

    "every label of the network has a dialogue spec (a new function cannot ship without context behaviour)" {
        val missing = labels.filter { FeatureSpecs.of(it) == null }
        missing shouldBe emptyList()
    }
    "every function can be repeated" {
        labels.filter { it != "none" }.forEach { FeatureSpecs.of(it)!!.follows shouldContain Follow.AGAIN }
    }
    "switches know their opposite, and it knows them back" {
        FeatureSpecs.all.values.filter { Follow.INVERSE in it.follows }.forEach { spec ->
            val other = FeatureSpecs.of(spec.inverse!!)!!
            other.inverse shouldBe spec.label
        }
    }
    "functions that list things declare how the list is navigated" {
        FeatureSpecs.all.values.filter { it.lists != null && it.lists != "weather" && it.lists != "contact" }.forEach { it.follows shouldContain Follow.NAVIGATE }
    }
})
