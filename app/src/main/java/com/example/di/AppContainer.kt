package com.example.di

import android.content.Context
import com.example.data.LibraryRepository
import com.example.data.ProfileRepository
import com.example.data.ReadingGoalRepository
import com.example.data.local.InkwellDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.remote.GitHubUpdateRepository
import com.example.data.remote.OpenLibraryRepository
import com.example.data.remote.ZLibraryRepository
import com.example.reader.HardwareKeyController
import com.example.widget.InkwellGoalsWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database: InkwellDatabase = InkwellDatabase.getInstance(appContext)
    val preferencesRepository = PreferencesRepository(appContext)
    val libraryRepository = LibraryRepository(appContext, database.libraryDao())
    val openLibraryRepository = OpenLibraryRepository()
    val readingGoalRepository = ReadingGoalRepository(
        context = appContext,
        goalDao = database.readingGoalDao(),
        libraryRepository = libraryRepository,
        openLibraryRepository = openLibraryRepository,
        preferencesRepository = preferencesRepository
    )
    val profileRepository = ProfileRepository(
        profileDao = database.profileDao(),
        libraryRepository = libraryRepository,
        preferencesRepository = preferencesRepository,
        onProfileSelected = {
            runCatching { InkwellGoalsWidgetUpdater.refreshAll(appContext) }
        },
        onProfileDeleted = { deletedId ->
            readingGoalRepository.deleteAllGoalDataForProfile(deletedId)
        }
    )
    val zLibraryRepository = ZLibraryRepository(appContext)
    val gitHubUpdateRepository = GitHubUpdateRepository(appContext)
    val hardwareKeyController = HardwareKeyController(appScope)
}
