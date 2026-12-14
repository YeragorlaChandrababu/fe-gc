package com.fegc.gullycricket.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MatchCloudSyncTest {
    @Test
    fun resolutionUploadsNewLocalMatchAndRecognizesMatchingCopies() {
        assertEquals(
            MatchSyncResolution.UPLOAD_LOCAL,
            resolveMatchSync("local", null, null)
        )
        assertEquals(
            MatchSyncResolution.UNCHANGED,
            resolveMatchSync("same", "same", "older")
        )
    }

    @Test
    fun resolutionUploadsOnlyWhenRemoteHasNotChangedSinceLastSync() {
        assertEquals(
            MatchSyncResolution.UPLOAD_LOCAL,
            resolveMatchSync("local-new", "base", "base")
        )
        assertEquals(
            MatchSyncResolution.RESTORE_REMOTE,
            resolveMatchSync("base", "remote-new", "base")
        )
    }

    @Test
    fun resolutionReportsConcurrentChangesAndDeletedRemoteCopiesAsConflicts() {
        assertEquals(
            MatchSyncResolution.CONFLICT,
            resolveMatchSync("local-new", "remote-new", "base")
        )
        assertEquals(
            MatchSyncResolution.CONFLICT,
            resolveMatchSync("local", null, "base")
        )
    }

    @Test
    fun resolutionRestoresRemoteWhenLocalMatchIsMissing() {
        assertEquals(
            MatchSyncResolution.RESTORE_REMOTE,
            resolveMatchSync(null, "remote", null)
        )
        assertEquals(
            MatchSyncResolution.UNCHANGED,
            resolveMatchSync(null, null, null)
        )
    }
}
