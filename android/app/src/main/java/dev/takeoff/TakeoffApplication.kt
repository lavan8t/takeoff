package dev.takeoff

import android.app.Application
import android.content.Context
import dev.takeoff.a11y.AgentRuntimeRegistry
import dev.takeoff.a11y.InstalledAppsHelper
import dev.takeoff.agent.TakeoffAgentController
import dev.takeoff.brain.TakeoffHttpClients
import dev.takeoff.capture.FastScreenCapturer
import dev.takeoff.data.ChatHistoryStore
import dev.takeoff.data.TakeoffPreferences

class TakeoffApplication : Application() {
    lateinit var preferences: TakeoffPreferences
        private set

    lateinit var historyStore: ChatHistoryStore
        private set

    lateinit var fastScreenCapturer: FastScreenCapturer
        private set

    lateinit var agentController: TakeoffAgentController
        private set

    override fun onCreate() {
        super.onCreate()
        appContext = applicationContext
        preferences = TakeoffPreferences(applicationContext)
        historyStore = ChatHistoryStore(applicationContext)
        fastScreenCapturer = FastScreenCapturer(applicationContext)
        AgentRuntimeRegistry.initHistory(historyStore)
        AgentRuntimeRegistry.fastScreenCapturer = fastScreenCapturer
        agentController = TakeoffAgentController(applicationContext, preferences)
        InstalledAppsHelper.warmCacheAsync(applicationContext)
        TakeoffHttpClients.warmUpAsync()
    }

    companion object {
        lateinit var appContext: Context
            private set
    }
}
