package lk.riderpulse.app

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

data class AccountState(
    // false when the build has no google-services.json: the app then works without sign in
    val configured: Boolean = false,
    val uid: String? = null,
    val email: String? = null,
    val verified: Boolean = false
) {
    val signedIn: Boolean get() = uid != null
}

// Email and password account. The email is verified with a 6-digit code sent by our Cloud Function.
object Account {
    private const val REGION = "asia-south1"

    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state

    private var started = false

    // Set right after sign up so the verify screen sends the first code by itself
    @Volatile
    var sendFirstCode: Boolean = false

    fun init(ctx: Context) {
        if (started) return
        started = true
        if (FirebaseApp.getApps(ctx).isEmpty()) {
            _state.value = AccountState(configured = false)
            return
        }
        val auth = FirebaseAuth.getInstance()
        publish(auth.currentUser)
        auth.addAuthStateListener { publish(it.currentUser) }
    }

    private fun publish(u: FirebaseUser?) {
        _state.value = AccountState(
            configured = true,
            uid = u?.uid,
            email = u?.email,
            verified = u?.isEmailVerified == true
        )
    }

    private fun auth(): FirebaseAuth = FirebaseAuth.getInstance()

    private fun functions(): FirebaseFunctions = FirebaseFunctions.getInstance(REGION)

    // Every call returns null on success, or a short message to show the person
    private suspend fun guarded(block: suspend () -> Unit): String? = try {
        block()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        friendly(e)
    }

    suspend fun signIn(email: String, password: String): String? = guarded {
        auth().signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun signUp(email: String, password: String): String? = guarded {
        auth().createUserWithEmailAndPassword(email.trim(), password).await()
        sendFirstCode = true
    }

    suspend fun resetPassword(email: String): String? = guarded {
        auth().sendPasswordResetEmail(email.trim()).await()
    }

    fun signOut() {
        sendFirstCode = false
        if (_state.value.configured) auth().signOut()
    }

    // Asks the server to email a new 6-digit code. Returns the masked address that got it.
    suspend fun sendCode(): Result<String> = try {
        val res = functions().getHttpsCallable("sendCode").call().await()
        val data = res.getData() as? Map<*, *>
        if (data?.get("alreadyVerified") == true) {
            refresh()
            Result.success("")
        } else {
            Result.success(data?.get("email") as? String ?: "your email")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(Exception(friendly(e)))
    }

    suspend fun verifyCode(code: String): String? = guarded {
        functions().getHttpsCallable("verifyCode").call(mapOf("code" to code)).await()
        refresh()
    }

    // Picks up the verified flag the server just set
    suspend fun refresh() {
        val u = auth().currentUser ?: return
        u.reload().await()
        u.getIdToken(true).await()
        publish(auth().currentUser)
    }

    // Deleting needs a recent sign in, so the password is asked again
    suspend fun deleteAccount(password: String): String? = guarded {
        val u = auth().currentUser ?: return@guarded
        val mail = u.email ?: return@guarded
        u.reauthenticate(EmailAuthProvider.getCredential(mail, password)).await()
        u.delete().await()
        signOut()
    }

    private fun friendly(e: Exception): String = when (e) {
        is FirebaseNetworkException -> "No internet. Check your connection and try again."
        is FirebaseFunctionsException -> when (e.code) {
            FirebaseFunctionsException.Code.UNAVAILABLE,
            FirebaseFunctionsException.Code.DEADLINE_EXCEEDED ->
                if (e.message?.contains("expired", ignoreCase = true) == true) e.message.orEmpty()
                else "Could not reach the server. Check your internet and try again."
            FirebaseFunctionsException.Code.NOT_FOUND ->
                "The email service is not switched on yet. Try again later."
            FirebaseFunctionsException.Code.INTERNAL,
            FirebaseFunctionsException.Code.UNKNOWN ->
                e.message?.takeIf { it.length < 120 && it != "INTERNAL" } ?: "Something went wrong. Try again."
            else -> e.message ?: "Something went wrong. Try again."
        }
        is FirebaseAuthException -> when (e.errorCode) {
            "ERROR_INVALID_EMAIL" -> "That email address does not look right."
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_USER_NOT_FOUND" ->
                "Wrong email or password."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "An account with this email already exists. Sign in instead."
            "ERROR_WEAK_PASSWORD" -> "Choose a stronger password (8 or more characters)."
            "ERROR_USER_DISABLED" -> "This account has been turned off."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many tries. Wait a few minutes and try again."
            "ERROR_REQUIRES_RECENT_LOGIN" -> "Please sign in again and retry."
            else -> "Could not sign in. Try again."
        }
        else -> "Something went wrong. Check your internet and try again."
    }
}
