package app.noor.platform.maps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

/**
 * Opens turn-by-turn directions in the user's maps app (Google Maps when installed, otherwise the
 * browser) from the current location to a place. No API key or SDK needed. When a Google Places
 * source is added, pass its place id for an exact match on Google's side.
 */
object Directions {
    /** Walk when it is close, drive otherwise. */
    fun travelMode(distanceMeters: Double): String = if (distanceMeters <= 1_500) "walking" else "driving"

    fun go(context: Context, latitude: Double, longitude: Double, distanceMeters: Double, googlePlaceId: String? = null) {
        val url = buildString {
            append("https://www.google.com/maps/dir/?api=1&destination=")
            append(String.format(Locale.US, "%.6f,%.6f", latitude, longitude))
            append("&travelmode=").append(travelMode(distanceMeters))
            if (googlePlaceId != null) append("&destination_place_id=").append(Uri.encode(googlePlaceId))
        }
        open(context, Uri.parse(url)) || open(context, geo(latitude, longitude, null))
    }

    /** Shows the place on a map (any maps app). */
    fun show(context: Context, latitude: Double, longitude: Double, label: String?) {
        open(context, geo(latitude, longitude, label)) ||
            open(context, Uri.parse(String.format(Locale.US, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f", latitude, longitude)))
    }

    private fun geo(lat: Double, lng: Double, label: String?): Uri {
        val ll = String.format(Locale.US, "%.6f,%.6f", lat, lng)
        return Uri.parse("geo:$ll?q=" + Uri.encode(if (label != null) "$ll($label)" else ll))
    }

    private fun open(context: Context, uri: Uri): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
