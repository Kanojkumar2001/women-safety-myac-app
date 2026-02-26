package com.project.safety.utils

import android.app.Activity
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider

class GoogleSignInHelper(
    private val activity: Activity,
    private val onSignInSuccess: (FirebaseUser) -> Unit,
    private val onSignInFailure: ((Exception) -> Unit)? = null
) {
    private val googleSignInClient: GoogleSignInClient

    init {
        // Note: You must replace 'YOUR_WEB_CLIENT_ID' with the real Client ID from your Firebase Console
        // Go to Firebase Console > Authentication > Sign-in method > Google > Web SDK configuration
        val webClientId = "643616016429-q6dtof24906djfeen0vt5j3eqaue07jd.apps.googleusercontent.com"
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId)
            .requestEmail()
            .build()
        googleSignInClient = GoogleSignIn.getClient(activity, gso)
    }

    fun getGoogleSignInClient(): GoogleSignInClient = googleSignInClient

    /**
     * Get the sign-in intent. 
     * @param forceAccountPicker If true, signs out the current Google session first so the account picker ALWAYS shows.
     */
    fun getSignInIntent(forceAccountPicker: Boolean = false): Intent {
        if (forceAccountPicker) {
            googleSignInClient.signOut()
        }
        return googleSignInClient.signInIntent
    }

    fun handleSignInResult(data: Intent?) {
        val task = GoogleSignIn.getSignedInAccountFromIntent(data)
        try {
            val account = task.getResult(ApiException::class.java)
            if (account != null) {
                firebaseAuthWithGoogle(account)
            } else {
                onSignInFailure?.invoke(IllegalStateException("Google sign-in yielded null account. Please check Google Play Services."))
            }
        } catch (e: ApiException) {
            val statusCode = e.statusCode
            val errorMessage = when (statusCode) {
                10 -> "Developer Error (10): This usually means your SHA-1 fingerprint is NOT registered in Firebase Console, or the package name is mismatched. \n\nFIX: Run './gradlew signingReport', copy the SHA-1 for 'debug', and add it to your Firebase Project Settings."
                7 -> "Network Error: Please check your internet connection."
                12500 -> "Sign-in failed: Internal error (12500). Usually related to SHA-1 or Google Play Services."
                12501 -> "Sign-in cancelled by user."
                8 -> "Internal Error (8): Please check your internet and play services."
                else -> "Google sign-in failed (Error $statusCode): ${e.message}"
            }
            android.util.Log.e("GoogleSignIn", "Error Code: $statusCode | $errorMessage")
            onSignInFailure?.invoke(Exception(errorMessage))
        }
    }

    private fun firebaseAuthWithGoogle(acct: GoogleSignInAccount) {
        val credential = GoogleAuthProvider.getCredential(acct.idToken, null)
        FirebaseAuth.getInstance().signInWithCredential(credential)
            .addOnCompleteListener(activity) { task ->
                if (task.isSuccessful) {
                    val user = FirebaseAuth.getInstance().currentUser
                    if (user != null) {
                        android.util.Log.d("GoogleSignIn", "Firebase auth successful for ${user.uid}")
                        onSignInSuccess(user)
                    } else {
                        val ex = IllegalStateException("Firebase user is null after Google sign-in")
                        android.util.Log.w("GoogleSignIn", ex.message ?: "Unknown Google sign-in error")
                        onSignInFailure?.invoke(ex)
                    }
                } else {
                    val ex = task.exception ?: Exception("Unknown Google sign-in error")
                    android.util.Log.w("GoogleSignIn", "Firebase auth failed: ${ex.message}")
                    onSignInFailure?.invoke(ex)
                }
            }
    }

    fun signOut(onComplete: (() -> Unit)? = null) {
        googleSignInClient.signOut().addOnCompleteListener {
            FirebaseAuth.getInstance().signOut()
            onComplete?.invoke()
        }
    }
}