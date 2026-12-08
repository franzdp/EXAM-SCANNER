package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.model.ScanMode
import com.example.ui.navigation.AnswerKeyRoute
import com.example.ui.navigation.ClassRecordsRoute
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.ExamCreateRoute
import com.example.ui.navigation.LearnersRoute
import com.example.ui.navigation.RecordsRoute
import com.example.ui.navigation.ReportsRoute
import com.example.ui.navigation.ScannerRoute
import com.example.ui.navigation.ScoreResultRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.SheetGeneratorRoute
import com.example.ui.screens.AnswerKeyScreen
import com.example.ui.screens.AnswerSheetGeneratorScreen
import com.example.ui.screens.ClassRecordsScreen
import com.example.ui.screens.ExamCreateScreen
import com.example.ui.screens.ExamRecordsScreen
import com.example.ui.screens.LearnerManagementScreen
import com.example.ui.screens.MainWorkspaceScreen
import com.example.ui.screens.OmrScannerScreen
import com.example.ui.screens.ReportsAndAnalyticsScreen
import com.example.ui.screens.ScoreResultScreen
import com.example.ui.screens.SettingsBackupScreen
import com.example.ui.theme.BagacayExamTheme
import com.example.ui.viewmodel.ExamSubTab
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.WorkspaceTab

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as BagacayExamApp

        setContent {
            BagacayExamTheme {
                val navController = rememberNavController()
                val vm: MainViewModel = viewModel(
                    factory = MainViewModel.Factory(app.repository)
                )

                NavHost(
                    navController = navController,
                    startDestination = DashboardRoute
                ) {
                    composable<DashboardRoute> {
                        MainWorkspaceScreen(
                            viewModel = vm,
                            onGoCreateExam = { navController.navigate(ExamCreateRoute()) },
                            onGoEditExam = { examId ->
                                navController.navigate(ExamCreateRoute(examId = examId))
                            },
                            onGoAnswerKey = { examId ->
                                navController.navigate(AnswerKeyRoute(examId = examId))
                            },
                            onGoScanner = { examId ->
                                navController.navigate(ScannerRoute(examId = examId))
                            },
                            onGoScanKey = { examId ->
                                navController.navigate(
                                    ScannerRoute(
                                        examId = examId,
                                        initialMode = ScanMode.ANSWER_KEY.name
                                    )
                                )
                            },
                            onGoReports = { examId ->
                                navController.navigate(ReportsRoute(examId = examId))
                            },
                            onOpenResult = { resultId ->
                                navController.navigate(ScoreResultRoute(resultId = resultId))
                            }
                        )
                    }

                    composable<ExamCreateRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ExamCreateRoute>()
                        ExamCreateScreen(
                            viewModel = vm,
                            examId = route.examId,
                            onBack = { navController.popBackStack() },
                            onExamCreated = { newId ->
                                vm.selectExam(newId, ExamSubTab.WORKSPACE)
                                navController.popBackStack()
                            },
                            onExamUpdated = { _ ->
                                navController.popBackStack()
                            }
                        )
                    }

                    composable<SheetGeneratorRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<SheetGeneratorRoute>()
                        AnswerSheetGeneratorScreen(
                            viewModel = vm,
                            initialExamId = route.examId,
                            initialGradeCode = route.gradeCode,
                            initialSection = route.section,
                            onBack = { navController.popBackStack() },
                            onGoCreateExam = { navController.navigate(ExamCreateRoute()) },
                            onGoAnswerKey = { examId ->
                                navController.navigate(AnswerKeyRoute(examId = examId))
                            }
                        )
                    }

                    composable<AnswerKeyRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<AnswerKeyRoute>()
                        AnswerKeyScreen(
                            viewModel = vm,
                            initialExamId = route.examId,
                            onBack = { navController.popBackStack() },
                            onGoCreateExam = { navController.navigate(ExamCreateRoute()) },
                            onScanAsKey = { examId ->
                                navController.navigate(
                                    ScannerRoute(
                                        examId = examId,
                                        initialMode = ScanMode.ANSWER_KEY.name
                                    )
                                )
                            }
                        )
                    }

                    composable<ScannerRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ScannerRoute>()
                        OmrScannerScreen(
                            viewModel = vm,
                            initialExamId = route.examId,
                            initialModeName = route.initialMode,
                            initialRescanSheetCode = route.rescanSheetCode,
                            onBack = { navController.popBackStack() },
                            onGoAnswerKey = { examId ->
                                navController.navigate(AnswerKeyRoute(examId = examId))
                            },
                            onIndividualResultSaved = { resultId ->
                                navController.navigate(ScoreResultRoute(resultId = resultId))
                            }
                        )
                    }

                    composable<ScoreResultRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ScoreResultRoute>()
                        ScoreResultScreen(
                            viewModel = vm,
                            resultId = route.resultId,
                            onBack = { navController.popBackStack() },
                            onScanAnother = { examId ->
                                val prevIsScanner = navController.previousBackStackEntry?.destination?.hasRoute<ScannerRoute>() == true
                                navController.popBackStack()
                                if (!prevIsScanner) {
                                    navController.navigate(ScannerRoute(examId = examId))
                                }
                            },
                            onRescanSheet = { examId, sheetCode ->
                                val prevIsScanner = navController.previousBackStackEntry?.destination?.hasRoute<ScannerRoute>() == true
                                navController.popBackStack()
                                if (prevIsScanner) {
                                    navController.popBackStack()
                                }
                                navController.navigate(
                                    ScannerRoute(
                                        examId = examId,
                                        rescanSheetCode = sheetCode
                                    )
                                )
                            }
                        )
                    }

                    composable<LearnersRoute> {
                        LearnerManagementScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<RecordsRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<RecordsRoute>()
                        ExamRecordsScreen(
                            viewModel = vm,
                            initialExamId = route.examId,
                            onBack = { navController.popBackStack() },
                            onGoCreateExam = { navController.navigate(ExamCreateRoute()) },
                            onGoEditExam = { examId ->
                                navController.navigate(ExamCreateRoute(examId = examId))
                            },
                            onGoAnswerKey = { examId ->
                                navController.navigate(AnswerKeyRoute(examId = examId))
                            },
                            onGoScanner = { examId ->
                                navController.navigate(ScannerRoute(examId = examId))
                            },
                            onGoScanKey = { examId ->
                                navController.navigate(
                                    ScannerRoute(
                                        examId = examId,
                                        initialMode = ScanMode.ANSWER_KEY.name
                                    )
                                )
                            },
                            onGoReports = { examId ->
                                navController.navigate(ReportsRoute(examId = examId))
                            },
                            onOpenResult = { resultId ->
                                navController.navigate(ScoreResultRoute(resultId = resultId))
                            }
                        )
                    }

                    composable<ClassRecordsRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ClassRecordsRoute>()
                        ClassRecordsScreen(
                            viewModel = vm,
                            initialGradeCode = route.gradeCode,
                            initialSection = route.section,
                            initialExamId = route.examId,
                            onBack = { navController.popBackStack() },
                            onOpenResult = { resultId ->
                                navController.navigate(ScoreResultRoute(resultId = resultId))
                            },
                            onOpenLearners = {
                                vm.selectTab(WorkspaceTab.CLASS)
                                navController.popBackStack()
                            },
                            onOpenExaminations = {
                                vm.selectTab(WorkspaceTab.EXAMS)
                                navController.popBackStack()
                            }
                        )
                    }

                    composable<ReportsRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ReportsRoute>()
                        ReportsAndAnalyticsScreen(
                            viewModel = vm,
                            initialExamId = route.examId,
                            onBack = { navController.popBackStack() },
                            onOpenResult = { resultId ->
                                navController.navigate(ScoreResultRoute(resultId = resultId))
                            }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsBackupScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
