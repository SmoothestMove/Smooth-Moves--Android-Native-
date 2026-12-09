package com.smoothmoves.app.data.repo

import com.smoothmoves.app.domain.model.Member
import com.smoothmoves.app.domain.model.RosterMember
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface MemberRepository {
    fun observeMembers(moveId: String): Flow<List<Member>>

    fun observeRoster(moveId: String): Flow<List<RosterMember>> = flowOf(emptyList())
}
