package app.noor.ui.navigation

import android.content.Intent
import android.net.Uri

/**
 * Links from the home-screen widgets into the app: noor://open/<route>. They are only ever sent as
 * explicit intents to MainActivity (nothing is registered for the scheme), and only the screens
 * listed here are accepted, whoever sends them.
 */
object DeepLinks {
    private const val SCHEME = "noor"
    private const val HOST = "open"
    private val screens = setOf(Routes.HOME, Routes.PRAYER, Routes.REMINDERS, Routes.NAMES, Routes.WIDGETS)
    private val reminder = Regex("reminder/[A-Za-z0-9_-]{1,64}")

    fun uri(route: String): Uri = Uri.parse("$SCHEME://$HOST/$route")

    /** The route [intent] asks for, or null. */
    fun route(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        if (uri.scheme != SCHEME || uri.host != HOST) return null
        return uri.path.orEmpty().trim('/').takeIf { it in screens || reminder.matches(it) }
    }
}
