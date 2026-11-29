package app.noor.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NumeralsTest {
    @Test fun latinIsUnchanged() = assertThat(Numerals.apply("12:45", ClockNumerals.LATIN, "ar")).isEqualTo("12:45")
    @Test fun arabicIndic() = assertThat(Numerals.apply("12:45", ClockNumerals.ARABIC_INDIC, "en")).isEqualTo("١٢:٤٥")
    @Test fun localeArabic() = assertThat(Numerals.apply("09", ClockNumerals.LOCALE, "ar")).isEqualTo("٠٩")
    @Test fun localeUrdu() = assertThat(Numerals.apply("09", ClockNumerals.LOCALE, "ur")).isEqualTo("۰۹")
    @Test fun localeEnglish() = assertThat(Numerals.apply("09", ClockNumerals.LOCALE, "en")).isEqualTo("09")

    @Test
    fun destinationTargets() {
        assertThat(WallpaperDestination.BOTH.targets).containsExactly(WallpaperDestination.LOCK, WallpaperDestination.HOME)
        assertThat(WallpaperDestination.LOCK.targets).containsExactly(WallpaperDestination.LOCK)
        assertThat(WallpaperDestination.HOME.targets).containsExactly(WallpaperDestination.HOME)
    }
}
