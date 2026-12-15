package com.fegc.gullycricket.domain.model

/**
 * Determines whether a cloud backup may be restored over a local match.
 *
 * Missing matches can be restored. Existing local data is only replaceable
 * when explicitly requested and owned by the currently authenticated account.
 */
fun canRestoreCloudMatch(
    existingMatch: Boolean,
    existingOwnerUid: String?,
    currentUserId: String,
    replaceExisting: Boolean
): Boolean {
    require(currentUserId.isNotBlank()) { "A signed-in account is required" }
    if (!existingMatch) return true
    return replaceExisting && existingOwnerUid == currentUserId
}
