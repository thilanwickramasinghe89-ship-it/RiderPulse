package lk.riderpulse.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private fun statusColor(s: String): Color = when (s) {
    Status.DELIVERED -> Brand
    Status.RESCHEDULED -> Amber
    else -> Danger
}

@Composable
fun WaybillsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos by vm.photos.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Status.DELIVERED) }
    var message by remember { mutableStateOf<String?>(null) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    val tabs = listOf(Status.DELIVERED, Status.RESCHEDULED, Status.RETURNED)
    // Folders show one day at a time. Today first, older days with the arrows.
    val today = Dates.today()
    var day by rememberSaveable { mutableStateOf(today) }
    val dayPhotos = photos.filter { Dates.fromMillis(it.takenAt) == day }
    val shown = dayPhotos.filter { it.status == tab }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Text("Waybill folders", fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            IconButton(onClick = { day = LocalDate.parse(day).minusDays(1).toString() }) {
                Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous day")
            }
            Text(
                (if (day == today) "Today · " else "") + Dates.short(day) + " " + day.take(4),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            IconButton(onClick = { day = LocalDate.parse(day).plusDays(1).toString() }, enabled = day < today) {
                Icon(Icons.Filled.ChevronRight, contentDescription = "Next day")
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEach { s ->
                val selected = s == tab
                val c = statusColor(s)
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { tab = s },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = if (selected) c else Color.White)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            dayPhotos.count { it.status == s }.toString(),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else c
                        )
                        Text(Status.label(s), fontSize = 12.sp, color = if (selected) Color.White else c)
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            Text(
                "No waybill photos in this folder for this day. They are saved here when you mark a parcel with a photo.",
                color = Mute,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 16.dp)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(shown, key = { it.id }) { ph ->
                    Column(Modifier.clickable { viewing = ph.path }) {
                        Thumb(
                            ph.path,
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.85f)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Text(ph.orderId, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
        // Parcels marked this day with no waybill photo (for example "Without photo" was chosen)
        val allParcels by vm.parcels.collectAsState()
        val missing = allParcels.filter { p ->
            p.status == tab && p.statusDate == day && photos.none { ph -> ph.parcelId == p.id && ph.status == tab }
        }
        if (missing.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        missing.size.toString() + " " + Status.label(tab) + " parcel(s) have no waybill photo on this day.",
                        fontSize = 13.sp
                    )
                    Text(missing.joinToString(", ") { it.orderId }, fontSize = 11.sp, color = Mute)
                    OutlinedButton(
                        onClick = {
                            vm.useLabelPhotos(missing) { n ->
                                message = "Added " + n + " photo(s) from the scan. " + (missing.size - n) +
                                    " had no scan photo. Open those in History and take a photo."
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Use scan photos for them") }
                }
            }
        }
        val msg = message
        if (msg != null) Text(msg, color = Mute, fontSize = 12.sp)
        Button(
            onClick = {
                val paths = vm.photoPaths(tab, day)
                if (paths.isEmpty()) {
                    message = "No " + Status.label(tab) + " photos for this day."
                } else {
                    message = if (paths.size > 30) "WhatsApp takes 30 photos at a time, sending the first 30." else null
                    Files.shareWhatsApp(ctx, paths.take(30))
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text(
            (if (day == today) "Send today's " else "Send " + Dates.short(day) + " ") + Status.label(tab) + " photos on WhatsApp",
            fontWeight = FontWeight.Bold
        ) }
        OutlinedButton(
            onClick = {
                scope.launch {
                    val zip = withContext(Dispatchers.IO) { Files.backupZip(ctx) }
                    if (zip != null) {
                        message = null
                        Files.shareZip(ctx, zip)
                    } else {
                        message = "No waybills saved yet."
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text("Back up all waybills as ZIP", fontWeight = FontWeight.Bold) }
    }
    val view = viewing
    if (view != null) PhotoViewer(view) { viewing = null }
}

@Composable
fun FuelScreen(vm: AppViewModel) {
    val days by vm.fuel.collectAsState()
    val per by vm.kmPerLitre.collectAsState()
    val price by vm.fuelPrice.collectAsState()
    val today = Dates.today()
    val cur = days.firstOrNull { it.date == today }

    var start by rememberSaveable(cur?.startKm) { mutableStateOf(cur?.startKm?.toString() ?: "") }
    var end by rememberSaveable(cur?.endKm) { mutableStateOf(cur?.endKm?.toString() ?: "") }
    var perText by rememberSaveable(per) { mutableStateOf(Fmt.one(per.toDouble())) }
    var priceText by rememberSaveable(price) { mutableStateOf(Fmt.one(price.toDouble())) }
    var error by remember { mutableStateOf<String?>(null) }

    val s = start.toIntOrNull()
    val e = end.toIntOrNull()
    val km = if (s != null && e != null && e > s) e - s else 0
    val litres = km / per.toDouble()
    val money = litres * price.toDouble()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(today, fontSize = 13.sp, color = Mute)
        Text("Fuel and meter", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                start, { start = it.filter { c -> c.isDigit() } }, Modifier.weight(1f),
                label = { Text("Start of day (km)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            OutlinedTextField(
                end, { end = it.filter { c -> c.isDigit() } }, Modifier.weight(1f),
                label = { Text("End of day (km)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Brand)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Distance today", color = Color.White)
                    Text("$km km", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fuel used (" + km + " ÷ " + Fmt.one(per.toDouble()) + ")", color = Color.White)
                    Text(Fmt.one(litres) + " L", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fuel money (at " + Fmt.rs(price.toLong()) + "/L)", color = Color.White)
                    Text(Fmt.rs2(money), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        val err = error
        if (err != null) Text(err, color = Danger, fontSize = 13.sp)
        Button(
            onClick = {
                if (s == null) {
                    error = "Enter the start reading."
                } else if (e != null && e <= s) {
                    error = "The end reading must be higher than the start reading."
                } else {
                    error = null
                    vm.saveFuel(today, s, e)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text("Save today's reading", fontWeight = FontWeight.Bold) }

        Text("Fuel rules", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                perText, { perText = it }, Modifier.weight(1f),
                label = { Text("Km per litre") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            OutlinedTextField(
                priceText, { priceText = it }, Modifier.weight(1f),
                label = { Text("Price per litre (Rs)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        }
        OutlinedButton(
            onClick = {
                val a = perText.toFloatOrNull()
                val b = priceText.toFloatOrNull()
                if (a != null && a > 0f && b != null && b > 0f) vm.setFuelRules(a, b)
            },
            shape = RoundedCornerShape(12.dp)
        ) { Text("Update rules") }
        Text("Days already saved keep the price they were saved with.", fontSize = 12.sp, color = Mute)

        Text("Recent days", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val recent = days.filter { it.km() > 0 }.take(7)
                if (recent.isEmpty()) Text("No completed days yet.", color = Mute)
                recent.forEach { d ->
                    InfoRow(d.date + " · " + d.km() + " km", Fmt.rs2(d.money()))
                }
            }
        }
    }
}

@Composable
fun EarningsScreen(vm: AppViewModel) {
    val parcels by vm.parcels.collectAsState()
    val days by vm.fuel.collectAsState()
    val from = LocalDate.now().minusDays(6).toString()

    val week = parcels.filter { it.statusDate >= from }
    val delivered = week.filter { it.status == Status.DELIVERED }
    val returned = week.count { it.status == Status.RETURNED }
    val cod = delivered.sumOf { it.cod }
    val fuelDays = days.filter { it.date >= from }
    val km = fuelDays.sumOf { it.km() }
    val fuelMoney = fuelDays.sumOf { it.money() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(from + " to " + Dates.today(), fontSize = 13.sp, color = Mute)
        Text("This week", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(delivered.size.toString(), "Delivered", Brand, Modifier.weight(1f))
            StatCard(returned.toString(), "Returned", Danger, Modifier.weight(1f))
        }
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Brand)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("COD collected this week", color = Color.White, fontSize = 13.sp)
                Text(Fmt.rs(cod), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text("Fuel money", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoRow("Distance", "$km km")
                InfoRow("Fuel", Fmt.one(fuelDays.sumOf { it.litres() }) + " L")
                InfoRow("Fuel money", Fmt.rs2(fuelMoney))
            }
        }
        Text("By day", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val byDay = delivered.groupBy { it.statusDate }.toSortedMap(compareByDescending<String> { it })
                if (byDay.isEmpty()) Text("No deliveries yet.", color = Mute)
                byDay.forEach { (date, list) ->
                    InfoRow(date, list.size.toString() + " parcels · " + Fmt.rs(list.sumOf { it.cod }))
                }
            }
        }
    }
}
