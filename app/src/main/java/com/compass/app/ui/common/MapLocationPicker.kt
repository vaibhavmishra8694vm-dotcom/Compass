package com.compass.app.ui.common

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.AppContainer
import com.compass.app.BuildConfig
import com.compass.app.R
import com.compass.app.core.location.MapProviderResolver
import com.compass.app.core.location.PickedLocation
import com.compass.app.core.location.PickedLocationValidator
import com.compass.app.core.location.ResolvedMapProvider
import com.compass.app.data.AppSettings
import com.compass.app.ui.online.OnlineConsentDialog
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

private const val DEFAULT_MAP_LAT = 28.6139
private const val DEFAULT_MAP_LON = 77.2090
private const val DEFAULT_MAP_ZOOM = 13.0f

private data class GeocodedCandidate(
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
)

/**
 * Reusable "Choose on map" host that automatically enforces the user's online consent setting,
 * selects Google Maps Compose or OpenStreetMap (osmdroid) based on API key + user preference,
 * shows the one-time tile-privacy notice, and returns a validated [PickedLocation].
 */
@Composable
fun MapLocationPickerDialog(
    initialLatitude: Double? = null,
    initialLongitude: Double? = null,
    onDismiss: () -> Unit,
    onPicked: (PickedLocation) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = remember(context) { AppContainer.getInstance(context.applicationContext) }
    val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val activeLocation by container.locationRepository.activeLocation.collectAsStateWithLifecycle()

    val isOnlineReady = settings.onlineFeaturesEnabled && settings.onlineConsentAccepted
    if (!isOnlineReady) {
        OnlineConsentDialog(
            onAccept = {
                scope.launch {
                    container.settingsRepository.setOnlineConsentAccepted(true)
                    container.settingsRepository.setOnlineFeaturesEnabled(true)
                }
            },
            onDecline = onDismiss,
        )
        return
    }

    val startLat = initialLatitude?.takeIf { it.isFinite() && it in -90.0..90.0 }
        ?: activeLocation?.latitude?.takeIf { it.isFinite() && it in -90.0..90.0 }
        ?: DEFAULT_MAP_LAT
    val startLon = initialLongitude?.takeIf { it.isFinite() }?.let(PickedLocationValidator::normalizeLongitude)
        ?: activeLocation?.longitude?.takeIf { it.isFinite() }?.let(PickedLocationValidator::normalizeLongitude)
        ?: DEFAULT_MAP_LON

    val resolvedProvider = remember(settings.mapProviderPreference) {
        MapProviderResolver.resolve(
            preference = settings.mapProviderPreference,
            hasGoogleMapsKey = BuildConfig.HAS_GOOGLE_MAPS_KEY,
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = LocalSecureFlagPolicy.current,
        ),
    ) {
        MapLocationPickerContent(
            provider = resolvedProvider,
            initialLat = startLat,
            initialLon = startLon,
            myLocationLat = activeLocation?.latitude,
            myLocationLon = activeLocation?.longitude,
            showTilePrivacyNotice = !settings.hasSeenMapTilesNotice,
            onDismissTilePrivacyNotice = {
                scope.launch { container.settingsRepository.setHasSeenMapTilesNotice(true) }
            },
            onDismiss = onDismiss,
            onPicked = onPicked,
        )
    }
}

