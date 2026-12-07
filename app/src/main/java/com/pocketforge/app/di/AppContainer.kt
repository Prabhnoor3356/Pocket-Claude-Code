package com.pocketforge.app.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.pocketforge.app.data.local.PocketForgeDatabase
import com.pocketforge.app.data.local.WorkspacePreferencesDataStore
import com.pocketforge.app.data.remote.ai.AiStreamingClient
import com.pocketforge.app.data.remote.github.GitHubApiFactory
import com.pocketforge.app.data.repository.AiChatRepository
import com.pocketforge.app.data.repository.GitHubRepository
import com.pocketforge.app.data.repository.PromptSkillRepository
import com.pocketforge.app.data.repository.VaultRepository
import com.pocketforge.app.data.repository.WorkspaceStagingRepository
import com.pocketforge.app.data.security.EncryptedVaultDataSource
import com.pocketforge.app.ui.diff.DiffViewerViewModel
import com.pocketforge.app.ui.github.GitHubBridgeViewModel
import com.pocketforge.app.ui.skills.SkillsViewModel
import com.pocketforge.app.ui.vault.VaultViewModel
import com.pocketforge.app.ui.workspace.WorkspaceViewModel

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val vaultDataSource: EncryptedVaultDataSource by lazy {
        EncryptedVaultDataSource(appContext)
    }

    val preferencesDataStore: WorkspacePreferencesDataStore by lazy {
        WorkspacePreferencesDataStore(appContext)
    }

    val database: PocketForgeDatabase by lazy {
        PocketForgeDatabase.build(appContext)
    }

    val aiStreamingClient: AiStreamingClient by lazy {
        AiStreamingClient()
    }

    val gitHubApiService by lazy {
        GitHubApiFactory.create { vaultDataSource.getGitHubPat() }
    }

    val vaultRepository: VaultRepository by lazy {
        VaultRepository(
            vaultDataSource = vaultDataSource,
            profileDao = database.modelProfileDao(),
            usageDao = database.usageDao(),
            preferencesDataStore = preferencesDataStore,
            aiStreamingClient = aiStreamingClient
        )
    }

    val promptSkillRepository: PromptSkillRepository by lazy {
        PromptSkillRepository(database.promptSkillDao())
    }

    val workspaceStagingRepository: WorkspaceStagingRepository by lazy {
        WorkspaceStagingRepository()
    }

    val gitHubRepository: GitHubRepository by lazy {
        GitHubRepository(gitHubApiService)
    }

    val aiChatRepository: AiChatRepository by lazy {
        AiChatRepository(
            chatDao = database.chatDao(),
            vaultRepository = vaultRepository,
            promptSkillRepository = promptSkillRepository,
            preferencesDataStore = preferencesDataStore,
            aiStreamingClient = aiStreamingClient
        )
    }

    val viewModelFactory: ViewModelProvider.Factory by lazy {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(WorkspaceViewModel::class.java) -> {
                        WorkspaceViewModel(
                            aiChatRepository = aiChatRepository,
                            vaultRepository = vaultRepository,
                            promptSkillRepository = promptSkillRepository,
                            stagingRepository = workspaceStagingRepository,
                            gitHubRepository = gitHubRepository
                        ) as T
                    }
                    modelClass.isAssignableFrom(DiffViewerViewModel::class.java) -> {
                        DiffViewerViewModel(
                            stagingRepository = workspaceStagingRepository,
                            gitHubRepository = gitHubRepository,
                            preferencesDataStore = preferencesDataStore
                        ) as T
                    }
                    modelClass.isAssignableFrom(SkillsViewModel::class.java) -> {
                        SkillsViewModel(
                            promptSkillRepository = promptSkillRepository,
                            aiChatRepository = aiChatRepository,
                            stagingRepository = workspaceStagingRepository
                        ) as T
                    }
                    modelClass.isAssignableFrom(GitHubBridgeViewModel::class.java) -> {
                        GitHubBridgeViewModel(
                            gitHubRepository = gitHubRepository,
                            vaultRepository = vaultRepository,
                            stagingRepository = workspaceStagingRepository,
                            preferencesDataStore = preferencesDataStore
                        ) as T
                    }
                    modelClass.isAssignableFrom(VaultViewModel::class.java) -> {
                        VaultViewModel(
                            vaultRepository = vaultRepository,
                            preferencesDataStore = preferencesDataStore
                        ) as T
                    }
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}
