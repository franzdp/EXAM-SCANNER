package com.example

import android.app.Application
import com.example.data.local.BagacayDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.repository.ExamRepository

class BagacayExamApp : Application() {
    val database: BagacayDatabase by lazy { BagacayDatabase.getInstance(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val repository: ExamRepository by lazy { ExamRepository(database, settingsDataStore) }
}
