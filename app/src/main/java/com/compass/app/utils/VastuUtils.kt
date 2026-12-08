package com.compass.app.utils

/**
 * 8-sector Vastu Shastra / directional zone model (45° per sector, clockwise from True/Active North).
 */
enum class VastuZone(
    val shortLabel: String,
    val centerDegrees: Float,
) {
    NORTH(shortLabel = "N", centerDegrees = 0f),
    NORTHEAST(shortLabel = "NE", centerDegrees = 45f),
    EAST(shortLabel = "E", centerDegrees = 90f),
    SOUTHEAST(shortLabel = "SE", centerDegrees = 135f),
    SOUTH(shortLabel = "S", centerDegrees = 180f),
    SOUTHWEST(shortLabel = "SW", centerDegrees = 225f),
    WEST(shortLabel = "W", centerDegrees = 270f),
    NORTHWEST(shortLabel = "NW", centerDegrees = 315f),
}

/**
 * Pure directional zoning helpers for the 8 Vastu 45° sectors (N, NE, E, SE, S, SW, W, NW).
 */
object VastuUtils {

    private const val SECTOR_WIDTH_DEG = 45f
    private const val HALF_SECTOR_DEG = 22.5f

    /**
     * Maps any [headingDegrees] (including negative or >= 360° values) to its 45° [VastuZone].
     * Each zone covers `[center - 22.5°, center + 22.5°)`, e.g. North spans `[337.5°, 22.5°)`.
     */
    fun zoneForHeading(headingDegrees: Float): VastuZone {
        val normalized = DirectionUtils.normalizeAngle(headingDegrees)
        val shifted = DirectionUtils.normalizeAngle(normalized + HALF_SECTOR_DEG)
        val index = (shifted / SECTOR_WIDTH_DEG).toInt() % VastuZone.entries.size
        return VastuZone.entries[index]
    }

    /**
     * Returns the starting clockwise angle (0°..360°) of [zone]'s 45° dial sector.
     */
    fun sectorStartDegrees(zone: VastuZone): Float =
        DirectionUtils.normalizeAngle(zone.centerDegrees - HALF_SECTOR_DEG)
}
