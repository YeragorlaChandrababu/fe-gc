package com.fegc.gullycricket.domain.model

data class MatchSyncSummary(
    val uploaded: Int,
    val restored: Int,
    val unchanged: Int,
    val conflicts: Int
)

enum class MatchSyncResolution {
    UPLOAD_LOCAL,
    RESTORE_REMOTE,
    UNCHANGED,
    CONFLICT
}

fun resolveMatchSync(
    localChecksum: String?,
    remoteChecksum: String?,
    lastSyncedChecksum: String?
): MatchSyncResolution = when {
    localChecksum == null && remoteChecksum == null -> MatchSyncResolution.UNCHANGED
    localChecksum == null -> MatchSyncResolution.RESTORE_REMOTE
    remoteChecksum == null && lastSyncedChecksum == null ->
        MatchSyncResolution.UPLOAD_LOCAL
    remoteChecksum == null -> MatchSyncResolution.CONFLICT
    localChecksum == remoteChecksum -> MatchSyncResolution.UNCHANGED
    lastSyncedChecksum != null && remoteChecksum == lastSyncedChecksum ->
        MatchSyncResolution.UPLOAD_LOCAL
    lastSyncedChecksum != null && localChecksum == lastSyncedChecksum ->
        MatchSyncResolution.RESTORE_REMOTE
    else -> MatchSyncResolution.CONFLICT
}
