package com.smoothmoves.app.data.repo

import com.smoothmoves.app.domain.model.ColorKey
import com.smoothmoves.app.domain.model.Person
import com.smoothmoves.app.domain.model.PersonRoleKind
import kotlinx.coroutines.flow.Flow

data class PersonUpdates(
    val name: String? = null,
    val initials: String? = null,
    val color: ColorKey? = null,
    val roleKind: PersonRoleKind? = null,
    val linkedUid: String? = null,
    val updateLinkedUid: Boolean = false,
)

interface PersonRepository {
    fun observePeople(moveId: String): Flow<List<Person>>

    fun createPerson(
        moveId: String,
        personId: String,
        name: String,
        initials: String,
        color: ColorKey,
        linkedUid: String?,
        actorUid: String,
        roleKind: PersonRoleKind = PersonRoleKind.HELPER,
    )

    fun updatePerson(
        moveId: String,
        personId: String,
        updates: PersonUpdates,
        actorUid: String,
    )

    fun archivePerson(
        moveId: String,
        personId: String,
        actorUid: String,
    )

    fun restorePerson(
        moveId: String,
        personId: String,
        actorUid: String,
    )
}
