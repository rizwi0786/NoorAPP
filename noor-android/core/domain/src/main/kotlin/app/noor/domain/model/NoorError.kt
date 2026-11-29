package app.noor.domain.model

/** Explicit failure model (03_SYSTEM_ARCHITECTURE §8). */
sealed interface NoorError {
    data object PermissionDenied : NoorError
    data object LocationUnavailable : NoorError
    data object NetworkUnavailable : NoorError
    data class ProviderRateLimited(val retryAfterSeconds: Long?) : NoorError
    data object ContentNotVerified : NoorError
    data class WallpaperDestinationUnsupported(val destination: WallpaperDestination) : NoorError
    data class WallpaperApplyFailed(val message: String?) : NoorError
    data object AodUnsupported : NoorError
    data class DatabaseFailure(val message: String?) : NoorError
}

sealed interface NoorResult<out T> {
    data class Ok<T>(val value: T) : NoorResult<T>
    data class Err(val error: NoorError) : NoorResult<Nothing>
}
