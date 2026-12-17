package lk.riderpulse.app

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser

// Optional account. Works only when the build has google-services.json (see README).
object Account {
    fun available(ctx: Context): Boolean = FirebaseApp.getApps(ctx).isNotEmpty()

    fun user(ctx: Context): FirebaseUser? =
        if (available(ctx)) FirebaseAuth.getInstance().currentUser else null

    fun signIn(ctx: Context, email: String, password: String, done: (String?) -> Unit) {
        if (!available(ctx)) {
            done("Accounts are not set up in this build.")
            return
        }
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), password)
            .addOnCompleteListener { t -> done(if (t.isSuccessful) null else friendly(t.exception?.message)) }
    }

    fun signUp(ctx: Context, email: String, password: String, done: (String?) -> Unit) {
        if (!available(ctx)) {
            done("Accounts are not set up in this build.")
            return
        }
        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email.trim(), password)
            .addOnCompleteListener { t -> done(if (t.isSuccessful) null else friendly(t.exception?.message)) }
    }

    fun resetPassword(ctx: Context, email: String, done: (String?) -> Unit) {
        if (!available(ctx)) {
            done("Accounts are not set up in this build.")
            return
        }
        FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim())
            .addOnCompleteListener { t -> done(if (t.isSuccessful) null else friendly(t.exception?.message)) }
    }

    fun signOut(ctx: Context) {
        if (available(ctx)) FirebaseAuth.getInstance().signOut()
    }

    private fun friendly(msg: String?): String = msg ?: "Something went wrong. Check your internet and try again."
}
