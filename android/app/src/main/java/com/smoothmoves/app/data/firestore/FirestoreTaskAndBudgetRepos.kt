package com.smoothmoves.app.data.firestore

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.smoothmoves.app.core.Ids
import com.smoothmoves.app.data.firestore.FirestoreMappers.provenanceOnCreate
import com.smoothmoves.app.data.firestore.FirestoreMappers.provenanceOnUpdate
import com.smoothmoves.app.data.firestore.FirestoreMappers.subtaskToMap
import com.smoothmoves.app.data.repo.BudgetRepository
import com.smoothmoves.app.data.repo.CategoryUpdates
import com.smoothmoves.app.data.repo.ExpenseUpdates
import com.smoothmoves.app.data.repo.SnapshotMetadataSink
import com.smoothmoves.app.data.repo.TaskFieldUpdates
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Subtask
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.CalculatedCategoryAllocation
import com.smoothmoves.app.domain.rules.TaskDueUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

class FirestoreTaskRepository(
    private val provider: FirestoreProvider,
    private val metadataSink: SnapshotMetadataSink,
    private val appScope: CoroutineScope,
) : TaskRepository {

    override fun observeTasks(moveId: String): Flow<List<Task>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "tasks",
            queryBuilder = { db ->
                db.collection("moves").document(moveId).collection("tasks")
            },
            mapper = FirestoreMappers::toTask,
        )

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
        val db = provider.dbOrNull() ?: return
        val doc = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("phaseId", phaseId.toStorage())
            put("title", title.trim())
            put("description", description)
            put("status", status.toStorage())
            put("priority", priority.toStorage())
            put("dueOffsetDays", dueOffsetDays)
            put("dueDate", dueDate)
            put("dueSource", dueSource.toStorage())
            put("assignedPersonId", assignedPersonId)
            put("subtasks", subtasks.map(::subtaskToMap))
            put("templateKey", null)
            put("doneAt", if (status == TaskStatus.DONE) FieldValue.serverTimestamp() else null)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("tasks").document(taskId)
                .set(doc)
                .reportWriteFailure("createTask")
        }
    }

    override fun updateTask(
        moveId: String,
        taskId: String,
        updates: TaskFieldUpdates,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            updates.phaseId?.let { put("phaseId", it.toStorage()) }
            updates.title?.let { put("title", it.trim()) }
            updates.description?.let { put("description", it) }
            updates.status?.let { newStatus ->
                put("status", newStatus.toStorage())
                put("doneAt", if (newStatus == TaskStatus.DONE) FieldValue.serverTimestamp() else null)
            }
            updates.priority?.let { put("priority", it.toStorage()) }
            if (updates.updateDueDate) put("dueDate", updates.dueDate)
            updates.dueSource?.let { put("dueSource", it.toStorage()) }
            if (updates.updateAssignedPersonId) put("assignedPersonId", updates.assignedPersonId)
            updates.subtasks?.let { list -> put("subtasks", list.map(::subtaskToMap)) }
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("tasks").document(taskId)
                .update(fields)
                .reportWriteFailure("updateTask")
        }
    }

    override fun applyDateUpdatesBatch(
        moveId: String,
        updates: List<TaskDueUpdate>,
        dueSourceOverride: DueSource?,
        actorUid: String,
    ) {
        if (updates.isEmpty()) return
        val db = provider.dbOrNull() ?: return
        val tasksCol = db.collection("moves").document(moveId).collection("tasks")
        updates.chunked(FIRESTORE_BATCH_LIMIT).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { change ->
                val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
                    put("dueDate", change.newDueDate)
                    dueSourceOverride?.let { put("dueSource", it.toStorage()) }
                }
                batch.update(tasksCol.document(change.taskId), fields)
            }
            with(provider) {
                batch.commit().reportWriteFailure("applyDateUpdatesBatch")
            }
        }
    }

    override fun deleteTask(moveId: String, taskId: String) {
        val db = provider.dbOrNull() ?: return
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("tasks").document(taskId)
                .delete()
                .reportWriteFailure("deleteTask")
        }
    }

    override fun recreateTask(moveId: String, task: Task, actorUid: String) {
        val db = provider.dbOrNull() ?: return
        val doc = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("phaseId", if (task.phaseId.isStorable) task.phaseId.toStorage() else PhaseId.GET_SET_UP.toStorage())
            put("title", task.title)
            put("description", task.description)
            put("status", if (task.status.isStorable) task.status.toStorage() else TaskStatus.TODO.toStorage())
            put("priority", if (task.priority.isStorable) task.priority.toStorage() else TaskPriority.MEDIUM.toStorage())
            put("dueOffsetDays", task.dueOffsetDays)
            put("dueDate", task.dueDate)
            put("dueSource", if (task.dueSource.isStorable) task.dueSource.toStorage() else DueSource.NONE.toStorage())
            put("assignedPersonId", task.assignedPersonId)
            put("subtasks", task.subtasks.map(::subtaskToMap))
            put("templateKey", task.templateKey)
            put("doneAt", task.doneAt?.let { Timestamp(it.epochSecond, it.nano) })
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("tasks").document(task.id)
                .set(doc)
                .reportWriteFailure("recreateTask")
        }
    }

    companion object {
        private const val FIRESTORE_BATCH_LIMIT = 500
    }
}

