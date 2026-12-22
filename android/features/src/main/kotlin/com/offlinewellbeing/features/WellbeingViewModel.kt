package com.offlinewellbeing.features

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offlinewellbeing.data.ActivityRepository
import com.offlinewellbeing.data.DayDetail
import com.offlinewellbeing.data.Night
import com.offlinewellbeing.engine.DailySummary
import com.offlinewellbeing.engine.DeviceActivity
import com.offlinewellbeing.engine.Interval
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data object Failed : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
}

/** Shared by all sections, so switching between them never reloads what is already known. */
class WellbeingViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ActivityRepository.get(application)

    private val _hasAccess = MutableStateFlow(repository.hasAccess())
    val hasAccess: StateFlow<Boolean> = _hasAccess.asStateFlow()

    /** Changes whenever derived data may have changed. */
    private val version = MutableStateFlow(0)

    private val _labels = MutableStateFlow<Map<String, String>>(emptyMap())
    val labels: StateFlow<Map<String, String>> = _labels.asStateFlow()

    val nights: StateFlow<Load<List<Night>>> = repository.nights
        .map<List<Night>, Load<List<Night>>> { Load.Ready(it) }
        .catch { emit(Load.Failed) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Load.Loading)

    val today: LocalDate get() = repository.today()

    /** Called each time the app comes to the front, which is also when access may have changed. */
    fun refresh() {
        viewModelScope.launch {
            _hasAccess.value = repository.hasAccess()
            attempt { val _ = repository.sync() }
            attempt { _labels.value = repository.labels() }
            version.update { it + 1 }
        }
    }

    fun day(date: LocalDate): Flow<Load<DayDetail>> = loading { repository.day(date) }

    fun summaries(days: Long): Flow<Load<Map<LocalDate, DailySummary>>> =
        loading { repository.summaries(today.minusDays(days - 1), today) }

    fun activity(range: Interval): Flow<Load<DeviceActivity>> = loading { repository.activity(range) }

    fun dayActivity(date: LocalDate): Flow<Load<DeviceActivity>> = loading {
        val zone = ZoneId.systemDefault()
        fun start(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
        repository.activity(Interval(start(date), start(date.plusDays(1))))
    }

    suspend fun icon(packageName: String) = repository.icon(packageName)

    fun correct(date: LocalDate, times: Interval) = change { repository.correct(date, times) }

    fun removeCorrection(date: LocalDate) = change { repository.removeCorrection(date) }

    fun deleteEverything() = change {
        repository.deleteEverything()
        _labels.value = emptyMap()
    }

    fun export(target: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val done = attempt {
                withContext(Dispatchers.IO) {
                    val output = getApplication<Application>().contentResolver.openOutputStream(target, "wt")
                        ?: throw IOException("No access to the chosen file")
                    output.use { repository.export(it) }
                }
            }
            onDone(done)
        }
    }

    private fun change(action: suspend () -> Unit) {
        viewModelScope.launch {
            attempt(action)
            version.update { it + 1 }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> loading(read: suspend () -> T): Flow<Load<T>> = version.mapLatest { read() }
        .map<T, Load<T>> { Load.Ready(it) }
        .catch { emit(Load.Failed) }

    private suspend fun attempt(action: suspend () -> Unit): Boolean = try {
        action()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}
