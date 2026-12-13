package app.aero.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** One day of weather at one place — the weather diary. */
@Entity(tableName = "days", primaryKeys = ["place", "day"])
data class DayRecord(
    /** Place.diaryKey (≈10 km grid). */
    val place: String,
    /** LocalDate.toEpochDay(). */
    val day: Long,
    val high: Double,
    val low: Double,
    val rain: Double,
    val code: Int,
    val windMax: Double,
    /** Highest US AQI seen that day, if Aero was running. */
    val aqi: Int? = null,
)

@Dao
interface DayDao {
    @Upsert
    suspend fun upsert(items: List<DayRecord>)

    @Query("SELECT * FROM days WHERE place = :place AND day BETWEEN :from AND :to ORDER BY day")
    fun range(place: String, from: Long, to: Long): Flow<List<DayRecord>>

    @Query("SELECT * FROM days WHERE place = :place AND day BETWEEN :from AND :to ORDER BY day")
    suspend fun rangeOnce(place: String, from: Long, to: Long): List<DayRecord>

    @Query("SELECT * FROM days WHERE place = :place AND day = :day")
    suspend fun get(place: String, day: Long): DayRecord?

    @Query("SELECT MIN(day) FROM days WHERE place = :place")
    suspend fun firstDay(place: String): Long?

    @Query("SELECT COUNT(*) FROM days WHERE place = :place")
    fun count(place: String): Flow<Int>

    @Query("SELECT * FROM days WHERE place = :place ORDER BY high DESC LIMIT 1")
    suspend fun hottest(place: String): DayRecord?

    @Query("SELECT * FROM days WHERE place = :place ORDER BY low ASC LIMIT 1")
    suspend fun coldest(place: String): DayRecord?

    @Query("SELECT * FROM days WHERE place = :place ORDER BY rain DESC LIMIT 1")
    suspend fun wettest(place: String): DayRecord?
}

@Database(entities = [DayRecord::class], version = 1, exportSchema = false)
abstract class AeroDatabase : RoomDatabase() {
    abstract fun days(): DayDao

    companion object {
        const val NAME = "aero.db"

        fun build(context: Context): AeroDatabase =
            Room.databaseBuilder(context, AeroDatabase::class.java, NAME)
                .fallbackToDestructiveMigration()
                .build()
    }
}
