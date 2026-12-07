package com.example.resumecraft.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthOutcome {
    data class Success(val user: FirebaseUser) : AuthOutcome
    data object Cancelled : AuthOutcome
    data class Error(val message: String) : AuthOutcome
}

sealed interface AccountDeletionResult {
    data object Deleted : AccountDeletionResult
    data object RequiresRecentLogin : AccountDeletionResult
    data class Error(val message: String) : AccountDeletionResult
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class GoogleAuthManager(
    private val auth: FirebaseAuth = Firebase.auth
) {
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    fun observeAuthState(): Flow<FirebaseUser?> = auth.authStateFlow()

    /**
     * Silent auto sign-in using GetGoogleIdOption (one option per GetCredentialRequest).
     */
    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (FirebaseUser) -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        val existing = auth.currentUser
        if (existing != null) {
            onAuthSuccess(existing)
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        if (clientId.isBlank()) {
            onUnauthenticated()
            return
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val result = credentialManager.getCredential(context, request)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val authResult = auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    val user = authResult.user
                    if (user != null) {
                        onAuthSuccess(user)
                    } else {
                        onUnauthenticated()
                    }
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: NoCredentialException) {
                onUnauthenticated()
            } catch (e: Exception) {
                Log.d(TAG, "Silent sign-in unavailable: ${e.message}")
                onUnauthenticated()
            }
        }
    }

    /**
     * Interactive Google Sign-In using GetSignInWithGoogleOption (strictly one option per request).
     */
    suspend fun signInInteractive(
        activity: Activity,
        credentialManager: CredentialManager
    ): AuthOutcome {
        val clientId = try {
            activity.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return AuthOutcome.Error("Google Sign-In configuration missing: default_web_client_id not found.")
        }
        if (clientId.isBlank()) {
            return AuthOutcome.Error("Google Sign-In client ID is empty.")
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(googleIdToken, null))
                    .await()
                val user = authResult.user
                if (user != null) {
                    AuthOutcome.Success(user)
                } else {
                    AuthOutcome.Error("Authentication succeeded but no user profile was returned.")
                }
            } else {
                AuthOutcome.Error("Unsupported credential type returned by Google Sign-In.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            AuthOutcome.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            AuthOutcome.Error(e.localizedMessage ?: "Google Sign-In failed. Check your network connection.")
        }
    }

    /**
     * Clears Credential Manager state and signs out from Firebase Auth inside NonCancellable.
     */
    suspend fun signOut(
        credentialManager: CredentialManager,
        beforeSignOut: suspend () -> Unit = {}
    ) {
        withContext(NonCancellable) {
            try {
                beforeSignOut()
            } catch (e: Exception) {
                Log.w(TAG, "Pre-sign-out cleanup encountered an issue: ${e.message}")
            }
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }

    /**
     * Deletes cloud data via callback, clears local cache, and deletes the Firebase Auth user.
     */
    suspend fun deleteAccount(
        credentialManager: CredentialManager,
        deleteCloudAndLocalData: suspend (uid: String) -> Result<Unit>
    ): AccountDeletionResult {
        val user = auth.currentUser
            ?: return AccountDeletionResult.Error("No signed-in user found.")
        return withContext(NonCancellable) {
            try {
                val dataResult = deleteCloudAndLocalData(user.uid)
                if (dataResult.isFailure) {
                    return@withContext AccountDeletionResult.Error(
                        dataResult.exceptionOrNull()?.localizedMessage
                            ?: "Could not delete cloud resume records."
                    )
                }
                user.delete().await()
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                auth.signOut()
                AccountDeletionResult.Deleted
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                Log.w(TAG, "Recent login required before deleting Firebase account", e)
                AccountDeletionResult.RequiresRecentLogin
            } catch (e: Exception) {
                Log.e(TAG, "Account deletion failed", e)
                AccountDeletionResult.Error(
                    e.localizedMessage ?: "Account deletion failed. Please try again."
                )
            }
        }
    }

    companion object {
        private const val TAG = "Auth"
    }
}
