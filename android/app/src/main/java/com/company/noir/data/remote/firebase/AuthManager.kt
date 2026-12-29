package com.company.noir.data.remote.firebase

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.company.noir.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

sealed class AuthResult {
    data class Success(val user: FirebaseUser) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

class AuthManager(private val context: Context) {

    val isConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    private val auth: FirebaseAuth?
        get() = if (isConfigured) FirebaseAuth.getInstance() else null

    val currentUser: FirebaseUser?
        get() = auth?.currentUser

    val authStateFlow: Flow<FirebaseUser?> = if (!isConfigured) {
        flowOf(null)
    } else {
        callbackFlow {
            val firebaseAuth = FirebaseAuth.getInstance()
            val listener = FirebaseAuth.AuthStateListener { state ->
                trySend(state.currentUser)
            }
            firebaseAuth.addAuthStateListener(listener)
            trySend(firebaseAuth.currentUser)
            awaitClose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    suspend fun signInWithEmail(email: String, password: String): AuthResult {
        val instance = auth ?: return AuthResult.Error("Firebase is not configured yet. Add google-services.json to enable accounts.")
        return runCatching {
            val result = instance.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: return AuthResult.Error("Sign-in succeeded without user profile")
            AuthResult.Success(user)
        }.getOrElse { AuthResult.Error(mapAuthError(it)) }
    }

    suspend fun registerWithEmail(name: String, email: String, password: String): AuthResult {
        val instance = auth ?: return AuthResult.Error("Firebase is not configured yet. Add google-services.json to enable accounts.")
        return runCatching {
            val result = instance.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: return AuthResult.Error("Registration failed")
            if (name.isNotBlank()) {
                user.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()
                ).await()
            }
            runCatching { user.sendEmailVerification().await() }
            AuthResult.Success(user)
        }.getOrElse { AuthResult.Error(mapAuthError(it)) }
    }

    suspend fun signInWithGoogle(activityContext: Context): AuthResult {
        val instance = auth ?: return AuthResult.Error("Firebase is not configured yet.")
        val webClientId = context.getString(R.string.default_web_client_id).trim()
        if (webClientId.isBlank() || webClientId.startsWith("REPLACE_")) {
            return AuthResult.Error(
                "Google Sign-In requires SHA-1/SHA-256 registration in Firebase Console and default_web_client_id in strings.xml."
            )
        }
        return runCatching {
            val credentialManager = CredentialManager.create(activityContext)
            val response = try {
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                credentialManager.getCredential(activityContext, request)
            } catch (_: NoCredentialException) {
                // Fall back to explicit Sign in with Google flow if no cached Google ID credential is offered
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                credentialManager.getCredential(activityContext, fallbackRequest)
            }
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authRes = instance.signInWithCredential(firebaseCred).await()
                val user = authRes.user ?: return AuthResult.Error("Google sign-in returned no user")
                AuthResult.Success(user)
            } else {
                AuthResult.Error("Unsupported credential type returned")
            }
        }.getOrElse { AuthResult.Error(mapAuthError(it)) }
    }

    suspend fun sendPasswordReset(email: String): AuthResult {
        val instance = auth ?: return AuthResult.Error("Firebase is not configured yet.")
        return runCatching {
            instance.sendPasswordResetEmail(email.trim()).await()
            val user = instance.currentUser
            if (user != null) AuthResult.Success(user)
            else AuthResult.Error("Password reset email sent to ${email.trim()}")
        }.getOrElse { AuthResult.Error(mapAuthError(it)) }
    }

    suspend fun sendEmailVerification(): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching {
            user.sendEmailVerification().await()
            Unit
        }
    }

    suspend fun reloadCurrentUser(): FirebaseUser? {
        val user = currentUser ?: return null
        return runCatching {
            user.reload().await()
            auth?.currentUser
        }.getOrNull()
    }

    suspend fun updateDisplayName(name: String): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching {
            user.updateProfile(
                UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()
            ).await()
            Unit
        }
    }

    fun signOut() {
        auth?.signOut()
    }

    suspend fun deleteAccount(): Result<Unit> {
        val user = currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return runCatching {
            user.delete().await()
            Unit
        }
    }

    private fun mapAuthError(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            msg.contains("INVALID_LOGIN_CREDENTIALS", true) ||
                msg.contains("wrong-password", true) ||
                msg.contains("invalid password", true) -> "Incorrect email or password."
            msg.contains("email address is already in use", true) -> "An account with this email already exists."
            msg.contains("badly formatted", true) -> "Please enter a valid email address."
            msg.contains("OPERATION_NOT_ALLOWED", true) ->
                "This sign-in provider is not enabled in Firebase Console (Authentication -> Sign-in method)."
            msg.contains("network error", true) -> "Network connection lost. Please try again."
            msg.contains("too many requests", true) -> "Too many attempts. Please wait a moment and try again."
            msg.contains("user-disabled", true) -> "This account has been disabled."
            msg.contains("weak password", true) || msg.contains("at least 6 characters", true) ->
                "Password must be at least 6 characters."
            msg.contains("canceled", true) || msg.contains("cancelled", true) -> "Sign-in was canceled."
            msg.contains("10:") || msg.contains("DEVELOPER_ERROR", true) ->
                "Google Sign-In configuration error (10). Verify SHA-1/SHA-256 and Web Client ID in Firebase Console."
            else -> msg.ifBlank { "Authentication failed. Please try again." }
        }
    }
}
