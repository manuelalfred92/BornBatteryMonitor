package de.bornbattery.app

import android.app.Application
import de.bornbattery.app.data.ObdRepository

/**
 * Application-Klasse: Sie haelt die einzige Verbindung zum Adapter, damit
 * alle Screens dieselbe Verbindung benutzen und sie einen Tab-Wechsel
 * ueberlebt.
 */
class BornApp : Application() {

    lateinit var repository: ObdRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = ObdRepository(this)
        repository.start()
    }

    override fun onTerminate() {
        repository.shutdown()
        super.onTerminate()
    }
}
