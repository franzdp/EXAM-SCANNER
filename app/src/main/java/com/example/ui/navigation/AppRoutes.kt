package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data class ExamCreateRoute(val examId: Long = -1L)

@Serializable
data class SheetGeneratorRoute(
    val examId: Long = -1L,
    val gradeCode: String = "",
    val section: String = ""
)

@Serializable
data class AnswerKeyRoute(val examId: Long = -1L)

@Serializable
data class ScannerRoute(
    val examId: Long = -1L,
    val initialMode: String = "INDIVIDUAL",
    val rescanSheetCode: String = ""
)

@Serializable
data class ScoreResultRoute(val resultId: Long)

@Serializable
data object LearnersRoute

@Serializable
data class RecordsRoute(val examId: Long = -1L)

@Serializable
data class ClassRecordsRoute(
    val gradeCode: String = "",
    val section: String = "",
    val examId: Long = -1L
)

@Serializable
data class ReportsRoute(val examId: Long = -1L)

@Serializable
data object SettingsRoute