@Composable
private fun MapLocationPickerContent(
    provider: ResolvedMapProvider,
    initialLat: Double,
    initialLon: Double,
    myLocationLat: Double?,
    myLocationLon: Double?,
    showTilePrivacyNotice: Boolean,
    onDismissTilePrivacyNotice: () -> Unit,
    onDismiss: () -> Unit,
    onPicked: (PickedLocation) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var centerLat by remember(initialLat) { mutableDoubleStateOf(initialLat) }
    var centerLon by remember(initialLon) { mutableDoubleStateOf(initialLon) }
    var pickedName by remember { mutableStateOf<String?>(null) }
    var isSatellite by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<GeocodedCandidate>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }

    // Camera-move request token so Google & OSM map views animate/center reliably
    var moveRequest by remember { mutableStateOf<Triple<Double, Double, Int>?>(null) }
    var moveSeq by remember { mutableStateOf(0) }

    val searchEmptyMsg = stringResource(R.string.map_picker_search_empty)
    val searchFailedMsg = stringResource(R.string.map_picker_search_failed)

    fun moveMapTo(lat: Double, lon: Double, label: String? = null) {
        val normLon = PickedLocationValidator.normalizeLongitude(lon)
        centerLat = lat.coerceIn(-90.0, 90.0)
        centerLon = normLon
        pickedName = label
        moveSeq += 1
        moveRequest = Triple(centerLat, centerLon, moveSeq)
    }

    fun runSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty()) return
        scope.launch {
            isSearching = true
            searchError = null
            val outcome = geocodePlaceName(context, q)
            isSearching = false
            outcome.onSuccess { list ->
                searchResults = list
                if (list.isEmpty()) {
                    searchError = searchEmptyMsg
                }
            }.onFailure {
                searchResults = emptyList()
                searchError = searchFailedMsg
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("map_location_picker_dialog"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Map Layer (Google Maps Compose or OpenStreetMap osmdroid)
            when (provider) {
                ResolvedMapProvider.GOOGLE -> {
                    GoogleMapPickerLayer(
                        initialLat = initialLat,
                        initialLon = initialLon,
                        isSatellite = isSatellite,
                        moveRequest = moveRequest,
                        onCenterChanged = { lat, lon ->
                            centerLat = lat
                            centerLon = PickedLocationValidator.normalizeLongitude(lon)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                ResolvedMapProvider.OPENSTREETMAP -> {
                    OsmMapPickerLayer(
                        initialLat = initialLat,
                        initialLon = initialLon,
                        moveRequest = moveRequest,
                        onCenterChanged = { lat, lon ->
                            centerLat = lat
                            centerLon = PickedLocationValidator.normalizeLongitude(lon)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Fixed Center Pin
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .size(44.dp)
                        .padding(bottom = 14.dp),
                )
            }

            // Top Bar + Search + Optional One-Time Tile Notice
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("map_picker_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.map_picker_cancel),
                                )
                            }
                            Text(
                                text = stringResource(R.string.map_picker_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (provider == ResolvedMapProvider.GOOGLE) {
                                TextButton(
                                    onClick = { isSatellite = !isSatellite },
                                    modifier = Modifier.testTag("map_picker_layer_toggle"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Layers,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (isSatellite) {
                                            stringResource(R.string.map_picker_layer_map)
                                        } else {
                                            stringResource(R.string.map_picker_layer_satellite)
                                        },
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                searchError = null
                                if (it.isBlank()) searchResults = emptyList()
                            },
                            placeholder = { Text(stringResource(R.string.map_picker_search_hint)) },
                            singleLine = true,
                            trailingIcon = {
                                if (isSearching) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    IconButton(
                                        onClick = ::runSearch,
                                        modifier = Modifier.testTag("map_picker_search_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = stringResource(R.string.map_picker_search_cd),
                                        )
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("map_picker_search_input"),
                        )

                        searchError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }

                        if (searchResults.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp),
                            ) {
                                items(searchResults) { candidate ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                moveMapTo(candidate.latitude, candidate.longitude, candidate.title)
                                                searchResults = emptyList()
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = candidate.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (candidate.subtitle.isNotBlank()) {
                                            Text(
                                                text = candidate.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showTilePrivacyNotice) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.96f),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("map_picker_tile_notice"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.map_picker_tile_notice),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onDismissTilePrivacyNotice,
                                modifier = Modifier.testTag("map_picker_tile_notice_dismiss"),
                            ) {
                                Text(stringResource(R.string.map_picker_tile_notice_dismiss))
                            }
                        }
                    }
                }
            }

            // Bottom Controls: My Location FAB, OSM Attribution, Live Coordinates + Confirm/Cancel
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (provider == ResolvedMapProvider.OPENSTREETMAP) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier.testTag("map_picker_osm_attribution"),
                        ) {
                            Text(
                                text = stringResource(R.string.map_picker_osm_attribution),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    if (myLocationLat != null && myLocationLon != null) {
                        FloatingActionButton(
                            onClick = { moveMapTo(myLocationLat, myLocationLon, null) },
                            shape = CircleShape,
                            modifier = Modifier.testTag("map_picker_my_location_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = stringResource(R.string.map_picker_my_location_cd),
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (!pickedName.isNullOrBlank()) {
                                Text(
                                    text = pickedName.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.5f°, %.5f°",
                                    centerLat,
                                    PickedLocationValidator.normalizeLongitude(centerLon),
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("map_picker_live_coords"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("map_picker_cancel_button"),
                            ) {
                                Text(stringResource(R.string.map_picker_cancel))
                            }
                            Button(
                                onClick = {
                                    val valid = PickedLocationValidator.validateAndBuild(
                                        latitude = centerLat,
                                        longitude = centerLon,
                                        name = pickedName,
                                    )
                                    if (valid != null) {
                                        onPicked(valid)
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.2f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("map_picker_confirm_button"),
                            ) {
                                Text(stringResource(R.string.map_picker_confirm))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GoogleMapPickerLayer(
    initialLat: Double,
    initialLon: Double,
    isSatellite: Boolean,
    moveRequest: Triple<Double, Double, Int>?,
    onCenterChanged: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(initialLat, initialLon), DEFAULT_MAP_ZOOM)
    }

    LaunchedEffect(cameraPositionState.position.target) {
        val t = cameraPositionState.position.target
        onCenterChanged(t.latitude, t.longitude)
    }

    LaunchedEffect(moveRequest) {
        val req = moveRequest ?: return@LaunchedEffect
        cameraPositionState.animate(
            update = CameraUpdateFactory.newLatLngZoom(LatLng(req.first, req.second), 14f),
            durationMs = 350,
        )
    }

    GoogleMap(
        modifier = modifier.testTag("map_picker_google_view"),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            mapType = if (isSatellite) MapType.HYBRID else MapType.NORMAL,
            isMyLocationEnabled = false,
        ),
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            compassEnabled = true,
            myLocationButtonEnabled = false,
            mapToolbarEnabled = false,
        ),
        onMapClick = { latLng ->
            scope.launch {
                cameraPositionState.animate(
                    update = CameraUpdateFactory.newLatLng(latLng),
                    durationMs = 250,
                )
            }
        },
    )
}

@Composable
private fun OsmMapPickerLayer(
    initialLat: Double,
    initialLon: Double,
    moveRequest: Triple<Double, Double, Int>?,
    onCenterChanged: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember(context) {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = "CompassAndroid/${BuildConfig.VERSION_NAME}"
        cfg.osmdroidBasePath = File(context.cacheDir, "osmdroid")
        cfg.osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setBuiltInZoomControls(false)
            controller.setZoom(DEFAULT_MAP_ZOOM.toDouble())
            controller.setCenter(GeoPoint(initialLat, initialLon))

            addMapListener(
                object : MapListener {
                    override fun onScroll(event: ScrollEvent?): Boolean {
                        val c = mapCenter
                        onCenterChanged(c.latitude, c.longitude)
                        return false
                    }

                    override fun onZoom(event: ZoomEvent?): Boolean {
                        val c = mapCenter
                        onCenterChanged(c.latitude, c.longitude)
                        return false
                    }
                },
            )

            overlays.add(
                MapEventsOverlay(
                    object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            if (p != null) {
                                controller.animateTo(p)
                                onCenterChanged(p.latitude, p.longitude)
                            }
                            return true
                        }

                        override fun longPressHelper(p: GeoPoint?): Boolean = false
                    },
                ),
            )
        }
    }

    LaunchedEffect(moveRequest) {
        val req = moveRequest ?: return@LaunchedEffect
        mapView.controller.animateTo(GeoPoint(req.first, req.second), 14.0, 350L)
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.testTag("map_picker_osm_view"),
    )
}

private suspend fun geocodePlaceName(
    context: Context,
    query: String,
): Result<List<GeocodedCandidate>> = withContext(Dispatchers.IO) {
    runCatching {
        if (!Geocoder.isPresent()) {
            throw IllegalStateException("Geocoder unavailable")
        }
        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocationName(
                    query,
                    5,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(results: MutableList<Address>) {
                            if (cont.isActive) cont.resume(results.toList())
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    },
                )
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocationName(query, 5).orEmpty()
        }
        addresses.mapNotNull { addr ->
            val lat = addr.latitude
            val lon = addr.longitude
            if (!lat.isFinite() || !lon.isFinite()) return@mapNotNull null
            val title = listOfNotNull(
                addr.featureName?.takeIf { it.isNotBlank() && it != addr.countryName },
                addr.locality?.takeIf { it.isNotBlank() },
                addr.adminArea?.takeIf { it.isNotBlank() },
            ).distinct().firstOrNull() ?: addr.getAddressLine(0) ?: query
            val subtitle = listOfNotNull(
                addr.locality?.takeIf { it.isNotBlank() && it != title },
                addr.adminArea?.takeIf { it.isNotBlank() && it != title },
                addr.countryName?.takeIf { it.isNotBlank() && it != title },
            ).distinct().joinToString(", ")
            GeocodedCandidate(
                title = title,
                subtitle = subtitle,
                latitude = lat,
                longitude = PickedLocationValidator.normalizeLongitude(lon),
            )
        }
    }
}
