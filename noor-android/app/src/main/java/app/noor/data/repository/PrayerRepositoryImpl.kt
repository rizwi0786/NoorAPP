package app.noor.data.repository

import app.noor.data.db.PrayerAdjustmentEntity
import app.noor.data.db.PrayerDao
import app.noor.data.db.PrayerScheduleEntity
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.LocationSnapshot
import app.noor.domain.model.PrayerCalculationPreferences
import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PrayerTime
import app.noor.domain.prayer.PrayerTimeCalculator
import app.noor.domain.repository.PrayerRefreshReason
import app.noor.domain.repository.PrayerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class PrayerRepositoryImpl @Inject constructor(
    private val dao: PrayerDao,
    private val settings: SettingsRepository,
) : PrayerRepository {

    /** Emits the current local date for the given zone each minute; distinct, so only on rollover. */
    private fun dateTicker(): Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis() / 60_000)
            delay(60_000)
        }
    }

    private val adjustments: Flow<Map<PrayerName, Int>> = dao.observeAdjustments().map { list ->
        list.mapNotNull { e -> PrayerName.entries.firstOrNull { it.name == e.prayerName }?.let { it to e.offsetMinutes } }.toMap()
    }

    fun observeAdjustments(): Flow<Map<PrayerName, Int>> = adjustments

    override fun observeLocation(): Flow<LocationSnapshot?> = settings.settings.map { it.location }.distinctUntilChanged()

    override fun observeToday(): Flow<PrayerDaySchedule?> =
        combine(settings.settings, adjustments, dateTicker()) { s, adj, _ ->
            val loc = s.location ?: return@combine null
            val zone = zoneFor(loc)
            val prefs = PrayerCalculationPreferences(s.prayer.method, s.prayer.asrSchool, s.prayer.highLatitudeRule, adj)
            computeAndCache(LocalDate.now(zone), loc, zone, prefs)
        }.distinctUntilChanged { a, b -> a?.times == b?.times && a?.locationLabel == b?.locationLabel && a?.method == b?.method }
            .flowOn(Dispatchers.IO)

    override suspend fun schedule(date: LocalDate): PrayerDaySchedule? = withContext(Dispatchers.IO) {
        val s = settings.current()
        val loc = s.location ?: return@withContext null
        val adj = adjustments.first()
        val prefs = PrayerCalculationPreferences(s.prayer.method, s.prayer.asrSchool, s.prayer.highLatitudeRule, adj)
        computeAndCache(date, loc, zoneFor(loc), prefs)
    }

    override suspend fun sunTimes(date: LocalDate): PrayerTimeCalculator.SunTimes? {
        val loc = settings.current().location ?: return null
        return PrayerTimeCalculator.sunTimes(date, loc.latitude, loc.longitude, zoneFor(loc))
    }

    /** Pre-computes and caches the next 30 days so the schedule is available offline and for reminders. */
    override suspend fun refresh(reason: PrayerRefreshReason) = withContext(Dispatchers.IO) {
        val s = settings.current()
        val loc = s.location ?: return@withContext
        val zone = zoneFor(loc)
        val adj = adjustments.first()
        val prefs = PrayerCalculationPreferences(s.prayer.method, s.prayer.asrSchool, s.prayer.highLatitudeRule, adj)
        val today = LocalDate.now(zone)
        val rows = (0L until 30L).mapNotNull { d ->
            PrayerTimeCalculator.calculate(today.plusDays(d), loc.latitude, loc.longitude, zone, prefs, loc.label)?.toEntity(loc, prefs)
        }
        dao.upsert(rows)
        dao.pruneBefore(today.minusDays(2).toString())
    }

    override suspend fun setLocation(snapshot: LocationSnapshot) {
        settings.setLocation(snapshot.copy(latitude = round2(snapshot.latitude), longitude = round2(snapshot.longitude)))
        refresh(PrayerRefreshReason.LOCATION_CHANGED)
    }

    override suspend fun clearLocation() {
        settings.clearLocation()
        withContext(Dispatchers.IO) { dao.clear() }
    }

    suspend fun setAdjustment(prayer: PrayerName, minutes: Int) = withContext(Dispatchers.IO) {
        dao.upsertAdjustment(PrayerAdjustmentEntity(prayer.name, minutes.coerceIn(-60, 60)))
    }

    suspend fun resetAdjustments() = withContext(Dispatchers.IO) { dao.clearAdjustments() }

    /** Last cached schedule's computation time, for the "last updated" indicator. */
    suspend fun lastComputedAt(): Long? = withContext(Dispatchers.IO) { dao.latest()?.fetchedAt }

    private suspend fun computeAndCache(date: LocalDate, loc: LocationSnapshot, zone: ZoneId, prefs: PrayerCalculationPreferences): PrayerDaySchedule? {
        val id = cacheId(date, loc, zone, prefs)
        dao.byId(id)?.let { cached -> return cached.toDomain(zone, prefs) }
        val computed = PrayerTimeCalculator.calculate(date, loc.latitude, loc.longitude, zone, prefs, loc.label) ?: return null
        dao.upsert(listOf(computed.toEntity(loc, prefs)))
        return computed
    }

    private fun zoneFor(loc: LocationSnapshot): ZoneId =
        runCatching { ZoneId.of(loc.timezoneId) }.getOrElse { ZoneId.systemDefault() }

    private fun cacheId(date: LocalDate, loc: LocationSnapshot, zone: ZoneId, prefs: PrayerCalculationPreferences): String {
        // Adjustments are part of the key so changing an offset produces a fresh cached row.
        val adj = PrayerName.entries.joinToString(",") { (prefs.adjustments[it] ?: 0).toString() }
        return listOf(date, zone.id, PrayerTimeCalculator.PROVIDER_ID, prefs.method, prefs.asrSchool, prefs.highLatitudeRule, round2(loc.latitude), round2(loc.longitude), adj)
            .joinToString("|")
    }

    private fun PrayerDaySchedule.toEntity(loc: LocationSnapshot, prefs: PrayerCalculationPreferences) = PrayerScheduleEntity(
        id = cacheId(date, loc, zone, prefs),
        localDate = date.toString(),
        latitudeRounded = round2(loc.latitude),
        longitudeRounded = round2(loc.longitude),
        locationLabel = locationLabel,
        timezoneId = zone.id,
        provider = provider,
        calculationMethod = method.name,
        asrSchool = asrSchool.name,
        fajr = time(PrayerName.FAJR).toOffsetDateTime().toString(),
        sunrise = time(PrayerName.SUNRISE).toOffsetDateTime().toString(),
        dhuhr = time(PrayerName.DHUHR).toOffsetDateTime().toString(),
        asr = time(PrayerName.ASR).toOffsetDateTime().toString(),
        maghrib = time(PrayerName.MAGHRIB).toOffsetDateTime().toString(),
        isha = time(PrayerName.ISHA).toOffsetDateTime().toString(),
        fetchedAt = computedAt,
        isManualOverride = hasManualAdjustments,
    )

    private fun PrayerScheduleEntity.toDomain(zone: ZoneId, prefs: PrayerCalculationPreferences): PrayerDaySchedule {
        fun t(v: String) = ZonedDateTime.parse(v).withZoneSameInstant(zone)
        return PrayerDaySchedule(
            date = LocalDate.parse(localDate),
            zone = zone,
            times = listOf(
                PrayerTime(PrayerName.FAJR, t(fajr)),
                PrayerTime(PrayerName.SUNRISE, t(sunrise)),
                PrayerTime(PrayerName.DHUHR, t(dhuhr)),
                PrayerTime(PrayerName.ASR, t(asr)),
                PrayerTime(PrayerName.MAGHRIB, t(maghrib)),
                PrayerTime(PrayerName.ISHA, t(isha)),
            ),
            provider = provider,
            method = runCatching { CalculationMethod.valueOf(calculationMethod) }.getOrDefault(prefs.method),
            asrSchool = runCatching { AsrSchool.valueOf(asrSchool) }.getOrDefault(prefs.asrSchool),
            locationLabel = locationLabel,
            computedAt = fetchedAt,
            hasManualAdjustments = isManualOverride,
        )
    }

    companion object {
        fun round2(v: Double): Double = (v * 100).roundToInt() / 100.0
    }
}
