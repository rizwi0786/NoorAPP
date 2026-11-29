package app.noor.domain.model

enum class ClockStyle { DIGITAL, DIGITAL_STACKED, ANALOG, ANALOG_MINIMAL }

enum class ClockNumerals { LOCALE, LATIN, ARABIC_INDIC, EXTENDED_ARABIC_INDIC }

enum class ClockFont { MODERN, ELEGANT_SERIF, MONO, THIN }

enum class ClockAlignment { START, CENTER, END }

enum class ClockPosition { TOP, UPPER_THIRD, CENTER }

/** Palette indices into the design-system clock colour list. */
data class ClockPreferences(
    val style: ClockStyle = ClockStyle.DIGITAL,
    val use24Hour: Boolean? = null, // null = follow system
    val numerals: ClockNumerals = ClockNumerals.LOCALE,
    val font: ClockFont = ClockFont.ELEGANT_SERIF,
    val sizeScale: Float = 1f, // 0.7 .. 1.4
    val weight: Int = 400, // 200..800
    val colorIndex: Int = 0,
    val alignment: ClockAlignment = ClockAlignment.CENTER,
    val position: ClockPosition = ClockPosition.UPPER_THIRD,
    val showDate: Boolean = true,
    val showWeekday: Boolean = true,
    val showHijriDate: Boolean = true,
    val showSeconds: Boolean = false,
    /**
     * Hijri date correction in days (−2…+2). The calculated Umm al-Qura date can differ from the
     * locally announced date (moon sighting), e.g. often 1 day behind in South Asia.
     */
    val hijriOffsetDays: Int = 0,
    val hijriCalendar: app.noor.domain.hijri.HijriCalendar = app.noor.domain.hijri.HijriCalendar.UMM_AL_QURA,
)

/** Digit transliteration for locale-aware numerals. Pure presentation. */
object Numerals {
    private const val ARABIC_INDIC = "٠١٢٣٤٥٦٧٨٩"
    private const val EXTENDED_ARABIC_INDIC = "۰۱۲۳۴۵۶۷۸۹"

    fun apply(text: String, numerals: ClockNumerals, languageCode: String): String {
        val target = when (numerals) {
            ClockNumerals.LATIN -> return text
            ClockNumerals.ARABIC_INDIC -> ARABIC_INDIC
            ClockNumerals.EXTENDED_ARABIC_INDIC -> EXTENDED_ARABIC_INDIC
            ClockNumerals.LOCALE -> when (languageCode) {
                "ar" -> ARABIC_INDIC
                "ur" -> EXTENDED_ARABIC_INDIC
                else -> return text
            }
        }
        val sb = StringBuilder(text.length)
        for (c in text) sb.append(if (c in '0'..'9') target[c - '0'] else c)
        return sb.toString()
    }
}
