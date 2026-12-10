package com.smoothmoves.app.data.session

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.smoothmoves.app.BuildConfig
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.JoinCodeType
import com.smoothmoves.app.domain.model.MoveRole
import kotlinx.coroutines.tasks.await
import java.io.IOException

data class CreatedMovePayload(
    val moveId: String,
    val joinCode: String,
    val memberCode: String = joinCode,
    val helperCode: String = joinCode,
)

data class RosterSlotSpec(
    val name: String,
    val initials: String,
    val color: ColorKey,
)

data class UnclaimedRosterOption(
    val rosterId: String,
    val name: String,
    val initials: String,
    val color: ColorKey,
)

data class InspectedJoinCode(
    val moveId: String,
    val moveName: String,
    val codeType: JoinCodeType,
    val alreadyJoinedRole: MoveRole?,
    val unclaimedRoster: List<UnclaimedRosterOption>,
    val takenMemberInitials: List<String> = emptyList(),
)

enum class RosterManageAction {
    ADD,
    UPDATE,
    REMOVE,
}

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
        creatorInitials: String? = null,
        roster: List<RosterSlotSpec> = emptyList(),
    ): AppResult<CreatedMovePayload, FunctionError>

    suspend fun inspectJoinCode(
        normalisedCode: String,
    ): AppResult<InspectedJoinCode, FunctionError> = AppResult.Success(
        InspectedJoinCode(
            moveId = "",
            moveName = "",
            codeType = JoinCodeType.HELPER,
            alreadyJoinedRole = null,
            unclaimedRoster = emptyList(),
        ),
    )

    suspend fun joinMove(
        normalisedCode: String,
        rosterId: String? = null,
        joinAsNewMember: Boolean = false,
        memberName: String? = null,
        memberInitials: String? = null,
    ): AppResult<String, FunctionError>

    suspend fun rotateJoinCode(
        moveId: String,
        codeType: JoinCodeType = JoinCodeType.HELPER,
    ): AppResult<String, FunctionError>

    suspend fun manageRosterSlot(
        moveId: String,
        action: RosterManageAction,
        rosterId: String? = null,
        name: String? = null,
        initials: String? = null,
        color: ColorKey? = null,
    ): AppResult<Unit, FunctionError> = AppResult.Success(Unit)

    suspend fun removeMember(
        moveId: String,
        memberUid: String,
    ): AppResult<Unit, FunctionError>

    suspend fun leaveMove(moveId: String): AppResult<Unit, FunctionError>

    suspend fun deleteMove(moveId: String): AppResult<Unit, FunctionError>

    suspend fun updateDisplayName(
        name: String,
        initials: String? = null,
    ): AppResult<Unit, FunctionError>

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
        creatorInitials: String?,
        roster: List<RosterSlotSpec>,
    ): AppResult<CreatedMovePayload, FunctionError> {
        val payload = HashMap<String, Any?>().apply {
            put("name", name.trim())
            if (!moveDate.isNullOrBlank()) {
                put("moveDate", moveDate)
            }
            if (!creatorInitials.isNullOrBlank()) {
                put("creatorInitials", creatorInitials.trim())
            }
            if (roster.isNotEmpty()) {
                put(
                    "roster",
                    roster.map { slot ->
                        mapOf(
                            "name" to slot.name.trim(),
                            "initials" to slot.initials.trim(),
                            "color" to (if (slot.color.isStorable) slot.color.toStorage() else ColorKey.BLUE.toStorage()),
                        )
                    },
                )
            }
        }
        return invokeMap("createMove", payload) { data ->
            val moveId = data["moveId"] as? String
            val joinCode = data["joinCode"] as? String
            if (moveId.isNullOrBlank() || joinCode.isNullOrBlank()) {
                null
            } else {
                val helperCode = (data["helperCode"] as? String)?.takeIf { it.isNotBlank() } ?: joinCode
                val memberCode = (data["memberCode"] as? String)?.takeIf { it.isNotBlank() } ?: joinCode
                CreatedMovePayload(
                    moveId = moveId,
                    joinCode = joinCode,
                    memberCode = memberCode,
                    helperCode = helperCode,
                )
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    override suspend fun inspectJoinCode(
        normalisedCode: String,
    ): AppResult<InspectedJoinCode, FunctionError> =
        invokeMap("inspectJoinCode", mapOf("code" to normalisedCode)) { data ->
            val moveId = (data["moveId"] as? String)?.takeIf { it.isNotBlank() } ?: return@invokeMap null
            val moveName = data["moveName"] as? String ?: ""
            val codeType = JoinCodeType.fromStorage(data["codeType"] as? String)
            val alreadyRole = (data["alreadyJoinedRole"] as? String)?.let { MoveRole.fromStorage(it) }
                ?.takeIf { it.isStorable }
            val rawSlots = data["unclaimedRoster"] as? List<*> ?: emptyList<Any?>()
            val slots = rawSlots.mapNotNull { raw ->
                val map = raw as? Map<String, Any?> ?: return@mapNotNull null
                val rId = (map["rosterId"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val rName = map["name"] as? String ?: return@mapNotNull null
                val rInit = map["initials"] as? String ?: ""
                val rColor = ColorKey.fromStorage(map["color"] as? String)
                UnclaimedRosterOption(
                    rosterId = rId,
                    name = rName,
                    initials = rInit,
                    color = if (rColor.isStorable) rColor else ColorKey.BLUE,
                )
            }
            val rawTaken = data["takenMemberInitials"] as? List<*> ?: emptyList<Any?>()
            val takenInitials = rawTaken.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
            InspectedJoinCode(
                moveId = moveId,
                moveName = moveName,
                codeType = codeType,
                alreadyJoinedRole = alreadyRole,
                unclaimedRoster = slots,
                takenMemberInitials = takenInitials,
            )
        }

    override suspend fun joinMove(
        normalisedCode: String,
        rosterId: String?,
        joinAsNewMember: Boolean,
        memberName: String?,
        memberInitials: String?,
    ): AppResult<String, FunctionError> {
        val params = HashMap<String, Any?>().apply {
            put("code", normalisedCode)
            if (joinAsNewMember) {
                put("joinAsNewMember", true)
                if (!memberName.isNullOrBlank()) put("memberName", memberName.trim())
                if (!memberInitials.isNullOrBlank()) put("memberInitials", memberInitials.trim())
            } else if (!rosterId.isNullOrBlank()) {
                put("rosterId", rosterId)
            }
        }
        return invokeMap("joinMove", params) { data ->
            (data["moveId"] as? String)?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun rotateJoinCode(
        moveId: String,
        codeType: JoinCodeType,
    ): AppResult<String, FunctionError> =
        invokeMap(
            "rotateJoinCode",
            mapOf("moveId" to moveId, "codeType" to codeType.toStorage()),
        ) { data ->
            (data["joinCode"] as? String)?.takeIf { it.isNotBlank() }
        }

    override suspend fun manageRosterSlot(
        moveId: String,
        action: RosterManageAction,
        rosterId: String?,
        name: String?,
        initials: String?,
        color: ColorKey?,
    ): AppResult<Unit, FunctionError> {
        val params = HashMap<String, Any?>().apply {
            put("moveId", moveId)
            put("action", action.name)
            if (!rosterId.isNullOrBlank()) put("rosterId", rosterId)
            if (!name.isNullOrBlank()) put("name", name.trim())
            if (!initials.isNullOrBlank()) put("initials", initials.trim())
            if (color != null && color.isStorable) put("color", color.toStorage())
        }
        return invokeUnit("manageRosterSlot", params)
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

    override suspend fun updateDisplayName(
        name: String,
        initials: String?,
    ): AppResult<Unit, FunctionError> {
        val params = HashMap<String, Any?>().apply {
            put("name", name.trim())
            if (!initials.isNullOrBlank()) {
                put("initials", initials.trim())
            }
        }
        return invokeUnit("updateDisplayName", params)
    }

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
