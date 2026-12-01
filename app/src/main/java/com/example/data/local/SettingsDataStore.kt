package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.ClassSectionConfig
import com.example.data.model.DefaultSubjects
import com.example.data.model.ScanSensitivity
import com.example.data.model.SheetLayoutType
import com.example.data.model.SubjectConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "bagacay_settings")

class SettingsDataStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val SCHOOL_NAME = stringPreferencesKey("school_name")
        val SCHOOL_DISTRICT = stringPreferencesKey("school_district")
        val SCHOOL_HEAD = stringPreferencesKey("school_head")
        val DEFAULT_TEACHER_NAME = stringPreferencesKey("default_teacher_name")
        val SCHOOL_LOGO_PATH = stringPreferencesKey("school_logo_path")
        val DEFAULT_GRADE = stringPreferencesKey("default_grade")
        val DEFAULT_MCQ_CHOICES = intPreferencesKey("default_mcq_choices")
        val DEFAULT_LAYOUT = stringPreferencesKey("default_layout")
        val SCAN_SENSITIVITY = stringPreferencesKey("scan_sensitivity")
        val PASSING_THRESHOLD = floatPreferencesKey("passing_threshold")
        val CUSTOM_SUBJECTS = stringPreferencesKey("custom_subjects")
        val CLASS_SECTIONS = stringPreferencesKey("class_sections")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val subjects = prefs[Keys.CUSTOM_SUBJECTS]?.let { raw ->
            runCatching { json.decodeFromString<List<SubjectConfig>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: DefaultSubjects.list

        val classSections = prefs[Keys.CLASS_SECTIONS]?.let { raw ->
            runCatching { json.decodeFromString<List<ClassSectionConfig>>(raw) }.getOrNull()
        } ?: emptyList()

        val layout = prefs[Keys.DEFAULT_LAYOUT]?.let { raw ->
            runCatching { SheetLayoutType.valueOf(raw) }.getOrNull()
        } ?: SheetLayoutType.STANDARD

        val sensitivity = prefs[Keys.SCAN_SENSITIVITY]?.let { raw ->
            runCatching { ScanSensitivity.valueOf(raw) }.getOrNull()
        } ?: ScanSensitivity.BALANCED

        AppSettings(
            schoolName = prefs[Keys.SCHOOL_NAME] ?: "BAGACAY ELEMENTARY SCHOOL",
            schoolDistrict = prefs[Keys.SCHOOL_DISTRICT] ?: "Department of Education",
            schoolHead = prefs[Keys.SCHOOL_HEAD] ?: "",
            defaultTeacherName = prefs[Keys.DEFAULT_TEACHER_NAME] ?: "",
            schoolLogoPath = prefs[Keys.SCHOOL_LOGO_PATH] ?: "",
            defaultGradeLevelCode = prefs[Keys.DEFAULT_GRADE] ?: "5",
            defaultMcqChoicesCount = (prefs[Keys.DEFAULT_MCQ_CHOICES] ?: 4).coerceIn(3, 5),
            defaultLayoutType = layout,
            scanSensitivity = sensitivity,
            passingThresholdPercent = (prefs[Keys.PASSING_THRESHOLD] ?: 75f).coerceIn(10f, 100f),
            customSubjects = subjects,
            classSections = classSections
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SCHOOL_NAME] = settings.schoolName.trim().ifEmpty { "BAGACAY ELEMENTARY SCHOOL" }
            prefs[Keys.SCHOOL_DISTRICT] = settings.schoolDistrict.trim()
            prefs[Keys.SCHOOL_HEAD] = settings.schoolHead.trim()
            prefs[Keys.DEFAULT_TEACHER_NAME] = settings.defaultTeacherName.trim()
            prefs[Keys.SCHOOL_LOGO_PATH] = settings.schoolLogoPath
            prefs[Keys.DEFAULT_GRADE] = settings.defaultGradeLevelCode
            prefs[Keys.DEFAULT_MCQ_CHOICES] = settings.defaultMcqChoicesCount.coerceIn(3, 5)
            prefs[Keys.DEFAULT_LAYOUT] = settings.defaultLayoutType.name
            prefs[Keys.SCAN_SENSITIVITY] = settings.scanSensitivity.name
            prefs[Keys.PASSING_THRESHOLD] = settings.passingThresholdPercent.coerceIn(10f, 100f)
            prefs[Keys.CUSTOM_SUBJECTS] = json.encodeToString(settings.customSubjects)
            prefs[Keys.CLASS_SECTIONS] = json.encodeToString(settings.classSections)
        }
    }

    suspend fun resetDefaults() {
        updateSettings(AppSettings())
    }
}
