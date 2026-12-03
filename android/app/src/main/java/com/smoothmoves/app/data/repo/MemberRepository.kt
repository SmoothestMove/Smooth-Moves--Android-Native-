package com.smoothmoves.app.data.repo

import com.smoothmoves.app.domain.model.Member
import kotlinx.coroutines.flow.Flow

interface MemberRepository {
    fun observeMembers(moveId: String): Flow<List<Member>>
}
