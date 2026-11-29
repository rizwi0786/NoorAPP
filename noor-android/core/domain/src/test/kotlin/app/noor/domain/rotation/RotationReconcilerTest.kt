package app.noor.domain.rotation

import app.noor.domain.model.ContentRotationState
import app.noor.domain.model.RotationEventSource
import app.noor.domain.model.RotationInterval
import app.noor.domain.model.RotationTrigger
import app.noor.domain.rotation.RotationReconciler.Decision
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RotationReconcilerTest {

    private val hour = 3_600_000L
    private val t0 = 1_700_000_000_000L

    private fun decide(
        source: RotationEventSource,
        now: Long,
        state: ContentRotationState,
        trigger: RotationTrigger = RotationTrigger.EVERY_UNLOCK,
        interval: RotationInterval = RotationInterval.OFF,
    ) = RotationReconciler.decide(source, now, state, trigger, interval)

    @Test
    fun noActiveContent_alwaysRotatesInitial() {
        val d = decide(RotationEventSource.FOREGROUND_RECONCILE, t0, ContentRotationState(null, null, null))
        assertThat(d).isEqualTo(Decision.Rotate(RotationEventSource.INITIAL))
    }

    @Test
    fun unlock_rotates_butIsDebounced() {
        val state = ContentRotationState("a", t0, null)
        assertThat(decide(RotationEventSource.UNLOCK, t0 + 1_000, state)).isEqualTo(Decision.Skip)
        assertThat(decide(RotationEventSource.UNLOCK, t0 + 10_000, state)).isEqualTo(Decision.Rotate(RotationEventSource.UNLOCK))
    }

    @Test
    fun unlock_ignored_whenTriggerIsManualOrInterval() {
        val state = ContentRotationState("a", t0, null)
        assertThat(decide(RotationEventSource.UNLOCK, t0 + hour, state, RotationTrigger.MANUAL)).isEqualTo(Decision.Skip)
        assertThat(decide(RotationEventSource.UNLOCK, t0 + hour, state, RotationTrigger.INTERVAL)).isEqualTo(Decision.Skip)
    }

    @Test
    fun missedUnlocks_reconcileAtMostOnce() {
        // Unlock recorded at t0+5min but process died before rotation.
        val pending = ContentRotationState("a", t0, t0 + 5 * 60_000)
        val first = decide(RotationEventSource.FOREGROUND_RECONCILE, t0 + hour, pending)
        assertThat(first).isEqualTo(Decision.Rotate(RotationEventSource.FOREGROUND_RECONCILE))
        // After rotating, lastRotatedAt advances past pendingUnlockAt; next reconcile must not rotate again.
        val after = ContentRotationState("b", t0 + hour, t0 + 5 * 60_000)
        assertThat(decide(RotationEventSource.FOREGROUND_RECONCILE, t0 + hour + 1_000, after)).isEqualTo(Decision.Skip)
    }

    @Test
    fun foreground_withoutPendingOrInterval_skips() {
        val state = ContentRotationState("a", t0, null)
        assertThat(decide(RotationEventSource.FOREGROUND_RECONCILE, t0 + 10 * hour, state)).isEqualTo(Decision.Skip)
    }

    @Test
    fun fallbackInterval_rotatesOnReconcileAndSchedule() {
        val state = ContentRotationState("a", t0, null)
        val i = RotationInterval.HOURS_3
        assertThat(decide(RotationEventSource.SCHEDULED, t0 + 2 * hour, state, interval = i)).isEqualTo(Decision.Skip)
        assertThat(decide(RotationEventSource.SCHEDULED, t0 + 3 * hour, state, interval = i)).isEqualTo(Decision.Rotate(RotationEventSource.SCHEDULED))
        assertThat(decide(RotationEventSource.FOREGROUND_RECONCILE, t0 + 4 * hour, state, interval = i))
            .isEqualTo(Decision.Rotate(RotationEventSource.FOREGROUND_RECONCILE))
    }

    @Test
    fun manualTrigger_neverAutoRotates_butManualRequestDoes() {
        val state = ContentRotationState("a", t0, t0 + 1)
        assertThat(decide(RotationEventSource.SCHEDULED, t0 + 100 * hour, state, RotationTrigger.MANUAL, RotationInterval.HOUR_1)).isEqualTo(Decision.Skip)
        assertThat(decide(RotationEventSource.FOREGROUND_RECONCILE, t0 + 100 * hour, state, RotationTrigger.MANUAL, RotationInterval.HOUR_1)).isEqualTo(Decision.Skip)
        assertThat(decide(RotationEventSource.MANUAL, t0 + 1, state, RotationTrigger.MANUAL)).isEqualTo(Decision.Rotate(RotationEventSource.MANUAL))
    }
}
