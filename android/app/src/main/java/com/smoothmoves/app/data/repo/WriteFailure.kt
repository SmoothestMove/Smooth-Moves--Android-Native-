package com.smoothmoves.app.data.repo

import kotlinx.coroutines.flow.SharedFlow

enum class WriteFailureKind {
    PERMISSION_DENIED,
    REJECTED_BY_SERVER,
    UNKNOWN,
}

data class WriteFailure(
    val kind: WriteFailureKind,
    val operationTag: String,
)

interface WriteFailureFeed {
    val writeFailures: SharedFlow<WriteFailure>
}

interface SnapshotMetadataSink {
    fun onSnapshotReceived(
        moveId: String,
        sourceKey: String,
        isFromCache: Boolean,
        hasPendingWrites: Boolean,
    )

    fun onListenerClosed(
        moveId: String,
        sourceKey: String,
    )

    fun onPermissionDenied(moveId: String)
}
