package com.smoothmoves.app.devpass

import android.content.Context
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.core.Codes
import com.smoothmoves.app.core.DateMath
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.data.repo.BoxFieldUpdates
import com.smoothmoves.app.data.repo.CategoryUpdates
import com.smoothmoves.app.data.repo.ExpenseUpdates
import com.smoothmoves.app.data.repo.NewPreparedBoxSpec
import com.smoothmoves.app.data.repo.PersonUpdates
import com.smoothmoves.app.data.repo.SpaceUpdates
import com.smoothmoves.app.data.repo.TaskFieldUpdates
import com.smoothmoves.app.data.session.AuthUser
import com.smoothmoves.app.data.session.CreatedMovePayload
import com.smoothmoves.app.data.session.FunctionError
import com.smoothmoves.app.data.session.InspectedJoinCode
import com.smoothmoves.app.data.session.RosterManageAction
import com.smoothmoves.app.data.session.RosterSlotSpec
import com.smoothmoves.app.data.session.SessionStore
import com.smoothmoves.app.data.session.UnclaimedRosterOption
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivityKind
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.model.JoinCodeInfo
import com.smoothmoves.app.domain.model.JoinCodeType
import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.Move
import com.smoothmoves.app.domain.model.MoveRef
import com.smoothmoves.app.domain.model.MoveRole
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PersonRoleKind
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.model.RosterMember
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceIcon
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.model.Subtask
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.CalculatedCategoryAllocation
import com.smoothmoves.app.domain.rules.TaskDueUpdate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.security.SecureRandom
import java.time.LocalDate
import java.util.Currency
import java.util.Locale

