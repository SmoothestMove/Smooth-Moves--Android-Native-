package com.smoothmoves.app.testutil

import com.smoothmoves.app.data.repo.BoxFieldUpdates
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.NewPreparedBoxSpec
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.PersonUpdates
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.data.repo.SpaceUpdates
import com.smoothmoves.app.data.repo.TaskFieldUpdates
import com.smoothmoves.app.data.repo.TaskRepository
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PhaseId
import com.smoothmoves.app.domain.model.Provenance
import com.smoothmoves.app.domain.model.Space
import com.smoothmoves.app.domain.model.SpaceKind
import com.smoothmoves.app.domain.model.Subtask
import com.smoothmoves.app.domain.model.Task
import com.smoothmoves.app.domain.model.TaskPriority
import com.smoothmoves.app.domain.model.TaskStatus
import com.smoothmoves.app.domain.rules.BoxStatus
import com.smoothmoves.app.domain.rules.TaskDueUpdate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

private val fakeProvenance = Provenance(
    createdAt = Instant.parse("2027-01-01T00:00:00Z"),
    createdBy = "uid-test",
    updatedAt = Instant.parse("2027-01-01T00:00:00Z"),
    updatedBy = "uid-test",
)

class FakePersonRepository(
    initialPeople: List<Person> = emptyList(),
) : PersonRepository {
    val peopleFlow = MutableStateFlow(initialPeople)

    override fun observePeople(moveId: String): Flow<List<Person>> = peopleFlow

    override fun createPerson(
        moveId: String,
        personId: String,
        name: String,
        initials: String,
        color: ColorKey,
        linkedUid: String?,
        actorUid: String,
    ) {
        val created = Person(
            id = personId,
            name = name,
            initials = initials,
            color = color,
            linkedUid = linkedUid,
            archivedAt = null,
            provenance = fakeProvenance.copy(createdBy = actorUid, updatedBy = actorUid),
        )
        peopleFlow.update { list -> list.filterNot { it.id == personId } + created }
    }

    override fun updatePerson(
        moveId: String,
        personId: String,
        updates: PersonUpdates,
        actorUid: String,
    ) {
        peopleFlow.update { list ->
            list.map { p ->
                if (p.id != personId) {
                    p
                } else {
                    p.copy(
                        name = updates.name ?: p.name,
                        initials = updates.initials ?: p.initials,
                        color = updates.color ?: p.color,
                        linkedUid = if (updates.updateLinkedUid) updates.linkedUid else p.linkedUid,
                    )
                }
            }
        }
    }

    override fun archivePerson(moveId: String, personId: String, actorUid: String) {
        peopleFlow.update { list ->
            list.map { p ->
                if (p.id == personId) p.copy(archivedAt = Instant.parse("2027-02-01T00:00:00Z")) else p
            }
        }
    }

    override fun restorePerson(moveId: String, personId: String, actorUid: String) {
        peopleFlow.update { list ->
            list.map { p ->
                if (p.id == personId) p.copy(archivedAt = null) else p
            }
        }
    }
}

class FakeSpaceRepository(
    initialSpaces: List<Space> = emptyList(),
) : SpaceRepository {
    val spacesFlow = MutableStateFlow(initialSpaces)

    override fun observeSpaces(moveId: String): Flow<List<Space>> = spacesFlow

    override fun createSpace(
        moveId: String,
        spaceId: String,
        name: String,
        kind: SpaceKind,
        color: ColorKey,
        actorUid: String,
    ) {
        val created = Space(
            id = spaceId,
            name = name,
            kind = kind,
            color = color,
            archivedAt = null,
            provenance = fakeProvenance.copy(createdBy = actorUid, updatedBy = actorUid),
        )
        spacesFlow.update { list -> list.filterNot { it.id == spaceId } + created }
    }

    override fun updateSpace(
        moveId: String,
        spaceId: String,
        updates: SpaceUpdates,
        actorUid: String,
    ) {
        spacesFlow.update { list ->
            list.map { s ->
                if (s.id != spaceId) {
                    s
                } else {
                    s.copy(
                        name = updates.name ?: s.name,
                        kind = updates.kind ?: s.kind,
                        color = updates.color ?: s.color,
                    )
                }
            }
        }
    }

    override fun archiveSpace(moveId: String, spaceId: String, actorUid: String) {
        spacesFlow.update { list ->
            list.map { s ->
                if (s.id == spaceId) s.copy(archivedAt = Instant.parse("2027-02-01T00:00:00Z")) else s
            }
        }
    }

    override fun restoreSpace(moveId: String, spaceId: String, actorUid: String) {
        spacesFlow.update { list ->
            list.map { s ->
                if (s.id == spaceId) s.copy(archivedAt = null) else s
            }
        }
    }
}

