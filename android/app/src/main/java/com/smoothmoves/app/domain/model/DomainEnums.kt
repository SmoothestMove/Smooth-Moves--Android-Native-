package com.smoothmoves.app.domain.model

import java.util.Locale

enum class MoveRole {
    OWNER,
    MEMBER,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN MoveRole to storage" }
        return name
    }

    companion object {
        fun fromStorage(raw: String?): MoveRole {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return UNKNOWN
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }
    }
}

enum class ColorKey {
    BLUE,
    RED,
    GREEN,
    PURPLE,
    ORANGE,
    TEAL,
    PINK,
    SLATE,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN ColorKey to storage" }
        return name
    }

    companion object {
        val DEFAULT_PERSON_ORDER: List<ColorKey> = listOf(
            ORANGE,
            BLUE,
            PURPLE,
            SLATE,
            GREEN,
            RED,
            TEAL,
            PINK,
        )

        fun fromStorage(raw: String?): ColorKey {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return UNKNOWN
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }

        fun nextPersonColor(alreadyUsed: Collection<ColorKey>): ColorKey {
            val usedSet = alreadyUsed.filter { it.isStorable }.toSet()
            return DEFAULT_PERSON_ORDER.firstOrNull { it !in usedSet }
                ?: DEFAULT_PERSON_ORDER[alreadyUsed.size % DEFAULT_PERSON_ORDER.size]
        }
    }
}

enum class SpaceKind {
    ROOM,
    STORAGE,
    UTILITY,
    OTHER,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN SpaceKind to storage" }
        return name
    }

    companion object {
        fun fromStorage(raw: String?): SpaceKind {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return UNKNOWN
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }
    }
}

enum class ActivitySource {
    SCAN,
    MANUAL_ENTRY,
    TAP,
    UNDO,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN ActivitySource to storage" }
        return name
    }

    companion object {
        fun fromStorage(raw: String?): ActivitySource {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return UNKNOWN
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }
    }
}

enum class PhaseId(
    val storageId: String,
    val order: Int,
    val windowStartDays: Int?,
    val windowEndDays: Int?,
) {
    GET_SET_UP("get_set_up", 0, null, null),
    PLAN_PURGE("plan_purge", 1, -56, -50),
    SUPPLIES("supplies", 2, -49, -43),
    LOGISTICS("logistics", 3, -42, -36),
    PACKING("packing", 4, -35, -29),
    ADMIN("admin", 5, -28, -22),
    CONFIRMATIONS("confirmations", 6, -21, -14),
    HOME_STRETCH("home_stretch", 7, -7, -3),
    DAY_BEFORE("day_before", 8, -1, -1),
    MOVE_DAY("move_day", 9, 0, 0),
    POST_MOVE("post_move", 10, 1, 30),
    UNKNOWN("", Int.MAX_VALUE, null, null),
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN PhaseId to storage" }
        return storageId
    }

    companion object {
        val ORDERED_PHASES: List<PhaseId> = entries
            .filter { it.isStorable }
            .sortedBy { it.order }

        fun fromStorage(raw: String?): PhaseId {
            val normalized = raw?.trim()?.lowercase(Locale.ROOT) ?: return UNKNOWN
            return ORDERED_PHASES.firstOrNull { it.storageId == normalized } ?: UNKNOWN
        }
    }
}

enum class TaskStatus {
    TODO,
    IN_PROGRESS,
    DONE,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN TaskStatus to storage" }
        return name
    }

    companion object {
        fun fromStorage(raw: String?): TaskStatus {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return UNKNOWN
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }
    }
}

enum class TaskPriority {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN TaskPriority to storage" }
        return name
    }

    companion object {
        fun fromStorage(raw: String?): TaskPriority {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return UNKNOWN
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }
    }
}

enum class DueSource {
    TEMPLATE,
    MANUAL,
    NONE,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN DueSource to storage" }
        return name
    }

    companion object {
        fun fromStorage(raw: String?): DueSource {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return UNKNOWN
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }
    }
}
