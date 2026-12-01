package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data object ExamCreateRoute

@Serializable
data class SheetGeneratorRoute(val examId: Long = -1L)

@Serializable
data class AnswerKeyRoute(val examId: Long = -1L)

@Serializable
data class ScannerRoute(val examId: Long = -1L, val initialMode: String = "INDIVIDUAL")

@Serializable
data class ScoreResultRoute(val resultId: Long)

@Serializable
data object LearnersRoute

@Serializable
data class RecordsRoute(val examId: Long = -1L)

@Serializable
data class ReportsRoute(val examId: Long = -1L)

@Serializable
data object SettingsRoute
