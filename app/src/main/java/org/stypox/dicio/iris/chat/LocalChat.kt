package org.stypox.dicio.iris.chat

import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.nluRegex
import java.time.LocalDate

enum class ChatKind(val situation: Situation) {
    GREETING(Situation.SMALLTALK_GREETING), HOW_ARE_YOU(Situation.SMALLTALK_HOW_ARE_YOU), HOW_WAS_DAY(Situation.SMALLTALK_HOW_WAS_DAY),
    THANKS(Situation.SMALLTALK_THANKS), FAREWELL(Situation.SMALLTALK_FAREWELL), INTRO(Situation.SMALLTALK_INTRO),
    MOOD_GOOD(Situation.SMALLTALK_MOOD_GOOD), MOOD_BAD(Situation.SMALLTALK_MOOD_BAD), MOOD_NEUTRAL(Situation.SMALLTALK_MOOD_NEUTRAL), COMPLIMENT(Situation.SMALLTALK_COMPLIMENT), INSULT(Situation.SMALLTALK_INSULT), LOVE(Situation.SMALLTALK_LOVE), TIRED(Situation.SMALLTALK_TIRED), BORED(Situation.SMALLTALK_BORED), SAD(Situation.SMALLTALK_SAD), RUDE(Situation.SMALLTALK_RUDE), JOKE(Situation.SMALLTALK_JOKE), HAPPY(Situation.SMALLTALK_HAPPY), AGE(Situation.SMALLTALK_AGE), ROBOT(Situation.SMALLTALK_ROBOT), CREATOR(Situation.SMALLTALK_CREATOR), DOING(Situation.SMALLTALK_DOING), SORRY(Situation.SMALLTALK_SORRY), HELP(Situation.SMALLTALK_HELP), ACK(Situation.SMALLTALK_ACK), SUGGEST(Situation.SMALLTALK_SUGGEST);

    /** Iris asked the user a question back, so a short mood answer may follow. */
    val asksBack get() = this == HOW_ARE_YOU || this == HOW_WAS_DAY
}

/** What the user wants from a daily overview: today or tomorrow. */
data class OverviewRequest(val tomorrow: Boolean) { fun day(today: LocalDate): LocalDate = if (tomorrow) today.plusDays(1) else today }

/**
 * Local, bounded small talk and overview requests (DE/EN). Only whole short utterances match, so a command such as
 * "Hallo, stell einen Wecker" or "Danke, und wie wird das Wetter?" is never swallowed here. Pure, no Android.
 */
