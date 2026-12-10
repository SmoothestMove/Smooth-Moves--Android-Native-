package com.smoothmoves.app.data.firestore

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.smoothmoves.app.domain.model.ActivityEntry
import com.smoothmoves.app.domain.model.ActivityKind
import com.smoothmoves.app.domain.model.ActivitySource
import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.Category
import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.DueSource
import com.smoothmoves.app.domain.model.Expense
import com.smoothmoves.app.domain.model.JoinCodeInfo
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
import java.time.Instant

internal object FirestoreMappers {

    fun DocumentSnapshot.estimatedInstant(field: String): Instant? {
        val ts = getTimestamp(field, ServerTimestampBehavior.ESTIMATE) ?: return null
        return Instant.ofEpochSecond(ts.seconds, ts.nanoseconds.toLong())
    }

    fun DocumentSnapshot.readProvenance(): Provenance? {
        val createdBy = getString("createdBy") ?: return null
        val updatedBy = getString("updatedBy") ?: createdBy
        return Provenance(
            createdAt = estimatedInstant("createdAt"),
            createdBy = createdBy,
            updatedAt = estimatedInstant("updatedAt"),
            updatedBy = updatedBy,
        )
    }

    fun provenanceOnCreate(actorUid: String): Map<String, Any?> = mapOf(
        "createdAt" to FieldValue.serverTimestamp(),
        "createdBy" to actorUid,
        "updatedAt" to FieldValue.serverTimestamp(),
        "updatedBy" to actorUid,
    )

    fun provenanceOnUpdate(actorUid: String): Map<String, Any?> = mapOf(
        "updatedAt" to FieldValue.serverTimestamp(),
        "updatedBy" to actorUid,
    )

    fun toMoveRef(doc: DocumentSnapshot): MoveRef? {
        val role = MoveRole.fromStorage(doc.getString("role"))
        return MoveRef(
            moveId = doc.id,
            role = role,
            joinedAt = doc.estimatedInstant("joinedAt"),
        )
    }

    fun toMove(doc: DocumentSnapshot): Move? {
        val name = doc.getString("name") ?: return null
        val ownerUid = doc.getString("ownerUid") ?: return null
        val provenance = doc.readProvenance() ?: return null
        return Move(
            id = doc.id,
            name = name,
            ownerUid = ownerUid,
            moveDate = doc.getString("moveDate"),
            currency = doc.getString("currency") ?: "USD",
            budgetTotalMinor = doc.getLong("budgetTotalMinor"),
            memberCount = (doc.getLong("memberCount") ?: 1L).toInt(),
            templateVersion = (doc.getLong("templateVersion") ?: 1L).toInt(),
            schemaVersion = (doc.getLong("schemaVersion") ?: 3L).toInt(),
            provenance = provenance,
        )
    }

    fun toJoinCodeInfo(doc: DocumentSnapshot): JoinCodeInfo? {
        val helperCode = doc.getString("helperCode") ?: doc.getString("code") ?: return null
        val helperExp = doc.estimatedInstant("helperCodeExpiresAt") ?: doc.estimatedInstant("expiresAt")
        val memberCode = doc.getString("memberCode")
        val memberExp = doc.estimatedInstant("memberCodeExpiresAt")
        return JoinCodeInfo(
            code = helperCode,
            expiresAt = helperExp,
            createdAt = doc.estimatedInstant("createdAt"),
            memberCode = memberCode,
            memberCodeExpiresAt = memberExp,
            helperCode = helperCode,
            helperCodeExpiresAt = helperExp,
        )
    }

    fun toMember(doc: DocumentSnapshot): Member? {
        val displayName = doc.getString("displayName") ?: return null
        return Member(
            uid = doc.id,
            role = MoveRole.fromStorage(doc.getString("role")),
            displayName = displayName,
            joinedAt = doc.estimatedInstant("joinedAt"),
            linkedPersonId = doc.getString("linkedPersonId"),
            initials = doc.getString("initials") ?: Person.deriveInitials(displayName),
        )
    }

    fun toRosterMember(doc: DocumentSnapshot): RosterMember? {
        val name = doc.getString("name") ?: return null
        val personId = doc.getString("personId") ?: return null
        val provenance = doc.readProvenance() ?: return null
        return RosterMember(
            id = doc.id,
            name = name,
            initials = doc.getString("initials") ?: Person.deriveInitials(name),
            color = ColorKey.fromStorage(doc.getString("color")),
            personId = personId,
            claimedByUid = doc.getString("claimedByUid"),
            claimedAt = doc.estimatedInstant("claimedAt"),
            provenance = provenance,
        )
    }

    fun toPerson(doc: DocumentSnapshot): Person? {
        val name = doc.getString("name") ?: return null
        val initials = doc.getString("initials") ?: Person.deriveInitials(name)
        val provenance = doc.readProvenance() ?: return null
        return Person(
            id = doc.id,
            name = name,
            initials = initials,
            color = ColorKey.fromStorage(doc.getString("color")),
            linkedUid = doc.getString("linkedUid"),
            archivedAt = doc.estimatedInstant("archivedAt"),
            provenance = provenance,
            roleKind = PersonRoleKind.fromStorage(doc.getString("roleKind")),
        )
    }

