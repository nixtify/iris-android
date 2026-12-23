package app.iris.agent.host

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
        for (said in listOf("Müllers Tür Code 4711", "Mullers Tür: Code 4711", "Müllers Tür: Code 4711.", "Müllers Tür: Code ４７１１", "")) {
            targets.aim(said, ::none) shouldBe Aim.Unknown
        }
    }
    "an entry of the memory goes by its value, or by its whole line when the value is there twice" {
        val lines = listOf("name: Ada", "dog: Ada", "city: Musterstadt")
        memoryTargets(lines).aim("Musterstadt", ::none) shouldBe Aim.Hit("city: Musterstadt", "Musterstadt")
        memoryTargets(lines).aim("name: Ada", ::none) shouldBe Aim.Hit("name: Ada", "name: Ada")
        memoryTargets(lines).everyChoiceLeadsToItsOwn("Ada") shouldContainExactly listOf("name: Ada", "dog: Ada")
    }
    "a contact with one number needs no label" {
        val targets = contactTargets(listOf(contact("Oma Erika", "0151 1111111"), contact("Oma Else", "0151 2222222", null)))
        targets.aim("oma erika", ::none).shouldBeInstanceOf<Aim.Hit<Entry>>().name shouldBe "Oma Erika (Mobil)"
        targets.aim("Oma Else", ::none).shouldBeInstanceOf<Aim.Hit<Entry>>().value.number shouldBe "0151 2222222"
        targets.everyChoiceLeadsToItsOwn("Oma") shouldContainExactly listOf("Oma Erika (Mobil)", "Oma Else")
    }
    "several numbers of one name are told apart by the label, then by their last digits" {
        val home = contact("Dr. Beispiel", "030 5550001", "Privat")
        val one = contact("Dr. Beispiel", "0151 5551234"); val two = contact("Dr. Beispiel", "0151 5555678")
        contactTargets(listOf(home, one)).everyChoiceLeadsToItsOwn("Dr. Beispiel") shouldContainExactly listOf("Dr. Beispiel (Privat)", "Dr. Beispiel (Mobil)")
        contactTargets(listOf(home, one, two)).everyChoiceLeadsToItsOwn("Dr. Beispiel") shouldContainExactly
            listOf("Dr. Beispiel (Privat)", "Dr. Beispiel (Mobil, ...1234)", "Dr. Beispiel (Mobil, ...5678)")
        contactTargets(listOf(contact("Sam", "030 5550001", null), contact("Sam", "040 5550001", null))).everyChoiceLeadsToItsOwn("Sam") shouldContainExactly
            listOf("Sam (...305550001)", "Sam (...405550001)")
    }
    "a number that two address books hold is one target" {
        val twice = listOf(contact("Oma Erika", "0151 1111111"), contact("Oma Erika", "+49 151 1111111", "Privat"))
        contactTargets(twice).aim("Oma Erika", ::none).shouldBeInstanceOf<Aim.Hit<Entry>>().value shouldBe twice[0]
        contactTargets(listOf(contact("Oma", "0151 1111111"), contact("Opa", "0151 1111111"))).offered("O") shouldContainExactly listOf("Oma (Mobil)", "Opa (Mobil)")
    }
    "a contact who is called like another one with a label is not mixed up with it" {
        val targets = contactTargets(listOf(contact("Oma", "0151 1111111"), contact("Oma (Mobil)", "0151 2222222", null)))
        targets.everyChoiceLeadsToItsOwn("Oma (Mobil)") shouldContainExactly listOf("Oma", "Oma (Mobil) (...2222)")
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
