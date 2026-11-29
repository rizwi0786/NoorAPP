package app.noor.platform.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import app.noor.domain.model.LocationMode
import app.noor.domain.model.LocationSnapshot
import app.noor.domain.model.NoorError
import app.noor.domain.model.NoorResult
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** One-shot foreground location (08 §5). Never requests background location; never runs continuously. */
interface LocationDataSource {
    fun hasForegroundPermission(): Boolean
    fun hasPrecisePermission(): Boolean
    suspend fun currentLocation(): NoorResult<LocationSnapshot>
}

@Singleton
class FusedLocationDataSource @Inject constructor(@ApplicationContext private val context: Context) : LocationDataSource {

    override fun hasForegroundPermission(): Boolean =
        granted(Manifest.permission.ACCESS_COARSE_LOCATION) || granted(Manifest.permission.ACCESS_FINE_LOCATION)

    override fun hasPrecisePermission(): Boolean = granted(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // checked in hasForegroundPermission()
    override suspend fun currentLocation(): NoorResult<LocationSnapshot> {
        if (!hasForegroundPermission()) return NoorResult.Err(NoorError.PermissionDenied)
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS) {
            return NoorResult.Err(NoorError.LocationUnavailable)
        }
        val client = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder()
            // Balanced power is sufficient for prayer times and works with approximate permission.
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(30 * 60_000L)
            .build()
        val location = try {
            withTimeoutOrNull(15_000) { client.getCurrentLocation(request, cts.token).await() }
                ?: client.lastLocation.await()
        } catch (e: SecurityException) {
            return NoorResult.Err(NoorError.PermissionDenied)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            cts.cancel()
        }
        location ?: return NoorResult.Err(NoorError.LocationUnavailable)

        val near = Cities.nearest(location.latitude, location.longitude)
        val label = near?.label ?: String.format(Locale.US, "%.2f°, %.2f°", location.latitude, location.longitude)
        return NoorResult.Ok(
            LocationSnapshot(
                latitude = location.latitude,
                longitude = location.longitude,
                label = label,
                // Device fixes follow the device timezone (handles travel + DST correctly).
                timezoneId = ZoneId.systemDefault().id,
                mode = LocationMode.DEVICE,
                capturedAt = System.currentTimeMillis(),
            ),
        )
    }
}