    fun toSpace(doc: DocumentSnapshot): Space? {
        val name = doc.getString("name") ?: return null
        val provenance = doc.readProvenance() ?: return null
        return Space(
            id = doc.id,
            name = name,
            kind = SpaceKind.fromStorage(doc.getString("kind")),
            color = ColorKey.fromStorage(doc.getString("color")),
            archivedAt = doc.estimatedInstant("archivedAt"),
            provenance = provenance,
            icon = SpaceIcon.fromStorage(doc.getString("icon")).storageKey,
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun toBox(doc: DocumentSnapshot): Box? {
        val shortCode = doc.getString("shortCode") ?: return null
        val name = doc.getString("name") ?: ""
        val rawItems = doc.get("items") as? List<*> ?: emptyList<Any?>()
        val items = rawItems.mapNotNull { it as? String }
        val notes = doc.getString("notes") ?: ""
        val provenance = doc.readProvenance() ?: return null
        return Box(
            id = doc.id,
            shortCode = shortCode,
            name = name,
            items = items,
            notes = notes,
            status = BoxStatus.fromStorage(doc.getString("status")),
            personId = doc.getString("personId"),
            destinationSpaceId = doc.getString("destinationSpaceId"),
            printedAt = doc.estimatedInstant("printedAt"),
            provenance = provenance,
            stagingLocation = doc.getString("stagingLocation").orEmpty(),
            destinationLocation = doc.getString("destinationLocation").orEmpty(),
            boxIconBase64 = doc.getString("boxIconBase64"),
            hasContentsPhoto = doc.getBoolean("hasContentsPhoto") == true,
        )
    }

    fun toActivityEntry(doc: DocumentSnapshot): ActivityEntry? {
        val by = doc.getString("by") ?: return null
        val provenance = doc.readProvenance() ?: return null
        val kind = ActivityKind.fromStorage(doc.getString("kind"))
        if (kind == ActivityKind.MOVE_DATE_CHANGED) {
            return ActivityEntry(
                id = doc.id,
                boxId = "",
                boxLabel = "",
                fromStatus = null,
                toStatus = BoxStatus.UNKNOWN,
                source = ActivitySource.TAP,
                at = doc.estimatedInstant("at"),
                by = by,
                provenance = provenance,
                kind = ActivityKind.MOVE_DATE_CHANGED,
                previousMoveDate = doc.getString("previousMoveDate"),
                newMoveDate = doc.getString("newMoveDate"),
            )
        }
        val boxId = doc.getString("boxId") ?: return null
        val boxLabel = doc.getString("boxLabel") ?: return null
        val toStatusRaw = doc.getString("toStatus") ?: return null
        val fromRaw = doc.getString("fromStatus")
        return ActivityEntry(
            id = doc.id,
            boxId = boxId,
            boxLabel = boxLabel,
            fromStatus = fromRaw?.let { BoxStatus.fromStorage(it) },
            toStatus = BoxStatus.fromStorage(toStatusRaw),
            source = ActivitySource.fromStorage(doc.getString("source")),
            at = doc.estimatedInstant("at"),
            by = by,
            provenance = provenance,
            kind = ActivityKind.BOX_STATUS,
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun toTask(doc: DocumentSnapshot): Task? {
        val title = doc.getString("title") ?: return null
        val provenance = doc.readProvenance() ?: return null
        val rawSubtasks = doc.get("subtasks") as? List<*> ?: emptyList<Any?>()
        val subtasks = rawSubtasks.mapNotNull { elem ->
            val map = elem as? Map<String, Any?> ?: return@mapNotNull null
            val subId = map["id"] as? String ?: return@mapNotNull null
            val subTitle = map["title"] as? String ?: return@mapNotNull null
            val done = map["done"] as? Boolean ?: false
            Subtask(id = subId, title = subTitle, done = done)
        }
        return Task(
            id = doc.id,
            phaseId = PhaseId.fromStorage(doc.getString("phaseId")),
            title = title,
            description = doc.getString("description") ?: "",
            status = TaskStatus.fromStorage(doc.getString("status")),
            priority = TaskPriority.fromStorage(doc.getString("priority")),
            dueOffsetDays = doc.getLong("dueOffsetDays")?.toInt(),
            dueDate = doc.getString("dueDate"),
            dueSource = DueSource.fromStorage(doc.getString("dueSource")),
            assignedPersonId = doc.getString("assignedPersonId"),
            subtasks = subtasks,
            templateKey = doc.getString("templateKey"),
            doneAt = doc.estimatedInstant("doneAt"),
            provenance = provenance,
        )
    }

    fun subtaskToMap(subtask: Subtask): Map<String, Any?> = mapOf(
        "id" to subtask.id,
        "title" to subtask.title,
        "done" to subtask.done,
    )

    fun toCategory(doc: DocumentSnapshot): Category? {
        val name = doc.getString("name") ?: return null
        val plannedMinor = doc.getLong("plannedMinor") ?: return null
        val provenance = doc.readProvenance() ?: return null
        return Category(
            id = doc.id,
            name = name,
            plannedMinor = plannedMinor,
            color = ColorKey.fromStorage(doc.getString("color")),
            icon = doc.getString("icon") ?: "wallet",
            systemKey = doc.getString("systemKey"),
            provenance = provenance,
        )
    }

    fun toExpense(doc: DocumentSnapshot): Expense? {
        val categoryId = doc.getString("categoryId") ?: return null
        val amountMinor = doc.getLong("amountMinor") ?: return null
        val date = doc.getString("date") ?: return null
        val provenance = doc.readProvenance() ?: return null
        return Expense(
            id = doc.id,
            categoryId = categoryId,
            amountMinor = amountMinor,
            date = date,
            merchant = doc.getString("merchant") ?: "",
            note = doc.getString("note") ?: "",
            provenance = provenance,
        )
    }
}
