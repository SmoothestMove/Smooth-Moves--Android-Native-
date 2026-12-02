package com.smoothmoves.app

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class AppContainer(
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + defaultDispatcher)

    fun close() {
        appScope.cancel()
    }
}
