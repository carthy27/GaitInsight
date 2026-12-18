package com.gaitinsight.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.gaitinsight.app.ui.screens.AnalyzingScreen
import com.gaitinsight.app.ui.screens.CaptureScreen
import com.gaitinsight.app.ui.screens.CheckInScreen
import com.gaitinsight.app.ui.screens.HistoryScreen
import com.gaitinsight.app.ui.screens.HomeScreen
import com.gaitinsight.app.ui.screens.OnboardingScreen
import com.gaitinsight.app.ui.screens.RecordScreen
import com.gaitinsight.app.ui.screens.ResultScreen
import com.gaitinsight.app.ui.screens.SettingsScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CHECK_IN = "checkin"
    const val CAPTURE = "capture"
    const val RECORD = "record"
    const val ANALYZING = "analyzing"
    const val RESULT = "result"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

@Composable
fun GaitInsightApp(vm: AppViewModel = viewModel()) {
    val nav = rememberNavController()
    val history by vm.history.collectAsState()
    val analysis by vm.analysis.collectAsState()
    val height by vm.heightCm.collectAsState()

    fun backHome() = nav.popBackStack(Routes.HOME, inclusive = false)

    NavHost(nav, startDestination = if (vm.onboardingDone) Routes.HOME else Routes.ONBOARDING) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onDone = {
                vm.finishOnboarding()
                nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(Routes.HOME) {
            HomeScreen(
                history = history,
                onStartCheck = { nav.navigate(Routes.CHECK_IN) },
                onHistory = { nav.navigate(Routes.HISTORY) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.CHECK_IN) {
            CheckInScreen(onBack = { nav.popBackStack() }, onContinue = { checkIn ->
                vm.startCheck(checkIn)
                nav.navigate(Routes.CAPTURE)
            })
        }
        composable(Routes.CAPTURE) {
            CaptureScreen(
                onBack = { nav.popBackStack() },
                onRecord = { nav.navigate(Routes.RECORD) },
                onPicked = { uri ->
                    vm.analyze(uri)
                    nav.navigate(Routes.ANALYZING)
                },
            )
        }
        composable(Routes.RECORD) {
            RecordScreen(onBack = { nav.popBackStack() }, onRecorded = { file ->
                vm.analyze(android.net.Uri.fromFile(file), ownedFile = file)
                nav.navigate(Routes.ANALYZING) { popUpTo(Routes.CAPTURE) }
            })
        }
        composable(Routes.ANALYZING) {
            AnalyzingScreen(
                state = analysis,
                onFinished = { nav.navigate(Routes.RESULT) { popUpTo(Routes.HOME) } },
                onTryAgain = { nav.popBackStack(Routes.CAPTURE, inclusive = false) },
                onCancel = { backHome() },
            )
        }
        composable(Routes.RESULT) {
            val outcome = (analysis as? AnalysisState.Finished)?.outcome
            if (outcome == null) backHome() else ResultScreen(outcome, heightCm = height, onDone = { backHome() })
        }
        composable(Routes.HISTORY) {
            HistoryScreen(history = history, onBack = { nav.popBackStack() }, onDelete = vm::deleteSession)
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                heightCm = height,
                onHeight = vm::setHeight,
                onDeleteEverything = vm::deleteEverything,
                onBack = { nav.popBackStack() },
            )
        }
    }
}