object LocalChat {
    private val kinds: List<Pair<ChatKind, Regex>> = listOf(
        ChatKind.HOW_WAS_DAY to nluRegex("^(?:wie war (?:dein|der) tag(?: heute)?|wie lief (?:dein|der) tag(?: heute)?|how was your day(?: today)?|how did your day go)$"),
        ChatKind.HOW_ARE_YOU to nluRegex("^(?:wie geht'?s(?: dir)?|wie geht es dir|wie gehts|alles gut bei dir|wie fühlst du dich|how are you(?: doing)?|how'?s it going|how are things|how do you feel)$"),
        ChatKind.THANKS to nluRegex("^(?:(?:super |okay |ok )?(?:danke|dankeschön|danke schön|vielen dank|besten dank|dank dir|danke dir)(?: sehr| schön| dir| vielmals)?|(?:ok |okay |great )?(?:thanks|thank you|thanks a lot|thank you very much|many thanks|cheers|thx))$"),
        ChatKind.FAREWELL to nluRegex("^(?:tschüss|tschüs|ciao|bis später|bis bald|bis gleich|auf wiedersehen|gute nacht|bis morgen|mach'?s gut|bye|goodbye|see you(?: later| soon| tomorrow)?|good night|take care)$"),
        ChatKind.INTRO to nluRegex("^(?:wer bist du|wie heißt du|was bist du|was kannst du|who are you|what'?s your name|what is your name|what are you|what can you do)$"),
        ChatKind.COMPLIMENT to nluRegex("^(?:du bist (?:echt |wirklich |richtig |so )?(?:toll|super|klasse|großartig|genial|schlau|cool|hilfreich|gut|die beste|der beste|prima|nett|lieb)|das war (?:echt |wirklich )?(?:super|toll|klasse|gut|perfekt|prima|hilfreich|genau richtig)|gut gemacht|bravo|sehr gut gemacht|stark gemacht|das hast du gut gemacht|you are (?:really |so )?(?:great|awesome|amazing|the best|smart|cool|helpful|nice|good|brilliant)|good job|well done|nice one|great job|that was (?:really )?(?:great|perfect|awesome|helpful|good)|nicely done)$"),
        ChatKind.JOKE to nluRegex("^(?:erzähl(?:e)? (?:mir )?(?:einen|nen|noch einen|nochmal einen|einen anderen) witz|sag (?:mir )?(?:einen|nen|noch einen) witz|kennst du (?:einen|nen) witz|witz|noch ein witz|mach (?:mal )?(?:einen|nen) witz|bring mich zum lachen|tell me (?:a|another|one more) joke|tell a joke|say a joke|joke|another joke|make me laugh|do you know a joke)$"),
        ChatKind.RUDE to nluRegex("^(?:(?:fuck|fak|fack|fuk|screw) (?:you|off)|f you|fick dich|arschloch|du arschloch|scheiß assistent|scheiss assistent|halt's maul|halts maul|du stinkst|du bist (?:echt |wirklich |so )?(?:hässlich|haesslich|eklig|peinlich|langweilig|lahm|ein idiot|ein trottel|ein depp)|halt (?:die klappe|den mund|die fresse)|sei still|leck mich|verpiss dich|geh weg|fresse|idiot|you stink|you are (?:really |so )?(?:ugly|boring|lame|an idiot|a loser)|shut up|shut your mouth|go away|get lost|idiot|loser)(?:,? \\p{L}+)?$"),
        ChatKind.INSULT to nluRegex("^(?:du bist (?:echt |wirklich |so )?(?:dumm|doof|schlecht|nutzlos|blöd|schrecklich|unbrauchbar|nervig)|du nervst|das war (?:falsch|nichts|schlecht|quatsch)|so ein mist|das ist falsch|du verstehst (?:mich )?nicht|du verstehst nichts|you are (?:really |so )?(?:stupid|dumb|useless|bad|terrible|annoying)|you suck|that was (?:wrong|bad|useless)|you don't understand|you do not understand|that's wrong)$"),
        ChatKind.LOVE to nluRegex("^(?:ich liebe dich|ich mag dich|ich hab dich lieb|ich habe dich lieb|ich find dich toll|ich finde dich toll|i love you|i like you|i really like you|love you)$"),
        ChatKind.TIRED to nluRegex("^(?:ich bin (?:total |ziemlich |sehr |so )?(?:müde|erschöpft|kaputt|fertig)|ich bin so müde|ich kann nicht mehr|i am (?:so |very |really )?(?:tired|exhausted|sleepy|worn out)|i'?m (?:so |very |really )?(?:tired|exhausted|sleepy))$"),
        ChatKind.BORED to nluRegex("^(?:mir ist (?:so |echt |total )?langweilig|ich langweile mich|ich bin gelangweilt|i am bored|i'?m bored|i am so bored|i'?m so bored)$"),
        ChatKind.SAD to nluRegex("^(?:ich bin (?:ein bisschen |etwas |sehr |echt )?(?:traurig|down|niedergeschlagen|deprimiert)|mir geht es (?:nicht gut|schlecht|nicht so gut)|ich fühle mich (?:schlecht|nicht gut|einsam)|ich hatte einen schlechten tag|i am (?:a bit |very |really )?(?:sad|down|depressed|lonely)|i'?m (?:a bit |very |really )?(?:sad|down|lonely)|i feel (?:bad|down|lonely)|i had a bad day)$"),
        ChatKind.HAPPY to nluRegex("^(?:ich bin (?:sehr |echt |richtig |total )?(?:glücklich|froh|happy|gut drauf|gut gelaunt)|ich freue mich|mir geht es (?:super|prima|toll|großartig)|i am (?:very |really |so )?(?:happy|glad|excited)|i'?m (?:very |really |so )?(?:happy|glad|excited)|i feel (?:great|good|amazing))$"),
        ChatKind.AGE to nluRegex("^(?:wie alt bist du|wann wurdest du (?:geboren|gebaut|gemacht)|hast du geburtstag|how old are you|when were you (?:born|made|built)|do you have a birthday)$"),
        ChatKind.ROBOT to nluRegex("^(?:bist du (?:ein |eine |1 )?(?:roboter|mensch|echt|real|ki|eine ki|1 ki|ein bot|1 bot|lebendig|ein computer|1 computer)|bist du menschlich|lebst du|are you (?:a |an )?(?:robot|human|real|an ai|a bot|alive|a computer|a person))$"),
        ChatKind.CREATOR to nluRegex("^(?:wer hat dich (?:gebaut|gemacht|erschaffen|programmiert|entwickelt|erfunden)|von wem bist du|wer ist dein (?:entwickler|schöpfer|erfinder)|who (?:made|built|created|programmed|developed) you|who is your (?:developer|creator|maker))$"),
        ChatKind.DOING to nluRegex("^(?:was machst du (?:gerade|so|denn)?|was treibst du|was gibt es neues|was gibt's neues|was geht|what are you doing|what'?s up|what is up|whats up|what'?s new|what is new)$"),
        ChatKind.SORRY to nluRegex("^(?:entschuldigung|entschuldige|tut mir leid|verzeihung|sorry|mein fehler|ups|sorry|i am sorry|i'?m sorry|my bad|excuse me|oops|apologies)$"),
        ChatKind.HELP to nluRegex("^(?:(?:was|welche) (?:kannst|kann) du(?: alles| so)?|was kannst du (?:alles|so)|welche (?:funktionen|dienste|fähigkeiten|features|skills) (?:hast|gibt es|kannst) (?:du)?|zeig mir (?:alle )?(?:deine )?(?:funktionen|fähigkeiten|skills|features)|(?:can you (?:anything|do anything|do something)|what (?:all )?can you do|what do you do|which (?:services|features|functions|skills) (?:or (?:services|features|functions|skills) )?(?:do you have|are there|can you do)|show me (?:all )?(?:of )?your (?:skills|features|functions|abilities)|what are your (?:skills|features|functions|abilities))|hilfe|hilf mir|ich brauche hilfe|kannst du mir helfen|was kann ich sagen|was kann ich dich fragen|was kann ich dir sagen|help|help me|i need help|can you help me|what can i say|what can i ask you)$"),
        ChatKind.SUGGEST to nluRegex("^(?:erzähl mir was|sag was|sag irgendwas|überrasch mich|unterhalte mich|unterhalt mich|tell me something|say something|surprise me|entertain me)$"),
        ChatKind.ACK to nluRegex("^(?:(?:okay|ok|alright|alles klar|na gut|gut|super|prima|nice|great) (?:cool|great|nice|super|gut|danke|thanks|perfect|prima|alles klar)|okay|ok|alles klar|verstanden|gut|na gut|in ordnung|passt|alles gut|schon gut|jo|jup|okay|ok|alright|all right|got it|understood|fine|cool|sounds good)$"),
        ChatKind.GREETING to nluRegex("^(?:hallo|hi|hey|moin|servus|huhu|guten (?:morgen|tag|abend)|grüß dich|hello|good (?:morning|afternoon|evening))$"),
    )
    private val moods: List<Pair<ChatKind, Regex>> = listOf(
        ChatKind.MOOD_BAD to nluRegex("^(?:(?:eher |ziemlich |ein bisschen |bisschen )?(?:schlecht|müde|stressig|anstrengend|mies|traurig)|nicht (?:so )?gut|nicht besonders|not (?:so )?good|not great|(?:a bit |pretty |very )?(?:bad|tired|stressful|exhausting|rough)|could be better)$"),
        ChatKind.MOOD_NEUTRAL to nluRegex("^(?:es geht|so lala|na ja|geht so|ganz okay|okay|ok|so so|it'?s okay|not bad|alright|fine|meh)$"),
        ChatKind.MOOD_GOOD to nluRegex("^(?:(?:sehr |ganz |echt |wirklich |richtig )?(?:gut|prima|super|toll|großartig|klasse|bestens)(?: danke)?|(?:very |really |pretty )?(?:good|great|wonderful|fantastic|excellent)(?: thanks| thank you)?)$"),
    )
    private val overview = nluRegex("^(?:(?:gib mir |gibst du mir |kannst du mir |erzähl mir |zeig mir )?(?:(?:meinen|den|einen|die|mein|meine) )?(?:morgenbericht|tagesbericht|tagesübersicht|tagesüberblick|morgenübersicht|überblick(?: für| über)?(?: (?:heute|morgen|den tag))?|übersicht)(?: geben| bitte)?|was steht (?:heute|morgen) (?:alles )?an|was steht (?:heute|morgen) auf dem plan|was habe ich (?:heute|morgen) (?:alles )?vor|was ist (?:heute|morgen) (?:alles )?los|wie sieht (?:mein|der) tag (?:heute |morgen )?aus|wie sieht (?:mein|der) (?:heutige |morgige )?tag (?:heute |morgen )?aus|wie sieht (?:mein )?(?:heute|morgen) aus|(?:give me |tell me |show me )?(?:my |the )?(?:daily|morning|day) (?:briefing|report|overview|summary)|what'?s (?:on|up) (?:for )?(?:today|tomorrow)|what is (?:on|up) (?:for )?(?:today|tomorrow)|what'?s on my (?:agenda|schedule|plan)(?: (?:today|tomorrow))?|what does my (?:day|tomorrow) look like(?: (?:today|tomorrow))?|how does my (?:day|tomorrow) look(?: (?:today|tomorrow))?|how is my (?:day|tomorrow) looking(?: (?:today|tomorrow))?)$")
    private val tomorrowWord = nluRegex("\\b(?:morgen|tomorrow|tomorrow'?s|morgige|morgigen)\\b")

