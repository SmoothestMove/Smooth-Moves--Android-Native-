package com.smoothmoves.app.devpass

import android.content.Context
import com.smoothmoves.app.core.Clock
import com.smoothmoves.app.data.session.NoOpDevPassGateway
import com.smoothmoves.app.data.session.SessionStore
import com.smoothmoves.app.data.session.VariantEnvironment
import kotlinx.coroutines.CoroutineScope

internal object VariantEnvironmentFactory {
    fun wrap(
        appContext: Context,
        appScope: CoroutineScope,
        clock: Clock,
        sessionStore: SessionStore,
        base: VariantEnvironment,
    ): VariantEnvironment = base.copy(devPassGateway = NoOpDevPassGateway)
}
