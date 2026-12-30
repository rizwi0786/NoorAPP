package app.noor.domain.model

enum class AppLanguage(val tag: String?) { SYSTEM(null), ARABIC("ar"), ENGLISH("en"), URDU("ur") }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class RotationTrigger { EVERY_UNLOCK, INTERVAL, MANUAL }

enum class RotationInterval(val minutes: Long) {
    OFF(0), HOUR_1(60), HOURS_3(180), HOURS_6(360), DAILY(1440)
}

/** Why a rotation was requested — persisted in history. */
enum class RotationEventSource { UNLOCK, FOREGROUND_RECONCILE, SCHEDULED, MANUAL, INITIAL }

/**
 * Longest reminder to rotate onto the lock screen. Limits are in characters of the longest of
 * Arabic / translation. Hadith get a higher limit because translations include the narrator intro.
 * Text is never truncated; longer items are simply not chosen (still available in the library).
 */
enum class ReminderLength(val quranMax: Int?, val hadithMax: Int?) {
    SHORT(160, 280), MEDIUM(320, 450), ANY(null, null);

    fun accepts(type: ContentType, length: Int): Boolean {
        val max = if (type == ContentType.QURAN) quranMax else hadithMax
        return max == null || length <= max
    }
}

data class ContentSelectionPreferences(
    val filter: ContentFilter = ContentFilter.COMBINED,
    val translationLanguage: ContentLanguage = ContentLanguage.ENGLISH,
    val showArabic: Boolean = true,
    val trigger: RotationTrigger = RotationTrigger.EVERY_UNLOCK,
    val fallbackInterval: RotationInterval = RotationInterval.HOURS_3,
    val avoidRecentCount: Int = 50,
    val favouritesOnly: Boolean = false,
    val excludedCategoryIds: Set<String> = emptySet(),
    val maxLength: ReminderLength = ReminderLength.SHORT,
)

data class ContentRotationState(
    val activeContentId: String?,
    val lastRotatedAt: Long?,
    /** Set by the unlock receiver; cleared once a rotation is performed. */
    val pendingUnlockAt: Long?,
)

data class PreviewElements(
    val showClock: Boolean = true,
    val showReminder: Boolean = true,
    val showPrayer: Boolean = true,
    val showSafeArea: Boolean = false,
)

/** Which clock the Night Clock shows. AUTO: digital upright, analog when the phone lies sideways. */
enum class NightClockMode { AUTO, DIGITAL, ANALOG }

/** Night Clock digital faces. Stored by name: never rename, only add. */
enum class NightDigitalStyle { THIN, BOLD, ELEGANT, STACKED, OUTLINE }

/** Night Clock analog dials. Stored by name: never rename, only add. */
enum class NightDialStyle { ISLAMIC, KHATAM, NUMERALS, MINIMAL }

/** Night Clock colours. RED keeps every lit pixel red, which is easiest on eyes used to the dark. */
enum class NightColor { GOLD, IVORY, EMERALD, SKY, ROSE, RED }

enum class NightClockSize(val scale: Float) { SMALL(0.85f), MEDIUM(1f), LARGE(1.15f) }

data class AodPreferences(
    val amoledBlack: Boolean = true,
    val showHijri: Boolean = false,
    /** Weekday and date under the clock. */
    val showDate: Boolean = true,
    val showReminder: Boolean = true,
    val showNextPrayer: Boolean = true,
    /** Night Clock: one of the 99 Names of Allah, changing every hour. */
    val showNames: Boolean = true,
    val mode: NightClockMode = NightClockMode.AUTO,
    val digitalStyle: NightDigitalStyle = NightDigitalStyle.THIN,
    val dialStyle: NightDialStyle = NightDialStyle.ISLAMIC,
    val color: NightColor = NightColor.GOLD,
    val size: NightClockSize = NightClockSize.MEDIUM,
    /** Night Clock analog dial: a smoothly sweeping seconds hand. */
    val secondsHand: Boolean = true,
    /** Screensaver while charging: stay at the phone's brightness. Off lets the phone dim it after a few seconds. */
    val dreamBright: Boolean = true,
    /** A small battery level on the Night Clock. */
    val showBattery: Boolean = true,
)
