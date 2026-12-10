package com.smoothmoves.app.domain.rules

import com.smoothmoves.app.domain.model.Box
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.Space

data class MilestoneCount(
    val count: Int,
    val percent: Int,
)

sealed interface BoxesProgress {
    val planned: Int
    val labelsReady: Int

    data object Empty : BoxesProgress {
        override val planned: Int = 0
        override val labelsReady: Int = 0
    }

    data class Populated(
        override val planned: Int,
        val packed: MilestoneCount,
        val loaded: MilestoneCount,
        val unloaded: MilestoneCount,
        val delivered: MilestoneCount,
        val unpacked: MilestoneCount,
        override val labelsReady: Int,
    ) : BoxesProgress
}

data class PersonProgressSlice(
    val person: Person?,
    val isArchived: Boolean,
    val progress: BoxesProgress.Populated,
)

data class SpaceProgressSlice(
    val space: Space?,
    val isArchived: Boolean,
    val progress: BoxesProgress.Populated,
)

object MilestoneProgress {
    fun milestoneProgress(boxes: List<Box>): BoxesProgress =
        fromStatuses(boxes.map { it.status })

    fun fromStatuses(statuses: List<BoxStatus>): BoxesProgress {
        val planned = statuses.size
        if (planned == 0) return BoxesProgress.Empty

        val packedCount = statuses.count { it.isAtOrPast(BoxStatus.PACKED) }
        val loadedCount = statuses.count { it.isAtOrPast(BoxStatus.LOADED) }
        val unloadedCount = statuses.count { it.isAtOrPast(BoxStatus.UNLOADED) }
        val deliveredCount = statuses.count { it.isAtOrPast(BoxStatus.DELIVERED) }
        val unpackedCount = statuses.count { it == BoxStatus.UNPACKED }
        val labelsReady = statuses.count { it == BoxStatus.PREPARED }

        return BoxesProgress.Populated(
            planned = planned,
            packed = MilestoneCount(packedCount, (packedCount * 100) / planned),
            loaded = MilestoneCount(loadedCount, (loadedCount * 100) / planned),
            unloaded = MilestoneCount(unloadedCount, (unloadedCount * 100) / planned),
            delivered = MilestoneCount(deliveredCount, (deliveredCount * 100) / planned),
            unpacked = MilestoneCount(unpackedCount, (unpackedCount * 100) / planned),
            labelsReady = labelsReady,
        )
    }

    fun byPerson(
        boxes: List<Box>,
        people: List<Person>,
    ): List<PersonProgressSlice> {
        if (boxes.isEmpty()) return emptyList()
        val peopleById = people.associateBy { it.id }
        return boxes.groupBy { it.personId }
            .mapNotNull { (personId, subset) ->
                val sliceProgress = milestoneProgress(subset) as? BoxesProgress.Populated
                    ?: return@mapNotNull null
                val person = personId?.let { peopleById[it] }
                PersonProgressSlice(
                    person = person,
                    isArchived = person?.isArchived == true,
                    progress = sliceProgress,
                )
            }
            .sortedWith(
                compareBy<PersonProgressSlice> { it.person == null }
                    .thenBy { it.person?.name?.lowercase().orEmpty() },
            )
    }

    fun bySpace(
        boxes: List<Box>,
        spaces: List<Space>,
    ): List<SpaceProgressSlice> {
        if (boxes.isEmpty()) return emptyList()
        val spacesById = spaces.associateBy { it.id }
        return boxes.groupBy { it.destinationSpaceId }
            .mapNotNull { (spaceId, subset) ->
                val sliceProgress = milestoneProgress(subset) as? BoxesProgress.Populated
                    ?: return@mapNotNull null
                val space = spaceId?.let { spacesById[it] }
                SpaceProgressSlice(
                    space = space,
                    isArchived = space?.isArchived == true,
                    progress = sliceProgress,
                )
            }
            .sortedWith(
                compareBy<SpaceProgressSlice> { it.space == null }
                    .thenBy { it.space?.name?.lowercase().orEmpty() },
            )
    }
}
