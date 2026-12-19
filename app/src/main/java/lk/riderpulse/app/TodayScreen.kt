package lk.riderpulse.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TodayScreen(vm: AppViewModel, onAdd: () -> Unit, onOpen: (Long) -> Unit) {
    val parcels by vm.parcels.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val today = Dates.today()

    // A parcel rescheduled today comes back on tomorrow's route, not today's
    val open = parcels.filter {
        it.status == Status.PENDING || (it.status == Status.RESCHEDULED && it.statusDate < today)
    }
    val rescheduledToday = parcels.count { it.status == Status.RESCHEDULED && it.statusDate >= today }
    val deliveredToday = parcels.filter { it.status == Status.DELIVERED && it.statusDate == today }
    val returnedToday = parcels.filter { it.status == Status.RETURNED && it.statusDate == today }
    val toCollect = open.sumOf { it.cod }
    val collected = deliveredToday.sumOf { it.cod }
    val list = open.filter { p ->
        query.isBlank() || listOf(p.orderId, p.customer, p.phone, p.address).any { it.contains(query, ignoreCase = true) }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(20.dp, 20.dp, 20.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column {
                    Text(today, fontSize = 13.sp, color = Mute)
                    Text("Today's route", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard(deliveredToday.size.toString(), "Delivered", Brand, Modifier.weight(1f))
                    StatCard(open.size.toString(), "To deliver", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                    StatCard(returnedToday.size.toString(), "Returned", Danger, Modifier.weight(1f))
                }
            }
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Brand)
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Cash on delivery to collect", fontSize = 12.sp, color = Color.White)
                            Text(Fmt.rs(toCollect), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Collected today", fontSize = 12.sp, color = Color.White)
                            Text(Fmt.rs(collected), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
            if (rescheduledToday > 0) {
                item {
                    Text(
                        "$rescheduledToday rescheduled today. They show here again tomorrow.",
                        fontSize = 12.sp,
                        color = Amber
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search order, name, phone, address") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
                )
            }
            if (list.isEmpty()) {
                item {
                    Text(
                        if (open.isEmpty()) "No parcels to deliver. Tap + to add one or scan a label." else "No match.",
                        color = Mute,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }
            }
            items(list, key = { it.id }) { p ->
                ParcelRow(p) { onOpen(p.id) }
            }
        }
        FloatingActionButton(
            onClick = onAdd,
            containerColor = Brand,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add parcel")
        }
    }
}

@Composable
fun ParcelRow(p: Parcel, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(p.address.ifBlank { "No address" }, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                val sub = buildString {
                    append(p.orderId)
                    if (p.customer.isNotBlank()) append(" · ").append(p.customer)
                    if (p.status == Status.RESCHEDULED) append(" · Rescheduled ").append(Dates.short(p.statusDate))
                }
                Text(sub, fontSize = 12.sp, color = Mute, maxLines = 1)
            }
            Text(
                if (p.cod > 0) Fmt.rs(p.cod) else "Paid",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = if (p.cod > 0) Amber else Mute
            )
        }
    }
}
