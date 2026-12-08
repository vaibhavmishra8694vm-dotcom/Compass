package com.compass.app.utils

import androidx.compose.runtime.Immutable

enum class AyanamsaSystem {
    LAHIRI,
    RAMAN,
    KP,
    TRUE_CHITRA,
}

enum class HinduMonthSystem {
    AMANTA,
    PURNIMANTA,
}

enum class HinduYearSystem {
    CHAITRADI,
    KARTIKADI_GUJARATI,
}

enum class PanchangNamesLanguage {
    ENGLISH,
    DEVANAGARI,
    BOTH,
}

enum class Paksha {
    SHUKLA,
    KRISHNA,
}

enum class ChoghadiyaType(val quality: ChoghadiyaQuality) {
    AMRIT(ChoghadiyaQuality.GOOD),
    SHUBH(ChoghadiyaQuality.GOOD),
    LABH(ChoghadiyaQuality.GOOD),
    CHAR(ChoghadiyaQuality.NEUTRAL),
    UDVEG(ChoghadiyaQuality.AVOID),
    ROG(ChoghadiyaQuality.AVOID),
    KAAL(ChoghadiyaQuality.AVOID),
}

enum class ChoghadiyaQuality {
    GOOD,
    NEUTRAL,
    AVOID,
}

@Immutable
data class PanchangSpan(
    val index: Int, // 1-based for tithi/nakshatra/yoga/karana position
    val extraIndex: Int = 0, // e.g., pada (1..4) or karana type (0..10)
    val startMillis: Long,
    val endMillis: Long,
)

@Immutable
data class TimePeriod(
    val startMillis: Long,
    val endMillis: Long,
) {
    fun contains(timeMillis: Long): Boolean = timeMillis in startMillis..<endMillis
}

@Immutable
data class ChoghadiyaSlot(
    val type: ChoghadiyaType,
    val isDaytime: Boolean,
    val indexInHalf: Int, // 0..7
    val startMillis: Long,
    val endMillis: Long,
) {
    fun contains(timeMillis: Long): Boolean = timeMillis in startMillis..<endMillis
}

@Immutable
data class MuhuratSummary(
    val weekdaySunday1: Int, // Calendar.SUNDAY=1 .. Calendar.SATURDAY=7
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val nextSunriseMillis: Long?,
    val isPolarCondition: Boolean,
    val rahuKaal: TimePeriod?,
    val yamaganda: TimePeriod?,
    val gulikaKaal: TimePeriod?,
    val abhijitMuhurat: TimePeriod?,
    val isAbhijitWednesdayCaution: Boolean,
    val brahmaMuhurta: TimePeriod?,
    val dayChoghadiyas: List<ChoghadiyaSlot>,
    val nightChoghadiyas: List<ChoghadiyaSlot>,
)

@Immutable
data class SankrantiEvent(
    val rashiIndex: Int, // 0..11 (Mesha..Meena)
    val timeMillis: Long,
)

@Immutable
data class HinduCalendarDate(
    val monthIndex: Int?, // 0=Chaitra .. 11=Phalguna, null if cannot be derived reliably
    val amantaMonthIndex: Int?,
    val purnimantaMonthIndex: Int?,
    val isAdhika: Boolean,
    val paksha: Paksha,
    val tithiInPaksha: Int, // 1..15
    val vikramSamvat: Int,
    val shakaYear: Int,
)

@Immutable
data class DailyPanchang(
    val localYear: Int,
    val localMonth1Based: Int,
    val localDay: Int,
    val weekdaySunday1: Int,
    val prevSunriseMillis: Long?,
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val nextSunriseMillis: Long?,
    val solarNoonMillis: Long,
    val localMidnightMillis: Long,
    val moonriseMillis: Long?,
    val moonsetMillis: Long?,
    val dayLengthMillis: Long?,
    val isPolarCondition: Boolean,
    val udayaTithi: PanchangSpan,
    val dayTithis: List<PanchangSpan>,
    val udayaNakshatra: PanchangSpan,
    val dayNakshatras: List<PanchangSpan>,
    val udayaYoga: PanchangSpan,
    val dayYogas: List<PanchangSpan>,
    val sunriseKarana: PanchangSpan,
    val nextKarana: PanchangSpan,
    val dayKaranas: List<PanchangSpan>,
    val moonRashiIndex: Int, // 0..11
    val sunRashiIndex: Int, // 0..11
    val chandraVasa: ChandraVasaInfo,
    val nextSankranti: SankrantiEvent,
    val moonIllumination: Double,
    val moonPhaseFraction: Double,
    val moonPhaseName: String,
    val hinduDate: HinduCalendarDate,
    val muhurat: MuhuratSummary,
)

@Immutable
data class CalendarDayBadgeSummary(
    val year: Int,
    val month1Based: Int,
    val day: Int,
    val udayaTithiNumber: Int, // 1..30
    val udayaNakshatraIndex: Int, // 1..27
    val moonPhaseFraction: Double,
    val isEkadashi: Boolean,
    val isPurnima: Boolean,
    val isAmavasya: Boolean,
    val isPradosh: Boolean,
    val isChaturthi: Boolean,
    val isAshtami: Boolean,
    val isSankranti: Boolean,
)
