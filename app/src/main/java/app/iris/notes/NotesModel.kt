package app.iris.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

/** Keeps the notes of a menu as they stand while it is open, also when the phone is turned: the search, what is selected, an open window, "Undo". */
internal class NotesModel(shelf: NoteShelf) : ViewModel() {
    val browser = NotesBrowser(shelf, viewModelScope)
}
