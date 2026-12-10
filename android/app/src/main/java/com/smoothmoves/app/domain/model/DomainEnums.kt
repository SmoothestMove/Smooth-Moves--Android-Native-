package com.smoothmoves.app.domain.model

import java.util.Locale

enum class MoveRole {
    OWNER,
    MEMBER,
    HELPER,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    val isFullMember: Boolean
        get() = this == OWNER || this == MEMBER

    val isHelper: Boolean
        get() = this == HELPER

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

enum class PersonRoleKind {
    MEMBER,
    HELPER,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN PersonRoleKind to storage" }
        return name
    }

    companion object {
        fun fromStorage(raw: String?): PersonRoleKind {
            if (raw.isNullOrBlank()) return HELPER
            val normalized = raw.trim().uppercase(Locale.ROOT)
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }
    }
}

enum class JoinCodeType {
    MEMBER_ROSTER,
    HELPER,
    ;

    fun toStorage(): String = name

    companion object {
        fun fromStorage(raw: String?): JoinCodeType =
            if (raw?.trim()?.uppercase(Locale.ROOT) == "MEMBER_ROSTER") MEMBER_ROSTER else HELPER
    }
}

enum class ActivityKind {
    BOX_STATUS,
    MOVE_DATE_CHANGED,
    UNKNOWN,
    ;

    val isStorable: Boolean
        get() = this != UNKNOWN

    fun toStorage(): String {
        require(isStorable) { "Cannot write UNKNOWN ActivityKind to storage" }
        return name
    }

    companion object {
        fun fromStorage(raw: String?): ActivityKind {
            if (raw.isNullOrBlank()) return BOX_STATUS
            val normalized = raw.trim().uppercase(Locale.ROOT)
            return entries.firstOrNull { it != UNKNOWN && it.name == normalized } ?: UNKNOWN
        }
    }
}

enum class SpaceIcon(val storageKey: String) {
    KITCHEN("kitchen"),
    LIVING_ROOM("living_room"),
    BEDROOM("bedroom"),
    BATHROOM("bathroom"),
    GARAGE("garage"),
    BASEMENT("basement"),
    DINING_ROOM("dining_room"),
    OFFICE("office"),
    LAUNDRY("laundry"),
    CLOSET("closet"),
    ATTIC("attic"),
    PATIO("patio"),
    NURSERY("nursery"),
    GYM("gym"),
    STORAGE("storage"),
    OTHER_ROOM("other_room"),
    ;

    companion object {
        val ALL_STORABLE_KEYS: List<String> = entries.map { it.storageKey }

        fun fromStorage(raw: String?): SpaceIcon {
            val normalized = raw?.trim()?.lowercase(Locale.ROOT) ?: return OTHER_ROOM
            return entries.firstOrNull { it.storageKey == normalized } ?: OTHER_ROOM
        }

        fun suggestForSpace(
            nameHint: String,
            alreadyUsedIcons: Collection<String>,
        ): SpaceIcon {
            val used = alreadyUsedIcons.map { it.trim().lowercase(Locale.ROOT) }.toSet()
            val lowerName = nameHint.trim().lowercase(Locale.ROOT)
            val matchedByName = when {
                "kitchen" in lowerName -> KITCHEN
                "living" in lowerName || "family" in lowerName || "den" in lowerName -> LIVING_ROOM
                "bed" in lowerName || "master" in lowerName || "guest" in lowerName -> BEDROOM
                "bath" in lowerName || "powder" in lowerName -> BATHROOM
                "garage" in lowerName -> GARAGE
                "basement" in lowerName || "cellar" in lowerName -> BASEMENT
                "dining" in lowerName -> DINING_ROOM
                "office" in lowerName || "study" in lowerName || "desk" in lowerName -> OFFICE
                "laundry" in lowerName || "utility" in lowerName -> LAUNDRY
                "closet" in lowerName || "wardrobe" in lowerName -> CLOSET
                "attic" in lowerName || "loft" in lowerName -> ATTIC
                "patio" in lowerName || "yard" in lowerName || "deck" in lowerName || "porch" in lowerName -> PATIO
                "nursery" in lowerName || "kid" in lowerName -> NURSERY
                "gym" in lowerName || "fitness" in lowerName -> GYM
                "storage" in lowerName || "shed" in lowerName -> STORAGE
                else -> null
            }
            if (matchedByName != null && matchedByName.storageKey !in used) {
                return matchedByName
            }
            return entries.firstOrNull { it.storageKey !in used } ?: OTHER_ROOM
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
