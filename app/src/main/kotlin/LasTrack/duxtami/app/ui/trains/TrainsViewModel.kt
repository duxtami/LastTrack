package LasTrack.duxtami.app.ui.trains

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

internal data class TrainsUiState(
    val query: String = "",
    val originDate: String = LocalDate.now(IndiaRailwayZone).toString(),
    val dateError: Boolean = false,
    val results: List<TrainSearchResult> = emptyList(),
    val searched: Boolean = false,
    val loading: Boolean = false,
    val loadingDetails: Boolean = false,
    val journey: TrainJourney? = null,
    val error: String? = null,
)

internal class TrainsViewModel : ViewModel() {
    var state by mutableStateOf(TrainsUiState())
        private set

    private val repository = TrainRepository()
    private var request: Job? = null
    private var selected: TrainSearchResult? = null

    fun updateQuery(query: String) {
        request?.cancel()
        selected = null
        state = state.copy(query = query.take(100), results = emptyList(), searched = false, journey = null, error = null, loading = false)
    }

    fun updateOriginDate(date: String) {
        request?.cancel()
        state = state.copy(originDate = date.take(10), dateError = false, journey = null, error = null, loading = false, searched = false)
    }

    fun search() {
        if (validDate() == null) return
        val query = state.query.trim()
        if (query.length < 2) {
            state = state.copy(error = "Enter a five-digit train number or at least two letters of its name.")
            return
        }
        val number = trainNumber(query)
        if (number != null) {
            select(TrainSearchResult(number, "Train " + number))
            return
        }
        request?.cancel()
        selected = null
        state = state.copy(loading = true, loadingDetails = false, error = null, journey = null, results = emptyList(), searched = false)
        request = viewModelScope.launch {
            try {
                val results = repository.search(query)
                state = state.copy(loading = false, results = results, searched = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(loading = false, error = failure.message ?: "Train search failed. Please retry.")
            }
        }
    }

    fun select(train: TrainSearchResult) {
        val originDate = validDate() ?: return
        request?.cancel()
        selected = train
        state = state.copy(query = train.number, loading = true, loadingDetails = true, error = null, journey = null, results = emptyList(), searched = false)
        request = viewModelScope.launch {
            try {
                val journey = repository.journey(train, originDate)
                state = state.copy(loading = false, journey = journey)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                state = state.copy(loading = false, error = failure.message ?: "Train information failed to load. Please retry.")
            }
        }
    }

    fun retry() {
        val train = selected
        if (train == null) search() else select(train)
    }

    fun cancelRequests() {
        request?.cancel()
        state = state.copy(loading = false)
    }

    private fun validDate(): LocalDate? {
        val originDate = trainOriginDate(state.originDate)
        state = state.copy(dateError = originDate == null)
        return originDate
    }
}
