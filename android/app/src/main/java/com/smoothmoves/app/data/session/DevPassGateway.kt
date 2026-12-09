package com.smoothmoves.app.data.session

interface DevPassGateway {
    val isAvailable: Boolean
    suspend fun activateDevPass()
}

object NoOpDevPassGateway : DevPassGateway {
    override val isAvailable: Boolean = false
    override suspend fun activateDevPass() = Unit
}
