package app.fitdash.health

import android.content.Context
import android.util.Log
import android.content.pm.PackageManager
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import app.fitdash.BuildConfig
import app.fitdash.metrics.Tuning
import app.fitdash.settings.LoggedWorkout
import app.fitdash.settings.NutrientKind
import app.fitdash.metrics.exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlin.reflect.KClass

const val HISTORY_PERMISSION = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
const val BACKGROUND_PERMISSION = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

// Large, high-frequency types only ever read for the last 30 days, even with the history permission.
private val SHORT_WINDOW_TYPES: Set<KClass<out Record>> = setOf(HeartRateRecord::class, PowerRecord::class, SpeedRecord::class)

// Health Connect sums these per day and per workout; their raw records (one a minute from most watches) are never read.
private val VOLUME_TYPES: Set<KClass<out Record>> =
    setOf(StepsRecord::class, DistanceRecord::class, TotalCaloriesBurnedRecord::class) + GENERIC_TYPES.filter { it.dailyTotal != null }.map { it.type }

data class NudgeInputs(val waterLiters: Double, val stepsLastHour: Long, val latestSteps: Instant?)

class HealthReader(private val context: Context) : HealthSource {
    private val client by lazy { HealthConnectClient.getOrCreate(context) }
    private val readRefused = AtomicBoolean()

