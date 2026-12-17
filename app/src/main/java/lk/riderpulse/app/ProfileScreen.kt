package lk.riderpulse.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

private const val PRIVACY_URL = "https://github.com/thilanwickramasinghe89-ship-it/RiderPulse/blob/main/PRIVACY.md"

@Composable
fun ProfileScreen() {
    val ctx = LocalContext.current
    val available = Account.available(ctx)
    var user by remember { mutableStateOf(Account.user(ctx)) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val donation = stringResource(R.string.donation_info)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Profile", fontSize = 30.sp, fontWeight = FontWeight.Bold)

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Account (optional)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                val u = user
                if (!available) {
                    Text(
                        "Accounts are not switched on in this version. The app works fully without an account. All your data stays on this phone.",
                        fontSize = 13.sp,
                        color = Mute
                    )
                } else if (u != null) {
                    Text("Signed in as", fontSize = 12.sp, color = Mute)
                    Text(u.email ?: "Account", fontWeight = FontWeight.SemiBold)
                    OutlinedButton(
                        onClick = {
                            Account.signOut(ctx)
                            user = null
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Sign out") }
                } else {
                    Text(
                        "Sign in to link with your company and keep an account. You can use the app without one.",
                        fontSize = 13.sp,
                        color = Mute
                    )
                    OutlinedTextField(
                        email, { email = it }, Modifier.fillMaxWidth(),
                        label = { Text("Email") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    OutlinedTextField(
                        password, { password = it }, Modifier.fillMaxWidth(),
                        label = { Text("Password (6 or more characters)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    val m = message
                    if (m != null) Text(m, color = Danger, fontSize = 13.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                busy = true
                                Account.signIn(ctx, email, password) { err ->
                                    busy = false
                                    message = err
                                    if (err == null) user = Account.user(ctx)
                                }
                            },
                            enabled = !busy && email.isNotBlank() && password.length >= 6,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Sign in") }
                        OutlinedButton(
                            onClick = {
                                busy = true
                                Account.signUp(ctx, email, password) { err ->
                                    busy = false
                                    message = err
                                    if (err == null) user = Account.user(ctx)
                                }
                            },
                            enabled = !busy && email.isNotBlank() && password.length >= 6,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Create account") }
                    }
                    TextButton(
                        onClick = {
                            Account.resetPassword(ctx, email) { err ->
                                message = err ?: "Password reset email sent."
                            }
                        },
                        enabled = email.isNotBlank()
                    ) { Text("Forgot password") }
                }
            }
        }

        if (donation.isNotBlank()) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Support RiderPulse", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(donation, fontSize = 14.sp)
                }
            }
        }

        OutlinedButton(
            onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) },
            shape = RoundedCornerShape(12.dp)
        ) { Text("Privacy policy") }
        Text("RiderPulse 3.0", fontSize = 12.sp, color = Mute)
    }
}
