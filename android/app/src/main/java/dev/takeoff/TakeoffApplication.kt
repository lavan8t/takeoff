package dev.takeoff

import android.app.Application
import android.content.Context
import dev.takeoff.a11y.InstalledAppsHelper
import dev.takeoff.agent.TakeoffAgentController
import dev.takeoff.data.TakeoffPreferences

class TakeoffApplication : Application() {
    lateinit var preferences: TakeoffPreferences
        private set

    lateinit var agentController: TakeoffAgentController
        private set

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        preferences = TakeoffPreferences(applicationContext)
        agentController = TakeoffAgentController(applicationContext, preferences)
        InstalledAppsHelper.warmCacheAsync(applicationContext)
    }

    companion object {
        lateinit var appContext: Context
            private set
    }
}
