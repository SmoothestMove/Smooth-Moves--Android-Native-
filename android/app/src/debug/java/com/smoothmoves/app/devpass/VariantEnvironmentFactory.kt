package com.smoothmoves.app.devpass

import android.app.Activity
import android.content.Context
import com.smoothmoves.app.core.AppResult
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.data.firestore.CacheCleaner
import com.smoothmoves.app.data.repo.BoxFieldUpdates
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.BudgetRepository
import com.smoothmoves.app.data.repo.CategoryUpdates
import com.smoothmoves.app.data.repo.ExpenseUpdates
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.repo.NewPreparedBoxSpec
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.PersonUpdates
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.data.repo.SpaceUpdates
import com.smoothmoves.app.data.repo.TaskFieldUpdates
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.data.session.AuthError
import com.smoothmoves.app.data.session.AuthRepository
import com.smoothmoves.app.data.session.AuthState
import com.smoothmoves.app.data.session.AuthUser
import com.smoothmoves.app.data.session.CreatedMovePayload
import com.smoothmoves.app.data.session.DevPassGateway
import com.smoothmoves.app.data.session.FunctionError
import com.smoothmoves.app.data.session.FunctionsClient
import com.smoothmoves.app.data.session.InspectedJoinCode
import com.smoothmoves.app.data.session.NetworkMonitor
import com.smoothmoves.app.data.session.RosterManageAction
import com.smoothmoves.app.data.session.RosterSlotSpec
import com.smoothmoves.app.data.session.SessionStore
import com.smoothmoves.app.data.session.VariantEnvironment
import com.smoothmoves.app.domain.model.ActivityEntry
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
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PersonRoleKind
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.RosterMember
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.model.Subtask
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.CalculatedCategoryAllocation
import com.smoothmoves.app.domain.rules.TaskDueUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
internal object VariantEnvironmentFactory {
    fun wrap(
        appContext: Context,
        appScope: CoroutineScope,
        clock: Clock,
        sessionStore: SessionStore,
        base: VariantEnvironment,
    ): VariantEnvironment {
        val sandbox = DevPassSandbox(
            appContext = appContext,
            clock = clock,
            sessionStore = sessionStore,
        )

        var skipNextFirestoreClear = false
        val networkMonitor = object : NetworkMonitor {
            override val isOnline: StateFlow<Boolean> = combine(
                sandbox.isActiveFlow,
                base.networkMonitor.isOnline,
            ) { devActive, realOnline ->
                devActive || realOnline
            }.stateIn(
                scope = appScope,
                started = SharingStarted.Eagerly,
                initialValue = sandbox.isActive || base.networkMonitor.isOnline.value,
            )
        }

        val authRepository = object : AuthRepository {
            override val authState: StateFlow<AuthState> = sandbox.isActiveFlow
                .flatMapLatest { devActive ->
                    if (devActive) {
                        sandbox.userFlow.map { AuthState.SignedIn(it) }
                    } else {
                        base.authRepository.authState
                    }
                }
                .stateIn(
                    scope = appScope,
                    started = SharingStarted.Eagerly,
                    initialValue = base.authRepository.authState.value,
                )

            override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser, AuthError> {
                sandbox.deactivate()
                return base.authRepository.signInWithEmail(email, password)
            }

            override suspend fun createAccountWithEmail(
                displayName: String,
                email: String,
                password: String,
            ): AppResult<AuthUser, AuthError> {
                val hadMovesInSandbox = sandbox.isActive || sandbox.hasAnyMoves
                sandbox.deactivate()
                val realRes = base.authRepository.createAccountWithEmail(displayName, email, password)
                if (realRes is AppResult.Failure &&
                    hadMovesInSandbox &&
                    (realRes.error == AuthError.OFFLINE || realRes.error == AuthError.UNKNOWN || realRes.error == AuthError.NOT_CONFIGURED)
                ) {
                    return AppResult.Success(sandbox.signInSandboxAccount(displayName, email))
                }
                return realRes
            }

            override suspend fun signInWithGoogleIdToken(idToken: String): AppResult<AuthUser, AuthError> {
                sandbox.deactivate()
                return base.authRepository.signInWithGoogleIdToken(idToken)
            }

            override suspend fun signInWithGoogleWebProvider(activity: Activity): AppResult<AuthUser, AuthError> {
                sandbox.deactivate()
                return base.authRepository.signInWithGoogleWebProvider(activity)
            }

            override suspend fun sendPasswordReset(email: String): AppResult<Unit, AuthError> =
                if (sandbox.isActive) AppResult.Success(Unit) else base.authRepository.sendPasswordReset(email)

            override suspend fun reauthenticateWithPassword(password: String): AppResult<Unit, AuthError> =
                if (sandbox.isActive) AppResult.Success(Unit) else base.authRepository.reauthenticateWithPassword(password)

            override suspend fun reauthenticateWithGoogleIdToken(idToken: String): AppResult<Unit, AuthError> =
                if (sandbox.isActive) AppResult.Success(Unit) else base.authRepository.reauthenticateWithGoogleIdToken(idToken)

            override fun signOut() {
                if (sandbox.isActive) {
                    skipNextFirestoreClear = true
                    sandbox.deactivate()
                }
                base.authRepository.signOut()
            }
        }

        val functionsClient = object : FunctionsClient {
            override suspend fun createMove(
                name: String,
                moveDate: String?,
                creatorInitials: String?,
                roster: List<RosterSlotSpec>,
            ): AppResult<CreatedMovePayload, FunctionError> =
                if (sandbox.isActive) {
                    sandbox.createMove(name, moveDate, creatorInitials, roster)
                } else {
                    base.functionsClient.createMove(name, moveDate, creatorInitials, roster)
                }

            override suspend fun inspectJoinCode(normalisedCode: String): AppResult<InspectedJoinCode, FunctionError> =
                if (sandbox.isActive) sandbox.inspectJoinCode(normalisedCode) else base.functionsClient.inspectJoinCode(normalisedCode)

            override suspend fun joinMove(
                normalisedCode: String,
                rosterId: String?,
                joinAsNewMember: Boolean,
                memberName: String?,
                memberInitials: String?,
            ): AppResult<String, FunctionError> =
                if (sandbox.isActive) {
                    sandbox.joinMove(normalisedCode, rosterId, joinAsNewMember, memberName, memberInitials)
                } else {
                    base.functionsClient.joinMove(normalisedCode, rosterId, joinAsNewMember, memberName, memberInitials)
                }

            override suspend fun rotateJoinCode(moveId: String, codeType: JoinCodeType): AppResult<String, FunctionError> =
                if (sandbox.isActive) sandbox.rotateJoinCode(moveId, codeType) else base.functionsClient.rotateJoinCode(moveId, codeType)

            override suspend fun manageRosterSlot(
                moveId: String,
                action: RosterManageAction,
                rosterId: String?,
                name: String?,
                initials: String?,
                color: ColorKey?,
            ): AppResult<Unit, FunctionError> =
                if (sandbox.isActive) {
                    sandbox.manageRosterSlot(moveId, action, rosterId, name, initials, color)
                } else {
                    base.functionsClient.manageRosterSlot(moveId, action, rosterId, name, initials, color)
                }

            override suspend fun removeMember(moveId: String, memberUid: String): AppResult<Unit, FunctionError> =
                if (sandbox.isActive) AppResult.Success(Unit) else base.functionsClient.removeMember(moveId, memberUid)

            override suspend fun leaveMove(moveId: String): AppResult<Unit, FunctionError> =
                if (sandbox.isActive) AppResult.Failure(FunctionError.OWNER_CANNOT_LEAVE) else base.functionsClient.leaveMove(moveId)

            override suspend fun deleteMove(moveId: String): AppResult<Unit, FunctionError> =
                if (sandbox.isActive) sandbox.deleteMove(moveId) else base.functionsClient.deleteMove(moveId)

            override suspend fun updateDisplayName(name: String, initials: String?): AppResult<Unit, FunctionError> =
                if (sandbox.isActive) sandbox.updateDisplayName(name, initials) else base.functionsClient.updateDisplayName(name, initials)

            override suspend fun deleteAccount(): AppResult<Unit, FunctionError> {
                if (sandbox.isActive) {
                    sandbox.deactivate()
                    return AppResult.Success(Unit)
                }
                return base.functionsClient.deleteAccount()
            }
        }

        val moveRepository = object : MoveRepository {
            override fun observeMoveRefs(uid: String): Flow<List<MoveRef>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeMoveRefs(uid) else base.moveRepository.observeMoveRefs(uid)
                }

            override fun observeMove(moveId: String): Flow<Move?> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeMove(moveId) else base.moveRepository.observeMove(moveId)
                }

