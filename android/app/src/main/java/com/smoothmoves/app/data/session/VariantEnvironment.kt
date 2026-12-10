package com.smoothmoves.app.data.session

import com.smoothmoves.app.data.firestore.CacheCleaner
import com.smoothmoves.app.data.repo.BoxRepository
import com.smoothmoves.app.data.repo.BudgetRepository
import com.smoothmoves.app.data.repo.MemberRepository
import com.smoothmoves.app.data.repo.MoveRepository
import com.smoothmoves.app.data.repo.PersonRepository
import com.smoothmoves.app.data.repo.SpaceRepository
import com.smoothmoves.app.data.repo.TaskRepository

data class VariantEnvironment(
    val networkMonitor: NetworkMonitor,
    val authRepository: AuthRepository,
    val functionsClient: FunctionsClient,
    val moveRepository: MoveRepository,
    val memberRepository: MemberRepository,
    val personRepository: PersonRepository,
    val spaceRepository: SpaceRepository,
    val boxRepository: BoxRepository,
    val taskRepository: TaskRepository,
    val budgetRepository: BudgetRepository,
    val cacheCleaner: CacheCleaner,
    val devPassGateway: DevPassGateway,
)
