package app.iris.ui.persona

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.log.IrisLog
import app.iris.persona.BrokenPersona
import app.iris.persona.ImportedPersonas
import app.iris.persona.PersonaCheck
import app.iris.persona.PersonaChoice
import app.iris.persona.PersonaFault
import com.anisync.android.R
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source
import org.stypox.dicio.iris.provider.CloudProviderId
import org.stypox.dicio.iris.provider.IrisCloudPreferences

sealed interface PersonaImport {
    data object None : PersonaImport

    /** Nothing to look at, and [why]. */
    data class Failed(@param:StringRes val why: Int) : PersonaImport

    /** What is wrong with a text, or with the imported character [name] that the core no longer takes. */
    data class Faulty(val faults: List<PersonaFault>, val name: String? = null) : PersonaImport

    /** Everything a character brings along, before the user takes it. Nothing is kept yet. */
    data class Preview(
        val now: PersonaCheck.Fine, val source: String,
        /** The one with the same id that it would replace. */
        val replaces: Replaced?,
        /** There is no room for another one. */
        val full: Boolean,
        val provider: CloudProviderId,
    ) : PersonaImport

    /** [character] is null when the core does not take the old one. [reset]: names of the sliders that go back to their default. */
    data class Replaced(val character: PersonaCheck.Fine?, val reset: List<String>)

    /** The user took it. */
    data class Taken(val id: String, val name: String, val replaced: Boolean) : PersonaImport
}

sealed interface PersonaImportAction {
    data class Open(val file: Uri) : PersonaImportAction
    /** What was in the clipboard. */
    data class Paste(val text: String?) : PersonaImportAction
    data class Explain(val broken: BrokenPersona) : PersonaImportAction
    /** The device has no app to choose a file with. */
    data object NoFileChooser : PersonaImportAction
    data object Take : PersonaImportAction
    data object Close : PersonaImportAction
}

/** Backs the import of a character: from a text to its preview, and to the kept file only when the user says so. */
@HiltViewModel
class PersonaImportViewModel @Inject constructor(@param:ApplicationContext private val context: Context) : ViewModel() {
    private val _state = MutableStateFlow<PersonaImport>(PersonaImport.None)
    val state: StateFlow<PersonaImport> = _state

    /** The text being looked at. A slow file must not take the place of what the user asked for after it. */
    private var looking: Job? = null

    fun onAction(action: PersonaImportAction) {
        // what was asked for before is not wanted any more; taking a character is not looking, and finishes
        if (action != PersonaImportAction.Take) looking?.cancel()
        when (action) {
            is PersonaImportAction.Open -> looking = work { read(action.file) }
            is PersonaImportAction.Paste -> looking = work { if (action.text.isNullOrBlank()) PersonaImport.Failed(R.string.persona_import_empty) else look(action.text) }
            is PersonaImportAction.Explain -> _state.value = PersonaImport.Faulty(action.broken.faults, action.broken.stored.name)
            PersonaImportAction.Take -> (_state.value as? PersonaImport.Preview)?.takeIf { !it.full }?.let { work { take(it) } }
            PersonaImportAction.NoFileChooser -> _state.value = PersonaImport.Failed(R.string.persona_import_no_chooser)
            PersonaImportAction.Close -> _state.value = PersonaImport.None
        }
    }

    private fun work(step: () -> PersonaImport): Job =
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) {
                try {
                    step()
                } catch (e: LinkageError) {
                    // a missing native library never takes the app down (CoreBridge)
                    IrisLog.w("Persona", "rust core unavailable: ${e.javaClass.simpleName}")
                    PersonaImport.Failed(R.string.persona_unavailable)
                }
            }
        }

    private fun read(file: Uri): PersonaImport {
        val text = try {
            val bytes = context.contentResolver.openInputStream(file)?.source()?.buffer()?.use { it.request(MOST_BYTES); it.buffer.readByteArray() } ?: throw IOException("nothing behind the file")
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            return PersonaImport.Failed(R.string.persona_import_no_text)
        } catch (e: IOException) {
            return unreadable(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // behind the file is another app, and what that one throws comes through to here
            return unreadable(e)
        }
        return look(text)
    }

    private fun unreadable(e: Exception): PersonaImport {
        IrisLog.w("Persona", "a chosen file was not read: ${e.javaClass.simpleName}")
        return PersonaImport.Failed(R.string.persona_import_unreadable)
    }

    private fun look(source: String): PersonaImport = when (val now = ImportedPersonas.check(source)) {
        is PersonaCheck.Faulty -> PersonaImport.Faulty(now.faults)
        is PersonaCheck.Fine -> {
            val stored = ImportedPersonas.get(context, now.id)
            PersonaImport.Preview(now, source, stored?.let { replaced(it.source, now) }, full = stored == null && ImportedPersonas.all(context).size >= ImportedPersonas.MAX, IrisCloudPreferences.provider(context))
        }
    }

    private fun replaced(source: String, now: PersonaCheck.Fine): PersonaImport.Replaced {
        val old = ImportedPersonas.check(source) as? PersonaCheck.Fine
        val setting = PersonaChoice.setting(context, now.id)
        val back = PersonaChoice.turnedBack(setting, old?.languages?.values?.first(), now.languages.values.first())
        return PersonaImport.Replaced(old, back.map { setting.dials.getValue(it).name })
    }

    private fun take(preview: PersonaImport.Preview): PersonaImport = try {
        ImportedPersonas.keep(context, preview.now, preview.source)
        PersonaImport.Taken(preview.now.id, preview.now.name, preview.replaces != null)
    } catch (e: IOException) {
        IrisLog.w("Persona", "an imported character was not kept: ${e.javaClass.simpleName}")
        PersonaImport.Failed(R.string.persona_import_not_kept)
    }

    private companion object {
        /** Far more than the core takes, so that it can say how much too long a text is, and little enough for the memory. */
        const val MOST_BYTES = 1L shl 20
    }
}
