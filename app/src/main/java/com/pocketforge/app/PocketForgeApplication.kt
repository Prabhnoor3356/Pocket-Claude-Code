package com.pocketforge.app

import android.app.Application
import com.pocketforge.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PocketForgeApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.vaultRepository.ensureSeeded()
            container.promptSkillRepository.ensureSeeded()
            container.aiChatRepository.ensureDefaultSession()
        }
    }
}
