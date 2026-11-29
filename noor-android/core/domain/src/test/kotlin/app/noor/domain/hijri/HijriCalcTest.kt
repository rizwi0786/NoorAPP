package app.noor.domain.hijri

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

class HijriCalcTest {
    // Expected values cross-checked against AlAdhan gToH (calendarMethod=MATHEMATICAL / UAQ) on 2026-11-29.
    @Test fun tabular_matchesMathematicalReference() {
        assertThat(HijriCalc.tabular(LocalDate.of(2026, 11, 29))).isEqualTo(HijriDay(18, 6, 1448))
        assertThat(HijriCalc.tabular(LocalDate.of(2026, 2, 18))).isEqualTo(HijriDay(1, 9, 1447))
        assertThat(HijriCalc.tabular(LocalDate.of(2025, 3, 1))).isEqualTo(HijriDay(1, 9, 1446))
    }

    @Test fun ummAlQura_matchesReference() {
        assertThat(HijriCalc.ummAlQura(LocalDate.of(2026, 11, 29))).isEqualTo(HijriDay(19, 6, 1448))
    }

    @Test fun tabular_isContinuousDayToDay() {
        var d = LocalDate.of(2020, 1, 1)
        var prev = HijriCalc.tabular(d)
        repeat(3000) {
            d = d.plusDays(1)
            val cur = HijriCalc.tabular(d)
            val advancedDay = cur.day == prev.day + 1 && cur.month == prev.month && cur.year == prev.year
            val newMonth = cur.day == 1 && (cur.month == prev.month + 1 || (cur.month == 1 && prev.month == 12 && cur.year == prev.year + 1))
            assertThat(advancedDay || newMonth).isTrue()
            assertThat(prev.day).isAtMost(30)
            prev = cur
        }
    }

    @Test fun onlyOnlineCalendarsNeedSync() {
        assertThat(HijriCalendar.UMM_AL_QURA.needsSync).isFalse()
        assertThat(HijriCalendar.MATHEMATICAL.needsSync).isFalse()
        assertThat(HijriCalendar.SAUDI_ANNOUNCED.needsSync).isTrue()
        assertThat(HijriCalendar.UNIFIED.needsSync).isTrue()
    }
}
