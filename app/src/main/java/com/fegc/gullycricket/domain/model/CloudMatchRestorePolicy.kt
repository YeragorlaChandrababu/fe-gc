package com.fegc.gullycricket.domain.model

/**
 * Determines whether a cloud backup may be restored over the local match.
 *
 * A missing local match can always be restored. Existing local data can only
 * be replaced when the caller explicitly requested replacement and the match
 * is owned by the currently authenticated account.
 */
fun canRestoreCloudMatch(
    existingOwnerUid: String?,
    currentUserId: String,
    replaceExisting: Boolean
): Boolean {
    require(currentUserId.isNotBlank()) { "A signed-in account is required" }
    return existingOwnerUid == null ||
        (replaceExisting && existingOwnerUid == currentUserId)
}
