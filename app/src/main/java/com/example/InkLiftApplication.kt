package com.example

import android.app.Application
import com.example.data.InkLiftDatabase
import com.example.data.NotebookRepository
import com.example.data.SettingsRepository

class InkLiftApplication : Application() {
    val database: InkLiftDatabase by lazy { InkLiftDatabase.getInstance(this) }
    val notebookRepository: NotebookRepository by lazy { NotebookRepository(database.notebookDao()) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
}
