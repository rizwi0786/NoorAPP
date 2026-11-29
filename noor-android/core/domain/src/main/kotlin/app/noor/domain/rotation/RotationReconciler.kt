package app.noor.domain.rotation

import app.noor.domain.model.ContentRotationState
import app.noor.domain.model.RotationEventSource
import app.noor.domain.model.RotationInterval
import app.noor.domain.model.RotationTrigger

/**
 * Decides whether a rotation should happen for a given signal (08 §2).
 *
 *  - Unlock delivery is best effort. A live receiver rotates directly (debounced).
 *  - If the process died after recording an unlock but before rotating, the next
 *    foreground reconcile performs **at most one** rotation — never a replay.
 *  - The optional fallback interval is honoured on reconcile and scheduled runs
 *    (WorkManager timing is inexact; we only check elapsed time).
 */
object RotationReconciler {

    /** Duplicate USER_PRESENT broadcasts can arrive in quick succession. */
    const val UNLOCK_DEBOUNCE_MS = 4_000L

    sealed interface Decision {
        data class Rotate(val source: RotationEventSource) : Decision
        data object Skip : Decision
    }

    fun decide(
        source: RotationEventSource,
        nowMillis: Long,
        state: ContentRotationState,
        trigger: RotationTrigger,
        fallbackInterval: RotationInterval,
    ): Decision {
        if (state.activeContentId == null) return Decision.Rotate(RotationEventSource.INITIAL)
        if (source == RotationEventSource.MANUAL) return Decision.Rotate(source)

        val last = state.lastRotatedAt ?: 0L
        val intervalMinutes = when (trigger) {
            RotationTrigger.INTERVAL -> fallbackInterval.minutes.takeIf { it > 0 } ?: RotationInterval.HOURS_3.minutes
            RotationTrigger.EVERY_UNLOCK -> fallbackInterval.minutes
            RotationTrigger.MANUAL -> 0L
        }
        val intervalElapsed = intervalMinutes > 0 && nowMillis - last >= intervalMinutes * 60_000

        return when (source) {
            RotationEventSource.UNLOCK -> when {
                trigger != RotationTrigger.EVERY_UNLOCK -> Decision.Skip
                nowMillis - last < UNLOCK_DEBOUNCE_MS -> Decision.Skip
                else -> Decision.Rotate(source)
            }
            RotationEventSource.FOREGROUND_RECONCILE -> {
                val pendingUnlock = trigger == RotationTrigger.EVERY_UNLOCK &&
                    state.pendingUnlockAt != null && state.pendingUnlockAt > last
                if (pendingUnlock || intervalElapsed) Decision.Rotate(source) else Decision.Skip
            }
            RotationEventSource.SCHEDULED -> if (intervalElapsed) Decision.Rotate(source) else Decision.Skip
            RotationEventSource.MANUAL, RotationEventSource.INITIAL -> Decision.Rotate(source)
        }
    }
}
