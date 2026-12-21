package com.example

import android.app.Application
import com.example.data.InkLiftDatabase
import com.example.data.LedgerRepository
import com.example.data.NotebookRepository
import com.example.data.SettingsRepository
import com.example.engine.ThermalPrinterClient

class InkLiftApplication : Application() {
    val database: InkLiftDatabase by lazy { InkLiftDatabase.getInstance(this) }
    val notebookRepository: NotebookRepository by lazy { NotebookRepository(database.notebookDao()) }
    val ledgerRepository: LedgerRepository by lazy { LedgerRepository(database) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
    val thermalPrinterClient: ThermalPrinterClient by lazy { ThermalPrinterClient(this) }
}
