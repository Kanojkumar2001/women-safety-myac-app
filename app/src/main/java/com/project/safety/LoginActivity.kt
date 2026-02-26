package com.project.safety

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.project.safety.databinding.ActivityLoginBinding
import com.project.safety.utils.Constants
import com.project.safety.utils.SharedPrefManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import android.text.InputType
import java.util.concurrent.Executor
import com.google.firebase.auth.FirebaseUser
import com.project.safety.utils.GoogleSignInHelper
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var sharedPref: SharedPrefManager
    private lateinit var executor: Executor
    private lateinit var biometricPrompt: BiometricPrompt
    private lateinit var promptInfo: BiometricPrompt.PromptInfo
    private lateinit var googleSignInHelper: GoogleSignInHelper
    private val googleSignInClient: com.google.android.gms.auth.api.signin.GoogleSignInClient get() = googleSignInHelper.getGoogleSignInClient()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = Firebase.auth
        db = Firebase.firestore
        sharedPref = SharedPrefManager.getInstance(this)
        
        setupBiometric()
        setupGoogleSignIn()
        setupClickListeners()

        // Check if user is already logged in
        if (sharedPref.isLoggedIn()) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        } else {
            // Auto-trigger biometric if enabled and credentials exist
            if (sharedPref.isBiometricEnabled() && sharedPref.getUserEmail() != null) {
                binding.root.postDelayed({
                    startBiometricLogin()
                }, 500)
            }
        }
    }

    private fun setupClickListeners() {
        binding.btnLogin.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString()

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please enter email and password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please enter email and password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            loginUser(email, password)
        }

        binding.btnRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        binding.btnPhoneLogin.setOnClickListener {
            startActivity(Intent(this, PhoneLoginActivity::class.java))
        }

        binding.btnBiometricLogin.setOnClickListener {
            startBiometricLogin()
        }
        
        binding.btnGoogleLogin.setOnClickListener {
            val signInIntent = googleSignInHelper.getSignInIntent(forceAccountPicker = true)
            startActivityForResult(signInIntent, Constants.RC_SIGN_IN)
        }
        
        binding.tvForgotPassword.setOnClickListener {
            showForgotPasswordDialog()
        }
    }
    
    private fun setupGoogleSignIn() {
        googleSignInHelper = GoogleSignInHelper(
            activity = this,
            onSignInSuccess = { firebaseUser -> handleGoogleLoginSuccess(firebaseUser) },
            onSignInFailure = { e ->
                binding.progressBar.visibility = android.view.View.GONE
                Toast.makeText(
                    this,
                    "Google sign-in failed: ${e.message ?: "Unknown error"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    private fun handleGoogleLoginSuccess(user: FirebaseUser) {
        val email = user.email ?: ""
        val displayName = user.displayName ?: ""
        binding.progressBar.visibility = android.view.View.VISIBLE
        
        sharedPref.setLoggedIn(true)
        sharedPref.saveAuthToken(user.uid)
        sharedPref.saveFirebaseUserId(user.uid)
        
        if (email.isNotEmpty()) {
            sharedPref.saveUserEmail(email)
        }

        // Fetch profile info if available, otherwise create a basic profile
        fetchUserProfileFromFirestore(user.uid, email, displayName)

        Toast.makeText(this, "Login successful with Google", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun loginUser(email: String, password: String) {
        binding.progressBar.visibility = android.view.View.VISIBLE

        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                binding.progressBar.visibility = android.view.View.GONE

                if (task.isSuccessful) {
                    val user = auth.currentUser
                    user?.let {
                        sharedPref.setLoggedIn(true)
                        sharedPref.saveAuthToken(user.uid)
                        sharedPref.saveFirebaseUserId(user.uid)
                        sharedPref.saveUserEmail(email) // Save email for biometric login
                        
                        // Fetch and save user profile from Firestore
                        fetchUserProfileFromFirestore(user.uid, email)

                        Toast.makeText(this, "Login successful", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    }
                } else {
                    val errorMsg = task.exception?.message ?: "Unknown error"
                    Toast.makeText(
                        this,
                        "Login failed: $errorMsg",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    
    private fun setupBiometric() {
        executor = ContextCompat.getMainExecutor(this)
        biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    Toast.makeText(this@LoginActivity, "Authentication error: $errString", Toast.LENGTH_SHORT).show()
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    // Auto-login with saved credentials
                    val savedEmail = sharedPref.getUserEmail()
                    if (savedEmail != null) {
                        sharedPref.setLoggedIn(true)
                        Toast.makeText(this@LoginActivity, "Biometric login successful", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                        finish()
                    } else {
                        Toast.makeText(this@LoginActivity, 
                            "Biometric login requires a previous successful login. Please login with Email/Password or Google first.", 
                            Toast.LENGTH_LONG).show()
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(this@LoginActivity, "Authentication failed", Toast.LENGTH_SHORT).show()
                }
            })

        promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Biometric Login")
            .setSubtitle("Log in using your biometric credential")
            .setNegativeButtonText("Cancel")
            .build()
    }

    private fun startBiometricLogin() {
        val biometricManager = BiometricManager.from(this)
        when (biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS ->
                biometricPrompt.authenticate(promptInfo)
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                Toast.makeText(this, "No biometric hardware available", Toast.LENGTH_SHORT).show()
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                Toast.makeText(this, "Biometric hardware unavailable", Toast.LENGTH_SHORT).show()
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                Toast.makeText(this, "No biometric credentials enrolled", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun showForgotPasswordDialog() {
        val builder = android.app.AlertDialog.Builder(this)
        val input = android.widget.EditText(this)
        input.hint = "Enter your email"
        input.inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        
        builder.setTitle("Reset Password")
            .setMessage("Enter your email to receive password reset link")
            .setView(input)
            .setPositiveButton("Send") { _, _ ->
                val email = input.text.toString().trim()
                if (email.isNotEmpty()) {
                    sendPasswordResetEmail(email)
                } else {
                    Toast.makeText(this, "Please enter email", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    
    private fun sendPasswordResetEmail(email: String) {
        auth.sendPasswordResetEmail(email)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    Toast.makeText(this, "Password reset email sent", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Failed: ${task.exception?.message}", Toast.LENGTH_SHORT).show()
                }
            }
    }
    
    
    private fun fetchUserProfileFromFirestore(uid: String, email: String, displayName: String = "") {
        db.collection(Constants.COLLECTION_USERS)
            .document(uid)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    val firestoreUser = document.toObject(com.project.safety.models.User::class.java)
                    firestoreUser?.let { user ->
                        // Save user profile to local storage
                        val userProfile = com.project.safety.models.UserProfile(
                            name = user.name,
                            email = user.email,
                            phone = user.phone,
                            bloodGroup = user.bloodGroup,
                            city = user.city,
                            age = user.age,
                            nativeLocation = user.nativeLocation,
                            fatherName = user.fatherName,
                            motherName = user.motherName,
                            occupation = user.occupation,
                            medicalConditions = user.medicalConditions,
                            photoUrl = user.profilePhotoUrl
                        )
                        sharedPref.saveUserProfile(userProfile)
                    }
                } else {
                    // If no profile exists, create basic profile and save to both local and Firestore
                    val finalName = if (displayName.isNotEmpty()) displayName else (auth.currentUser?.displayName ?: "")
                    
                    val basicProfile = com.project.safety.models.UserProfile(
                        name = finalName,
                        email = email,
                        phone = ""
                    )
                    sharedPref.saveUserProfile(basicProfile)
                    
                    // Also save to Firestore so it's available in ProfileDashboard
                    val newUser = com.project.safety.models.User(
                        id = uid,
                        name = finalName,
                        email = email
                    )
                    db.collection(Constants.COLLECTION_USERS).document(uid).set(newUser)
                        .addOnFailureListener { e ->
                            android.util.Log.e("LoginActivity", "Failed to create basic user in Firestore: ${e.message}")
                        }
                }
            }
            .addOnFailureListener { e ->
                android.util.Log.e("LoginActivity", "Failed to fetch profile: ${e.message}")
                // Save basic profile as fallback
                val finalName = if (displayName.isNotEmpty()) displayName else (auth.currentUser?.displayName ?: "")
                val basicProfile = com.project.safety.models.UserProfile(
                    name = finalName,
                    email = email,
                    phone = ""
                )
                sharedPref.saveUserProfile(basicProfile)
            }
    }
    
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        
        if (requestCode == Constants.RC_SIGN_IN) {
            googleSignInHelper.handleSignInResult(data)
        }
    }
}
