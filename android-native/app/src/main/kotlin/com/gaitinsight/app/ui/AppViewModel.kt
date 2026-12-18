package com.gaitinsight.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gaitinsight.app.data.CheckOutcome
import com.gaitinsight.app.data.CheckResult
import com.gaitinsight.app.data.DailyCheck
import com.gaitinsight.app.data.SessionRecord
import com.gaitinsight.app.data.SessionRepository
import com.gaitinsight.app.pose.PoseExtractor
import com.gaitinsight.core.CheckIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface AnalysisState {
    data object Idle : AnalysisState
    data class Running(val progress: Float) : AnalysisState
    data class Finished(val outcome: CheckOutcome) : AnalysisState
    data class Failed(val message: String) : AnalysisState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SessionRepository(app)
    private val dailyCheck = DailyCheck()

    private val _history = MutableStateFlow(repo.all())
    val history: StateFlow<List<SessionRecord>> = _history.asStateFlow()

    private val _analysis = MutableStateFlow<AnalysisState>(AnalysisState.Idle)
    val analysis: StateFlow<AnalysisState> = _analysis.asStateFlow()

    private val _heightCm = MutableStateFlow(repo.heightCm)
    val heightCm: StateFlow<Int?> = _heightCm.asStateFlow()

    val onboardingDone get() = repo.onboardingDone

    var pendingCheckIn: CheckIn? = null
        private set

    private var job: Job? = null

    fun startCheck(checkIn: CheckIn) {
        pendingCheckIn = checkIn
        _analysis.value = AnalysisState.Idle
    }

    /**
     * Analyses a clip and saves the result. [ownedFile] is a recording the app made itself,
     * deleted as soon as the poses are read so no video is kept.
     */
    fun analyze(uri: Uri, ownedFile: File? = null) {
        val checkIn = pendingCheckIn ?: return
        job?.cancel()
        _analysis.value = AnalysisState.Running(0f)
        job = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val track = PoseExtractor(getApplication()).extract(uri) { p ->
                        _analysis.value = AnalysisState.Running(p)
                    }
                    dailyCheck.run(track.frames, track.width, track.height, checkIn, _history.value, System.currentTimeMillis())
                }.also { ownedFile?.delete() }
            }
            _analysis.value = result.fold(
                onSuccess = { r ->
                    when (r) {
                        is CheckResult.Done -> {
                            withContext(Dispatchers.IO) { repo.add(r.outcome.record) }
                            _history.value = repo.all()
                            AnalysisState.Finished(r.outcome)
                        }
                        is CheckResult.Retry -> AnalysisState.Failed(r.message)
                    }
                },
                onFailure = { AnalysisState.Failed("Something went wrong reading the video. Try recording again.") },
            )
        }
    }

    fun deleteSession(id: Long) {
        repo.delete(id)
        _history.value = repo.all()
    }

    fun deleteEverything() {
        repo.deleteEverything()
        _history.value = emptyList()
        _heightCm.value = null
    }

    fun setHeight(cm: Int?) {
        repo.heightCm = cm
        _heightCm.value = cm
    }

    fun finishOnboarding() {
        repo.onboardingDone = true
    }
}
