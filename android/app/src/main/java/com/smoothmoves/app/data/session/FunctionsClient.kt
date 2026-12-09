package com.smoothmoves.app.data.session

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.smoothmoves.app.BuildConfig
import com.smoothmoves.app.core.AppResult
import kotlinx.coroutines.tasks.await
import java.io.IOException

data class CreatedMovePayload(
    val moveId: String,
    val joinCode: String,
)

enum class FunctionError {
    OFFLINE,
    UNAUTHENTICATED,
    INVALID_ARGUMENT,
    PERMISSION_DENIED,
    INVALID_OR_EXPIRED_CODE,
    MOVE_FULL_OR_PRECONDITION,
    REAUTH_REQUIRED,
    OWNER_CANNOT_LEAVE,
    RESOURCE_EXHAUSTED,
    ALREADY_EXISTS,
    NOT_CONFIGURED,
    UNKNOWN,
}

interface FunctionsClient {
    suspend fun createMove(
        name: String,
        moveDate: String?,
    ): AppResult<CreatedMovePayload, FunctionError>

    suspend fun joinMove(normalisedCode: String): AppResult<String, FunctionError>

    suspend fun rotateJoinCode(moveId: String): AppResult<String, FunctionError>

    suspend fun removeMember(
        moveId: String,
        memberUid: String,
    ): AppResult<Unit, FunctionError>

    suspend fun leaveMove(moveId: String): AppResult<Unit, FunctionError>

    suspend fun deleteMove(moveId: String): AppResult<Unit, FunctionError>

    suspend fun updateDisplayName(name: String): AppResult<Unit, FunctionError>

    suspend fun deleteAccount(): AppResult<Unit, FunctionError>
}

