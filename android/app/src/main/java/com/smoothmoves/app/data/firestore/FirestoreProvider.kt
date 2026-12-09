package com.smoothmoves.app.data.firestore

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PersistentCacheSettings
import com.smoothmoves.app.BuildConfig
import com.smoothmoves.app.data.repo.WriteFailure
import com.smoothmoves.app.data.repo.WriteFailureFeed
import com.smoothmoves.app.data.repo.WriteFailureKind
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.Collections

interface CacheCleaner {
    fun stopAllListeners()
    suspend fun terminateAndClearCache()
}

class FirestoreProvider(
    private val appContext: Context,
    private val emulatorHost: String = DEFAULT_EMULATOR_HOST,
    private val emulatorPort: Int = DEFAULT_FIRESTORE_PORT,
    private val useEmulators: Boolean = BuildConfig.USE_FIREBASE_EMULATORS,
) : WriteFailureFeed, CacheCleaner {

    private val lock = Any()
    private val teardownMutex = Mutex()
    private var appCheckInstalled = false
    private var activeFirestore: FirebaseFirestore? = null
    private val activeListeners: MutableSet<ListenerRegistration> =
        Collections.synchronizedSet( LinkedHashSet() )

    private val _writeFailures = MutableSharedFlow<WriteFailure>(extraBufferCapacity = 16)
    override val writeFailures: SharedFlow<WriteFailure> = _writeFailures.asSharedFlow()

    val isFirebaseConfigured: Boolean
        get() = FirebaseApp.getApps(appContext).isNotEmpty()

    fun ensureAppCheckInstalled() {
        if (!isFirebaseConfigured || useEmulators) return
        synchronized(lock) {
            if (!appCheckInstalled) {
                AppCheckInstaller.install(FirebaseAppCheck.getInstance())
                appCheckInstalled = true
            }
        }
    }

    fun dbOrNull(): FirebaseFirestore? {
        if (!isFirebaseConfigured) return null
        ensureAppCheckInstalled()
        synchronized(lock) {
            activeFirestore?.let { return it }
            val instance = FirebaseFirestore.getInstance()
            configureInstance(instance)
            activeFirestore = instance
            return instance
        }
    }

    private fun configureInstance(instance: FirebaseFirestore) {
        try {
            if (useEmulators) {
                instance.useEmulator(emulatorHost, emulatorPort)
            }
            val cacheSettings = PersistentCacheSettings.newBuilder()
                .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                .build()
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(cacheSettings)
                .build()
            instance.firestoreSettings = settings
        } catch (_: IllegalStateException) {
            // Instance was already started earlier in this process; existing settings remain active.
        }
    }

    fun trackListener(registration: ListenerRegistration): ListenerRegistration {
        activeListeners.add(registration)
        return ListenerRegistration {
            activeListeners.remove(registration)
            registration.remove()
        }
    }

    override fun stopAllListeners() {
        val snapshot = synchronized(activeListeners) {
            val copy = activeListeners.toList()
            activeListeners.clear()
            copy
        }
        snapshot.forEach { runCatching { it.remove() } }
    }

    override suspend fun terminateAndClearCache() {
        teardownMutex.withLock {
            stopAllListeners()
            val instance = synchronized(lock) {
                val current = activeFirestore
                activeFirestore = null
                current
            } ?: if (isFirebaseConfigured) FirebaseFirestore.getInstance() else null

            if (instance != null) {
                runCatching { instance.terminate().await() }
                runCatching { instance.clearPersistence().await() }
            }
        }
    }

    internal fun Task<Void>.reportWriteFailure(operationTag: String) {
        addOnFailureListener { throwable ->
            val kind = when ((throwable as? FirebaseFirestoreException)?.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> WriteFailureKind.PERMISSION_DENIED
                FirebaseFirestoreException.Code.INVALID_ARGUMENT,
                FirebaseFirestoreException.Code.FAILED_PRECONDITION,
                FirebaseFirestoreException.Code.OUT_OF_RANGE,
                -> WriteFailureKind.REJECTED_BY_SERVER
                else -> WriteFailureKind.UNKNOWN
            }
            _writeFailures.tryEmit(WriteFailure(kind = kind, operationTag = operationTag))
        }
    }

    companion object {
        const val DEFAULT_EMULATOR_HOST = "10.0.2.2"
        const val DEFAULT_FIRESTORE_PORT = 8080
    }
}
