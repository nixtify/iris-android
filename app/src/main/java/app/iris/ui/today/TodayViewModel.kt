package app.iris.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import app.iris.today.DayNow
import app.iris.today.Part
import app.iris.today.TodayReader
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
internal class TodayViewModel @Inject constructor(private val reader: TodayReader) : ViewModel() {
    val now = reader.now
    suspend fun follow() = reader.follow()
    fun retry(part: Part) { viewModelScope.launch { reader.retry(part) } }
}

/** The day, read again on every return and kept up to date only while the user looks at it. Also the end of a permission dialog is a return. */
@Composable
internal fun followToday(viewModel: TodayViewModel = hiltViewModel()): DayNow? {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, owner) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.follow() } }
    val now by viewModel.now.collectAsStateWithLifecycle(null)
    return now
}

/** Reads a part of the day again, for the same day as [followToday]. */
@Composable
internal fun readTodayAgain(viewModel: TodayViewModel = hiltViewModel()): (Part) -> Unit = viewModel::retry
