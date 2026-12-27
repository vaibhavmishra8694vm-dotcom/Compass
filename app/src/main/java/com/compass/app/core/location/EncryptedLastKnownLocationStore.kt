package com.compass.app.core.location

import android.content.Context
import com.compass.app.data.AesGcmCryptoHelper
import com.compass.app.data.AndroidKeystoreKeyProvider
import com.compass.app.utils.AppErrorReporter
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Persists the last known GPS location in AES-256-GCM encrypted storage using a dedicated
 * AndroidKeyStore alias (`compass_last_known_location_aes_gcm_v1`), with transparent fallback
 * migration from the legacy shared alias (`compass_waypoints_aes_gcm_v1`).
 */
interface LastKnownLocationStore {
    fun load(): ActiveLocation?
    fun save(location: ActiveLocation)
    fun clear()
}

class InMemoryLastKnownLocationStore : LastKnownLocationStore {
    @Volatile
    private var saved: ActiveLocation? = null

    override fun load(): ActiveLocation? = saved

    override fun save(location: ActiveLocation) {
        saved = location.copy(source = LocationSource.LAST_KNOWN, quality = LocationQuality.WEAK)
    }

    override fun clear() {
        saved = null
    }
}

class EncryptedLastKnownLocationStore(
    private val file: File,
    private val crypto: AesGcmCryptoHelper,
    private val legacyCrypto: AesGcmCryptoHelper? = null,
) : LastKnownLocationStore {

    private val lock = Any()

    override fun load(): ActiveLocation? = synchronized(lock) {
        if (!file.exists()) return null
        val cipherBytes = runCatching { file.readBytes() }
            .onFailure { err -> AppErrorReporter.recordError("LastKnownLocationRead", err) }
            .getOrNull() ?: return null

        var migratedFromLegacy = false
        val plainBytes = runCatching {
            crypto.decrypt(cipherBytes)
        }.getOrElse {
            val legacy = legacyCrypto
            if (legacy != null) {
                runCatching {
                    legacy.decrypt(cipherBytes).also { migratedFromLegacy = true }
                }.getOrNull()
            } else {
                null
            }
        }

        if (plainBytes == null) {
            // Unreadable or generated with an invalidated key: purge stale cache quietly
            // so the user is not shown a permanent decryption banner on every launch.
            runCatching { file.delete() }
            return null
        }

        val loaded = runCatching {
            val plain = String(plainBytes, StandardCharsets.UTF_8)
            val json = JSONObject(plain)
            val lat = json.getDouble(KEY_LAT)
            val lon = json.getDouble(KEY_LON)
            val ts = json.getLong(KEY_TIMESTAMP)
            if (!LocationFixValidator.isCoordinateValid(lat, lon) || ts <= 0L) return null
            val alt = if (json.has(KEY_ALT) && !json.isNull(KEY_ALT)) {
                json.getDouble(KEY_ALT).takeIf { it.isFinite() }
            } else {
                null
            }
            val mslAlt = if (json.has(KEY_MSL_ALT) && !json.isNull(KEY_MSL_ALT)) {
                json.getDouble(KEY_MSL_ALT).takeIf { it.isFinite() }
            } else {
                null
            }
            val acc = if (json.has(KEY_ACC) && !json.isNull(KEY_ACC)) {
                json.getDouble(KEY_ACC).toFloat().takeIf { it.isFinite() && it > 0f }
            } else {
                null
            }
            val nearest = NearestCityLocator.findNearest(lat, lon)
            ActiveLocation(
                latitude = lat,
                longitude = lon,
                altitudeMeters = alt,
                mslAltitudeMeters = mslAlt,
                accuracyMeters = acc,
                timestampMillis = ts,
                source = LocationSource.LAST_KNOWN,
                nearestCityLabel = nearest?.displayLabel,
                nearestCityDistanceKm = nearest?.distanceKm,
                quality = LocationQuality.WEAK,
            )
        }.onFailure { err ->
            AppErrorReporter.recordError("LastKnownLocationRead", err)
        }.getOrNull()

        if (loaded != null && migratedFromLegacy) {
            save(loaded)
        }
        return loaded
    }

    override fun save(location: ActiveLocation) {
        synchronized(lock) {
            if (!LocationFixValidator.isCoordinateValid(location.latitude, location.longitude)) return
            runCatching {
                val json = JSONObject().apply {
                    put(KEY_LAT, location.latitude)
                    put(KEY_LON, location.longitude)
                    put(KEY_TIMESTAMP, location.timestampMillis)
                    if (location.altitudeMeters != null && location.altitudeMeters.isFinite()) {
                        put(KEY_ALT, location.altitudeMeters)
                    }
                    if (location.mslAltitudeMeters != null && location.mslAltitudeMeters.isFinite()) {
                        put(KEY_MSL_ALT, location.mslAltitudeMeters)
                    }
                    if (location.accuracyMeters != null && location.accuracyMeters.isFinite()) {
                        put(KEY_ACC, location.accuracyMeters.toDouble())
                    }
                }
                val encrypted = crypto.encrypt(json.toString().toByteArray(StandardCharsets.UTF_8))
                val temp = File(file.parentFile, "${file.name}.tmp")
                java.io.FileOutputStream(temp).use { out ->
                    out.write(encrypted)
                    out.flush()
                    out.fd.sync()
                }
                if (!temp.renameTo(file)) {
                    temp.delete()
                    error("Atomic rename failed for ${file.name}")
                }
            }.onFailure { err ->
                AppErrorReporter.recordError("LastKnownLocationWrite", err)
            }
        }
    }

    override fun clear() {
        synchronized(lock) {
            runCatching {
                if (file.exists()) file.delete()
            }.onFailure { err ->
                AppErrorReporter.recordError("LastKnownLocationClear", err)
            }
        }
    }

    companion object {
        private const val FILE_NAME = "last_known_location.enc"
        private const val KEYSTORE_ALIAS = "compass_last_known_location_aes_gcm_v1"
        private const val KEY_LAT = "lat"
        private const val KEY_LON = "lon"
        private const val KEY_ALT = "alt"
        private const val KEY_MSL_ALT = "msl_alt"
        private const val KEY_ACC = "acc"
        private const val KEY_TIMESTAMP = "ts"

        fun create(context: Context): EncryptedLastKnownLocationStore {
            val appCtx = context.applicationContext
            return EncryptedLastKnownLocationStore(
                file = File(appCtx.filesDir, FILE_NAME),
                crypto = AesGcmCryptoHelper(AndroidKeystoreKeyProvider(alias = KEYSTORE_ALIAS)),
                legacyCrypto = AesGcmCryptoHelper(AndroidKeystoreKeyProvider()),
            )
        }
    }
}
