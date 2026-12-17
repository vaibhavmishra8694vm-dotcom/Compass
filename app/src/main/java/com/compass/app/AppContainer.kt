package com.compass.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.compass.app.core.heading.AndroidHeadingRepository
import com.compass.app.core.heading.HeadingRepository
import com.compass.app.core.location.AndroidLocationRepository
import com.compass.app.core.location.LocationRepository
import com.compass.app.core.online.HttpsOnlineClient
import com.compass.app.core.online.OnlineVerificationEngine
import com.compass.app.core.target.TargetRepository
import com.compass.app.core.time.SystemTimeProvider
import com.compass.app.core.time.TimeProvider
import com.compass.app.core.track.TrackRecorder
import com.compass.app.data.BacktrackRepository
import com.compass.app.data.BirthdaySkyRepository
import com.compass.app.data.DataStoreSettingsRepository
import com.compass.app.data.EncryptedFileBacktrackRepository
import com.compass.app.data.EncryptedFileBirthdaySkyRepository
import com.compass.app.data.EncryptedFilePlannerRepository
import com.compass.app.data.EncryptedFileWaypointRepository
import com.compass.app.data.PlannerRepository
import com.compass.app.data.SettingsRepository
import com.compass.app.data.WaypointRepository
import com.compass.app.location.BacktrackSessionManager
import com.compass.app.ui.CompassViewModel
import com.compass.app.ui.backtrack.BacktrackViewModel
import com.compass.app.ui.birthday.BirthdaySkyViewModel
import com.compass.app.ui.metal.MetalDetectorViewModel
import com.compass.app.ui.panchang.PanchangViewModel
import com.compass.app.ui.places.PlacesViewModel
import com.compass.app.ui.planner.PlannerViewModel
import com.compass.app.ui.settings.SettingsViewModel
import com.compass.app.ui.trip.TripViewModel
import com.compass.app.utils.AppErrorReporter
import com.compass.app.widget.CompassWidget

/**
 * Lightweight manual dependency-injection container owned by [CompassApplication].
 * Holds application-scoped singletons (location, heading, clock, targets, track recorder,
 * settings, encrypted stores) and ViewModel factories. Retains only [Context.getApplicationContext]
 * so no Activity or View instance can ever be leaked.
 */
class AppContainer private constructor(
    private val appContext: Context,
) {
    val timeProvider: TimeProvider by lazy {
        SystemTimeProvider()
    }

    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository.getInstance(appContext)
    }

    val locationRepository: LocationRepository by lazy {
        AndroidLocationRepository(
            context = appContext,
            timeProvider = timeProvider,
            settingsRepository = settingsRepository,
        )
    }

    val headingRepository: HeadingRepository by lazy {
        AndroidHeadingRepository(
            context = appContext,
            settingsRepository = settingsRepository,
            locationRepository = locationRepository,
            timeProvider = timeProvider,
        )
    }

    val targetRepository: TargetRepository by lazy {
        TargetRepository()
    }

    val trackRecorder: TrackRecorder
        get() = BacktrackSessionManager.trackRecorder

    val waypointRepository: WaypointRepository by lazy {
        EncryptedFileWaypointRepository.getInstance(appContext)
    }

    val backtrackRepository: BacktrackRepository by lazy {
        EncryptedFileBacktrackRepository.getInstance(appContext)
    }

    val plannerRepository: PlannerRepository by lazy {
        EncryptedFilePlannerRepository.getInstance(appContext)
    }

    val birthdaySkyRepository: BirthdaySkyRepository by lazy {
        EncryptedFileBirthdaySkyRepository.getInstance(appContext)
    }

    val onlineVerificationEngine: OnlineVerificationEngine by lazy {
        OnlineVerificationEngine(
            httpClient = HttpsOnlineClient(),
            timeProvider = timeProvider,
        )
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
            birthdaySkyRepository = birthdaySkyRepository,
            trackRecorder = trackRecorder,
            onWidgetHeadingSaved = onWidgetHeadingSaved,
        )

    fun settingsViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        SettingsViewModel(settingsRepository)
    }

    fun tripViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        TripViewModel(com.compass.app.ui.trip.TripStateHolder(trackRecorder))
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

    fun birthdaySkyViewModelFactory(): ViewModelProvider.Factory = singleFactory {
        BirthdaySkyViewModel(birthdaySkyRepository, settingsRepository)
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
