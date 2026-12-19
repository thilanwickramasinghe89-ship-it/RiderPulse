package lk.riderpulse.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

object Status {
    const val PENDING = "PENDING"
    const val DELIVERED = "DELIVERED"
    const val RESCHEDULED = "RESCHEDULED"
    const val RETURNED = "RETURNED"

    // Words for the history timeline
    fun eventLabel(s: String): String = when (s) {
        DELIVERED -> "Delivered, cash collected"
        RESCHEDULED -> "Rescheduled"
        RETURNED -> "Returned"
        else -> "Added to route"
    }

    fun label(s: String): String = when (s) {
        DELIVERED -> "Delivered"
        RESCHEDULED -> "Rescheduled"
        RETURNED -> "Returned"
        else -> "To deliver"
    }
}

@Entity(tableName = "parcels")
data class Parcel(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: String,
    val customer: String,
    val phone: String,
    val phone2: String = "",
    val address: String,
    val cod: Long,
    val status: String = Status.PENDING,
    val statusDate: String,
    val note: String = "",
    // Photo of the label taken when the parcel was scanned (kept as proof)
    val labelPhoto: String = ""
)

// One line in a parcel's story: added, rescheduled, delivered, returned...
@Entity(tableName = "parcel_events", indices = [Index("parcelId")])
data class ParcelEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parcelId: Long,
    val orderId: String,
    val status: String,
    val date: String,
    // Epoch millis, 0 for events rebuilt from older versions of the app
    val at: Long,
    val note: String = "",
    val photo: String = ""
)

@Entity(tableName = "photos")
data class WaybillPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parcelId: Long,
    val orderId: String,
    val path: String,
    val status: String,
    val takenAt: Long
)

@Entity(tableName = "fuel")
data class FuelDay(
    @PrimaryKey val date: String,
    val startKm: Int,
    val endKm: Int?,
    // Rules used when the day was saved, so changing the price later does not change old days
    val kmPerLitre: Float,
    val price: Float
)

fun FuelDay.km(): Int {
    val end = endKm ?: return 0
    return if (end > startKm) end - startKm else 0
}

fun FuelDay.litres(): Double = km() / kmPerLitre.toDouble()

fun FuelDay.money(): Double = litres() * price.toDouble()

@Dao
interface AppDao {
    @Query("SELECT * FROM parcels ORDER BY id DESC")
    fun parcels(): Flow<List<Parcel>>

    @Insert
    suspend fun insert(p: Parcel): Long

    @Update
    suspend fun update(p: Parcel)

    @Delete
    suspend fun delete(p: Parcel)

    @Query("SELECT * FROM photos ORDER BY takenAt DESC")
    fun photos(): Flow<List<WaybillPhoto>>

    @Insert
    suspend fun insertPhoto(p: WaybillPhoto)

    @Query("SELECT * FROM parcel_events ORDER BY at ASC, id ASC")
    fun events(): Flow<List<ParcelEvent>>

    @Insert
    suspend fun insertEvent(e: ParcelEvent)

    @Query("DELETE FROM parcel_events WHERE parcelId = :parcelId")
    suspend fun deleteEvents(parcelId: Long)

    @Query("SELECT * FROM fuel ORDER BY date DESC")
    fun fuel(): Flow<List<FuelDay>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFuel(f: FuelDay)
}

@Database(entities = [Parcel::class, WaybillPhoto::class, FuelDay::class, ParcelEvent::class], version = 4, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile
        private var instance: AppDb? = null

        fun get(ctx: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "riderpulse.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
                .also { instance = it }
        }
    }
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE parcels ADD COLUMN phone2 TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE parcels ADD COLUMN labelPhoto TEXT NOT NULL DEFAULT ''")
    }
}

// Parcel history: one starting line per existing parcel, built from what the old version knew
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS parcel_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "parcelId INTEGER NOT NULL, orderId TEXT NOT NULL, status TEXT NOT NULL, date TEXT NOT NULL, " +
                "at INTEGER NOT NULL, note TEXT NOT NULL, photo TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_parcel_events_parcelId ON parcel_events (parcelId)")
        db.execSQL(
            "INSERT INTO parcel_events (parcelId, orderId, status, date, at, note, photo) " +
                "SELECT id, orderId, status, statusDate, 0, " +
                "CASE WHEN status = 'PENDING' THEN 'Added' ELSE note END, " +
                "CASE WHEN status = 'PENDING' THEN labelPhoto ELSE '' END FROM parcels"
        )
    }
}
