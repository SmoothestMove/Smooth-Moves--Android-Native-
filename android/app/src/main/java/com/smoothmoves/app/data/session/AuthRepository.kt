package com.smoothmoves.app.data.session

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.smoothmoves.app.BuildConfig
import com.smoothmoves.app.core.AppResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await

data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val usesPasswordProvider: Boolean,
    val initials: String? = null,
)

sealed interface AuthState {
    data object Initializing : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val user: AuthUser) : AuthState
}

enum class AuthError {
    OFFLINE,
    INVALID_EMAIL,
    WEAK_PASSWORD,
    WRONG_CREDENTIALS,
    EMAIL_ALREADY_IN_USE,
    TOO_MANY_REQUESTS,
    GOOGLE_NOT_CONFIGURED,
    GOOGLE_CANCELLED,
    REAUTH_REQUIRED,
    NOT_CONFIGURED,
    UNKNOWN,
}

interface AuthRepository {
    val authState: StateFlow<AuthState>

    suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser, AuthError>

    suspend fun createAccountWithEmail(
        displayName: String,
        email: String,
        password: String,
    ): AppResult<AuthUser, AuthError>

    suspend fun signInWithGoogleIdToken(idToken: String): AppResult<AuthUser, AuthError>

    suspend fun signInWithGoogleWebProvider(activity: Activity): AppResult<AuthUser, AuthError> =
        AppResult.Failure(AuthError.GOOGLE_NOT_CONFIGURED)

    suspend fun sendPasswordReset(email: String): AppResult<Unit, AuthError>

    suspend fun reauthenticateWithPassword(password: String): AppResult<Unit, AuthError>

    suspend fun reauthenticateWithGoogleIdToken(idToken: String): AppResult<Unit, AuthError>

    fun signOut()
}