    private fun clean(input: String): String {
        var t = Normalizer.normalize(input).replace(nluRegex("\\biris\\b"), " ").replace(nluRegex("\\s+"), " ").trim()
        t = t.replace(nluRegex("\\b(?:bitte|please)$"), "").trim()
        return t
    }

    fun classify(input: String): ChatKind? {
        if (input.length > 80) return null
        val t = clean(input)
        if (t.isEmpty()) return null
        kinds.firstOrNull { it.second.matches(t) }?.let { return it.first }
        // "Hallo Iris, wie geht es dir?" - a greeting word in front of another small-talk phrase.
        val rest = t.replace(nluRegex("^(?:hallo|hi|hey|moin|servus|hello)\\s+"), "")
        if (rest != t) kinds.firstOrNull { it.first != ChatKind.GREETING && it.second.matches(rest) }?.let { return it.first }
        return null
    }

    /** A short answer to Iris's own question ("Und dir?"). Only valid right after such a question. */
    fun followUp(previous: ChatKind?, input: String): ChatKind? {
        if (previous?.asksBack != true || input.length > 60) return null
        val t = clean(input)
        return moods.firstOrNull { it.second.matches(t) }?.first
    }

    private val favorites = nluRegex("^(?:(?:welche|was sind|zeig mir|nenn mir|nenne mir|liste|lies mir)\\s+(?:mir\\s+)?(?:meine\\s+|deine\\s+)?(?:favoriten|favoriten apps|favoriten app|lieblings apps|lieblingsapps|lieblings app|eigenen aktionen|aktionen)(?:\\s+auf|\\s+vor|\\s+habe ich|\\s+hab ich|\\s+gibt es)?|(?:hast|kennst) du meine (?:app )?(?:favoriten|lieblings apps)|what are my (?:favorites|favourites|favorite apps|actions)|show (?:me )?my (?:favorites|favourites|actions)|list my (?:favorites|favourites|actions)|which favorites do i have)$")
    fun favoritesRequest(input: String): Boolean = input.length <= 80 && favorites.matches(clean(input))

    fun overviewRequest(input: String): OverviewRequest? {
        if (input.length > 90) return null
        val t = clean(input)
        if (!overview.matches(t)) return null
        // "Morgenbericht" is the morning report for today; only the standalone words mean the next day.
        return OverviewRequest(tomorrow = tomorrowWord.containsMatchIn(t.replace(nluRegex("\\bguten morgen\\b"), "")))
    }
}
