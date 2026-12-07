package app.noor.domain.prayer

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The direction of the Kaaba from a place: the first bearing of the shortest way over the globe. */
object Qibla {
    const val KAABA_LAT = 21.4225
    const val KAABA_LNG = 39.8262

    /** Degrees clockwise from true north, 0 until 360. */
    fun bearing(latitude: Double, longitude: Double): Double {
        val p1 = Math.toRadians(latitude)
        val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LNG - longitude)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /** How far to turn from [heading] to face [bearing]: -180 until 180, negative to the left. */
    fun turn(heading: Double, bearing: Double): Double = ((bearing - heading + 540.0) % 360.0) - 180.0
}