class FirestoreBudgetRepository(
    private val provider: FirestoreProvider,
    private val metadataSink: SnapshotMetadataSink,
    private val appScope: CoroutineScope,
) : BudgetRepository {

    override fun observeCategories(moveId: String): Flow<List<Category>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "categories",
            queryBuilder = { db ->
                db.collection("moves").document(moveId).collection("categories")
            },
            mapper = FirestoreMappers::toCategory,
        )

    override fun observeExpenses(moveId: String): Flow<List<Expense>> =
        FirestoreListenerHelpers.observeMoveCollection(
            provider = provider,
            metadataSink = metadataSink,
            appScope = appScope,
            moveId = moveId,
            sourceKey = "expenses",
            queryBuilder = { db ->
                db.collection("moves").document(moveId).collection("expenses")
            },
            mapper = FirestoreMappers::toExpense,
        )

    override fun createCategory(
        moveId: String,
        categoryId: String,
        name: String,
        plannedMinor: Long,
        color: ColorKey,
        icon: String,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val doc = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("name", name.trim())
            put("plannedMinor", plannedMinor)
            put("color", color.toStorage())
            put("icon", icon)
            put("systemKey", null)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("categories").document(categoryId)
                .set(doc)
                .reportWriteFailure("createCategory")
        }
    }

    override fun updateCategory(
        moveId: String,
        categoryId: String,
        updates: CategoryUpdates,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            updates.name?.let { put("name", it.trim()) }
            updates.plannedMinor?.let { put("plannedMinor", it) }
            updates.color?.let { put("color", it.toStorage()) }
            updates.icon?.let { put("icon", it) }
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("categories").document(categoryId)
                .update(fields)
                .reportWriteFailure("updateCategory")
        }
    }

    override fun deleteCategory(moveId: String, categoryId: String) {
        val db = provider.dbOrNull() ?: return
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("categories").document(categoryId)
                .delete()
                .reportWriteFailure("deleteCategory")
        }
    }

    override fun deleteCategoryMovingExpensesToMiscBatch(
        moveId: String,
        categoryId: String,
        expenseIds: List<String>,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val moveRef = db.collection("moves").document(moveId)
        val expensesCol = moveRef.collection("expenses")
        val chunks = expenseIds.chunked(FIRESTORE_BATCH_LIMIT - 1).ifEmpty { listOf(emptyList()) }

        chunks.forEachIndexed { index, chunk ->
            val batch = db.batch()
            chunk.forEach { expenseId ->
                val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
                    put("categoryId", Ids.CATEGORY_MISCELLANEOUS_ID)
                }
                batch.update(expensesCol.document(expenseId), fields)
            }
            if (index == chunks.lastIndex) {
                batch.delete(moveRef.collection("categories").document(categoryId))
            }
            with(provider) {
                batch.commit().reportWriteFailure("deleteCategoryMovingExpensesToMisc")
            }
        }
    }

    override fun recreateCategoryAndRestoreExpensesBatch(
        moveId: String,
        category: Category,
        expenseIdsToReassign: List<String>,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val moveRef = db.collection("moves").document(moveId)
        val catDoc = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("name", category.name)
            put("plannedMinor", category.plannedMinor)
            put("color", if (category.color.isStorable) category.color.toStorage() else ColorKey.SLATE.toStorage())
            put("icon", category.icon)
            put("systemKey", category.systemKey)
        }
        val chunks = expenseIdsToReassign.chunked(FIRESTORE_BATCH_LIMIT - 1).ifEmpty { listOf(emptyList()) }
        chunks.forEachIndexed { index, chunk ->
            val batch = db.batch()
            if (index == 0) {
                batch.set(moveRef.collection("categories").document(category.id), catDoc)
            }
            chunk.forEach { expenseId ->
                val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
                    put("categoryId", category.id)
                }
                batch.update(moveRef.collection("expenses").document(expenseId), fields)
            }
            with(provider) {
                batch.commit().reportWriteFailure("recreateCategoryAndRestoreExpenses")
            }
        }
    }

    override fun createExpense(
        moveId: String,
        expenseId: String,
        categoryId: String,
        amountMinor: Long,
        date: String,
        merchant: String,
        note: String,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val doc = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
            put("categoryId", categoryId)
            put("amountMinor", amountMinor)
            put("date", date)
            put("merchant", merchant.trim())
            put("note", note)
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("expenses").document(expenseId)
                .set(doc)
                .reportWriteFailure("createExpense")
        }
    }

    override fun updateExpense(
        moveId: String,
        expenseId: String,
        updates: ExpenseUpdates,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val fields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            updates.categoryId?.let { put("categoryId", it) }
            updates.amountMinor?.let { put("amountMinor", it) }
            updates.date?.let { put("date", it) }
            updates.merchant?.let { put("merchant", it.trim()) }
            updates.note?.let { put("note", it) }
        }
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("expenses").document(expenseId)
                .update(fields)
                .reportWriteFailure("updateExpense")
        }
    }

    override fun deleteExpense(moveId: String, expenseId: String) {
        val db = provider.dbOrNull() ?: return
        with(provider) {
            db.collection("moves").document(moveId)
                .collection("expenses").document(expenseId)
                .delete()
                .reportWriteFailure("deleteExpense")
        }
    }

    override fun recreateExpense(moveId: String, expense: Expense, actorUid: String) {
        createExpense(
            moveId = moveId,
            expenseId = expense.id,
            categoryId = expense.categoryId,
            amountMinor = expense.amountMinor,
            date = expense.date,
            merchant = expense.merchant,
            note = expense.note,
            actorUid = actorUid,
        )
    }

    override fun applyBudgetPresetBatch(
        moveId: String,
        budgetTotalMinor: Long,
        allocations: List<CalculatedCategoryAllocation>,
        existingCategoryIds: Set<String>,
        actorUid: String,
    ) {
        val db = provider.dbOrNull() ?: return
        val moveRef = db.collection("moves").document(moveId)
        val categoriesCol = moveRef.collection("categories")
        val batch = db.batch()

        val moveFields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
            put("budgetTotalMinor", budgetTotalMinor)
        }
        batch.update(moveRef, moveFields)

        allocations.forEach { alloc ->
            val catId = alloc.spec.categoryId
            if (catId in existingCategoryIds) {
                val updateFields = HashMap<String, Any?>(provenanceOnUpdate(actorUid)).apply {
                    put("plannedMinor", alloc.plannedMinor)
                }
                batch.update(categoriesCol.document(catId), updateFields)
            } else {
                val createFields = HashMap<String, Any?>(provenanceOnCreate(actorUid)).apply {
                    put("name", alloc.spec.defaultName)
                    put("plannedMinor", alloc.plannedMinor)
                    put("color", alloc.spec.color.toStorage())
                    put("icon", alloc.spec.iconKey)
                    put("systemKey", alloc.spec.systemKey)
                }
                batch.set(categoriesCol.document(catId), createFields)
            }
        }

        with(provider) {
            batch.commit().reportWriteFailure("applyBudgetPresetBatch")
        }
    }

    companion object {
        private const val FIRESTORE_BATCH_LIMIT = 500
    }
}
