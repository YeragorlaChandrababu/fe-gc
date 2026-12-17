package com.fegc.gullycricket.data.sync

import androidx.room.withTransaction
import com.fegc.gullycricket.data.local.CricketDatabase
import java.util.UUID

/**
 * Guest records are private local data until sign-in. Never reassign an
 * existing owner or import a league with dependencies owned by another account.
 * Claim and durable queue creation are one transaction.
 */
internal suspend fun adoptGuestData(database: CricketDatabase, accountId: String, isCurrent: () -> Boolean) {
    database.withTransaction {
        if (!isCurrent()) return@withTransaction
        val links = database.organizationSyncDao()
        val now = System.currentTimeMillis()
        fun token() = UUID.randomUUID().toString()
        links.getUnlinkedTeamIds().forEach { id ->
            links.queueInitialBackup(id, "TEAM", accountId, now, token())
        }
        links.getUnlinkedTournamentIds().forEach { id ->
            val league = database.tournamentDao().getTournamentWithTeams(id) ?: return@forEach
            if (league.teams.all { links.getLink(it.id, "TEAM")?.ownerUid == accountId }) {
                links.queueInitialBackup(id, "TOURNAMENT", accountId, now, token())
            }
        }
        val matches = database.matchDao()
        matches.getUnassignedIds().forEach { id ->
            val match = matches.getMatch(id) ?: return@forEach
            val teamsSafe = listOfNotNull(match.homeTeamId, match.awayTeamId).all {
                links.getLink(it, "TEAM")?.ownerUid == accountId
            }
            val leagueSafe = match.tournamentId?.let { links.getLink(it, "TOURNAMENT")?.ownerUid == accountId } ?: true
            if (teamsSafe && leagueSafe && matches.claimUnassignedMatch(id, accountId) == 1) {
                database.syncOutboxDao().markPending(id, now)
            }
        }
        check(isCurrent()) { "Account changed during guest data association" }
    }
}
