package lk.riderpulse.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REPO_URL = "https://github.com/thilanwickramasinghe89-ship-it/RiderPulse"
private const val PRIVACY_URL = REPO_URL + "/blob/main/PRIVACY.md"
private const val ISSUES_URL = REPO_URL + "/issues"

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val acc by Account.state.collectAsState()
    val per by vm.kmPerLitre.collectAsState()
    val price by vm.fuelPrice.collectAsState()
    val donation = stringResource(R.string.donation_info)

    var perText by rememberSaveable(per) { mutableStateOf(Fmt.one(per.toDouble())) }
    var priceText by rememberSaveable(price) { mutableStateOf(Fmt.one(price.toDouble())) }
    var fuelMsg by remember { mutableStateOf<String?>(null) }
    var backupMsg by remember { mutableStateOf<String?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deletePassword by rememberSaveable { mutableStateOf("") }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var deleteBusy by remember { mutableStateOf(false) }

    val versionText = remember {
        try {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "RiderPulse " + (pi.versionName ?: "") + " (build " + PackageInfoCompat.getLongVersionCode(pi) + ")"
        } catch (e: Exception) {
            "RiderPulse"
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Bold)

        if (acc.configured) {
            SettingsCard("Account") {
                Text("Signed in as", fontSize = 12.sp, color = Mute)
                Text(acc.email ?: "Account", fontWeight = FontWeight.SemiBold)
                Text(
                    if (acc.verified) "Email verified" else "Email not verified",
                    fontSize = 12.sp,
                    color = if (acc.verified) Brand else Danger
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { confirmSignOut = true },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Sign out") }
                    OutlinedButton(
                        onClick = {
                            deletePassword = ""
                            deleteError = null
                            deleting = true
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Delete account", color = Danger) }
                }
            }
        }

        SettingsCard("Fuel rules") {
            Text("Used to work out fuel money from your meter readings.", fontSize = 12.sp, color = Mute)
            OutlinedTextField(
                perText, { perText = it }, Modifier.fillMaxWidth(),
                label = { Text("Km per 1 litre") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            OutlinedTextField(
                priceText, { priceText = it }, Modifier.fillMaxWidth(),
                label = { Text("Price of 1 litre (Rs)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            val fm = fuelMsg
            if (fm != null) Text(fm, fontSize = 12.sp, color = Mute)
            Button(
                onClick = {
                    val k = perText.replace(',', '.').toFloatOrNull()
                    val pr = priceText.replace(',', '.').toFloatOrNull()
                    if (k != null && k > 0f && pr != null && pr > 0f) {
                        vm.setFuelRules(k, pr)
                        fuelMsg = "Saved. Days you already saved keep their old rule."
                    } else {
                        fuelMsg = "Enter numbers bigger than 0."
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Save fuel rules") }
        }

        SettingsCard("Your data") {
            Text(
                "Parcels, photos and fuel readings are stored on this phone. Back up the waybill photos now and then.",
                fontSize = 12.sp,
                color = Mute
            )
            val bm = backupMsg
            if (bm != null) Text(bm, fontSize = 12.sp, color = Mute)
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val zip = withContext(Dispatchers.IO) { Files.backupZip(ctx) }
                        if (zip != null) {
                            backupMsg = null
                            Files.shareZip(ctx, zip)
                        } else {
                            backupMsg = "No waybill photos saved yet."
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Back up waybill photos (ZIP)") }
        }

        if (donation.isNotBlank()) {
            SettingsCard("Support RiderPulse") { Text(donation, fontSize = 14.sp) }
        }

        SettingsCard("About") {
            OutlinedButton(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Privacy policy") }
            OutlinedButton(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ISSUES_URL))) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Report a problem") }
            Text(versionText, fontSize = 12.sp, color = Mute)
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("Your parcels stay on this phone. You will need to sign in again to open the app.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    Account.signOut()
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } }
        )
    }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { if (!deleteBusy) deleting = false },
            title = { Text("Delete account?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This removes your online account. Parcels and photos already on this phone are not deleted. Type your password to confirm.",
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        deletePassword, { deletePassword = it }, Modifier.fillMaxWidth(),
                        label = { Text("Password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    val de = deleteError
                    if (de != null) Text(de, color = Danger, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteBusy = true
                        deleteError = null
                        scope.launch {
                            val err = Account.deleteAccount(deletePassword)
                            deleteBusy = false
                            if (err != null) deleteError = err else deleting = false
                        }
                    },
                    enabled = deletePassword.isNotEmpty() && !deleteBusy
                ) { Text("Delete", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = false }, enabled = !deleteBusy) { Text("Cancel") }
            }
        )
    }
}