class FirebaseAuthRepository(
    private val appContext: Context,
    private val networkMonitor: NetworkMonitor,
    appScope: CoroutineScope,
    private val emulatorHost: String = DEFAULT_EMULATOR_HOST,
    private val emulatorPort: Int = DEFAULT_AUTH_PORT,
    private val useEmulators: Boolean = BuildConfig.USE_FIREBASE_EMULATORS,
) : AuthRepository {

    private var emulatorConfigured = false

    private fun authOrNull(): FirebaseAuth? {
        if (FirebaseApp.getApps(appContext).isEmpty()) return null
        val auth = FirebaseAuth.getInstance()
        synchronized(this) {
            if (useEmulators && !emulatorConfigured) {
                runCatching { auth.useEmulator(emulatorHost, emulatorPort) }
                emulatorConfigured = true
            }
        }
        return auth
    }

    override val authState: StateFlow<AuthState> = callbackFlow {
        val auth = authOrNull()
        if (auth == null) {
            trySend(AuthState.SignedOut)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val current = firebaseAuth.currentUser?.toAuthUser()
            trySend(if (current != null) AuthState.SignedIn(current) else AuthState.SignedOut)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.stateIn(
        scope = appScope,
        started = SharingStarted.Eagerly,
        initialValue = AuthState.Initializing,
    )

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): AppResult<AuthUser, AuthError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(AuthError.OFFLINE)
        val auth = authOrNull() ?: return AppResult.Failure(AuthError.NOT_CONFIGURED)
        return try {
            val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user?.toAuthUser() ?: return AppResult.Failure(AuthError.UNKNOWN)
            AppResult.Success(user)
        } catch (t: Throwable) {
            AppResult.Failure(mapAuthThrowable(t))
        }
    }

    override suspend fun createAccountWithEmail(
        displayName: String,
        email: String,
        password: String,
    ): AppResult<AuthUser, AuthError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(AuthError.OFFLINE)
        val auth = authOrNull() ?: return AppResult.Failure(AuthError.NOT_CONFIGURED)
        return try {
            val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
            val firebaseUser = result.user ?: return AppResult.Failure(AuthError.UNKNOWN)
            val trimmedName = displayName.trim()
            if (trimmedName.isNotEmpty()) {
                val profileUpdate = UserProfileChangeRequest.Builder()
                    .setDisplayName(trimmedName)
                    .build()
                runCatching { firebaseUser.updateProfile(profileUpdate).await() }
            }
            AppResult.Success(
                firebaseUser.toAuthUser().copy(
                    displayName = trimmedName.ifEmpty { firebaseUser.displayName },
                ),
            )
        } catch (t: Throwable) {
            AppResult.Failure(mapAuthThrowable(t))
        }
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): AppResult<AuthUser, AuthError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(AuthError.OFFLINE)
        val auth = authOrNull() ?: return AppResult.Failure(AuthError.NOT_CONFIGURED)
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val result = auth.signInWithCredential(credential).await()
            val user = result.user?.toAuthUser() ?: return AppResult.Failure(AuthError.UNKNOWN)
            AppResult.Success(user)
        } catch (t: Throwable) {
            AppResult.Failure(mapAuthThrowable(t))
        }
    }

    override suspend fun signInWithGoogleWebProvider(activity: Activity): AppResult<AuthUser, AuthError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(AuthError.OFFLINE)
        val auth = authOrNull() ?: return AppResult.Failure(AuthError.NOT_CONFIGURED)
        if (useEmulators) return AppResult.Failure(AuthError.GOOGLE_NOT_CONFIGURED)
        return try {
            val pending = auth.pendingAuthResult
            val result = if (pending != null) {
                pending.await()
            } else {
                val provider = OAuthProvider.newBuilder(GoogleAuthProvider.PROVIDER_ID)
                    .addCustomParameter("prompt", "select_account")
                    .build()
                auth.startActivityForSignInWithProvider(activity, provider).await()
            }
            val user = result.user?.toAuthUser() ?: return AppResult.Failure(AuthError.UNKNOWN)
            AppResult.Success(user)
        } catch (t: Throwable) {
            val msg = t.message?.lowercase().orEmpty()
            if (msg.contains("cancel")) {
                AppResult.Failure(AuthError.GOOGLE_CANCELLED)
            } else {
                AppResult.Failure(mapAuthThrowable(t))
            }
        }
    }

    override suspend fun sendPasswordReset(email: String): AppResult<Unit, AuthError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(AuthError.OFFLINE)
        val auth = authOrNull() ?: return AppResult.Failure(AuthError.NOT_CONFIGURED)
        return try {
            auth.sendPasswordResetEmail(email.trim()).await()
            AppResult.Success(Unit)
        } catch (_: FirebaseAuthInvalidUserException) {
            // S3 Flow 1: always show neutral success message regardless of whether account exists
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            val err = mapAuthThrowable(t)
            if (err == AuthError.WRONG_CREDENTIALS) {
                AppResult.Success(Unit)
            } else {
                AppResult.Failure(err)
            }
        }
    }

    override suspend fun reauthenticateWithPassword(password: String): AppResult<Unit, AuthError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(AuthError.OFFLINE)
        val auth = authOrNull() ?: return AppResult.Failure(AuthError.NOT_CONFIGURED)
        val user = auth.currentUser ?: return AppResult.Failure(AuthError.REAUTH_REQUIRED)
        val email = user.email ?: return AppResult.Failure(AuthError.REAUTH_REQUIRED)
        return try {
            val credential = EmailAuthProvider.getCredential(email, password)
            user.reauthenticate(credential).await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Failure(mapAuthThrowable(t))
        }
    }

    override suspend fun reauthenticateWithGoogleIdToken(idToken: String): AppResult<Unit, AuthError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(AuthError.OFFLINE)
        val auth = authOrNull() ?: return AppResult.Failure(AuthError.NOT_CONFIGURED)
        val user = auth.currentUser ?: return AppResult.Failure(AuthError.REAUTH_REQUIRED)
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            user.reauthenticate(credential).await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Failure(mapAuthThrowable(t))
        }
    }

    override fun signOut() {
        authOrNull()?.signOut()
    }

    private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
        uid = uid,
        email = email,
        displayName = displayName,
        usesPasswordProvider = providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID },
    )

    private fun mapAuthThrowable(t: Throwable): AuthError = when (t) {
        is FirebaseNetworkException -> AuthError.OFFLINE
        is FirebaseAuthWeakPasswordException -> AuthError.WEAK_PASSWORD
        is FirebaseAuthUserCollisionException -> AuthError.EMAIL_ALREADY_IN_USE
        is FirebaseAuthRecentLoginRequiredException -> AuthError.REAUTH_REQUIRED
        is FirebaseTooManyRequestsException -> AuthError.TOO_MANY_REQUESTS
        is FirebaseAuthInvalidCredentialsException -> {
            if (t.errorCode == "ERROR_INVALID_EMAIL") AuthError.INVALID_EMAIL else AuthError.WRONG_CREDENTIALS
        }
        is FirebaseAuthInvalidUserException -> AuthError.WRONG_CREDENTIALS
        is FirebaseAuthException -> when (t.errorCode) {
            "ERROR_INVALID_EMAIL" -> AuthError.INVALID_EMAIL
            "ERROR_EMAIL_ALREADY_IN_USE" -> AuthError.EMAIL_ALREADY_IN_USE
            "ERROR_WEAK_PASSWORD" -> AuthError.WEAK_PASSWORD
            else -> AuthError.WRONG_CREDENTIALS
        }
        else -> AuthError.UNKNOWN
    }

    companion object {
        const val DEFAULT_EMULATOR_HOST = "10.0.2.2"
        const val DEFAULT_AUTH_PORT = 9099
    }
}

