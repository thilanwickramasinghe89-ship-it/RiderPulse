package lk.riderpulse.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

object Dates {
    fun today(): String = LocalDate.now().toString()

    fun fromMillis(ms: Long): String =
        java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

    // "19 Dec"
    fun short(d: String): String = try {
        LocalDate.parse(d).format(java.time.format.DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
    } catch (e: Exception) {
        d
    }
}

object Fmt {
    fun rs(v: Long): String = "Rs " + String.format(Locale.US, "%,d", v)
    fun rs2(v: Double): String = "Rs " + String.format(Locale.US, "%,.2f", v)
    fun one(v: Double): String = String.format(Locale.US, "%.1f", v)
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDb.get(app).dao()
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val parcels: StateFlow<List<Parcel>> =
        dao.parcels().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val photos: StateFlow<List<WaybillPhoto>> =
        dao.photos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val events: StateFlow<List<ParcelEvent>> =
        dao.events().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val fuel: StateFlow<List<FuelDay>> =
        dao.fuel().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Fuel rules: 1 litre per 40 km, Rs 394 per litre (change in the Fuel screen)
    val kmPerLitre = MutableStateFlow(prefs.getFloat("kmPerLitre", 40f))
    val fuelPrice = MutableStateFlow(prefs.getFloat("fuelPrice", 394f))

    fun setFuelRules(km: Float, price: Float) {
        prefs.edit().putFloat("kmPerLitre", km).putFloat("fuelPrice", price).apply()
        kmPerLitre.value = km
        fuelPrice.value = price
    }

    // Sender phone numbers seen on labels, ignored by the label reader next time
    fun skipPhones(): Set<String> = prefs.getStringSet("skipPhones", emptySet()) ?: emptySet()

    fun addSkipPhones(list: List<String>) {
        if (list.isEmpty()) return
        val merged = (skipPhones() + list).toList().takeLast(80).toSet()
        prefs.edit().putStringSet("skipPhones", merged).apply()
    }

    fun orderExists(orderId: String): Boolean =
        parcels.value.any { it.orderId.equals(orderId.trim(), ignoreCase = true) }

    fun addParcel(p: Parcel, onDone: () -> Unit) {
        viewModelScope.launch {
            val id = dao.insert(p)
            dao.insertEvent(
                ParcelEvent(
                    parcelId = id,
                    orderId = p.orderId,
                    status = Status.PENDING,
                    date = Dates.today(),
                    at = System.currentTimeMillis(),
                    note = "Added",
                    photo = p.labelPhoto
                )
            )
            onDone()
        }
    }

    // Waybill photo goes into the folder of the new status (Delivered, Rescheduled or Returned)
    fun mark(p: Parcel, status: String, note: String, photoPath: String?) {
        viewModelScope.launch {
            dao.update(p.copy(status = status, statusDate = Dates.today(), note = note))
            dao.insertEvent(
                ParcelEvent(
                    parcelId = p.id,
                    orderId = p.orderId,
                    status = status,
                    date = Dates.today(),
                    at = System.currentTimeMillis(),
                    note = note.trim(),
                    photo = photoPath ?: ""
                )
            )
            if (photoPath != null) {
                dao.insertPhoto(
                    WaybillPhoto(
                        parcelId = p.id,
                        orderId = p.orderId,
                        path = photoPath,
                        status = status,
                        takenAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    // Time stamp that puts a late photo into the day the parcel was marked
    private fun stamp(day: String): Long =
        if (day == Dates.today()) System.currentTimeMillis()
        else LocalDate.parse(day).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    // Marks the parcel and puts a copy of an earlier photo of the same waybill into the new status folder
    fun markWithPhotoFrom(p: Parcel, status: String, note: String, source: String) {
        viewModelScope.launch {
            val src = java.io.File(source)
            if (!src.exists()) {
                mark(p, status, note, null)
                return@launch
            }
            val dest = Files.newWaybill(getApplication(), status, p.orderId)
            withContext(Dispatchers.IO) { src.copyTo(dest, overwrite = true) }
            mark(p, status, note, dest.absolutePath)
        }
    }

    // A waybill photo added after the parcel was already marked
    fun attachPhoto(p: Parcel, path: String) {
        viewModelScope.launch {
            dao.insertPhoto(
                WaybillPhoto(
                    parcelId = p.id,
                    orderId = p.orderId,
                    path = path,
                    status = p.status,
                    takenAt = stamp(p.statusDate)
                )
            )
        }
    }

    // Copies the photo taken when the label was scanned into the parcel's status folder
    private suspend fun copyLabelPhoto(p: Parcel): Boolean {
        val src = java.io.File(p.labelPhoto)
        if (p.labelPhoto.isBlank() || !src.exists()) return false
        val dest = Files.newWaybill(getApplication(), p.status, p.orderId)
        withContext(Dispatchers.IO) { src.copyTo(dest, overwrite = true) }
        dao.insertPhoto(
            WaybillPhoto(
                parcelId = p.id,
                orderId = p.orderId,
                path = dest.absolutePath,
                status = p.status,
                takenAt = stamp(p.statusDate)
            )
        )
        return true
    }

    fun useLabelPhoto(p: Parcel) {
        viewModelScope.launch { copyLabelPhoto(p) }
    }

    // Returns how many parcels got a photo
    fun useLabelPhotos(list: List<Parcel>, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            var n = 0
            for (p in list) if (copyLabelPhoto(p)) n++
            onDone(n)
        }
    }

    // Waybill photos of one folder (Delivered, Rescheduled or Returned) taken on one day, for the WhatsApp send
    fun photoPaths(status: String, day: String): List<String> {
        return photos.value
            .filter { it.status == status && Dates.fromMillis(it.takenAt) == day }
            .map { it.path }
            .distinct()
            .filter { java.io.File(it).exists() }
    }

    fun deleteParcel(p: Parcel) {
        viewModelScope.launch {
            dao.delete(p)
            dao.deleteEvents(p.id)
        }
    }

    fun saveFuel(date: String, startKm: Int, endKm: Int?) {
        viewModelScope.launch {
            dao.upsertFuel(FuelDay(date, startKm, endKm, kmPerLitre.value, fuelPrice.value))
        }
    }
}