class FakeBoxRepository(
    initialBoxes: List<Box> = emptyList(),
    initialActivity: List<ActivityEntry> = emptyList(),
) : BoxRepository {
    val boxesFlow = MutableStateFlow(initialBoxes)
    val activityFlow = MutableStateFlow(initialActivity)

    override fun observeBoxes(moveId: String): Flow<List<Box>> = boxesFlow

    override fun observeRecentActivity(moveId: String, limit: Int): Flow<List<ActivityEntry>> =
        activityFlow.map { it.take(limit) }

    override fun observeBoxActivity(moveId: String, boxId: String): Flow<List<ActivityEntry>> =
        activityFlow.map { list -> list.filter { it.boxId == boxId } }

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
            provenance = fakeProvenance.copy(createdBy = actorUid, updatedBy = actorUid),
        )
        val entry = ActivityEntry(
            id = activityEntryId,
            boxId = boxId,
            boxLabel = box.activityLabel,
            fromStatus = null,
            toStatus = status,
            source = source,
            at = Instant.now(),
            by = actorUid,
            provenance = fakeProvenance.copy(createdBy = actorUid, updatedBy = actorUid),
        )
        boxesFlow.update { it + box }
        activityFlow.update { listOf(entry) + it }
    }

    override fun createPreparedBoxesBatch(moveId: String, specs: List<NewPreparedBoxSpec>, actorUid: String) {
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

    override fun updateBox(moveId: String, boxId: String, updates: BoxFieldUpdates, actorUid: String) {
        boxesFlow.update { list ->
            list.map { b ->
                if (b.id != boxId) {
                    b
                } else {
                    b.copy(
                        name = updates.name ?: b.name,
                        items = updates.items ?: b.items,
                        notes = updates.notes ?: b.notes,
                        personId = if (updates.updatePersonId) updates.personId else b.personId,
                        destinationSpaceId = if (updates.updateDestinationSpaceId) updates.destinationSpaceId else b.destinationSpaceId,
                        shortCode = updates.shortCodeReplacement ?: b.shortCode,
                    )
                }
            }
        }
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
        boxesFlow.update { list ->
            list.map { b ->
                if (b.id != boxId) {
                    b
                } else {
                    b.copy(
                        status = toStatus,
                        name = optionalNewName?.takeIf { it.isNotBlank() } ?: b.name,
                    )
                }
            }
        }
        val entry = ActivityEntry(
            id = activityEntryId,
            boxId = boxId,
            boxLabel = boxLabel,
            fromStatus = fromStatus,
            toStatus = toStatus,
            source = source,
            at = Instant.now(),
            by = actorUid,
            provenance = fakeProvenance.copy(createdBy = actorUid, updatedBy = actorUid),
        )
        activityFlow.update { listOf(entry) + it }
    }

    override fun repairBoxStatus(moveId: String, boxId: String, repairedStatus: BoxStatus, actorUid: String) {
        boxesFlow.update { list ->
            list.map { if (it.id == boxId) it.copy(status = repairedStatus) else it }
        }
    }

    override fun markBoxesPrintedBatch(moveId: String, boxIds: List<String>, actorUid: String) {
        val idSet = boxIds.toSet()
        boxesFlow.update { list ->
            list.map { if (it.id in idSet) it.copy(printedAt = Instant.now()) else it }
        }
    }

    override fun deleteBox(moveId: String, boxId: String) {
        boxesFlow.update { list -> list.filterNot { it.id == boxId } }
    }

    override fun recreateBox(moveId: String, box: Box, actorUid: String) {
        boxesFlow.update { list -> list.filterNot { it.id == box.id } + box }
    }

    override fun deleteBoxesBatch(moveId: String, boxIds: List<String>) {
        val idSet = boxIds.toSet()
        boxesFlow.update { list -> list.filterNot { it.id in idSet } }
    }

    override fun recreateBoxesBatch(moveId: String, boxes: List<Box>, actorUid: String) {
        val ids = boxes.map { it.id }.toSet()
        boxesFlow.update { list -> list.filterNot { it.id in ids } + boxes }
    }
}

class FakeTaskRepository(
    initialTasks: List<Task> = emptyList(),
) : TaskRepository {
    val tasksFlow = MutableStateFlow(initialTasks)

    override fun observeTasks(moveId: String): Flow<List<Task>> = tasksFlow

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
            doneAt = if (status == TaskStatus.DONE) Instant.now() else null,
            provenance = fakeProvenance.copy(createdBy = actorUid, updatedBy = actorUid),
        )
        tasksFlow.update { it + task }
    }

    override fun updateTask(moveId: String, taskId: String, updates: TaskFieldUpdates, actorUid: String) {
        tasksFlow.update { list ->
            list.map { t ->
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
                        doneAt = if (newStatus == TaskStatus.DONE) (t.doneAt ?: Instant.now()) else null,
                    )
                }
            }
        }
    }

    override fun applyDateUpdatesBatch(
        moveId: String,
        updates: List<TaskDueUpdate>,
        dueSourceOverride: DueSource?,
        actorUid: String,
    ) {
        val byId = updates.associateBy { it.taskId }
        tasksFlow.update { list ->
            list.map { t ->
                val u = byId[t.id] ?: return@map t
                t.copy(
                    dueDate = u.newDueDate,
                    dueSource = dueSourceOverride ?: t.dueSource,
                )
            }
        }
    }

    override fun deleteTask(moveId: String, taskId: String) {
        tasksFlow.update { list -> list.filterNot { it.id == taskId } }
    }

    override fun recreateTask(moveId: String, task: Task, actorUid: String) {
        tasksFlow.update { list -> list.filterNot { it.id == task.id } + task }
    }
}