object GoogleSignInHelper {
    suspend fun signInWithGoogle(
        activityContext: Context,
        serverClientId: String,
        authRepository: AuthRepository,
    ): AppResult<AuthUser, AuthError> {
        if (serverClientId.isBlank()) {
            return AppResult.Failure(AuthError.GOOGLE_NOT_CONFIGURED)
        }
        val activity = activityContext.findActivity() ?: return AppResult.Failure(AuthError.UNKNOWN)
        return when (val tokenRes = requestGoogleIdToken(activity, serverClientId)) {
            is AppResult.Success -> authRepository.signInWithGoogleIdToken(tokenRes.value)
            is AppResult.Failure -> {
                if (tokenRes.error == AuthError.GOOGLE_CANCELLED) {
                    AppResult.Failure(AuthError.GOOGLE_CANCELLED)
                } else {
                    // Fallback to Firebase Auth browser/Custom-Tab OAuth when CredentialManager
                    // has no OS Google account (e.g. emulator) or GMS GoogleIdService Binder times out.
                    authRepository.signInWithGoogleWebProvider(activity)
                }
            }
        }
    }

    suspend fun requestGoogleIdToken(
        activityContext: Context,
        serverClientId: String,
    ): AppResult<String, AuthError> {
        if (serverClientId.isBlank()) {
            return AppResult.Failure(AuthError.GOOGLE_NOT_CONFIGURED)
        }
        val hostContext = activityContext.findActivity() ?: activityContext
        return try {
            val credentialManager = CredentialManager.create(hostContext)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = hostContext,
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                (
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL ||
                        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
                    )
            ) {
                val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
                AppResult.Success(googleToken.idToken)
            } else {
                AppResult.Failure(AuthError.UNKNOWN)
            }
        } catch (_: GetCredentialCancellationException) {
            AppResult.Failure(AuthError.GOOGLE_CANCELLED)
        } catch (_: Throwable) {
            AppResult.Failure(AuthError.UNKNOWN)
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext?.findActivity()
        else -> null
    }
}