            override fun observeJoinCode(moveId: String): Flow<JoinCodeInfo?> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeJoinCode(moveId) else base.moveRepository.observeJoinCode(moveId)
                }

            override fun updateMoveName(moveId: String, name: String, actorUid: String) {
                if (sandbox.isActive) sandbox.updateMoveName(moveId, name, actorUid) else base.moveRepository.updateMoveName(moveId, name, actorUid)
            }

            override fun updateMoveDate(moveId: String, moveDate: String?, actorUid: String) {
                if (sandbox.isActive) sandbox.updateMoveDate(moveId, moveDate, actorUid) else base.moveRepository.updateMoveDate(moveId, moveDate, actorUid)
            }

            override fun updateBudgetTotal(moveId: String, budgetTotalMinor: Long?, actorUid: String) {
                if (sandbox.isActive) sandbox.updateBudgetTotal(moveId, budgetTotalMinor, actorUid) else base.moveRepository.updateBudgetTotal(moveId, budgetTotalMinor, actorUid)
            }
        }

        val memberRepository = object : MemberRepository {
            override fun observeMembers(moveId: String): Flow<List<Member>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeMembers(moveId) else base.memberRepository.observeMembers(moveId)
                }

            override fun observeRoster(moveId: String): Flow<List<RosterMember>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeRoster(moveId) else base.memberRepository.observeRoster(moveId)
                }
        }

        val personRepository = object : PersonRepository {
            override fun observePeople(moveId: String): Flow<List<Person>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observePeople(moveId) else base.personRepository.observePeople(moveId)
                }

            override fun createPerson(
                moveId: String,
                personId: String,
                name: String,
                initials: String,
                color: ColorKey,
                linkedUid: String?,
                actorUid: String,
                roleKind: PersonRoleKind,
            ) {
                if (sandbox.isActive) {
                    sandbox.createPerson(moveId, personId, name, initials, color, linkedUid, actorUid, roleKind)
                } else {
                    base.personRepository.createPerson(moveId, personId, name, initials, color, linkedUid, actorUid, roleKind)
                }
            }

            override fun updatePerson(moveId: String, personId: String, updates: PersonUpdates, actorUid: String) {
                if (sandbox.isActive) sandbox.updatePerson(moveId, personId, updates, actorUid) else base.personRepository.updatePerson(moveId, personId, updates, actorUid)
            }

            override fun archivePerson(moveId: String, personId: String, actorUid: String) {
                if (sandbox.isActive) sandbox.archivePerson(moveId, personId, actorUid) else base.personRepository.archivePerson(moveId, personId, actorUid)
            }

            override fun restorePerson(moveId: String, personId: String, actorUid: String) {
                if (sandbox.isActive) sandbox.restorePerson(moveId, personId, actorUid) else base.personRepository.restorePerson(moveId, personId, actorUid)
            }
        }

        val spaceRepository = object : SpaceRepository {
            override fun observeSpaces(moveId: String): Flow<List<Space>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeSpaces(moveId) else base.spaceRepository.observeSpaces(moveId)
                }

            override fun createSpace(moveId: String, spaceId: String, name: String, kind: SpaceKind, color: ColorKey, actorUid: String, icon: String) {
                if (sandbox.isActive) sandbox.createSpace(moveId, spaceId, name, kind, color, actorUid, icon) else base.spaceRepository.createSpace(moveId, spaceId, name, kind, color, actorUid, icon)
            }

            override fun updateSpace(moveId: String, spaceId: String, updates: SpaceUpdates, actorUid: String) {
                if (sandbox.isActive) sandbox.updateSpace(moveId, spaceId, updates, actorUid) else base.spaceRepository.updateSpace(moveId, spaceId, updates, actorUid)
            }

            override fun archiveSpace(moveId: String, spaceId: String, actorUid: String) {
                if (sandbox.isActive) sandbox.archiveSpace(moveId, spaceId, actorUid) else base.spaceRepository.archiveSpace(moveId, spaceId, actorUid)
            }

            override fun restoreSpace(moveId: String, spaceId: String, actorUid: String) {
                if (sandbox.isActive) sandbox.restoreSpace(moveId, spaceId, actorUid) else base.spaceRepository.restoreSpace(moveId, spaceId, actorUid)
            }
        }

        val boxRepository = object : BoxRepository {
            override fun observeBoxes(moveId: String): Flow<List<Box>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeBoxes(moveId) else base.boxRepository.observeBoxes(moveId)
                }

            override fun observeRecentActivity(moveId: String, limit: Int): Flow<List<ActivityEntry>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeRecentActivity(moveId, limit) else base.boxRepository.observeRecentActivity(moveId, limit)
                }

            override fun observeBoxActivity(moveId: String, boxId: String): Flow<List<ActivityEntry>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeBoxActivity(moveId, boxId) else base.boxRepository.observeBoxActivity(moveId, boxId)
                }

            override fun observeBoxContentsPhoto(moveId: String, boxId: String): Flow<String?> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeBoxContentsPhoto(moveId, boxId) else base.boxRepository.observeBoxContentsPhoto(moveId, boxId)
                }

            override fun saveBoxContentsPhoto(moveId: String, boxId: String, imageBase64: String, actorUid: String) {
                if (sandbox.isActive) {
                    sandbox.saveBoxContentsPhoto(moveId, boxId, imageBase64, actorUid)
                } else {
                    base.boxRepository.saveBoxContentsPhoto(moveId, boxId, imageBase64, actorUid)
                }
            }

            override fun deleteBoxContentsPhoto(moveId: String, boxId: String, actorUid: String) {
                if (sandbox.isActive) {
                    sandbox.deleteBoxContentsPhoto(moveId, boxId, actorUid)
                } else {
                    base.boxRepository.deleteBoxContentsPhoto(moveId, boxId, actorUid)
                }
            }

            override fun createBox(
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
                if (sandbox.isActive) {
                    sandbox.createBox(moveId, boxId, activityEntryId, shortCode, name, status, personId, destinationSpaceId, source, actorUid)
                } else {
                    base.boxRepository.createBox(moveId, boxId, activityEntryId, shortCode, name, status, personId, destinationSpaceId, source, actorUid)
                }
            }

            override fun createPreparedBoxesBatch(moveId: String, specs: List<NewPreparedBoxSpec>, actorUid: String) {
                if (sandbox.isActive) sandbox.createPreparedBoxesBatch(moveId, specs, actorUid) else base.boxRepository.createPreparedBoxesBatch(moveId, specs, actorUid)
            }

            override fun updateBox(moveId: String, boxId: String, updates: BoxFieldUpdates, actorUid: String) {
                if (sandbox.isActive) sandbox.updateBox(moveId, boxId, updates, actorUid) else base.boxRepository.updateBox(moveId, boxId, updates, actorUid)
            }

            override fun changeBoxStatus(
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
                if (sandbox.isActive) {
                    sandbox.changeBoxStatus(moveId, boxId, activityEntryId, boxLabel, fromStatus, toStatus, source, optionalNewName, actorUid)
                } else {
                    base.boxRepository.changeBoxStatus(moveId, boxId, activityEntryId, boxLabel, fromStatus, toStatus, source, optionalNewName, actorUid)
                }
            }

            override fun repairBoxStatus(moveId: String, boxId: String, repairedStatus: BoxStatus, actorUid: String) {
                if (sandbox.isActive) sandbox.repairBoxStatus(moveId, boxId, repairedStatus, actorUid) else base.boxRepository.repairBoxStatus(moveId, boxId, repairedStatus, actorUid)
            }

            override fun recordMoveDateChangedActivity(
                moveId: String,
                activityEntryId: String,
                previousMoveDate: String?,
                newMoveDate: String?,
                actorUid: String,
            ) {
                if (sandbox.isActive) {
                    sandbox.recordMoveDateChangedActivity(moveId, activityEntryId, previousMoveDate, newMoveDate, actorUid)
                } else {
                    base.boxRepository.recordMoveDateChangedActivity(moveId, activityEntryId, previousMoveDate, newMoveDate, actorUid)
                }
            }

            override fun markBoxesPrintedBatch(moveId: String, boxIds: List<String>, actorUid: String) {
                if (sandbox.isActive) sandbox.markBoxesPrintedBatch(moveId, boxIds, actorUid) else base.boxRepository.markBoxesPrintedBatch(moveId, boxIds, actorUid)
            }

            override fun deleteBox(moveId: String, boxId: String) {
                if (sandbox.isActive) sandbox.deleteBox(moveId, boxId) else base.boxRepository.deleteBox(moveId, boxId)
            }

            override fun recreateBox(moveId: String, box: Box, actorUid: String) {
                if (sandbox.isActive) sandbox.recreateBox(moveId, box, actorUid) else base.boxRepository.recreateBox(moveId, box, actorUid)
            }

            override fun deleteBoxesBatch(moveId: String, boxIds: List<String>) {
                if (sandbox.isActive) sandbox.deleteBoxesBatch(moveId, boxIds) else base.boxRepository.deleteBoxesBatch(moveId, boxIds)
            }

            override fun recreateBoxesBatch(moveId: String, boxes: List<Box>, actorUid: String) {
                if (sandbox.isActive) sandbox.recreateBoxesBatch(moveId, boxes, actorUid) else base.boxRepository.recreateBoxesBatch(moveId, boxes, actorUid)
            }
        }

        val taskRepository = object : TaskRepository {
            override fun observeTasks(moveId: String): Flow<List<Task>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeTasks(moveId) else base.taskRepository.observeTasks(moveId)
                }

            override fun createTask(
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
                if (sandbox.isActive) {
                    sandbox.createTask(moveId, taskId, phaseId, title, description, status, priority, dueOffsetDays, dueDate, dueSource, assignedPersonId, subtasks, actorUid)
                } else {
                    base.taskRepository.createTask(moveId, taskId, phaseId, title, description, status, priority, dueOffsetDays, dueDate, dueSource, assignedPersonId, subtasks, actorUid)
                }
            }

            override fun updateTask(moveId: String, taskId: String, updates: TaskFieldUpdates, actorUid: String) {
                if (sandbox.isActive) sandbox.updateTask(moveId, taskId, updates, actorUid) else base.taskRepository.updateTask(moveId, taskId, updates, actorUid)
            }

            override fun applyDateUpdatesBatch(moveId: String, updates: List<TaskDueUpdate>, dueSourceOverride: DueSource?, actorUid: String) {
                if (sandbox.isActive) sandbox.applyDateUpdatesBatch(moveId, updates, dueSourceOverride, actorUid) else base.taskRepository.applyDateUpdatesBatch(moveId, updates, dueSourceOverride, actorUid)
            }

            override fun deleteTask(moveId: String, taskId: String) {
                if (sandbox.isActive) sandbox.deleteTask(moveId, taskId) else base.taskRepository.deleteTask(moveId, taskId)
            }

            override fun recreateTask(moveId: String, task: Task, actorUid: String) {
                if (sandbox.isActive) sandbox.recreateTask(moveId, task, actorUid) else base.taskRepository.recreateTask(moveId, task, actorUid)
            }
        }

        val budgetRepository = object : BudgetRepository {
            override fun observeCategories(moveId: String): Flow<List<Category>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeCategories(moveId) else base.budgetRepository.observeCategories(moveId)
                }

            override fun observeExpenses(moveId: String): Flow<List<Expense>> =
                sandbox.isActiveFlow.flatMapLatest { active ->
                    if (active) sandbox.observeExpenses(moveId) else base.budgetRepository.observeExpenses(moveId)
                }

            override fun createCategory(moveId: String, categoryId: String, name: String, plannedMinor: Long, color: ColorKey, icon: String, actorUid: String) {
                if (sandbox.isActive) sandbox.createCategory(moveId, categoryId, name, plannedMinor, color, icon, actorUid) else base.budgetRepository.createCategory(moveId, categoryId, name, plannedMinor, color, icon, actorUid)
            }

            override fun updateCategory(moveId: String, categoryId: String, updates: CategoryUpdates, actorUid: String) {
                if (sandbox.isActive) sandbox.updateCategory(moveId, categoryId, updates, actorUid) else base.budgetRepository.updateCategory(moveId, categoryId, updates, actorUid)
            }

            override fun deleteCategory(moveId: String, categoryId: String) {
                if (sandbox.isActive) sandbox.deleteCategory(moveId, categoryId) else base.budgetRepository.deleteCategory(moveId, categoryId)
            }

            override fun deleteCategoryMovingExpensesToMiscBatch(moveId: String, categoryId: String, expenseIds: List<String>, actorUid: String) {
                if (sandbox.isActive) sandbox.deleteCategoryMovingExpensesToMiscBatch(moveId, categoryId, expenseIds, actorUid) else base.budgetRepository.deleteCategoryMovingExpensesToMiscBatch(moveId, categoryId, expenseIds, actorUid)
            }

            override fun recreateCategoryAndRestoreExpensesBatch(moveId: String, category: Category, expenseIdsToReassign: List<String>, actorUid: String) {
                if (sandbox.isActive) sandbox.recreateCategoryAndRestoreExpensesBatch(moveId, category, expenseIdsToReassign, actorUid) else base.budgetRepository.recreateCategoryAndRestoreExpensesBatch(moveId, category, expenseIdsToReassign, actorUid)
            }

            override fun createExpense(moveId: String, expenseId: String, categoryId: String, amountMinor: Long, date: String, merchant: String, note: String, actorUid: String) {
                if (sandbox.isActive) sandbox.createExpense(moveId, expenseId, categoryId, amountMinor, date, merchant, note, actorUid) else base.budgetRepository.createExpense(moveId, expenseId, categoryId, amountMinor, date, merchant, note, actorUid)
            }

            override fun updateExpense(moveId: String, expenseId: String, updates: ExpenseUpdates, actorUid: String) {
                if (sandbox.isActive) sandbox.updateExpense(moveId, expenseId, updates, actorUid) else base.budgetRepository.updateExpense(moveId, expenseId, updates, actorUid)
            }

            override fun deleteExpense(moveId: String, expenseId: String) {
                if (sandbox.isActive) sandbox.deleteExpense(moveId, expenseId) else base.budgetRepository.deleteExpense(moveId, expenseId)
            }

            override fun recreateExpense(moveId: String, expense: Expense, actorUid: String) {
                if (sandbox.isActive) sandbox.recreateExpense(moveId, expense, actorUid) else base.budgetRepository.recreateExpense(moveId, expense, actorUid)
            }

            override fun applyBudgetPresetBatch(
                moveId: String,
                budgetTotalMinor: Long,
                allocations: List<CalculatedCategoryAllocation>,
                existingCategoryIds: Set<String>,
                actorUid: String,
            ) {
                if (sandbox.isActive) {
                    sandbox.applyBudgetPresetBatch(moveId, budgetTotalMinor, allocations, existingCategoryIds, actorUid)
                } else {
                    base.budgetRepository.applyBudgetPresetBatch(moveId, budgetTotalMinor, allocations, existingCategoryIds, actorUid)
                }
            }
        }

        val cacheCleaner = object : CacheCleaner {
            override fun stopAllListeners() {
                base.cacheCleaner.stopAllListeners()
            }

            override suspend fun terminateAndClearCache() {
                base.cacheCleaner.stopAllListeners()
                val skip = skipNextFirestoreClear || sandbox.isActive
                skipNextFirestoreClear = false
                if (!skip) {
                    base.cacheCleaner.terminateAndClearCache()
                }
            }
        }

        val devPassGateway = object : DevPassGateway {
            override val isAvailable: Boolean = true

            override suspend fun activateDevPass() {
                base.cacheCleaner.stopAllListeners()
                sandbox.activate()
            }
        }

        return VariantEnvironment(
            networkMonitor = networkMonitor,
            authRepository = authRepository,
            functionsClient = functionsClient,
            moveRepository = moveRepository,
            memberRepository = memberRepository,
            personRepository = personRepository,
            spaceRepository = spaceRepository,
            boxRepository = boxRepository,
            taskRepository = taskRepository,
            budgetRepository = budgetRepository,
            cacheCleaner = cacheCleaner,
            devPassGateway = devPassGateway,
        )
    }
}
