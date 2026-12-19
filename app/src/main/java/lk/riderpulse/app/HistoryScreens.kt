package lk.riderpulse.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun tint(s: String): Color = when (s) {
    Status.DELIVERED -> Brand
    Status.RESCHEDULED -> Amber
    Status.RETURNED -> Danger
    else -> Mute
}

private fun storyWord(s: String): String = when (s) {
    Status.PENDING -> "Added"
    else -> Status.label(s)
}

private fun whenText(e: ParcelEvent): String {
    val day = try {
        LocalDate.parse(e.date).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))
    } catch (ex: Exception) {
        e.date
    }
    if (e.at <= 0L) return day
    val time = java.time.Instant.ofEpochMilli(e.at)
        .atZone(java.time.ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    return "$day · $time"
}

// The full story of one parcel, oldest first, until it was delivered
@Composable
fun Timeline(events: List<ParcelEvent>, onPhoto: (String) -> Unit) {
    if (events.isEmpty()) {
        Text("No history recorded yet.", fontSize = 13.sp, color = Mute)
        return
    }
    Column {
        events.forEachIndexed { i, e ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    Modifier
                        .width(14.dp)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(tint(e.status))
                    )
                    if (i < events.lastIndex) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .weight(1f)
                                .background(Color(0xFFD3DEDB))
                        )
                    }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(Status.eventLabel(e.status), fontWeight = FontWeight.SemiBold, color = tint(e.status))
                    Text(whenText(e), fontSize = 12.sp, color = Mute)
                    if (e.note.isNotBlank() && !(e.status == Status.PENDING && e.note == "Added")) {
                        Text(e.note, fontSize = 13.sp)
                    }
                    if (e.photo.isNotBlank() && File(e.photo).exists()) {
                        Thumb(
                            e.photo,
                            Modifier
                                .padding(top = 4.dp)
                                .size(80.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPhoto(e.photo) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(vm: AppViewModel, onOpen: (Long) -> Unit) {
    val parcels by vm.parcels.collectAsState()
    val events by vm.events.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("ALL") }
    val byParcel = remember(events) { events.groupBy { it.parcelId } }
    val q = query.trim()
    val list = parcels.filter { p ->
        (filter == "ALL" || p.status == filter) &&
            (q.isEmpty() || listOf(p.orderId, p.customer, p.phone, p.phone2, p.address).any { it.contains(q, ignoreCase = true) })
    }
    val filters = listOf(
        "ALL" to "All",
        Status.PENDING to Status.label(Status.PENDING),
        Status.RESCHEDULED to Status.label(Status.RESCHEDULED),
        Status.DELIVERED to Status.label(Status.DELIVERED),
        Status.RETURNED to Status.label(Status.RETURNED)
    )

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Text("All parcels", fontSize = 13.sp, color = Mute, modifier = Modifier.padding(top = 20.dp))
        Text("Parcel history", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            singleLine = true,
            placeholder = { Text("Search COD number, name, phone") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
        )
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filters.forEach { (key, label) ->
                FilterChip(selected = filter == key, onClick = { filter = key }, label = { Text(label) })
            }
        }
        if (list.isEmpty()) {
            Text(
                if (parcels.isEmpty()) "No parcels yet." else "No parcel matches.",
                color = Mute,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(list, key = { it.id }) { p ->
                HistoryRow(p, byParcel[p.id].orEmpty()) { onOpen(p.id) }
            }
        }
    }
}

@Composable
private fun HistoryRow(p: Parcel, story: List<ParcelEvent>, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(p.orderId, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(Status.label(p.status), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = tint(p.status))
            }
            val who = listOf(p.customer, p.address).filter { it.isNotBlank() }.joinToString(" · ")
            if (who.isNotBlank()) Text(who, fontSize = 12.sp, color = Mute, maxLines = 1)
            val line = if (story.isEmpty()) {
                storyWord(p.status) + " " + Dates.short(p.statusDate)
            } else {
                story.joinToString("  →  ") { storyWord(it.status) + " " + Dates.short(it.date) }
            }
            Text(line, fontSize = 12.sp, color = tint(p.status))
            Text(if (p.cod > 0) Fmt.rs(p.cod) else "Paid", fontSize = 12.sp, color = Amber)
        }
    }
}