internal class DevPassSandbox(
    private val appContext: Context,
    private val clock: Clock,
    private val sessionStore: SessionStore,
) {
    private val random = SecureRandom()

    private val _isActive = MutableStateFlow(false)
    val isActiveFlow: StateFlow<Boolean> = _isActive.asStateFlow()
    val isActive: Boolean get() = _isActive.value

    private val _userFlow = MutableStateFlow(
        AuthUser(
            uid = DEV_PASS_UID,
            email = DEV_PASS_EMAIL,
            displayName = DEV_PASS_NAME,
            usesPasswordProvider = true,
            initials = "DV",
        ),
    )
    val userFlow: StateFlow<AuthUser> = _userFlow.asStateFlow()

    private val movesById = MutableStateFlow<Map<String, Move>>(emptyMap())
    private val moveRefsByUid = MutableStateFlow<Map<String, List<MoveRef>>>(emptyMap())
    private val joinCodesByMoveId = MutableStateFlow<Map<String, JoinCodeInfo>>(emptyMap())
    private val membersByMoveId = MutableStateFlow<Map<String, List<Member>>>(emptyMap())
    private val rosterByMoveId = MutableStateFlow<Map<String, List<RosterMember>>>(emptyMap())
    private val peopleByMoveId = MutableStateFlow<Map<String, List<Person>>>(emptyMap())
    private val spacesByMoveId = MutableStateFlow<Map<String, List<Space>>>(emptyMap())
    private val boxesByMoveId = MutableStateFlow<Map<String, List<Box>>>(emptyMap())
    private val boxContentsPhotos = MutableStateFlow<Map<Pair<String, String>, String>>(emptyMap())
    private val activityByMoveId = MutableStateFlow<Map<String, List<ActivityEntry>>>(emptyMap())
    private val tasksByMoveId = MutableStateFlow<Map<String, List<Task>>>(emptyMap())
    private val categoriesByMoveId = MutableStateFlow<Map<String, List<Category>>>(emptyMap())
    private val expensesByMoveId = MutableStateFlow<Map<String, List<Expense>>>(emptyMap())

    val hasAnyMoves: Boolean
        get() = movesById.value.isNotEmpty()

    fun signInSandboxAccount(displayName: String, email: String): AuthUser {
        val cleanName = displayName.trim().ifEmpty { "Member" }
        val uid = "uid-sandbox-${email.trim().lowercase(Locale.ROOT).hashCode().toUInt()}"
        val user = AuthUser(
            uid = uid,
            email = email.trim(),
            displayName = cleanName,
            usesPasswordProvider = true,
            initials = Codes.deriveInitials(cleanName),
        )
        _userFlow.value = user
        _isActive.value = true
        return user
    }

    suspend fun activate() {
        _userFlow.value = AuthUser(
            uid = DEV_PASS_UID,
            email = DEV_PASS_EMAIL,
            displayName = DEV_PASS_NAME,
            usesPasswordProvider = true,
            initials = "DV",
        )
        if (!movesById.value.containsKey(DEV_REVIEW_MOVE_ID)) {
            val moveDate = nextJanuaryFirstIso()
            seedMoveInternal(
                moveId = DEV_REVIEW_MOVE_ID,
                name = DEV_REVIEW_MOVE_NAME,
                moveDate = moveDate,
                helperCode = DEV_REVIEW_JOIN_CODE,
                memberCode = DEV_REVIEW_MEMBER_CODE,
                creatorInitials = "DV",
                rosterSpecs = emptyList(),
            )
        }
        sessionStore.markServerSnapshotReceived(DEV_PASS_UID, DEV_REVIEW_MOVE_ID)
        sessionStore.setActiveMoveId(DEV_PASS_UID, DEV_REVIEW_MOVE_ID)
        _isActive.value = true
    }

    fun deactivate() {
        _isActive.value = false
    }

    private fun nextJanuaryFirstIso(): String {
        val today = clock.today()
        val year = if (today.monthValue == 1 && today.dayOfMonth == 1) {
            today.year
        } else {
            today.year + 1
        }
        return DateMath.formatDate(LocalDate.of(year, 1, 1))
    }

    private fun newProvenance(actorUid: String): Provenance {
        val now = clock.now()
        return Provenance(
            createdAt = now,
            createdBy = actorUid,
            updatedAt = now,
            updatedBy = actorUid,
        )
    }

    private fun updatedProvenance(existing: Provenance, actorUid: String): Provenance =
        existing.copy(
            updatedAt = clock.now(),
            updatedBy = actorUid,
        )

    private fun defaultCurrencyCode(): String {
        val code = runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }
            .getOrNull()
        return if (code != null && code.length == 3) code else "USD"
    }

    private fun randomJoinCode(): String = buildString(Codes.JOIN_CODE_LENGTH) {
        repeat(Codes.JOIN_CODE_LENGTH) {
            append(Codes.ALPHABET[random.nextInt(Codes.ALPHABET.length)])
        }
    }

    private fun seedMoveInternal(
        moveId: String,
        name: String,
        moveDate: String?,
        helperCode: String,
        memberCode: String = randomJoinCode(),
        creatorInitials: String? = null,
        rosterSpecs: List<RosterSlotSpec> = emptyList(),
    ) {
        val now = clock.now()
        val currentUser = _userFlow.value
        val displayName = currentUser.displayName?.takeIf { it.isNotBlank() } ?: DEV_PASS_NAME
        val provenance = newProvenance(currentUser.uid)

        val move = Move(
            id = moveId,
            name = name,
            ownerUid = currentUser.uid,
            moveDate = moveDate,
            currency = defaultCurrencyCode(),
            budgetTotalMinor = null,
            memberCount = 1,
            templateVersion = 1,
            schemaVersion = 3,
            provenance = provenance,
        )
        val moveRef = MoveRef(
            moveId = moveId,
            role = MoveRole.OWNER,
            joinedAt = now,
        )
        val initials = Codes.normaliseInitials(creatorInitials)
            ?: Codes.normaliseInitials(currentUser.initials)
            ?: Codes.deriveInitials(displayName, fallback = "DV")
        val ownerPersonId = Ids.newId()
        val member = Member(
            uid = currentUser.uid,
            role = MoveRole.OWNER,
            displayName = displayName,
            joinedAt = now,
            linkedPersonId = ownerPersonId,
            initials = initials,
        )
        val exp = now.plusSeconds(FOURTEEN_DAYS_SECONDS)
        val joinCodeInfo = JoinCodeInfo(
            code = helperCode,
            expiresAt = exp,
            createdAt = now,
            memberCode = memberCode,
            memberCodeExpiresAt = exp,
            helperCode = helperCode,
            helperCodeExpiresAt = exp,
        )

        val ownerPerson = Person(
            id = ownerPersonId,
            name = displayName,
            initials = initials,
            color = ColorKey.ORANGE,
            linkedUid = currentUser.uid,
            archivedAt = null,
            provenance = provenance,
            roleKind = PersonRoleKind.MEMBER,
        )

        val rosterPeople = mutableListOf<Person>()
        val rosterEntries = rosterSpecs.map { spec ->
            val pId = Ids.newId()
            val rId = Ids.newId()
            val cleanInit = Codes.normaliseInitials(spec.initials) ?: Codes.deriveInitials(spec.name)
            rosterPeople += Person(
                id = pId,
                name = spec.name.trim(),
                initials = cleanInit,
                color = spec.color,
                linkedUid = null,
                archivedAt = null,
                provenance = provenance,
                roleKind = PersonRoleKind.MEMBER,
            )
            RosterMember(
                id = rId,
                name = spec.name.trim(),
                initials = cleanInit,
                color = spec.color,
                personId = pId,
                claimedByUid = null,
                claimedAt = null,
                provenance = provenance,
            )
        }

        val parsedSeed = parseTemplateAssets(moveDate = moveDate, provenance = provenance)

        movesById.update { it + (moveId to move) }
        moveRefsByUid.update { current ->
            val existing = current[currentUser.uid].orEmpty().filterNot { it.moveId == moveId }
            current + (currentUser.uid to (listOf(moveRef) + existing))
        }
        joinCodesByMoveId.update { it + (moveId to joinCodeInfo) }
        membersByMoveId.update { it + (moveId to listOf(member)) }
        rosterByMoveId.update { it + (moveId to rosterEntries) }
        peopleByMoveId.update { it + (moveId to (listOf(ownerPerson) + rosterPeople)) }
        spacesByMoveId.update { it + (moveId to parsedSeed.spaces) }
        categoriesByMoveId.update { it + (moveId to parsedSeed.categories) }
        tasksByMoveId.update { it + (moveId to parsedSeed.tasks) }
        boxesByMoveId.update { it + (moveId to emptyList()) }
        activityByMoveId.update { it + (moveId to emptyList()) }
        expensesByMoveId.update { it + (moveId to emptyList()) }
    }

    private data class ParsedTemplateSeed(
        val tasks: List<Task>,
        val categories: List<Category>,
        val spaces: List<Space>,
    )

    private fun parseTemplateAssets(
        moveDate: String?,
        provenance: Provenance,
    ): ParsedTemplateSeed {
        val rawJson = runCatching {
            appContext.assets.open(TEMPLATE_ASSET_NAME).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return fallbackSeed(provenance)

        return runCatching {
            val root = JSONObject(rawJson)
            val tasksJson = root.getJSONArray("tasks")
            val tasks = buildList(tasksJson.length()) {
                for (i in 0 until tasksJson.length()) {
                    val obj = tasksJson.getJSONObject(i)
                    val key = obj.getString("key")
                    val phaseId = PhaseId.fromStorage(obj.getString("phaseId"))
                    val priority = TaskPriority.fromStorage(obj.getString("priority"))
                    val hasOffset = !obj.isNull("dueOffsetDays")
                    val offsetDays = if (hasOffset) obj.getInt("dueOffsetDays") else null
                    val dueSource = if (hasOffset) DueSource.TEMPLATE else DueSource.NONE
                    val dueDate = if (offsetDays != null && moveDate != null) {
                        DateMath.computeDueDate(moveDate, offsetDays)
                    } else {
                        null
                    }
                    val subsJson = obj.getJSONArray("subtasks")
                    val subtasks = buildList(subsJson.length()) {
                        for (j in 0 until subsJson.length()) {
                            val subTitle = when (val item = subsJson.get(j)) {
                                is JSONObject -> item.getString("title")
                                else -> item.toString()
                            }
                            add(Subtask(id = Ids.newId(), title = subTitle, done = false))
                        }
                    }
                    add(
                        Task(
                            id = Ids.templateTaskId(key),
                            phaseId = phaseId,
                            title = obj.getString("title"),
                            description = obj.optString("description", ""),
                            status = TaskStatus.TODO,
                            priority = priority,
                            dueOffsetDays = offsetDays,
                            dueDate = dueDate,
                            dueSource = dueSource,
                            assignedPersonId = null,
                            subtasks = subtasks,
                            templateKey = key,
                            doneAt = null,
                            provenance = provenance,
                        ),
                    )
                }
            }

            val categoriesJson = root.getJSONArray("defaultCategories")
            val categories = buildList(categoriesJson.length()) {
                for (i in 0 until categoriesJson.length()) {
                    val obj = categoriesJson.getJSONObject(i)
                    val systemKey = obj.getString("systemKey")
                    add(
                        Category(
                            id = Ids.systemCategoryId(systemKey),
                            name = obj.getString("name"),
                            plannedMinor = obj.getLong("plannedMinor"),
                            color = ColorKey.fromStorage(obj.getString("color")),
                            icon = obj.getString("icon"),
                            systemKey = systemKey,
                            provenance = provenance,
                        ),
                    )
                }
            }

            val spacesJson = root.getJSONArray("defaultSpaces")
            val spaces = buildList(spacesJson.length()) {
                for (i in 0 until spacesJson.length()) {
                    val obj = spacesJson.getJSONObject(i)
                    val systemKey = obj.getString("systemKey")
                    add(
                        Space(
                            id = Ids.systemSpaceId(systemKey),
                            name = obj.getString("name"),
                            kind = SpaceKind.fromStorage(obj.getString("kind")),
                            color = ColorKey.fromStorage(obj.getString("color")),
                            archivedAt = null,
                            provenance = provenance,
                            icon = SpaceIcon.fromStorage(obj.optString("icon", systemKey)).storageKey,
                        ),
                    )
                }
            }

            ParsedTemplateSeed(tasks = tasks, categories = categories, spaces = spaces)
        }.getOrElse { fallbackSeed(provenance) }
    }

    private fun fallbackSeed(provenance: Provenance): ParsedTemplateSeed = ParsedTemplateSeed(
        tasks = emptyList(),
        categories = listOf(
            Category(
                id = Ids.CATEGORY_MISCELLANEOUS_ID,
                name = "Miscellaneous",
                plannedMinor = 0L,
                color = ColorKey.SLATE,
                icon = "more_horiz",
                systemKey = "miscellaneous",
                provenance = provenance,
            ),
        ),
        spaces = listOf(
            Space(
                id = Ids.systemSpaceId("kitchen"),
                name = "Kitchen",
                kind = SpaceKind.ROOM,
                color = ColorKey.ORANGE,
                archivedAt = null,
                provenance = provenance,
                icon = SpaceIcon.KITCHEN.storageKey,
            ),
        ),
    )

    // --- Callable function equivalents ---

    suspend fun createMove(
        name: String,
        moveDate: String?,
        creatorInitials: String? = null,
        roster: List<RosterSlotSpec> = emptyList(),
    ): AppResult<CreatedMovePayload, FunctionError> {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 80) {
            return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
        }
        val validDate = moveDate?.takeIf { it.isNotBlank() }
        if (validDate != null && !DateMath.isValidIsoDate(validDate)) {
            return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
        }
        val moveId = Ids.newId()
        val helperCode = randomJoinCode()
        var memberCode = randomJoinCode()
        while (memberCode == helperCode) {
            memberCode = randomJoinCode()
        }
        seedMoveInternal(
            moveId = moveId,
            name = trimmed,
            moveDate = validDate,
            helperCode = helperCode,
            memberCode = memberCode,
            creatorInitials = creatorInitials,
            rosterSpecs = roster,
        )
        sessionStore.markServerSnapshotReceived(_userFlow.value.uid, moveId)
        return AppResult.Success(
            CreatedMovePayload(
                moveId = moveId,
                joinCode = helperCode,
                memberCode = memberCode,
                helperCode = helperCode,
            ),
        )
    }

    fun inspectJoinCode(normalisedCode: String): AppResult<InspectedJoinCode, FunctionError> {
        for ((moveId, info) in joinCodesByMoveId.value.entries) {
            val isMemberCode = info.memberCode == normalisedCode
            val isHelperCode = info.helperCode == normalisedCode || info.code == normalisedCode
            if (isMemberCode || isHelperCode) {
                val move = movesById.value[moveId] ?: continue
                val codeType = if (isMemberCode) JoinCodeType.MEMBER_ROSTER else JoinCodeType.HELPER
                val unclaimed = if (isMemberCode) {
                    rosterByMoveId.value[moveId].orEmpty()
                        .filter { !it.isClaimed }
                        .map { UnclaimedRosterOption(it.id, it.name, it.initials, it.color) }
                } else {
                    emptyList()
                }
                val takenInitials = if (isMemberCode) {
                    val memberInits = membersByMoveId.value[moveId].orEmpty()
                        .filter { it.role.isFullMember }
                        .mapNotNull { Codes.normaliseInitials(it.initials) }
                    val rosterInits = unclaimed.mapNotNull { Codes.normaliseInitials(it.initials) }
                    (memberInits + rosterInits).distinct().sorted()
                } else {
                    emptyList()
                }
                val existingRole = membersByMoveId.value[moveId].orEmpty()
                    .firstOrNull { it.uid == _userFlow.value.uid }?.role
                return AppResult.Success(
                    InspectedJoinCode(
                        moveId = moveId,
                        moveName = move.name,
                        codeType = codeType,
                        alreadyJoinedRole = existingRole,
                        unclaimedRoster = unclaimed,
                        takenMemberInitials = takenInitials,
                    ),
                )
            }
        }
        return AppResult.Failure(FunctionError.INVALID_OR_EXPIRED_CODE)
    }

    suspend fun joinMove(
        normalisedCode: String,
        rosterId: String? = null,
        joinAsNewMember: Boolean = false,
        memberName: String? = null,
        memberInitials: String? = null,
    ): AppResult<String, FunctionError> {
        val inspected = when (val res = inspectJoinCode(normalisedCode)) {
            is AppResult.Success -> res.value
            is AppResult.Failure -> return AppResult.Failure(res.error)
        }
        val moveId = inspected.moveId
        val currentUser = _userFlow.value
        val uid = currentUser.uid
        val now = clock.now()

        if (inspected.alreadyJoinedRole != null) {
            sessionStore.markServerSnapshotReceived(uid, moveId)
            return AppResult.Success(moveId)
        }

        val currentMembers = membersByMoveId.value[moveId].orEmpty()
        if (currentMembers.size >= 10) {
            return AppResult.Failure(FunctionError.MOVE_FULL_OR_PRECONDITION)
        }

        when (inspected.codeType) {
            JoinCodeType.MEMBER_ROSTER -> {
                if (joinAsNewMember) {
                    val cleanName = (memberName ?: currentUser.displayName ?: "Member").trim()
                    if (cleanName.length !in 1..60) return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
                    val cleanInit = Codes.normaliseInitials(
                        memberInitials ?: currentUser.initials ?: Codes.deriveInitials(cleanName),
                    ) ?: return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
                    if (cleanInit in inspected.takenMemberInitials) {
                        return AppResult.Failure(FunctionError.ALREADY_EXISTS)
                    }
                    val usedColors = peopleByMoveId.value[moveId].orEmpty().map { it.color }
                    val newPersonId = Ids.newId()
                    createPerson(
                        moveId = moveId,
                        personId = newPersonId,
                        name = cleanName,
                        initials = cleanInit,
                        color = ColorKey.nextPersonColor(usedColors),
                        linkedUid = uid,
                        actorUid = uid,
                        roleKind = PersonRoleKind.MEMBER,
                    )
                    val newMember = Member(uid, MoveRole.MEMBER, cleanName, now, newPersonId, cleanInit)
                    membersByMoveId.update { all -> all + (moveId to (all[moveId].orEmpty() + newMember)) }
                    moveRefsByUid.update { all ->
                        val existing = all[uid].orEmpty().filterNot { it.moveId == moveId }
                        all + (uid to (listOf(MoveRef(moveId, MoveRole.MEMBER, now)) + existing))
                    }
                } else {
                    val slot = rosterByMoveId.value[moveId].orEmpty()
                        .firstOrNull { it.id == rosterId && !it.isClaimed }
                        ?: return AppResult.Failure(FunctionError.MOVE_FULL_OR_PRECONDITION)
                    rosterByMoveId.update { all ->
                        all + (moveId to all[moveId].orEmpty().map {
                            if (it.id == slot.id) it.copy(claimedByUid = uid, claimedAt = now) else it
                        })
                    }
                    updatePerson(
                        moveId = moveId,
                        personId = slot.personId,
                        updates = PersonUpdates(linkedUid = uid, updateLinkedUid = true),
                        actorUid = uid,
                    )
                    val newMember = Member(uid, MoveRole.MEMBER, slot.name, now, slot.personId, slot.initials)
                    membersByMoveId.update { all -> all + (moveId to (all[moveId].orEmpty() + newMember)) }
                    moveRefsByUid.update { all ->
                        val existing = all[uid].orEmpty().filterNot { it.moveId == moveId }
                        all + (uid to (listOf(MoveRef(moveId, MoveRole.MEMBER, now)) + existing))
                    }
                }
            }
            JoinCodeType.HELPER -> {
                val cleanName = currentUser.displayName?.takeIf { it.isNotBlank() } ?: "Helper"
                val cleanInit = Codes.normaliseInitials(currentUser.initials) ?: Codes.deriveInitials(cleanName)
                val helperPersonId = Ids.newId()
                createPerson(
                    moveId = moveId,
                    personId = helperPersonId,
                    name = cleanName,
                    initials = cleanInit,
                    color = ColorKey.TEAL,
                    linkedUid = uid,
                    actorUid = uid,
                    roleKind = PersonRoleKind.HELPER,
                )
                val newMember = Member(uid, MoveRole.HELPER, cleanName, now, helperPersonId, cleanInit)
                membersByMoveId.update { all -> all + (moveId to (all[moveId].orEmpty() + newMember)) }
                moveRefsByUid.update { all ->
                    val existing = all[uid].orEmpty().filterNot { it.moveId == moveId }
                    all + (uid to (listOf(MoveRef(moveId, MoveRole.HELPER, now)) + existing))
                }
            }
        }
        movesById.update { all ->
            val currentMove = all[moveId] ?: return@update all
            all + (moveId to currentMove.copy(memberCount = currentMove.memberCount + 1))
        }
        sessionStore.markServerSnapshotReceived(uid, moveId)
        return AppResult.Success(moveId)
    }

    fun rotateJoinCode(
        moveId: String,
        codeType: JoinCodeType = JoinCodeType.HELPER,
    ): AppResult<String, FunctionError> {
        val existing = joinCodesByMoveId.value[moveId]
            ?: return AppResult.Failure(FunctionError.INVALID_OR_EXPIRED_CODE)
        val newCode = randomJoinCode()
        val exp = clock.now().plusSeconds(FOURTEEN_DAYS_SECONDS)
        val updated = if (codeType == JoinCodeType.MEMBER_ROSTER) {
            existing.copy(memberCode = newCode, memberCodeExpiresAt = exp)
        } else {
            existing.copy(code = newCode, expiresAt = exp, helperCode = newCode, helperCodeExpiresAt = exp)
        }
        joinCodesByMoveId.update { it + (moveId to updated) }
        return AppResult.Success(newCode)
    }

    fun manageRosterSlot(
        moveId: String,
        action: RosterManageAction,
        rosterId: String?,
        name: String?,
        initials: String?,
        color: ColorKey?,
    ): AppResult<Unit, FunctionError> {
        val uid = _userFlow.value.uid
        val prov = newProvenance(uid)
        when (action) {
            RosterManageAction.REMOVE -> {
                val target = rosterByMoveId.value[moveId].orEmpty().firstOrNull { it.id == rosterId }
                    ?: return AppResult.Success(Unit)
                if (target.isClaimed) return AppResult.Failure(FunctionError.MOVE_FULL_OR_PRECONDITION)
                rosterByMoveId.update { map ->
                    map + (moveId to map[moveId].orEmpty().filterNot { it.id == rosterId })
                }
                archivePerson(moveId, target.personId, uid)
            }
            RosterManageAction.ADD -> {
                val cleanName = name?.trim()?.takeIf { it.length in 1..60 }
                    ?: return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
                val cleanInit = Codes.normaliseInitials(initials ?: Codes.deriveInitials(cleanName))
                    ?: return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
                val usedInits = rosterByMoveId.value[moveId].orEmpty().map { it.initials } +
                    membersByMoveId.value[moveId].orEmpty().filter { it.role.isFullMember }.map { it.initials }
                if (cleanInit in usedInits) return AppResult.Failure(FunctionError.ALREADY_EXISTS)
                val pId = Ids.newId()
                val rId = Ids.newId()
                val resolvedColor = color?.takeIf { it.isStorable } ?: ColorKey.BLUE
                createPerson(moveId, pId, cleanName, cleanInit, resolvedColor, null, uid, PersonRoleKind.MEMBER)
                val slot = RosterMember(rId, cleanName, cleanInit, resolvedColor, pId, null, null, prov)
                rosterByMoveId.update { map -> map + (moveId to (map[moveId].orEmpty() + slot)) }
            }
            RosterManageAction.UPDATE -> {
                val target = rosterByMoveId.value[moveId].orEmpty().firstOrNull { it.id == rosterId }
                    ?: return AppResult.Failure(FunctionError.INVALID_OR_EXPIRED_CODE)
                val cleanName = name?.trim()?.takeIf { it.length in 1..60 }
                    ?: return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
                val cleanInit = Codes.normaliseInitials(initials ?: Codes.deriveInitials(cleanName))
                    ?: return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
                val resolvedColor = color?.takeIf { it.isStorable } ?: target.color
                rosterByMoveId.update { map ->
                    map + (moveId to map[moveId].orEmpty().map {
                        if (it.id == target.id) it.copy(name = cleanName, initials = cleanInit, color = resolvedColor) else it
                    })
                }
                updatePerson(moveId, target.personId, PersonUpdates(name = cleanName, initials = cleanInit, color = resolvedColor), uid)
            }
        }
        return AppResult.Success(Unit)
    }

    fun deleteMove(moveId: String): AppResult<Unit, FunctionError> {
        val uid = _userFlow.value.uid
        movesById.update { it - moveId }
        moveRefsByUid.update { map ->
            map + (uid to map[uid].orEmpty().filterNot { it.moveId == moveId })
        }
        joinCodesByMoveId.update { it - moveId }
        membersByMoveId.update { it - moveId }
        rosterByMoveId.update { it - moveId }
        peopleByMoveId.update { it - moveId }
        spacesByMoveId.update { it - moveId }
        boxesByMoveId.update { it - moveId }
        activityByMoveId.update { it - moveId }
        tasksByMoveId.update { it - moveId }
        categoriesByMoveId.update { it - moveId }
        expensesByMoveId.update { it - moveId }
        return AppResult.Success(Unit)
    }

    fun updateDisplayName(
        name: String,
        initials: String? = null,
    ): AppResult<Unit, FunctionError> {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 60) {
            return AppResult.Failure(FunctionError.INVALID_ARGUMENT)
        }
        val cleanInit = initials?.let { Codes.normaliseInitials(it) ?: return AppResult.Failure(FunctionError.INVALID_ARGUMENT) }
        val uid = _userFlow.value.uid
        _userFlow.update { it.copy(displayName = trimmed, initials = cleanInit ?: it.initials) }
        membersByMoveId.update { all ->
            all.mapValues { (_, list) ->
                list.map { m ->
                    if (m.uid == uid) m.copy(displayName = trimmed, initials = cleanInit ?: m.initials) else m
                }
            }
        }
        peopleByMoveId.update { all ->
            all.mapValues { (_, list) ->
                list.map { p ->
                    if (p.linkedUid == uid) p.copy(name = trimmed, initials = cleanInit ?: p.initials) else p
                }
            }
        }
        return AppResult.Success(Unit)
    }

    // --- Move & Member observations/updates ---

    fun observeMoveRefs(uid: String): Flow<List<MoveRef>> =
        moveRefsByUid.map { it[uid].orEmpty() }

    fun observeMove(moveId: String): Flow<Move?> =
        movesById.map { it[moveId] }

    fun observeJoinCode(moveId: String): Flow<JoinCodeInfo?> =
        joinCodesByMoveId.map { it[moveId] }

    fun observeMembers(moveId: String): Flow<List<Member>> =
        membersByMoveId.map { it[moveId].orEmpty() }

    fun observeRoster(moveId: String): Flow<List<RosterMember>> =
        rosterByMoveId.map { it[moveId].orEmpty() }

    fun updateMoveName(moveId: String, name: String, actorUid: String) {
        movesById.update { map ->
            val current = map[moveId] ?: return@update map
            map + (moveId to current.copy(name = name.trim(), provenance = updatedProvenance(current.provenance, actorUid)))
        }
    }

    fun updateMoveDate(moveId: String, moveDate: String?, actorUid: String) {
        movesById.update { map ->
            val current = map[moveId] ?: return@update map
            map + (moveId to current.copy(moveDate = moveDate, provenance = updatedProvenance(current.provenance, actorUid)))
        }
    }

    fun updateBudgetTotal(moveId: String, budgetTotalMinor: Long?, actorUid: String) {
        movesById.update { map ->
            val current = map[moveId] ?: return@update map
            map + (moveId to current.copy(budgetTotalMinor = budgetTotalMinor, provenance = updatedProvenance(current.provenance, actorUid)))
        }
    }

    // --- People ---

    fun observePeople(moveId: String): Flow<List<Person>> =
        peopleByMoveId.map { it[moveId].orEmpty() }

    fun createPerson(
        moveId: String,
        personId: String,
        name: String,
        initials: String,
        color: ColorKey,
        linkedUid: String?,
        actorUid: String,
        roleKind: PersonRoleKind = PersonRoleKind.HELPER,
    ) {
        val created = Person(
            id = personId,
            name = name,
            initials = initials,
            color = color,
            linkedUid = linkedUid,
            archivedAt = null,
            provenance = newProvenance(actorUid),
            roleKind = roleKind,
        )
        peopleByMoveId.update { map ->
            val list = map[moveId].orEmpty().filterNot { it.id == personId } + created
            map + (moveId to list)
        }
    }

    fun updatePerson(moveId: String, personId: String, updates: PersonUpdates, actorUid: String) {
        peopleByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { p ->
                if (p.id != personId) {
                    p
                } else {
                    p.copy(
                        name = updates.name ?: p.name,
                        initials = updates.initials ?: p.initials,
                        color = updates.color ?: p.color,
                        roleKind = updates.roleKind ?: p.roleKind,
                        linkedUid = if (updates.updateLinkedUid) updates.linkedUid else p.linkedUid,
                        provenance = updatedProvenance(p.provenance, actorUid),
                    )
                }
            }
            map + (moveId to list)
        }
    }

    fun archivePerson(moveId: String, personId: String, actorUid: String) {
        val now = clock.now()
        peopleByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { p ->
                if (p.id == personId) p.copy(archivedAt = now, provenance = updatedProvenance(p.provenance, actorUid)) else p
            }
            map + (moveId to list)
        }
    }

    fun restorePerson(moveId: String, personId: String, actorUid: String) {
        peopleByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { p ->
                if (p.id == personId) p.copy(archivedAt = null, provenance = updatedProvenance(p.provenance, actorUid)) else p
            }
            map + (moveId to list)
        }
    }

    // --- Spaces ---

    fun observeSpaces(moveId: String): Flow<List<Space>> =
        spacesByMoveId.map { it[moveId].orEmpty() }

    fun createSpace(
        moveId: String,
        spaceId: String,
        name: String,
        kind: SpaceKind,
        color: ColorKey,
        actorUid: String,
        icon: String = SpaceIcon.OTHER_ROOM.storageKey,
    ) {
        val created = Space(
            id = spaceId,
            name = name,
            kind = kind,
            color = color,
            archivedAt = null,
            provenance = newProvenance(actorUid),
            icon = SpaceIcon.fromStorage(icon).storageKey,
        )
        spacesByMoveId.update { map ->
            val list = map[moveId].orEmpty().filterNot { it.id == spaceId } + created
            map + (moveId to list)
        }
    }

    fun updateSpace(moveId: String, spaceId: String, updates: SpaceUpdates, actorUid: String) {
        spacesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { s ->
                if (s.id != spaceId) {
                    s
                } else {
                    s.copy(
                        name = updates.name ?: s.name,
                        kind = updates.kind ?: s.kind,
                        color = updates.color ?: s.color,
                        icon = updates.icon?.let { SpaceIcon.fromStorage(it).storageKey } ?: s.icon,
                        provenance = updatedProvenance(s.provenance, actorUid),
                    )
                }
            }
            map + (moveId to list)
        }
    }

    fun archiveSpace(moveId: String, spaceId: String, actorUid: String) {
        val now = clock.now()
        spacesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { s ->
                if (s.id == spaceId) s.copy(archivedAt = now, provenance = updatedProvenance(s.provenance, actorUid)) else s
            }
            map + (moveId to list)
        }
    }

    fun restoreSpace(moveId: String, spaceId: String, actorUid: String) {
        spacesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { s ->
                if (s.id == spaceId) s.copy(archivedAt = null, provenance = updatedProvenance(s.provenance, actorUid)) else s
            }
            map + (moveId to list)
        }
    }

    // --- Boxes & Activity ---

    fun observeBoxes(moveId: String): Flow<List<Box>> =
        boxesByMoveId.map { it[moveId].orEmpty() }

    fun observeRecentActivity(moveId: String, limit: Int): Flow<List<ActivityEntry>> =
        activityByMoveId.map { it[moveId].orEmpty().take(limit) }

    fun observeBoxActivity(moveId: String, boxId: String): Flow<List<ActivityEntry>> =
        activityByMoveId.map { it[moveId].orEmpty().filter { entry -> entry.boxId == boxId } }

    fun observeBoxContentsPhoto(moveId: String, boxId: String): Flow<String?> =
        boxContentsPhotos.map { it[moveId to boxId] }

    fun saveBoxContentsPhoto(moveId: String, boxId: String, imageBase64: String, actorUid: String) {
        if (imageBase64.isBlank()) return
        boxContentsPhotos.update { it + ((moveId to boxId) to imageBase64) }
        updateBox(moveId, boxId, BoxFieldUpdates(hasContentsPhoto = true), actorUid)
    }

    fun deleteBoxContentsPhoto(moveId: String, boxId: String, actorUid: String) {
        boxContentsPhotos.update { it - (moveId to boxId) }
        updateBox(moveId, boxId, BoxFieldUpdates(hasContentsPhoto = false), actorUid)
    }

    fun createBox(
        moveId: String,
        boxId: String,
        activityEntryId: String,
        shortCode: String,
        name: String,
        status: BoxStatus,
        personId: String?,
        destinationSpaceId: String?,
        source: ActivitySource,
        actorUid: String,
    ) {
        val prov = newProvenance(actorUid)
        val box = Box(
            id = boxId,
            shortCode = shortCode,
            name = name,
            items = emptyList(),
            notes = "",
            status = status,
            personId = personId,
            destinationSpaceId = destinationSpaceId,
            printedAt = null,
            provenance = prov,
        )
        val entry = ActivityEntry(
            id = activityEntryId,
            boxId = boxId,
            boxLabel = box.activityLabel,
            fromStatus = null,
            toStatus = status,
            source = source,
            at = clock.now(),
            by = actorUid,
            provenance = prov,
        )
        boxesByMoveId.update { map -> map + (moveId to (map[moveId].orEmpty() + box)) }
        activityByMoveId.update { map -> map + (moveId to (listOf(entry) + map[moveId].orEmpty())) }
    }

    fun recordMoveDateChangedActivity(
        moveId: String,
        activityEntryId: String,
        previousMoveDate: String?,
        newMoveDate: String?,
        actorUid: String,
    ) {
        if (previousMoveDate == newMoveDate) return
        val prov = newProvenance(actorUid)
        val entry = ActivityEntry(
            id = activityEntryId,
            boxId = "",
            boxLabel = "",
            fromStatus = null,
            toStatus = BoxStatus.UNKNOWN,
            source = ActivitySource.TAP,
            at = clock.now(),
            by = actorUid,
            provenance = prov,
            kind = ActivityKind.MOVE_DATE_CHANGED,
            previousMoveDate = previousMoveDate,
            newMoveDate = newMoveDate,
        )
        activityByMoveId.update { map -> map + (moveId to (listOf(entry) + map[moveId].orEmpty())) }
    }

    fun createPreparedBoxesBatch(moveId: String, specs: List<NewPreparedBoxSpec>, actorUid: String) {
        specs.forEach { spec ->
            createBox(
                moveId = moveId,
                boxId = spec.boxId,
                activityEntryId = spec.activityEntryId,
                shortCode = spec.shortCode,
                name = "",
                status = BoxStatus.PREPARED,
                personId = spec.personId,
                destinationSpaceId = spec.destinationSpaceId,
                source = ActivitySource.TAP,
                actorUid = actorUid,
            )
        }
    }

    fun updateBox(moveId: String, boxId: String, updates: BoxFieldUpdates, actorUid: String) {
        boxesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { b ->
                if (b.id != boxId) {
                    b
                } else {
                    b.copy(
                        name = updates.name ?: b.name,
                        items = updates.items ?: b.items,
                        notes = updates.notes ?: b.notes,
                        personId = if (updates.updatePersonId) updates.personId else b.personId,
                        destinationSpaceId = if (updates.updateDestinationSpaceId) updates.destinationSpaceId else b.destinationSpaceId,
                        stagingLocation = updates.stagingLocation ?: b.stagingLocation,
                        destinationLocation = updates.destinationLocation ?: b.destinationLocation,
                        boxIconBase64 = if (updates.updateBoxIcon) updates.boxIconBase64 else b.boxIconBase64,
                        hasContentsPhoto = updates.hasContentsPhoto ?: b.hasContentsPhoto,
                        shortCode = updates.shortCodeReplacement ?: b.shortCode,
                        provenance = updatedProvenance(b.provenance, actorUid),
                    )
                }
            }
            map + (moveId to list)
        }
    }

    fun changeBoxStatus(
        moveId: String,
        boxId: String,
        activityEntryId: String,
        boxLabel: String,
        fromStatus: BoxStatus,
        toStatus: BoxStatus,
        source: ActivitySource,
        optionalNewName: String?,
        actorUid: String,
    ) {
        boxesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { b ->
                if (b.id != boxId) {
                    b
                } else {
                    b.copy(
                        status = toStatus,
                        name = optionalNewName?.takeIf { it.isNotBlank() } ?: b.name,
                        provenance = updatedProvenance(b.provenance, actorUid),
                    )
                }
            }
            map + (moveId to list)
        }
        val entry = ActivityEntry(
            id = activityEntryId,
            boxId = boxId,
            boxLabel = boxLabel,
            fromStatus = fromStatus,
            toStatus = toStatus,
            source = source,
            at = clock.now(),
            by = actorUid,
            provenance = newProvenance(actorUid),
        )
        activityByMoveId.update { map -> map + (moveId to (listOf(entry) + map[moveId].orEmpty())) }
    }

    fun repairBoxStatus(moveId: String, boxId: String, repairedStatus: BoxStatus, actorUid: String) {
        boxesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { b ->
                if (b.id == boxId) b.copy(status = repairedStatus, provenance = updatedProvenance(b.provenance, actorUid)) else b
            }
            map + (moveId to list)
        }
    }

    fun markBoxesPrintedBatch(moveId: String, boxIds: List<String>, actorUid: String) {
        val idSet = boxIds.toSet()
        val now = clock.now()
        boxesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { b ->
                if (b.id in idSet) b.copy(printedAt = now, provenance = updatedProvenance(b.provenance, actorUid)) else b
            }
            map + (moveId to list)
        }
    }

    fun deleteBox(moveId: String, boxId: String) {
        boxesByMoveId.update { map -> map + (moveId to map[moveId].orEmpty().filterNot { it.id == boxId }) }
    }

    fun recreateBox(moveId: String, box: Box, actorUid: String) {
        val restored = box.copy(provenance = updatedProvenance(box.provenance, actorUid))
        boxesByMoveId.update { map ->
            map + (moveId to (map[moveId].orEmpty().filterNot { it.id == box.id } + restored))
        }
    }

    fun deleteBoxesBatch(moveId: String, boxIds: List<String>) {
        val idSet = boxIds.toSet()
        boxesByMoveId.update { map -> map + (moveId to map[moveId].orEmpty().filterNot { it.id in idSet }) }
    }

    fun recreateBoxesBatch(moveId: String, boxes: List<Box>, actorUid: String) {
        val ids = boxes.map { it.id }.toSet()
        val restored = boxes.map { it.copy(provenance = updatedProvenance(it.provenance, actorUid)) }
        boxesByMoveId.update { map ->
            map + (moveId to (map[moveId].orEmpty().filterNot { it.id in ids } + restored))
        }
    }

    // --- Tasks ---

    fun observeTasks(moveId: String): Flow<List<Task>> =
        tasksByMoveId.map { it[moveId].orEmpty() }

    fun createTask(
        moveId: String,
        taskId: String,
        phaseId: PhaseId,
        title: String,
        description: String,
        status: TaskStatus,
        priority: TaskPriority,
        dueOffsetDays: Int?,
        dueDate: String?,
        dueSource: DueSource,
        assignedPersonId: String?,
        subtasks: List<Subtask>,
        actorUid: String,
    ) {
        val task = Task(
            id = taskId,
            phaseId = phaseId,
            title = title,
            description = description,
            status = status,
            priority = priority,
            dueOffsetDays = dueOffsetDays,
            dueDate = dueDate,
            dueSource = dueSource,
            assignedPersonId = assignedPersonId,
            subtasks = subtasks,
            templateKey = null,
            doneAt = if (status == TaskStatus.DONE) clock.now() else null,
            provenance = newProvenance(actorUid),
        )
        tasksByMoveId.update { map -> map + (moveId to (map[moveId].orEmpty() + task)) }
    }

    fun updateTask(moveId: String, taskId: String, updates: TaskFieldUpdates, actorUid: String) {
        val now = clock.now()
        tasksByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { t ->
                if (t.id != taskId) {
                    t
                } else {
                    val newStatus = updates.status ?: t.status
                    t.copy(
                        phaseId = updates.phaseId ?: t.phaseId,
                        title = updates.title ?: t.title,
                        description = updates.description ?: t.description,
                        status = newStatus,
                        priority = updates.priority ?: t.priority,
                        dueDate = if (updates.updateDueDate) updates.dueDate else t.dueDate,
                        dueSource = updates.dueSource ?: t.dueSource,
                        assignedPersonId = if (updates.updateAssignedPersonId) updates.assignedPersonId else t.assignedPersonId,
                        subtasks = updates.subtasks ?: t.subtasks,
                        doneAt = if (newStatus == TaskStatus.DONE) (t.doneAt ?: now) else null,
                        provenance = updatedProvenance(t.provenance, actorUid),
                    )
                }
            }
            map + (moveId to list)
        }
    }

    fun applyDateUpdatesBatch(
        moveId: String,
        updates: List<TaskDueUpdate>,
        dueSourceOverride: DueSource?,
        actorUid: String,
    ) {
        val byId = updates.associateBy { it.taskId }
        tasksByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { t ->
                val u = byId[t.id] ?: return@map t
                t.copy(
                    dueDate = u.newDueDate,
                    dueSource = dueSourceOverride ?: t.dueSource,
                    provenance = updatedProvenance(t.provenance, actorUid),
                )
            }
            map + (moveId to list)
        }
    }

    fun deleteTask(moveId: String, taskId: String) {
        tasksByMoveId.update { map -> map + (moveId to map[moveId].orEmpty().filterNot { it.id == taskId }) }
    }

    fun recreateTask(moveId: String, task: Task, actorUid: String) {
        val restored = task.copy(provenance = updatedProvenance(task.provenance, actorUid))
        tasksByMoveId.update { map ->
            map + (moveId to (map[moveId].orEmpty().filterNot { it.id == task.id } + restored))
        }
    }

    // --- Budget ---

    fun observeCategories(moveId: String): Flow<List<Category>> =
        categoriesByMoveId.map { it[moveId].orEmpty() }

    fun observeExpenses(moveId: String): Flow<List<Expense>> =
        expensesByMoveId.map { it[moveId].orEmpty() }

    fun createCategory(
        moveId: String,
        categoryId: String,
        name: String,
        plannedMinor: Long,
        color: ColorKey,
        icon: String,
        actorUid: String,
    ) {
        val cat = Category(
            id = categoryId,
            name = name,
            plannedMinor = plannedMinor,
            color = color,
            icon = icon,
            systemKey = null,
            provenance = newProvenance(actorUid),
        )
        categoriesByMoveId.update { map ->
            map + (moveId to (map[moveId].orEmpty().filterNot { it.id == categoryId } + cat))
        }
    }

    fun updateCategory(moveId: String, categoryId: String, updates: CategoryUpdates, actorUid: String) {
        categoriesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { c ->
                if (c.id != categoryId) {
                    c
                } else {
                    c.copy(
                        name = updates.name ?: c.name,
                        plannedMinor = updates.plannedMinor ?: c.plannedMinor,
                        color = updates.color ?: c.color,
                        icon = updates.icon ?: c.icon,
                        provenance = updatedProvenance(c.provenance, actorUid),
                    )
                }
            }
            map + (moveId to list)
        }
    }

    fun deleteCategory(moveId: String, categoryId: String) {
        categoriesByMoveId.update { map ->
            map + (moveId to map[moveId].orEmpty().filterNot { it.id == categoryId })
        }
    }

    fun deleteCategoryMovingExpensesToMiscBatch(
        moveId: String,
        categoryId: String,
        expenseIds: List<String>,
        actorUid: String,
    ) {
        val idSet = expenseIds.toSet()
        categoriesByMoveId.update { map ->
            map + (moveId to map[moveId].orEmpty().filterNot { it.id == categoryId })
        }
        expensesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { e ->
                if (e.id in idSet) {
                    e.copy(categoryId = Ids.CATEGORY_MISCELLANEOUS_ID, provenance = updatedProvenance(e.provenance, actorUid))
                } else {
                    e
                }
            }
            map + (moveId to list)
        }
    }

    fun recreateCategoryAndRestoreExpensesBatch(
        moveId: String,
        category: Category,
        expenseIdsToReassign: List<String>,
        actorUid: String,
    ) {
        val idSet = expenseIdsToReassign.toSet()
        val restoredCat = category.copy(provenance = updatedProvenance(category.provenance, actorUid))
        categoriesByMoveId.update { map ->
            map + (moveId to (map[moveId].orEmpty().filterNot { it.id == category.id } + restoredCat))
        }
        expensesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { e ->
                if (e.id in idSet) {
                    e.copy(categoryId = category.id, provenance = updatedProvenance(e.provenance, actorUid))
                } else {
                    e
                }
            }
            map + (moveId to list)
        }
    }

    fun createExpense(
        moveId: String,
        expenseId: String,
        categoryId: String,
        amountMinor: Long,
        date: String,
        merchant: String,
        note: String,
        actorUid: String,
    ) {
        val expense = Expense(
            id = expenseId,
            categoryId = categoryId,
            amountMinor = amountMinor,
            date = date,
            merchant = merchant,
            note = note,
            provenance = newProvenance(actorUid),
        )
        expensesByMoveId.update { map ->
            map + (moveId to (map[moveId].orEmpty().filterNot { it.id == expenseId } + expense))
        }
    }

    fun updateExpense(moveId: String, expenseId: String, updates: ExpenseUpdates, actorUid: String) {
        expensesByMoveId.update { map ->
            val list = map[moveId].orEmpty().map { e ->
                if (e.id != expenseId) {
                    e
                } else {
                    e.copy(
                        categoryId = updates.categoryId ?: e.categoryId,
                        amountMinor = updates.amountMinor ?: e.amountMinor,
                        date = updates.date ?: e.date,
                        merchant = updates.merchant ?: e.merchant,
                        note = updates.note ?: e.note,
                        provenance = updatedProvenance(e.provenance, actorUid),
                    )
                }
            }
            map + (moveId to list)
        }
    }

    fun deleteExpense(moveId: String, expenseId: String) {
        expensesByMoveId.update { map ->
            map + (moveId to map[moveId].orEmpty().filterNot { it.id == expenseId })
        }
    }

    fun recreateExpense(moveId: String, expense: Expense, actorUid: String) {
        val restored = expense.copy(provenance = updatedProvenance(expense.provenance, actorUid))
        expensesByMoveId.update { map ->
            map + (moveId to (map[moveId].orEmpty().filterNot { it.id == expense.id } + restored))
        }
    }

    fun applyBudgetPresetBatch(
        moveId: String,
        budgetTotalMinor: Long,
        allocations: List<CalculatedCategoryAllocation>,
        existingCategoryIds: Set<String>,
        actorUid: String,
    ) {
        updateBudgetTotal(moveId, budgetTotalMinor, actorUid)
        allocations.forEach { alloc ->
            val catId = alloc.spec.categoryId
            if (catId in existingCategoryIds) {
                updateCategory(moveId, catId, CategoryUpdates(plannedMinor = alloc.plannedMinor), actorUid)
            } else {
                val created = Category(
                    id = catId,
                    name = alloc.spec.defaultName,
                    plannedMinor = alloc.plannedMinor,
                    color = alloc.spec.color,
                    icon = alloc.spec.iconKey,
                    systemKey = alloc.spec.systemKey,
                    provenance = newProvenance(actorUid),
                )
                categoriesByMoveId.update { map ->
                    map + (moveId to (map[moveId].orEmpty().filterNot { it.id == catId } + created))
                }
            }
        }
    }

    companion object {
        const val DEV_PASS_UID = "uid-dev-pass"
        const val DEV_PASS_NAME = "Developer"
        const val DEV_PASS_EMAIL = "Dev@dev.com"
        const val DEV_REVIEW_MOVE_ID = "move-dev-review"
        const val DEV_REVIEW_MOVE_NAME = "Dev Review"
        const val DEV_REVIEW_JOIN_CODE = "DEV27REV1W"
        const val DEV_REVIEW_MEMBER_CODE = "MBR27REV1W"
        private const val TEMPLATE_ASSET_NAME = "planner-template.v1.json"
        private const val FOURTEEN_DAYS_SECONDS = 14L * 24L * 60L * 60L
    }
}
