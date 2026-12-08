package com.compass.app.core.time

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.TimeZone

/**
 * Single clock abstraction shared by Sky Map, Birthday Sky, Panchang, Namaz, Planner,
 * Location staleness checks, and Widget summaries. Supports optional time-travel offset
 * and deterministic injection in unit tests.
 */
interface TimeProvider {
    val timeTravelOffsetMillis: StateFlow<Long>
    fun nowMillis(): Long
    fun realNowMillis(): Long
    fun timeZone(): TimeZone
    fun setTimeTravelOffsetMillis(offsetMillis: Long)
    fun shiftTimeTravelBy(deltaMillis: Long)
    fun resetTimeTravel()
}

class SystemTimeProvider(
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val timeZoneProvider: () -> TimeZone = TimeZone::getDefault,
) : TimeProvider {

    private val _timeTravelOffsetMillis = MutableStateFlow(0L)
    override val timeTravelOffsetMillis: StateFlow<Long> = _timeTravelOffsetMillis.asStateFlow()

    override fun nowMillis(): Long = clockMillis() + _timeTravelOffsetMillis.value

    override fun realNowMillis(): Long = clockMillis()

    override fun timeZone(): TimeZone = timeZoneProvider()

    override fun setTimeTravelOffsetMillis(offsetMillis: Long) {
        _timeTravelOffsetMillis.value = offsetMillis
    }

    override fun shiftTimeTravelBy(deltaMillis: Long) {
        _timeTravelOffsetMillis.value = _timeTravelOffsetMillis.value + deltaMillis
    }

    override fun resetTimeTravel() {
        _timeTravelOffsetMillis.value = 0L
    }
}

/**
 * Deterministic test clock with mutable epoch time and optional time-travel offset.
 */
class FixedTimeProvider(
    private var fixedEpochMillis: Long,
    private val fixedTimeZone: TimeZone = TimeZone.getTimeZone("UTC"),
) : TimeProvider {

    private val _timeTravelOffsetMillis = MutableStateFlow(0L)
    override val timeTravelOffsetMillis: StateFlow<Long> = _timeTravelOffsetMillis.asStateFlow()

    fun setFixedNowMillis(epochMillis: Long) {
        fixedEpochMillis = epochMillis
    }

    fun advanceBy(deltaMillis: Long) {
        fixedEpochMillis += deltaMillis
    }

    override fun nowMillis(): Long = fixedEpochMillis + _timeTravelOffsetMillis.value

    override fun realNowMillis(): Long = fixedEpochMillis

    override fun timeZone(): TimeZone = fixedTimeZone

    override fun setTimeTravelOffsetMillis(offsetMillis: Long) {
        _timeTravelOffsetMillis.value = offsetMillis
    }

    override fun shiftTimeTravelBy(deltaMillis: Long) {
        _timeTravelOffsetMillis.value = _timeTravelOffsetMillis.value + deltaMillis
    }

    override fun resetTimeTravel() {
        _timeTravelOffsetMillis.value = 0L
    }
}
