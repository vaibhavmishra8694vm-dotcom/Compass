package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.BacktrackRepository
import com.example.data.DataStoreSettingsRepository
import com.example.data.EncryptedFileBacktrackRepository
import com.example.data.EncryptedFilePlannerRepository
import com.example.data.EncryptedFileWaypointRepository
import com.example.data.PlannerRepository
import com.example.data.SettingsRepository
import com.example.data.WaypointRepository
import com.example.ui.CompassViewModel
import com.example.ui.backtrack.BacktrackViewModel
import com.example.ui.metal.MetalDetectorViewModel
import com.example.ui.panchang.PanchangViewModel
import com.example.ui.places.PlacesViewModel
import com.example.ui.planner.PlannerViewModel
import com.example.ui.settings.SettingsViewModel
import com.example.ui.trip.TripViewModel
import com.example.utils.AppErrorReporter
import com.example.widget.CompassWidget

/**
 * Lightweight manual dependency-injection container holding application-scoped repositories
 * and ViewModel factories. Retains only [Context.getApplicationContext] so no Activity or
 * View instance can ever be leaked.
 */
class AppContainer private constructor(
    private val appContext: Context,
) {
    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository.getInstance(appContext)
    }

    val waypointRepository: WaypointRepository by lazy {
        EncryptedFileWaypointRepository.getInstance(appContext)
    }

    val backtrackRepository: BacktrackRepository by lazy {
        EncryptedFileBacktrackRepository.getInstance(appContext)
    }

    val plannerRepository: PlannerRepository by lazy {
        EncryptedFilePlannerRepository.getInstance(appContext)
    }

    private val onWidgetHeadingSaved: suspend () -> Unit = {
        runCatching {
            CompassWidget.updateAllInstances(appContext)
        }.onFailure { err ->
            AppErrorReporter.recordError("Widget", err)
        }
    }

    fun compassViewModelFactory(): ViewModelProvider.Factory =
        CompassViewModel.Factory(
            settingsRepository = settingsRepository,
            waypointRepository = waypointRepository,
            backtrackRepository = backtrackRepository,
            plannerRepository = plannerRepository,
            onWidgetHeadingSaved = onWidgetHeadingSaved,
        )

    fun settingsViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        SettingsViewModel(settingsRepository)
    }

    fun tripViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        TripViewModel()
    }

    fun placesViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        PlacesViewModel(waypointRepository)
    }

    fun backtrackViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        BacktrackViewModel(backtrackRepository, settingsRepository)
    }

    fun metalDetectorViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        MetalDetectorViewModel(settingsRepository)
    }

    fun plannerViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        PlannerViewModel(plannerRepository, settingsRepository)
    }

    fun panchangViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        PanchangViewModel(settingsRepository)
    }

    private inline fun <reified VM : ViewModel> singleFactory(
        crossinline creator: () -> VM,
    ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(VM::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return creator() as T
        }
    }

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun getInstance(context: Context): AppContainer =
            instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
    }
}
