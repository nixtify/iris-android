package app.iris.ui.topics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.iris.history.Topics
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Keeps the page of the topics while the phone is turned. */
@HiltViewModel
internal class TopicsViewModel @Inject constructor(topics: Topics) : ViewModel() {
    val model = TopicsModel(topics, viewModelScope)
}
