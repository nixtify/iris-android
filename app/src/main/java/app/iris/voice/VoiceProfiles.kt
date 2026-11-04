package app.iris.voice

import app.marmalade.tts.audio.EffectBlock
import app.marmalade.tts.audio.EffectBlockJson
import app.marmalade.tts.data.SettingsRepository
import app.marmalade.tts.data.db.Effect
import app.marmalade.tts.data.db.EffectDao
import app.marmalade.tts.data.db.VoiceAlias
import app.marmalade.tts.data.db.VoiceAliasDao
import app.marmalade.tts.data.db.VoiceMeta
import app.marmalade.tts.data.db.VoiceMetaDao
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Everything needed to say a sentence the way the active profile says it. */
data class SpeechStyle(
    val voiceId: String,
    val speed: Float,
    val effectBlocks: List<EffectBlock>,
    val phonemizationLanguage: String?,
    val expressiveness: Float?,
    val sentencePauseMs: Int,
)

/**
 * Voice profiles for Iris, stored as Marmalade TTS voice aliases: a profile is a name with a voice, a speaking speed, a
 * sound effect, an expressiveness and a pause between sentences. Exactly one is active; Iris speaks with it. The Voice
 * output settings edit these, and [VoiceOutput] reads the active one.
 */
@Singleton
class VoiceProfiles @Inject constructor(
    private val aliases: VoiceAliasDao,
    private val voices: VoiceMetaDao,
    private val effects: EffectDao,
    private val settings: SettingsRepository,
) {
    val all: Flow<List<VoiceAlias>> = aliases.getAll()
    val effectsList: Flow<List<Effect>> = effects.getAll()

    /** The active profile, or null while none exists yet. */
    val active: Flow<VoiceAlias?> = combine(aliases.getAll(), settings.primaryAliasId) { list, id -> list.firstOrNull { it.id == id } }

    suspend fun activate(id: String) = settings.setPrimaryAliasId(id)

    suspend fun save(alias: VoiceAlias) = aliases.upsert(alias)

    suspend fun delete(id: String) {
        val wasActive = settings.primaryAliasId.first() == id
        aliases.delete(id)
        if (wasActive) settings.setPrimaryAliasId(aliases.getAll().first().firstOrNull()?.id)
    }

    /** True when [name] is allowed and not used by another profile. */
    suspend fun nameFree(name: String, exceptId: String? = null): Boolean =
        VoiceAlias.isValidName(name) && aliases.findByName(name.trim())?.id.let { it == null || it == exceptId }

    /** A new profile named [name] that starts from [from] (or from [voice] with default settings). */
    suspend fun create(name: String, from: VoiceAlias?, voice: VoiceMeta?): VoiceAlias? {
        val base = from ?: voice?.let {
            VoiceAlias(
                id = VoiceAlias.newId(), name = name.trim(), engine = it.engine, voiceId = it.id, speed = 1f,
                effectPreset = "NONE", createdAt = System.currentTimeMillis(),
            )
        } ?: return null
        val alias = base.copy(id = VoiceAlias.newId(), name = name.trim(), createdAt = System.currentTimeMillis())
        aliases.upsert(alias)
        return alias
    }

    /** Makes sure a profile exists once a voice is installed: "Iris", on [voice], active. */
    suspend fun ensureActive(voice: VoiceMeta): VoiceAlias {
        active.first()?.let { return it }
        val existing = aliases.getAll().first().firstOrNull()
        if (existing != null) { settings.setPrimaryAliasId(existing.id); return existing }
        val name = if (aliases.findByName("Iris") == null) "Iris" else "Iris ${System.currentTimeMillis() % 1000}"
        val alias = create(name, null, voice)!!
        settings.setPrimaryAliasId(alias.id)
        return alias
    }

    /** The style Iris speaks with: the active profile, else the chosen default voice at normal speed. */
    suspend fun style(): SpeechStyle? {
        val profile = active.first()
        if (profile != null) return styleOf(profile)
        val voiceId = settings.defaultVoiceId.first()
        voices.findById(voiceId) ?: return null
        return SpeechStyle(voiceId, 1f, emptyList(), null, null, 0)
    }

    suspend fun styleOf(alias: VoiceAlias): SpeechStyle {
        val blocks = alias.effectId?.let { effects.findById(it) }?.let { EffectBlockJson.decode(it.blocksJson) }.orEmpty()
        return SpeechStyle(alias.voiceId, alias.speed, blocks, alias.phonemizationLanguage, alias.expressiveness, alias.sentencePauseMs)
    }

    /** A new sound made by stacking the blocks of existing effects, in the order given. Null when [name] or the stack is unusable. */
    suspend fun createSound(name: String, from: List<Effect>): Effect? {
        val clean = name.trim()
        if (clean.isEmpty() || clean.length > 40 || from.isEmpty()) return null
        val blocks = from.flatMap { EffectBlockJson.decode(it.blocksJson) }
        if (blocks.isEmpty()) return null
        val fx = Effect("custom:" + java.util.UUID.randomUUID(), clean, isBuiltin = false, blocksJson = EffectBlockJson.encode(blocks), createdAt = System.currentTimeMillis())
        effects.upsert(fx)
        return fx
    }

    suspend fun deleteSound(id: String) {
        effects.deleteCustom(id)
        // A profile that used it goes back to no effect.
        aliases.getAll().first().filter { it.effectId == id }.forEach { aliases.upsert(it.copy(effectId = null)) }
    }

    suspend fun voice(id: String): VoiceMeta? = voices.findById(id)
}
