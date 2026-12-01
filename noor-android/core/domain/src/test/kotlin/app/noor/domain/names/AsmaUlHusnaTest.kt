package app.noor.domain.names

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AsmaUlHusnaTest {
    @Test fun exactly99_numberedInOrder_unique() {
        val all = AsmaUlHusna.all
        assertThat(all).hasSize(99)
        assertThat(all.map { it.number }).isEqualTo((1..99).toList())
        assertThat(all.map { it.arabic }.toSet()).hasSize(99)
        assertThat(all.first().transliteration).isEqualTo("Ar-Rahman")
        assertThat(all.last().transliteration).isEqualTo("As-Sabur")
        all.forEach { assertThat(it.english).isNotEmpty(); assertThat(it.urdu).isNotEmpty() }
    }

    @Test fun rotation_cyclesThroughAllNames() {
        assertThat(AsmaUlHusna.forEpochMinute(0).number).isEqualTo(1)
        assertThat(AsmaUlHusna.forEpochMinute(60).number).isEqualTo(2)
        assertThat(AsmaUlHusna.forEpochMinute(99L * 60).number).isEqualTo(1)
        assertThat(AsmaUlHusna.forEpochDay(-1).number).isEqualTo(99)
        assertThat(AsmaUlHusna.forEpochDay(98).number).isEqualTo(99)
    }
}
