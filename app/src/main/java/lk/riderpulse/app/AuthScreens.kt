package lk.riderpulse.app

import android.util.Patterns
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Shows the sign in screen first. The app opens only for a signed in account with a verified email.
@Composable
fun AuthGate(content: @Composable () -> Unit) {
    val st by Account.state.collectAsState()
    when {
        !st.configured -> content()
        !st.signedIn -> SignInScreen()
        !st.verified -> VerifyScreen(st.email)
        else -> content()
    }
}

@Composable
private fun AuthShell(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brand),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "RiderPulse",
                    modifier = Modifier.size(84.dp)
                )
            }
            Text("RiderPulse", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Brand)
            content()
        }
    }
}

@Composable
private fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    imeAction: ImeAction,
    onDone: () -> Unit
) {
    var show by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(
                    if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (show) "Hide password" else "Show password"
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() })
    )
}

@Composable
fun SignInScreen() {
    val scope = rememberCoroutineScope()
    var create by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val emailOk = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val canGo = !busy && emailOk &&
        (if (create) password.length >= 8 && confirm == password else password.isNotEmpty())

    fun submit() {
        if (!canGo) return
        busy = true
        error = null
        info = null
        scope.launch {
            val err = if (create) Account.signUp(email, password) else Account.signIn(email, password)
            busy = false
            error = err
        }
    }

    AuthShell {
        Text(
            if (create) "Create your account" else "Welcome back",
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Track parcels, cash on delivery and fuel in one place.",
            fontSize = 13.sp,
            color = Mute,
            textAlign = TextAlign.Center
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (create) {
                OutlinedButton(
                    onClick = { create = false; error = null; info = null },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Sign in") }
                Button(
                    onClick = {},
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Create account") }
            } else {
                Button(
                    onClick = {},
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Sign in") }
                OutlinedButton(
                    onClick = { create = true; error = null; info = null },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Create account") }
            }
        }
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
        )
        PasswordField(
            value = password,
            onChange = { password = it },
            label = if (create) "Password (8 or more characters)" else "Password",
            imeAction = if (create) ImeAction.Next else ImeAction.Done,
            onDone = { submit() }
        )
        if (create) {
            PasswordField(
                value = confirm,
                onChange = { confirm = it },
                label = "Confirm password",
                imeAction = ImeAction.Done,
                onDone = { submit() }
            )
            if (confirm.isNotEmpty() && confirm != password) {
                Text("Passwords do not match.", color = Danger, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
            }
        }
        val e = error
        if (e != null) Text(e, color = Danger, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
        val i = info
        if (i != null) Text(i, color = Mute, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { submit() },
            enabled = canGo,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = androidx.compose.ui.graphics.Color.White)
            } else {
                Text(if (create) "Create account" else "Sign in", fontWeight = FontWeight.Bold)
            }
        }
        if (create) {
            Text(
                "We will email you a link to confirm your address.",
                fontSize = 12.sp,
                color = Mute,
                textAlign = TextAlign.Center
            )
        } else {
            TextButton(
                onClick = {
                    if (!emailOk) {
                        error = "Type your email above first."
                    } else {
                        error = null
                        scope.launch {
                            val err = Account.resetPassword(email)
                            if (err != null) error = err
                            else info = "If an account exists for this email, a reset link was sent. Check your inbox and spam."
                        }
                    }
                },
                enabled = !busy
            ) { Text("Forgot password?") }
        }
    }
}

@Composable
fun VerifyScreen(email: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var cooldown by remember { mutableIntStateOf(0) }
    var sent by rememberSaveable { mutableStateOf(false) }

    fun send() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            val err = Account.sendVerificationEmail()
            busy = false
            if (err != null) {
                error = err
            } else {
                sent = true
                info = "Email sent. Check your inbox and spam folder."
                cooldown = 60
            }
        }
    }

    fun check() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                Account.refresh()
                if (!Account.state.value.verified) {
                    error = "Not verified yet. Open the link in the email first, then tap here again."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Could not check. Check your internet and try again."
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        if (Account.sendFirstCode) {
            Account.sendFirstCode = false
            send()
        }
    }
    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000)
            cooldown -= 1
        }
    }
    // While this screen is open, notice by itself when the link was opened
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000)
            try {
                Account.refresh()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
            }
        }
    }

    AuthShell {
        Text("Confirm your email", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (sent) "We sent a link to ${email ?: "your email"}. Open the email, tap the link, then come back here."
            else "Open the link we emailed to ${email ?: "your email"}, or send a new one.",
            fontSize = 13.sp,
            color = Mute,
            textAlign = TextAlign.Center
        )
        val e = error
        if (e != null) Text(e, color = Danger, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
        val i = info
        if (i != null && e == null) Text(i, color = Mute, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { check() },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = androidx.compose.ui.graphics.Color.White)
            } else {
                Text("I have confirmed", fontWeight = FontWeight.Bold)
            }
        }
        OutlinedButton(
            onClick = {
                try {
                    ctx.startActivity(
                        android.content.Intent.makeMainSelectorActivity(
                            android.content.Intent.ACTION_MAIN,
                            android.content.Intent.CATEGORY_APP_EMAIL
                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (ex: android.content.ActivityNotFoundException) {
                    error = "No email app found. Open your email yourself."
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("Open email app") }
        TextButton(onClick = { send() }, enabled = !busy && cooldown == 0) {
            Text(if (cooldown > 0) "Send again in ${cooldown}s" else "Send the email again")
        }
        TextButton(onClick = { Account.signOut() }) { Text("Use a different account") }
    }
}
