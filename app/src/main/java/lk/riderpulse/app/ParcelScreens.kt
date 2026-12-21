package lk.riderpulse.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ParcelScreen(vm: AppViewModel, id: Long, onBack: () -> Unit) {
    val parcels by vm.parcels.collectAsState()
    val photos by vm.photos.collectAsState()
    val allEvents by vm.events.collectAsState()
    val p = parcels.firstOrNull { it.id == id }
    if (p == null) {
        Column(Modifier.padding(20.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Parcel not found")
        }
        return
    }
    val ctx = LocalContext.current
    var note by rememberSaveable(p.id) { mutableStateOf(p.note) }
    var ask by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val st = pendingStatus
        val path = pendingPath
        if (ok && st != null && path != null) {
            vm.mark(p, st, note, path)
            pendingStatus = null
            pendingPath = null
            onBack()
        } else {
            if (path != null) File(path).delete()
            pendingStatus = null
            pendingPath = null
        }
    }

    val mine = photos.filter { it.parcelId == p.id }

    // The newest photo of this waybill (an earlier status photo, or the scan photo), so it need not be taken again
    val earlier: String? = mine.maxByOrNull { it.takenAt }?.path?.takeIf { File(it).exists() }
        ?: p.labelPhoto.takeIf { it.isNotBlank() && File(it).exists() }

    var attachPath by rememberSaveable { mutableStateOf<String?>(null) }
    val attachCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = attachPath
        if (path != null) {
            if (ok) vm.attachPhoto(p, path) else File(path).delete()
        }
        attachPath = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text(p.orderId, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(p.customer.ifBlank { "No name" }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(p.address.ifBlank { "No address" }, fontSize = 14.sp, color = Mute)
                if (p.phone.isNotBlank()) Text(p.phone, fontSize = 14.sp, color = Mute)
                if (p.phone2.isNotBlank()) Text(p.phone2, fontSize = 14.sp, color = Mute)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cash on delivery", fontSize = 13.sp, color = Mute)
                    Text(
                        if (p.cod > 0) Fmt.rs(p.cod) else "Paid",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Amber
                    )
                }
                Text("Status: " + Status.label(p.status) + " (" + p.statusDate + ")", fontSize = 13.sp, color = Mute)
            }
        }
        if (p.phone.isNotBlank()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { Actions.dial(ctx, p.phone) },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Call") }
                OutlinedButton(
                    onClick = { Actions.whatsapp(ctx, p.phone) },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("WhatsApp") }
            }
        }
        SectionTitle("Mark this parcel")
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Note (reason, new date...)") }
        )
        Button(
            onClick = { ask = Status.DELIVERED },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text("Delivered, cash collected", fontWeight = FontWeight.Bold) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { ask = Status.RESCHEDULED },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Reschedule") }
            OutlinedButton(
                onClick = { ask = Status.RETURNED },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger)
            ) { Text("Returned") }
        }
        if (p.status != Status.PENDING && mine.none { it.status == p.status }) {
            SectionTitle("No " + Status.label(p.status) + " waybill photo yet")
            if (p.labelPhoto.isNotBlank() && File(p.labelPhoto).exists()) {
                OutlinedButton(
                    onClick = { vm.useLabelPhoto(p) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Use the scan photo as waybill photo") }
            }
            OutlinedButton(
                onClick = {
                    val f = Files.newWaybill(ctx, p.status, p.orderId)
                    attachPath = f.absolutePath
                    attachCamera.launch(Files.uri(ctx, f))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Take a waybill photo now") }
        }
        if (p.labelPhoto.isNotBlank() && File(p.labelPhoto).exists()) {
            SectionTitle("Label photo (scan proof)")
            Thumb(
                p.labelPhoto,
                Modifier
                    .size(140.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { viewing = p.labelPhoto }
            )
        }
        if (mine.isNotEmpty()) {
            SectionTitle("Waybill photos")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                mine.forEach { ph ->
                    Column(Modifier.clickable { viewing = ph.path }) {
                        Thumb(ph.path, Modifier.size(96.dp).clip(RoundedCornerShape(10.dp)))
                        Text(Status.label(ph.status), fontSize = 11.sp, color = Mute)
                    }
                }
            }
        }
        val story = allEvents.filter { it.parcelId == p.id }
        SectionTitle("History")
        Timeline(story) { viewing = it }
        TextButton(onClick = { confirmDelete = true }) { Text("Delete this parcel", color = Danger) }
    }

    val view = viewing
    if (view != null) PhotoViewer(view) { viewing = null }

    val asking = ask
    if (asking != null) {
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text("Mark as " + Status.label(asking)) },
            text = {
                Text(
                    if (earlier != null) "This waybill already has a photo. Use it again, or take a new one. It is saved in the " +
                        Status.label(asking) + " folder."
                    else "Take a photo of the waybill. It is saved in the " + Status.label(asking) + " folder."
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (earlier != null) {
                        TextButton(onClick = {
                            vm.markWithPhotoFrom(p, asking, note, earlier)
                            ask = null
                            onBack()
                        }) { Text("Use the earlier photo") }
                    }
                    TextButton(onClick = {
                        val file = Files.newWaybill(ctx, asking, p.orderId)
                        pendingStatus = asking
                        pendingPath = file.absolutePath
                        ask = null
                        camera.launch(Files.uri(ctx, file))
                    }) { Text("Take a new photo") }
                    TextButton(onClick = {
                        vm.mark(p, asking, note, null)
                        ask = null
                        onBack()
                    }) { Text("Without photo") }
                    TextButton(onClick = { ask = null }) { Text("Cancel") }
                }
            }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete parcel?") },
            text = { Text("This removes the parcel record. Saved waybill photos stay in their folders.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteParcel(p)
                    onBack()
                }) { Text("Delete", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AddParcelScreen(vm: AppViewModel, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var orderId by rememberSaveable { mutableStateOf("") }
    var customer by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var phone2 by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var cod by rememberSaveable { mutableStateOf("") }
    var scanPath by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var scanned by remember { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = scanPath
        if (!ok && path != null) {
            File(path).delete()
            scanPath = null
        }
        if (ok && path != null) {
            scope.launch {
                busy = true
                val text = Ocr.read(ctx, Files.uri(ctx, File(path)))
                val r = LabelParser.parse(text, vm.skipPhones())
                vm.addSkipPhones(r.senderPhones)
                if (r.orderId.isNotEmpty()) orderId = r.orderId
                if (r.customer.isNotEmpty()) customer = r.customer
                if (r.phone.isNotEmpty()) phone = r.phone
                if (r.phone2.isNotEmpty()) phone2 = r.phone2
                if (r.address.isNotEmpty()) address = r.address
                if (r.cod > 0) cod = r.cod.toString()
                scanned = true
                busy = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Add parcel", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = {
                scanPath?.let { File(it).delete() }
                val f = Files.newScan(ctx)
                scanPath = f.absolutePath
                camera.launch(Files.uri(ctx, f))
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text("Scan label with camera", fontWeight = FontWeight.Bold) }
        OutlinedButton(
            onClick = {
                GmsBarcodeScanning.getClient(ctx).startScan()
                    .addOnSuccessListener { b ->
                        val raw = b.rawValue.orEmpty()
                        if (raw.isNotBlank()) orderId = LabelParser.normCod(raw)
                    }
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text("Scan barcode (COD number)") }
        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Text("Reading the label...", color = Mute)
            }
        }
        if (scanned && !busy) {
            Text(
                "Check each field below before saving. Fix anything that looks wrong.",
                fontSize = 12.sp,
                color = Mute
            )
        }
        val shot = scanPath
        if (scanned && shot != null && File(shot).exists()) {
            Text("Label photo is saved with this parcel as proof.", fontSize = 12.sp, color = Mute)
            Thumb(shot, Modifier.size(120.dp).clip(RoundedCornerShape(10.dp)))
        }
        OutlinedTextField(orderId, { orderId = it }, Modifier.fillMaxWidth(), label = { Text("COD number (e.g. cod1016385)") }, singleLine = true)
        OutlinedTextField(customer, { customer = it }, Modifier.fillMaxWidth(), label = { Text("Customer name") }, singleLine = true)
        OutlinedTextField(
            phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("Phone") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )
        OutlinedTextField(
            phone2, { phone2 = it }, Modifier.fillMaxWidth(), label = { Text("Second phone (optional)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )
        OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("Address") }, minLines = 2)
        OutlinedTextField(
            cod, { cod = it.filter { c -> c.isDigit() } }, Modifier.fillMaxWidth(),
            label = { Text("Value to collect (Rs), 0 if paid") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        val err = error
        if (err != null) Text(err, color = Danger, fontSize = 13.sp)
        Button(
            onClick = {
                val id = LabelParser.normCod(orderId)
                if (id.isEmpty()) {
                    error = "Enter the COD number."
                } else if (vm.orderExists(id)) {
                    error = "This COD number is already saved."
                } else {
                    vm.addParcel(
                        Parcel(
                            orderId = id,
                            customer = customer.trim(),
                            phone = phone.trim(),
                            phone2 = phone2.trim(),
                            address = address.trim(),
                            cod = cod.toLongOrNull() ?: 0L,
                            statusDate = Dates.today(),
                            labelPhoto = if (scanned && shot != null && File(shot).exists()) shot else ""
                        ),
                        onDone
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text("Save parcel", fontWeight = FontWeight.Bold) }
    }
}
