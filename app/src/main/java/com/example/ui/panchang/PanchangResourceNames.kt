package com.example.ui.panchang

import android.content.Context
import com.example.R
import com.example.utils.ChoghadiyaQuality
import com.example.utils.ChoghadiyaType
import com.example.utils.Paksha
import com.example.utils.PanchangNamesLanguage
import com.example.utils.PrayerName

/**
 * Resolves localized English transliteration, Devanagari, or combined names
 * from Android string-array resources so every Panchang term supports localization.
 */
internal object PanchangResourceNames {

    private fun pick(
        en: String,
        hi: String,
        language: PanchangNamesLanguage,
    ): String = when (language) {
        PanchangNamesLanguage.ENGLISH -> en
        PanchangNamesLanguage.DEVANAGARI -> hi
        PanchangNamesLanguage.BOTH -> "$en ($hi)"
    }

    private fun arrayPick(
        context: Context,
        enRes: Int,
        hiRes: Int,
        zeroBasedIndex: Int,
        language: PanchangNamesLanguage,
    ): String {
        val enArr = context.resources.getStringArray(enRes)
        val hiArr = context.resources.getStringArray(hiRes)
        val safeIdx = zeroBasedIndex.coerceIn(0, (enArr.size - 1).coerceAtLeast(0))
        val en = enArr.getOrElse(safeIdx) { "" }
        val hi = hiArr.getOrElse(safeIdx) { en }
        return pick(en, hi, language)
    }

    fun tithiName(context: Context, tithi1To30: Int, language: PanchangNamesLanguage): String =
        arrayPick(context, R.array.panchang_tithi_names_en, R.array.panchang_tithi_names_hi, tithi1To30 - 1, language)

    fun pakshaName(context: Context, paksha: Paksha, language: PanchangNamesLanguage): String {
        val en = context.getString(if (paksha == Paksha.SHUKLA) R.string.panchang_paksha_shukla_en else R.string.panchang_paksha_krishna_en)
        val hi = context.getString(if (paksha == Paksha.SHUKLA) R.string.panchang_paksha_shukla_hi else R.string.panchang_paksha_krishna_hi)
        return pick(en, hi, language)
    }

    fun nakshatraName(context: Context, nakshatra1To27: Int, language: PanchangNamesLanguage): String =
        arrayPick(context, R.array.panchang_nakshatra_names_en, R.array.panchang_nakshatra_names_hi, nakshatra1To27 - 1, language)

    fun yogaName(context: Context, yoga1To27: Int, language: PanchangNamesLanguage): String =
        arrayPick(context, R.array.panchang_yoga_names_en, R.array.panchang_yoga_names_hi, yoga1To27 - 1, language)

    fun karanaName(context: Context, karanaType0To10: Int, language: PanchangNamesLanguage): String =
        arrayPick(context, R.array.panchang_karana_names_en, R.array.panchang_karana_names_hi, karanaType0To10, language)

    fun rashiName(context: Context, rashi0To11: Int, language: PanchangNamesLanguage): String =
        arrayPick(context, R.array.panchang_rashi_names_en, R.array.panchang_rashi_names_hi, rashi0To11, language)

    fun hinduMonthName(context: Context, month0To11: Int, language: PanchangNamesLanguage): String =
        arrayPick(context, R.array.panchang_month_names_en, R.array.panchang_month_names_hi, month0To11, language)

    fun varaName(context: Context, weekdaySunday1: Int, language: PanchangNamesLanguage): String =
        arrayPick(context, R.array.panchang_vara_names_en, R.array.panchang_vara_names_hi, weekdaySunday1 - 1, language)

    fun choghadiyaName(context: Context, type: ChoghadiyaType, language: PanchangNamesLanguage): String =
        arrayPick(context, R.array.panchang_choghadiya_names_en, R.array.panchang_choghadiya_names_hi, type.ordinal, language)

    fun choghadiyaQualityLabel(context: Context, quality: ChoghadiyaQuality): String = when (quality) {
        ChoghadiyaQuality.GOOD -> context.getString(R.string.choghadiya_quality_good)
        ChoghadiyaQuality.NEUTRAL -> context.getString(R.string.choghadiya_quality_neutral)
        ChoghadiyaQuality.AVOID -> context.getString(R.string.choghadiya_quality_avoid)
    }

    fun prayerLabel(context: Context, name: PrayerName, isJumuah: Boolean = false): String = when (name) {
        PrayerName.FAJR -> context.getString(R.string.namaz_fajr)
        PrayerName.SUNRISE -> context.getString(R.string.namaz_sunrise)
        PrayerName.DHUHR -> context.getString(if (isJumuah) R.string.namaz_jumuah else R.string.namaz_dhuhr)
        PrayerName.ASR -> context.getString(R.string.namaz_asr)
        PrayerName.MAGHRIB -> context.getString(R.string.namaz_maghrib)
        PrayerName.ISHA -> context.getString(R.string.namaz_isha)
    }
}
