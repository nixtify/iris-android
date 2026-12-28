package app.iris.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

/** Keeps the lists of a menu as they stand while it is open, also when the phone is turned: what is open, a search, what is selected or written, "Undo". */
internal class TasksModel(shelf: TaskShelf, kept: TaskKept) : ViewModel() {
    val browser = TasksBrowser(shelf, kept, viewModelScope)
}
