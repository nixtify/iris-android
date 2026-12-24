package app.iris.capabilities

import app.iris.assistant.ChatCard.Contacts.Entry
import app.iris.skills.WatchingItem
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.stypox.dicio.iris.shortcuts.UserAction
import org.stypox.dicio.iris.shortcuts.UserActionType

/** The yes was to a name: only the one thing with exactly that name is touched. All names and numbers are invented. */
class ConfirmedTargetTest : StringSpec({
    fun <T> all(targets: List<Target<T>>) = targets
    fun <T> none(@Suppress("UNUSED_PARAMETER") targets: List<Target<T>>) = emptyList<Target<T>>()
    fun <T> Targets<T>.offered(said: String): List<String> = aim(said, ::all).shouldBeInstanceOf<Aim.Offer<T>>().choices
    /** Every choice must lead to one thing when it comes back, and each to another one. */
    fun <T> Targets<T>.everyChoiceLeadsToItsOwn(said: String): List<String> {
        val offer = aim(said, ::all).shouldBeInstanceOf<Aim.Offer<T>>()
        offer.choices.map { aim(it, ::none) } shouldBe offer.found.zip(offer.choices).map { (value, name) -> Aim.Hit(value, name) }
        return offer.choices
    }
    fun contact(name: String, number: String, label: String? = "Mobil") = Entry(name, number, label, null)
    fun contacts(vararg entries: Entry) = contactTargets(entries.toList(), "ohne Bezeichnung")
    fun show(id: Long, romaji: String, english: String? = null) = WatchingItem(id, romaji, english, null, 1, 3, 4, null, null)
    fun favorite(id: String, name: String, vararg aliases: String) = UserAction(id, name, aliases.toList(), UserActionType.OPEN_URL, "https://example.org/$id")

    "what is only similar is offered, also when it is a single one" {
        for ((kept, asked) in listOf(
            "Lieblingsfarbe ist Grün" to "Lieblingsfarbe ist Blau", "Schwester heißt Mia Muster" to "Schwester heißt Pia Muster",
            "Arzttermin am 3. Mai" to "Arzttermin am 8. Mai", "Mag keine Pilze" to "Pilze", "Türcode 4711" to "Türcode 4712",
        )) {
            memoryTargets(listOf("fact_1: $kept")).everyChoiceLeadsToItsOwn(asked) shouldContainExactly listOf(kept)
        }
    }
    "nothing that resembles the name is not found" {
        memoryTargets(listOf("fact_1: Türcode 4711")).aim("Geige", ::none) shouldBe Aim.Unknown
        memoryTargets(emptyList()).aim("Geige", ::all) shouldBe Aim.Unknown
    }
    "case, white space and Unicode form do not matter, anything else does" {
        val targets = memoryTargets(listOf("fact_1: Müllers Tür: Code  4711"))
        for (said in listOf("müllers tür: code 4711", "Mu\u0308llers Tu\u0308r: Code 4711", " Müllers\u00a0Tür:\tCode 4711 ", "FACT_1: MÜLLERS TÜR: CODE 4711")) {
            targets.aim(said, ::none) shouldBe Aim.Hit("fact_1: Müllers Tür: Code  4711", "Müllers Tür: Code 4711")
        }
        for (said in listOf("Müllers Tür Code 4711", "Mullers Tür: Code 4711", "Müllers Tür: Code ４７１１", "")) {
            targets.aim(said, ::none) shouldBe Aim.Unknown
        }
    }
    "quotes around a name and the sign behind it do not matter, unless they tell two things apart" {
        val erika = contacts(contact("Oma Erika", "0151 1111111"), contact("Sam Jr.", "0151 2222222"))
        for (said in listOf("Oma Erika.", "„Oma Erika“", "\"Oma Erika.\"", "‚Oma Erika‘!", "»Oma Erika (Mobil)«")) {
            erika.aim(said, ::none).shouldBeInstanceOf<Aim.Hit<Entry>>().name shouldBe "Oma Erika (Mobil)"
        }
        erika.aim("sam jr", ::none).shouldBeInstanceOf<Aim.Hit<Entry>>().name shouldBe "Sam Jr. (Mobil)"
        val doors = memoryTargets(listOf("a: Tür zu", "b: Tür zu!"))
        doors.aim("Tür zu!", ::none) shouldBe Aim.Hit("b: Tür zu!", "Tür zu!")
        doors.everyChoiceLeadsToItsOwn("„Tür zu?“") shouldContainExactly listOf("Tür zu", "Tür zu!")
        // nothing is left of the name, so it fits nothing
        contacts(contact("???", "0151 1111111")).aim("...", ::none) shouldBe Aim.Unknown
    }
    "a show whose title differs in the last sign only is another show" {
        val shows = showTargets(listOf(show(5, "Rei!!")))
        for (said in listOf("Rei!", "Rei", "Rei!!.")) shows.aim(said, ::none) shouldBe Aim.Unknown
        shows.everyChoiceLeadsToItsOwn("Rei!") shouldContainExactly listOf("Rei!!")
    }
    "an entry of the memory goes by its value, or by its whole line when the value is there twice" {
        val lines = listOf("name: Ada", "dog: Ada", "city: Musterstadt")
        memoryTargets(lines).aim("Musterstadt", ::none) shouldBe Aim.Hit("city: Musterstadt", "Musterstadt")
        memoryTargets(lines).aim("name: Ada", ::none) shouldBe Aim.Hit("name: Ada", "name: Ada")
        memoryTargets(lines).everyChoiceLeadsToItsOwn("Ada") shouldContainExactly listOf("name: Ada", "dog: Ada")
    }
    "a contact with one number needs no label" {
        val targets = contacts(contact("Oma Erika", "0151 1111111"), contact("Oma Else", "0151 2222222", null))
        targets.aim("oma erika", ::none).shouldBeInstanceOf<Aim.Hit<Entry>>().name shouldBe "Oma Erika (Mobil)"
        targets.aim("Oma Else", ::none).shouldBeInstanceOf<Aim.Hit<Entry>>().value.number shouldBe "0151 2222222"
        targets.everyChoiceLeadsToItsOwn("Oma") shouldContainExactly listOf("Oma Erika (Mobil)", "Oma Else")
    }
    "numbers of one name are told apart by the label, and no digit is shown" {
        val home = contact("Dr. Beispiel", "030 5550001", "Privat"); val mobile = contact("Dr. Beispiel", "0151 5551234"); val bare = contact("dr. beispiel", "040 5559876", null)
        contacts(home, mobile, bare).everyChoiceLeadsToItsOwn("Dr. Beispiel") shouldContainExactly
            listOf("Dr. Beispiel (Privat)", "Dr. Beispiel (Mobil)", "dr. beispiel (ohne Bezeichnung)")
        contacts(contact("Oma", "0151 1111111"), contact("Oma (Mobil)", "0151 2222222", null)).everyChoiceLeadsToItsOwn("Oma (Mobil)") shouldContainExactly
            listOf("Oma", "Oma (Mobil) (ohne Bezeichnung)")
    }
    "same name and same label: the last four digits, or nine when four are the same too" {
        fun choices(first: String, second: String, label: String? = "Mobil") = contacts(contact("Sam", first, label), contact("Sam", second, label)).everyChoiceLeadsToItsOwn("Sam")
        choices("0151 5551234", "0151 5555678") shouldContainExactly listOf("Sam (Mobil, ...1234)", "Sam (Mobil, ...5678)")
        choices("0151 5551234", "0151 5561234") shouldContainExactly listOf("Sam (Mobil, ...515551234)", "Sam (Mobil, ...515561234)")
        choices("030 5550001", "040 5550001", null) shouldContainExactly listOf("Sam (...305550001)", "Sam (...405550001)")
        // the label of a third number is not touched
        contacts(contact("Sam", "0151 5551234"), contact("Sam", "0151 5555678"), contact("Sam", "030 5559999", "Privat")).everyChoiceLeadsToItsOwn("Sam") shouldContainExactly
            listOf("Sam (Mobil, ...1234)", "Sam (Mobil, ...5678)", "Sam (Privat)")
    }
    "when nine digits do not do, no name leads to a number" {
        val targets = contacts(contact("Sam", "0151 23456789"), contact("Sam", "0171 23456789"))
        for (said in listOf("Sam", "Sam (Mobil)", "Sam (Mobil, ...6789)", "Sam (Mobil, ...123456789)") + targets.offered("Sam")) targets.aim(said, ::none).shouldBeInstanceOf<Aim.Offer<Entry>>()
        targets.offered("Sam") shouldContainExactly listOf("Sam (Mobil)", "Sam (Mobil)")
    }
    "a number that is saved twice for one name is one target" {
        for (other in listOf("0151/111 11 11", "+49 151 1111111", "0049 (0)151 1111111")) {
            contacts(contact("Oma Erika", "0151 1111111"), contact("Oma Erika", other, "Privat")).aim("Oma Erika", ::none).shouldBeInstanceOf<Aim.Hit<Entry>>()
        }
        contacts(contact("Oma", "0151 1111111"), contact("Opa", "0151 1111111")).offered("O") shouldContainExactly listOf("Oma (Mobil)", "Opa (Mobil)")
        // the short form could be either of them
        contacts(contact("Oma", "0151 1111111"), contact("Oma", "+49 151 1111111"), contact("Oma", "+43 151 1111111")).aim("Oma", ::none).shouldBeInstanceOf<Aim.Offer<Entry>>()
        contacts(contact("Blumen", "0800 BLUMEN"), contact("Blumen", "0800 GARTEN")).aim("Blumen", ::none).shouldBeInstanceOf<Aim.Offer<Entry>>()
    }
    "a number saved with its country code and without it is one target in every country" {
        fun one(short: String, full: String) = contacts(contact("Sam", short), contact("Sam", full)).aim("Sam", ::none)
        for ((short, full) in listOf(
            "555 123 4567" to "+1 555 123 4567", "1 555 123 4567" to "+1 555 123 4567", "612 345 678" to "+34 612 345 678", "12 34 56 78" to "+45 12 34 56 78",
            "555 1234" to "+354 555 1234", "06 1234567" to "+39 06 1234567", "0151 5551234" to "0049 151 5551234",
        )) one(short, full).shouldBeInstanceOf<Aim.Hit<Entry>>().value.number shouldBe full
        // an emergency number, a piece of an area code, another country's number
        for ((short, full) in listOf("112" to "+49 112", "9 1234567" to "+49 89 1234567", "0234567" to "+43 1 234567", "555 123 4567" to "+1 555 123 4568")) {
            one(short, full).shouldBeInstanceOf<Aim.Offer<Entry>>()
        }
    }
    "a contact without a name is not offered under any of its numbers, because its name is a number" {
        val nameless = "+49 151 5551234"
        contacts(contact(nameless, nameless), contact(nameless, "030 5559876", "Privat"), contact("Sam", "0151 5555678")).offered("0151") shouldContainExactly listOf("Sam (Mobil)")
    }
    "a name with a number in it is a name" {
        for ((name, number) in listOf("Taxi 22456" to "22456", "Notruf 112" to "112")) {
            contacts(contact(name, number)).aim(name, ::none).shouldBeInstanceOf<Aim.Hit<Entry>>().value.number shouldBe number
        }
    }
    "a show goes by both titles, and two shows of one title by their number" {
        val shows = listOf(show(5, "Rei Zokuhen", "Beispielserie"), show(6, "Rei", "Beispielserie"), show(7, "Doppelt"), show(8, "Doppelt"))
        showTargets(shows).aim("rei zokuhen", ::none) shouldBe Aim.Hit(shows[0], "Rei Zokuhen")
        showTargets(shows).everyChoiceLeadsToItsOwn("Beispielserie") shouldContainExactly listOf("Rei Zokuhen", "Rei")
        showTargets(shows).everyChoiceLeadsToItsOwn("Doppelt") shouldContainExactly listOf("Doppelt (#7)", "Doppelt (#8)")
    }
    "a favorite goes by its name and its aliases" {
        val site = favorite("a", "Kantine", "essen"); val plan = favorite("b", "Kantine", "speiseplan")
        favoriteTargets(listOf(site)).aim("Essen", ::none) shouldBe Aim.Hit(site, "Kantine")
        favoriteTargets(listOf(site, plan)).everyChoiceLeadsToItsOwn("Kantine") shouldContainExactly listOf("essen", "speiseplan")
    }
})