class FirebaseFunctionsClient(
    private val appContext: Context,
    private val networkMonitor: NetworkMonitor,
    private val emulatorHost: String = DEFAULT_EMULATOR_HOST,
    private val emulatorPort: Int = DEFAULT_FUNCTIONS_PORT,
    private val useEmulators: Boolean = BuildConfig.USE_FIREBASE_EMULATORS,
) : FunctionsClient {

    private var emulatorConfigured = false

    private fun functionsOrNull(): FirebaseFunctions? {
        if (FirebaseApp.getApps(appContext).isEmpty()) return null
        val functions = FirebaseFunctions.getInstance(DEFAULT_FUNCTIONS_REGION)
        synchronized(this) {
            if (useEmulators && !emulatorConfigured) {
                runCatching { functions.useEmulator(emulatorHost, emulatorPort) }
                emulatorConfigured = true
            }
        }
        return functions
    }

    override suspend fun createMove(
        name: String,
        moveDate: String?,
    ): AppResult<CreatedMovePayload, FunctionError> {
        val payload = HashMap<String, Any?>().apply {
            put("name", name.trim())
            if (!moveDate.isNullOrBlank()) {
                put("moveDate", moveDate)
            }
        }
        return invokeMap("createMove", payload) { data ->
            val moveId = data["moveId"] as? String
            val joinCode = data["joinCode"] as? String
            if (moveId.isNullOrBlank() || joinCode.isNullOrBlank()) {
                null
            } else {
                CreatedMovePayload(moveId = moveId, joinCode = joinCode)
            }
        }
    }

    override suspend fun joinMove(normalisedCode: String): AppResult<String, FunctionError> =
        invokeMap("joinMove", mapOf("code" to normalisedCode)) { data ->
            (data["moveId"] as? String)?.takeIf { it.isNotBlank() }
        }

    override suspend fun rotateJoinCode(moveId: String): AppResult<String, FunctionError> =
        invokeMap("rotateJoinCode", mapOf("moveId" to moveId)) { data ->
            (data["joinCode"] as? String)?.takeIf { it.isNotBlank() }
        }

    override suspend fun removeMember(
        moveId: String,
        memberUid: String,
    ): AppResult<Unit, FunctionError> =
        invokeUnit("removeMember", mapOf("moveId" to moveId, "uid" to memberUid))

    override suspend fun leaveMove(moveId: String): AppResult<Unit, FunctionError> =
        invokeUnit("leaveMove", mapOf("moveId" to moveId), isLeaveCall = true)

    override suspend fun deleteMove(moveId: String): AppResult<Unit, FunctionError> =
        invokeUnit("deleteMove", mapOf("moveId" to moveId))

    override suspend fun updateDisplayName(name: String): AppResult<Unit, FunctionError> =
        invokeUnit("updateDisplayName", mapOf("name" to name.trim()))

    override suspend fun deleteAccount(): AppResult<Unit, FunctionError> =
        invokeUnit("deleteAccount", emptyMap(), isDeleteAccountCall = true)

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> invokeMap(
        functionName: String,
        params: Map<String, Any?>,
        extractor: (Map<String, Any?>) -> T?,
    ): AppResult<T, FunctionError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(FunctionError.OFFLINE)
        val functions = functionsOrNull() ?: return AppResult.Failure(FunctionError.NOT_CONFIGURED)
        return try {
            val result = functions.getHttpsCallable(functionName).call(params).await()
            val map = result.getData() as? Map<String, Any?> ?: return AppResult.Failure(FunctionError.UNKNOWN)
            val parsed = extractor(map) ?: return AppResult.Failure(FunctionError.UNKNOWN)
            AppResult.Success(parsed)
        } catch (t: Throwable) {
            AppResult.Failure(mapThrowable(t))
        }
    }

    private suspend fun invokeUnit(
        functionName: String,
        params: Map<String, Any?>,
        isLeaveCall: Boolean = false,
        isDeleteAccountCall: Boolean = false,
    ): AppResult<Unit, FunctionError> {
        if (!networkMonitor.isOnline.value) return AppResult.Failure(FunctionError.OFFLINE)
        val functions = functionsOrNull() ?: return AppResult.Failure(FunctionError.NOT_CONFIGURED)
        return try {
            functions.getHttpsCallable(functionName).call(params).await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Failure(mapThrowable(t, isLeaveCall = isLeaveCall, isDeleteAccountCall = isDeleteAccountCall))
        }
    }

    private fun mapThrowable(
        t: Throwable,
        isLeaveCall: Boolean = false,
        isDeleteAccountCall: Boolean = false,
    ): FunctionError = when (t) {
        is FirebaseNetworkException, is IOException -> FunctionError.OFFLINE
        is FirebaseFunctionsException -> when (t.code) {
            FirebaseFunctionsException.Code.UNAVAILABLE,
            FirebaseFunctionsException.Code.DEADLINE_EXCEEDED,
            -> FunctionError.OFFLINE
            FirebaseFunctionsException.Code.UNAUTHENTICATED -> FunctionError.UNAUTHENTICATED
            FirebaseFunctionsException.Code.INVALID_ARGUMENT -> FunctionError.INVALID_ARGUMENT
            FirebaseFunctionsException.Code.PERMISSION_DENIED -> FunctionError.PERMISSION_DENIED
            FirebaseFunctionsException.Code.NOT_FOUND -> FunctionError.INVALID_OR_EXPIRED_CODE
            FirebaseFunctionsException.Code.FAILED_PRECONDITION -> when {
                isDeleteAccountCall -> FunctionError.REAUTH_REQUIRED
                isLeaveCall -> FunctionError.OWNER_CANNOT_LEAVE
                else -> FunctionError.MOVE_FULL_OR_PRECONDITION
            }
            FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED -> FunctionError.RESOURCE_EXHAUSTED
            FirebaseFunctionsException.Code.ALREADY_EXISTS -> FunctionError.ALREADY_EXISTS
            else -> FunctionError.UNKNOWN
        }
        else -> FunctionError.UNKNOWN
    }

    companion object {
        const val DEFAULT_FUNCTIONS_REGION = "us-central1"
        const val DEFAULT_EMULATOR_HOST = "10.0.2.2"
        const val DEFAULT_FUNCTIONS_PORT = 5001
    }
}
