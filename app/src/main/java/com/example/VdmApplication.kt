package com.example

import android.app.Application
import com.example.data.VdmRepository
import com.example.data.local.SettingsStore
import com.example.data.local.VdmDatabase
import com.example.engine.DownloadEngine

class VdmApplication : Application() {
    lateinit var database: VdmDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var repository: VdmRepository
        private set
    lateinit var engine: DownloadEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = VdmDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        repository = VdmRepository(database.vdmDao(), settingsStore)
        engine = DownloadEngine(this, repository)
    }
}