    private val declared: Set<String> = run {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }
        info.requestedPermissions.orEmpty().toSet()
    }

    private val types = ALL_TYPES.filter { HealthPermission.getReadPermission(it.type) in declared }

    private val writeWater = HealthPermission.getWritePermission(HydrationRecord::class)
    private val writeHeight = HealthPermission.getWritePermission(HeightRecord::class)
    private val writeSteps = HealthPermission.getWritePermission(StepsRecord::class)
    private val writeSleep = HealthPermission.getWritePermission(SleepSessionRecord::class)
    private val writeExercise = HealthPermission.getWritePermission(ExerciseSessionRecord::class)
    private val writeNutrition = HealthPermission.getWritePermission(NutritionRecord::class)
    private val history = HISTORY_PERMISSION.takeIf { it in declared }

    override val allPermissions: Set<String> =
        types.map { HealthPermission.getReadPermission(it.type) }.toSet() + writeWater + writeHeight + writeSteps + writeSleep + writeExercise + listOfNotNull(history) +
            listOfNotNull(writeNutrition.takeIf { BuildConfig.FLAVOR != "play" })

    override val historyPermission: String? get() = history

    override suspend fun backgroundPermission(): String? {
        if (BACKGROUND_PERMISSION !in declared) return null
        val status = runCatching { client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) }.getOrNull()
        return BACKGROUND_PERMISSION.takeIf { status == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE }
    }

    override fun availability() = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> Availability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Availability.NEEDS_UPDATE
        else -> Availability.NOT_INSTALLED
    }

    override suspend fun grantedPermissions(): Set<String> = client.permissionController.getGrantedPermissions()

    override suspend fun read(now: ZonedDateTime, since: Instant?, days: Long?, onProgress: (ReadProgress) -> Unit): HealthSnapshot = withContext(Dispatchers.Default) {
        readRefused.set(false)
        val granted = grantedPermissions()
        fun can(type: KClass<out Record>) = HealthPermission.getReadPermission(type) in granted

        val windowDays = minOf(days ?: Long.MAX_VALUE, if (history != null && history in granted) Tuning.HISTORY_DAYS else Tuning.BASELINE_DAYS)
        val longStart = now.toLocalDate().minusDays(windowDays).atStartOfDay(now.zone)
        val shortStart = now.toLocalDate().minusDays(minOf(windowDays, Tuning.BASELINE_DAYS)).atStartOfDay(now.zone)
        fun from(start: ZonedDateTime) = maxOf(start.toInstant(), since ?: start.toInstant())
        val longRange = TimeRangeFilter.between(from(longStart), now.toInstant())
        val shortRange = TimeRangeFilter.between(from(shortStart), now.toInstant())
        val shortLocal = TimeRangeFilter.between(shortStart.toLocalDateTime(), now.toLocalDateTime())

        // Every type is read concurrently; Health Connect serves them in parallel and this is where the time goes.
        val done = AtomicInteger()
        val lists: Map<KClass<out Record>, List<Record>> = coroutineScope {
            types.map { info ->
                async {
                    val range = if (info.type in SHORT_WINDOW_TYPES) shortRange else longRange
                    val list = if (can(info.type) && info.type !in VOLUME_TYPES) readAllOrEmpty(info.type, range) else emptyList()
                    // Count and report together so the counts arrive in order.
                    synchronized(done) { onProgress(ReadProgress(done.incrementAndGet(), types.size, info.label)) }
                    info.type to list
                }
            }.awaitAll().toMap()
        }
        onProgress(ReadProgress(types.size, types.size, "Working out your numbers"))
        val records: Map<KClass<out Record>, List<Record>> = lists

        // The sums are independent and each takes Health Connect seconds over months of minute records, so ask for them together.
        val hourlyAsync = async {
            if (can(StepsRecord::class)) orEmptyList("hourly steps") {
                client.aggregateGroupByDuration(
                    AggregateGroupByDurationRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = shortLocal,
                        timeRangeSlicer = Duration.ofHours(1),
                    ),
                ).map { HourBucket(it.startTime, it.result[StepsRecord.COUNT_TOTAL] ?: 0L) }
            } else emptyList()
        }

        // Health Connect sums on one thread; 180 days in one request kept it busy for over ten minutes on a Pixel.
        fun byDay(metrics: Set<AggregateMetric<*>>, start: ZonedDateTime, what: String) = async {
            if (metrics.isEmpty()) emptyList() else orEmptyList(what) {
                val end = now.toLocalDateTime()
                generateSequence(start.toLocalDateTime()) { it.plusDays(30) }.takeWhile { it < end }.toList().flatMap { from ->
                    client.aggregateGroupByPeriod(
                        AggregateGroupByPeriodRequest(metrics, TimeRangeFilter.between(from, minOf(from.plusDays(30), end)), Period.ofDays(1)),
                    )
                }
            }
        }
        val dailyGroupsAsync = byDay(
            buildSet {
                if (can(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
                if (can(DistanceRecord::class)) add(DistanceRecord.DISTANCE_TOTAL)
            },
            longStart, "daily activity",
        )
        // Burned calories include resting energy Health Connect works out minute by minute, the slowest sum by far.
        val caloriesAsync = byDay(
            if (can(TotalCaloriesBurnedRecord::class)) setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL) else emptySet(), shortStart, "daily calories",
        )
        val totals = GENERIC_TYPES.filter { it.dailyTotal != null && can(it.type) }
        val dailyTotalsAsync = byDay(totals.map { it.dailyTotal!!.metric }.toSet(), longStart, "daily totals")
        val waterAsync = async {
            if (can(HydrationRecord::class)) orEmptyMap("water") {
                client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = setOf(HydrationRecord.VOLUME_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(longStart.toLocalDateTime(), now.toLocalDate().plusDays(1).atStartOfDay()),
                        timeRangeSlicer = Period.ofDays(1),
                    ),
                ).mapNotNull { day -> day.result[HydrationRecord.VOLUME_TOTAL]?.let { day.startTime.toLocalDate() to it.inLiters } }.toMap()
            } else emptyMap()
        }
        val hourly = hourlyAsync.await()
        val dailyGroups = dailyGroupsAsync.await()
        val calories = caloriesAsync.await()
        val dailyTotals = dailyTotalsAsync.await()
        val waterDaily = waterAsync.await()
        val activityByDay = dailyGroups.associateBy { it.startTime.toLocalDate() }
        val kcalByDay = calories.associate { it.startTime.toLocalDate() to (it.result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories ?: 0.0) }
        val daily = (activityByDay.keys + kcalByDay.keys).sorted().map { date ->
                DayActivity(
                    date = date,
                    steps = activityByDay[date]?.result?.get(StepsRecord.COUNT_TOTAL) ?: 0L,
                    distanceMeters = activityByDay[date]?.result?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters ?: 0.0,
                    kcal = kcalByDay[date] ?: 0.0,
                )
            }.filter { it.steps > 0 || it.distanceMeters > 0 || it.kcal > 0 }

        val volumeMetrics: Map<KClass<out Record>, AggregateMetric<*>> = mapOf(
            StepsRecord::class to StepsRecord.COUNT_TOTAL,
            DistanceRecord::class to DistanceRecord.DISTANCE_TOTAL,
            TotalCaloriesBurnedRecord::class to TotalCaloriesBurnedRecord.ENERGY_TOTAL,
        ) + totals.associate { it.type to it.dailyTotal!!.metric }
        val sources = types.map { info ->
            val metric = volumeMetrics[info.type]
            val apps = if (metric != null) {
                (dailyGroups + calories + dailyTotals).map { it.result }.filter { metric in it }.flatMap { r -> r.dataOrigins.map { it.packageName } }.toSet()
            } else lists.getValue(info.type).map { it.metadata.dataOrigin.packageName }.toSet()
            SourceStatus(info.label, can(info.type), apps.isNotEmpty(), apps)
        }
        val generic = GENERIC_TYPES.mapNotNull { g ->
            val total = g.dailyTotal
            val shown = if (total != null) {
                dailyTotals.mapNotNull { day ->
                    total.value(day.result)?.let { Sample(day.startTime.atZone(now.zone).toInstant(), it) }
                }
            } else records[g.type].orEmpty().mapNotNull(g::sample).sortedBy { it.time }
            val second = if (total != null) emptyList() else records[g.type].orEmpty().mapNotNull(g::second).sortedBy { it.time }
            if (shown.isEmpty()) null else GenericSeries(g.label, g.unit, shown, second)
        }

        val rawHeartRate = records.of<HeartRateRecord>().flatMap { r -> r.samples.map { Sample(it.time, it.beatsPerMinute.toDouble()) } }
        // One mean per minute: watches write every few seconds, and 30 days of that made the cache tens of MB.
        val heartRate = rawHeartRate.groupBy { it.time.epochSecond / 60 }
            .map { (minute, s) -> Sample(Instant.ofEpochSecond(minute * 60), s.sumOf { it.value } / s.size) }
            .sortedBy { it.time }

        val snapshot = HealthSnapshot(
            sleep = records.of<SleepSessionRecord>().map { s ->
                SleepSession(s.startTime, s.endTime, s.stages.mapNotNull { st ->
                    stageType(st.stage)?.let { SleepStage(st.startTime, st.endTime, it) }
                })
            },
            hrv = records.of<HeartRateVariabilityRmssdRecord>().map { Sample(it.time, it.heartRateVariabilityMillis) },
            restingHr = records.of<RestingHeartRateRecord>().map { Sample(it.time, it.beatsPerMinute.toDouble()) },
            heartRate = heartRate,
            spo2 = records.of<OxygenSaturationRecord>().map { Sample(it.time, it.percentage.value) },
            respiratoryRate = records.of<RespiratoryRateRecord>().map { Sample(it.time, it.rate) },
            skinTempDelta = records.of<SkinTemperatureRecord>().flatMap { r -> r.deltas.map { Sample(it.time, it.delta.inCelsius) } },
            hourlySteps = hourly,
            dailyActivity = daily,
            workouts = workouts(records.of(), rawHeartRate, now, ::can),
            generic = generic,
            sources = sources,
            waterDaily = waterDaily,
            heightMeters = if (can(HeightRecord::class)) orNull("height") { latest<HeightRecord>(now)?.height?.inMeters } else null,
            weightKg = if (can(WeightRecord::class)) orNull("weight") { latest<WeightRecord>(now)?.weight?.inKilograms } else null,
            windowDays = windowDays,
        )
        // Saving this would replace the cache with a mostly empty snapshot.
        if (readRefused.get()) error("Health Connect refused part of the read")
        snapshot
    }

    // Distance, calories and steps come from one Health Connect sum per session, about a quarter second each,
    // so only the last week's sessions get them; watches that auto-log walks write a hundred a month.
    private suspend fun workouts(sessions: List<ExerciseSessionRecord>, heartRate: List<Sample>, now: ZonedDateTime, can: (KClass<out Record>) -> Boolean): List<Workout> = coroutineScope {
        val totalsFrom = now.minusDays(Tuning.WEEK_DAYS).toInstant()
        val metrics = buildSet<AggregateMetric<*>> {
            if (can(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
            if (can(DistanceRecord::class)) add(DistanceRecord.DISTANCE_TOTAL)
            if (can(ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (can(TotalCaloriesBurnedRecord::class)) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
        }
        // Grouped by day so a session only looks at its own days, not the whole window.
        val hr = heartRate.groupBy { it.time.epochSecond / 86_400 }
        sessions
            .filter { Duration.between(it.startTime, it.endTime) >= Duration.ofMinutes(Tuning.MIN_WORKOUT_MINUTES) }
            .sortedBy { it.startTime }
            .map { s ->
                async {
                    val sums = if (metrics.isEmpty() || s.endTime.isBefore(totalsFrom)) null else orNull("workout totals") {
                        client.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(s.startTime, s.endTime)))
                    }
                    val days = (s.startTime.epochSecond / 86_400 - 1)..(s.endTime.epochSecond / 86_400)
                    val inSession = days.flatMap { hr[it].orEmpty() }.filter { !it.time.isBefore(s.startTime) && !it.time.isAfter(s.endTime) }
                    Workout(
                        start = s.startTime,
                        end = s.endTime,
                        type = s.exerciseType,
                        title = s.title?.trim()?.takeIf { it.isNotEmpty() },
                        distanceMeters = sums?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters?.takeIf { it > 0 },
                        kcal = sums?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories?.takeIf { it > 0 }
                            ?: sums?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories?.takeIf { it > 0 },
                        steps = sums?.get(StepsRecord.COUNT_TOTAL)?.takeIf { it > 0 },
                        avgHr = inSession.takeIf { it.size >= Tuning.MIN_WORKOUT_HR_SAMPLES }?.map { it.value }?.average(),
                        maxHr = inSession.takeIf { it.size >= Tuning.MIN_WORKOUT_HR_SAMPLES }?.maxOf { it.value },
                        app = s.metadata.dataOrigin.packageName,
                        sets = s.segments
                            .filter { it.segmentType != ExerciseSegment.EXERCISE_SEGMENT_TYPE_REST && it.segmentType != ExerciseSegment.EXERCISE_SEGMENT_TYPE_PAUSE }
                            .sortedBy { it.startTime }
                            .map { WorkoutSet(it.startTime, it.endTime, it.segmentType, it.repetitions) },
                    )
                }
            }.awaitAll()
    }

    // A small live read for the reminder worker: today's water, the last hour's steps, and when steps last came in.
    suspend fun nudgeInputs(now: ZonedDateTime): NudgeInputs {
        val dayStart = now.toLocalDate().atStartOfDay(now.zone).toInstant()
        val water = orNull("water today") {
            client.aggregate(AggregateRequest(setOf(HydrationRecord.VOLUME_TOTAL), TimeRangeFilter.between(dayStart, now.toInstant())))[HydrationRecord.VOLUME_TOTAL]?.inLiters
        } ?: 0.0
        val steps = orEmptyList("recent steps") {
            client.readRecords(ReadRecordsRequest(StepsRecord::class, TimeRangeFilter.between(now.minusHours(3).toInstant(), now.toInstant()))).records
        }
        val hourAgo = now.minusHours(1).toInstant()
        return NudgeInputs(water, steps.filter { it.endTime > hourAgo }.sumOf { it.count }, steps.maxOfOrNull { it.endTime })
    }

    override suspend fun addWater(liters: Double, at: Instant): String? {
        if (writeWater !in grantedPermissions()) return null
        val offset = ZoneId.systemDefault().rules.getOffset(at)
        val record = HydrationRecord(at, offset, at.plusSeconds(1), offset, Volume.liters(liters), Metadata.manualEntry())
        return try {
            client.insertRecords(listOf(record)).recordIdsList.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun deleteWater(id: String): Boolean = try {
        client.deleteRecords(HydrationRecord::class, listOf(id), emptyList())
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    override suspend fun addSteps(start: Instant, end: Instant, count: Long): Boolean {
        if (writeSteps !in grantedPermissions()) return false
        val zone = ZoneId.systemDefault().rules
        val record = StepsRecord(start, zone.getOffset(start), end, zone.getOffset(end), count, Metadata.autoRecorded(Device(type = Device.TYPE_PHONE)))
        return try {
            client.insertRecords(listOf(record))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun addSleep(start: Instant, end: Instant): String? {
        if (writeSleep !in grantedPermissions()) return null
        val zone = ZoneId.systemDefault().rules
        val record = SleepSessionRecord(
            startTime = start, startZoneOffset = zone.getOffset(start), endTime = end, endZoneOffset = zone.getOffset(end),
            metadata = Metadata.manualEntry(),
        )
        return try {
            client.insertRecords(listOf(record)).recordIdsList.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun deleteSleep(id: String): Boolean = try {
        client.deleteRecords(SleepSessionRecord::class, listOf(id), emptyList())
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    override suspend fun setHeight(meters: Double, at: Instant): Boolean {
        if (writeHeight !in grantedPermissions()) return false
        val offset = ZoneId.systemDefault().rules.getOffset(at)
        return try {
            client.insertRecords(listOf(HeightRecord(at, offset, Length.meters(meters), Metadata.manualEntry())))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun addNutrient(kind: NutrientKind, amount: Double, at: Instant): String? {
        if (writeNutrition !in grantedPermissions()) return null
        val offset = ZoneId.systemDefault().rules.getOffset(at)
        val record = NutritionRecord(
            startTime = at, startZoneOffset = offset, endTime = at.plusSeconds(1), endZoneOffset = offset,
            protein = Mass.grams(amount).takeIf { kind == NutrientKind.PROTEIN },
            caffeine = Mass.milligrams(amount).takeIf { kind == NutrientKind.CAFFEINE },
            metadata = Metadata.manualEntry(),
        )
        return try {
            client.insertRecords(listOf(record)).recordIdsList.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun deleteNutrient(id: String): Boolean = try {
        client.deleteRecords(NutritionRecord::class, listOf(id), emptyList())
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    override suspend fun addWorkout(workout: LoggedWorkout): String? {
        if (writeExercise !in grantedPermissions()) return null
        return try {
            client.insertRecords(listOf(workoutRecord(workout, ZoneId.systemDefault()))).recordIdsList.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("fitdash", "Could not save the workout", e)
            null
        }
    }

    override suspend fun deleteWorkout(id: String): Boolean = try {
        client.deleteRecords(ExerciseSessionRecord::class, listOf(id), emptyList())
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private suspend inline fun <reified T : Record> latest(now: ZonedDateTime): T? =
        client.readRecords(ReadRecordsRequest(T::class, TimeRangeFilter.before(now.toInstant()), ascendingOrder = false, pageSize = 1)).records.firstOrNull()

    // One call failing (a type this device does not support, or Health Connect deciding we left the foreground mid-read)
    // must not take the whole snapshot down with it.
    private suspend fun <T> orNull(what: String, block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("fitdash", "Could not read $what", e)
        if (isReadRefusal(e.message)) readRefused.set(true)
        null
    }

    private suspend fun <T> orEmptyList(what: String, block: suspend () -> List<T>): List<T> = orNull(what, block) ?: emptyList()

    private suspend fun <K, V> orEmptyMap(what: String, block: suspend () -> Map<K, V>): Map<K, V> = orNull(what, block) ?: emptyMap()

    // One type failing (e.g. skin temperature unsupported on this device) must not hide the rest.
    private suspend fun readAllOrEmpty(type: KClass<out Record>, range: TimeRangeFilter): List<Record> = try {
        val out = mutableListOf<Record>()
        var token: String? = null
        do {
            @Suppress("UNCHECKED_CAST")
            val res = client.readRecords(
                ReadRecordsRequest(recordType = type as KClass<Record>, timeRangeFilter = range, pageSize = 5000, pageToken = token),
            )
            out += res.records
            token = res.pageToken
        } while (token != null)
        out
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("fitdash", "Could not read ${type.simpleName}", e)
        if (isReadRefusal(e.message)) readRefused.set(true)
        emptyList()
    }
}

// The client id makes a retry replace the record instead of adding a second one. Health Connect has no field for weight.
internal fun workoutRecord(w: LoggedWorkout, zone: ZoneId) = ExerciseSessionRecord(
    startTime = w.start, startZoneOffset = zone.rules.getOffset(w.start), endTime = w.end, endZoneOffset = zone.rules.getOffset(w.end),
    metadata = Metadata.manualEntry("fitdash-workout-${w.start.toEpochMilli()}"),
    exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
    title = w.name,
    segments = w.sets.mapNotNull { s ->
        val e = exercise(s.exercise) ?: return@mapNotNull null
        ExerciseSegment(s.start, s.end, e.segment, if (e.timed) 0 else s.amount)
    },
)

private inline fun <reified T : Record> Map<KClass<out Record>, List<Record>>.of(): List<T> =
    this[T::class].orEmpty().filterIsInstance<T>()

private fun stageType(stage: Int): StageType? = when (stage) {
    SleepSessionRecord.STAGE_TYPE_AWAKE,
    SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
    SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> StageType.AWAKE
    SleepSessionRecord.STAGE_TYPE_LIGHT -> StageType.LIGHT
    SleepSessionRecord.STAGE_TYPE_DEEP -> StageType.DEEP
    SleepSessionRecord.STAGE_TYPE_REM -> StageType.REM
    SleepSessionRecord.STAGE_TYPE_SLEEPING -> StageType.SLEEPING
    else -> null
}

// Without the background permission, Health Connect refuses every call once the app is off screen or the phone locks.
// Refused because fitdash left the screen or used up its call quota, as opposed to one type this device does not support.
internal fun isReadRefusal(message: String?) = listOf("foreground", "from other applications", "quota exceeded").any { it in message.orEmpty() }
