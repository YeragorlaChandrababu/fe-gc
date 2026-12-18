package com.fegc.gullycricket.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.sync.MatchSyncScheduler
import com.fegc.gullycricket.domain.model.MatchStatus
import com.fegc.gullycricket.domain.model.NewMatch
import com.fegc.gullycricket.domain.model.TossDecision
import com.fegc.gullycricket.domain.repository.MatchRepository
import com.fegc.gullycricket.domain.scoring.BattingEnd
import com.fegc.gullycricket.domain.scoring.Delivery
import com.fegc.gullycricket.domain.scoring.InningsAction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomMatchRepositoryTest {
    private lateinit var database: CricketDatabase
    private lateinit var repository: MatchRepository
    private var currentAccountId: String? = "test-account"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            CricketDatabase::class.java
        ).allowMainThreadQueries().build()
        repository = RoomMatchRepository(
            database,
            object : MatchSyncScheduler {
                override fun startObservingAuth() = Unit
                override fun currentAccountId(): String? = currentAccountId
                override fun enqueueForCurrentAccount() = Unit
            }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createMatch_persistsNormalizedMatchAndOpeningInnings() = runBlocking {
        val matchId = repository.createMatch(
            NewMatch(
                homeTeam = "  Tigers ",
                awayTeam = " Hawks  ",
                overs = 5,
                wicketLimit = 10,
                striker = " Batter A ",
                nonStriker = " Batter B ",
                openingBowler = "",
                venue = " Ground 1 ",
                tossWinner = "tigers",
                tossDecision = TossDecision.BAT
            )
        )

        val match = repository.observeMatch(matchId).first()

        assertNotNull(match)
        assertEquals("Tigers", match?.homeTeam)
        assertEquals("Hawks", match?.awayTeam)
        assertEquals("Ground 1", match?.venue)
        assertEquals("Tigers", match?.firstBattingTeam)
        assertEquals("Batter A", match?.innings?.striker)
        assertEquals("Batter B", match?.innings?.nonStriker)
        assertEquals("Hawks", match?.innings?.bowler)
        assertEquals(MatchStatus.IN_PROGRESS, match?.status)
        assertEquals(1, match?.currentInningsNumber)
    }

    @Test
    fun recordAction_persistsDeliveryAndUndoRestoresPreviousScore() = runBlocking {
        val matchId = createMatch()

        repository.recordAction(
            matchId,
            InningsAction.Ball(Delivery(runsOffBat = 4))
        )

        val scored = requireNotNull(repository.observeMatch(matchId).first())
        assertEquals(4, scored.innings.runs)
        assertEquals(1, scored.innings.legalBalls)
        assertEquals(4, scored.innings.batters["Batter A"]?.runs)

        repository.undoLastAction(matchId)

        val undone = requireNotNull(repository.observeMatch(matchId).first())
        assertEquals(0, undone.innings.runs)
        assertEquals(0, undone.innings.legalBalls)
        assertFalse(undone.innings.batters.containsKey("Batter A"))
    }

    @Test
    fun rejectedAction_doesNotPersistAnAction() = runBlocking {
        val matchId = createMatch()

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.recordAction(
                    matchId,
                    InningsAction.BatterSelected("Batter A", BattingEnd.STRIKER)
                )
            }
        }

        val match = requireNotNull(repository.observeMatch(matchId).first())
        assertEquals(0, match.innings.runs)
        assertEquals(0, match.innings.legalBalls)
        assertNull(match.innings.batters["Batter A"])
        assertEquals(1L, database.syncOutboxDao().getPendingSyncChanges("test-account").single().revision)
    }

    @Test
    fun startSecondInnings_requiresCompletedFirstInningsAndSetsTarget() = runBlocking {
        val matchId = createMatch(overs = 1)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.startSecondInnings(
                    matchId,
                    striker = "Batter C",
                    nonStriker = "Batter D",
                    openingBowler = "Bowler B"
                )
            }
        }

        repeat(6) {
            repository.recordAction(matchId, InningsAction.Ball(Delivery(runsOffBat = 1)))
        }

        val firstInnings = requireNotNull(repository.observeMatch(matchId).first())
        assertEquals(MatchStatus.AWAITING_SECOND_INNINGS, firstInnings.status)
        assertEquals(6, firstInnings.firstInnings.runs)

        repository.startSecondInnings(
            matchId,
            striker = "Batter C",
            nonStriker = "Batter D",
            openingBowler = "Bowler A"
        )

        val chase = requireNotNull(repository.observeMatch(matchId).first())
        assertEquals(2, chase.currentInningsNumber)
        assertEquals("Hawks", chase.battingTeam)
        assertEquals(7, chase.target)
        assertEquals(MatchStatus.IN_PROGRESS, chase.status)
        assertEquals("Batter C", chase.innings.striker)
        assertEquals("Batter D", chase.innings.nonStriker)
        assertEquals("Bowler A", chase.innings.bowler)
        assertEquals(6, chase.firstInnings.runs)
        assertEquals(0, chase.innings.runs)

        repository.recordAction(matchId, InningsAction.Ball(Delivery(runsOffBat = 4)))
        val scored = requireNotNull(repository.observeMatch(matchId).first())
        assertEquals(4, scored.innings.runs)
        assertEquals(6, scored.firstInnings.runs)
        assertEquals(7, scored.target)
        assertEquals(2, scored.currentInningsNumber)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.startSecondInnings(matchId, "Other A", "Other B", "Other C") }
        }
        val unchanged = requireNotNull(repository.observeMatch(matchId).first())
        assertEquals(4, unchanged.innings.runs)
    }


    @Test
    fun startSecondInnings_rejectsMissingOpeningPlayersWithoutChangingInnings() = runBlocking {
        val matchId = createMatch(overs = 1)
        repeat(6) {
            repository.recordAction(matchId, InningsAction.Ball(Delivery(runsOffBat = 1)))
        }

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.startSecondInnings(matchId, "", "Batter D", "Bowler B") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.startSecondInnings(matchId, "Batter C", "", "Bowler B") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.startSecondInnings(matchId, "Batter C", "Batter D", " ") }
        }

        val unchanged = requireNotNull(repository.observeMatch(matchId).first())
        assertEquals(1, unchanged.currentInningsNumber)
        assertEquals(MatchStatus.AWAITING_SECOND_INNINGS, unchanged.status)
    }

    @Test
    fun outboxRevisionPreventsStaleAcknowledgement() = runBlocking {
        val matchId = createMatch()
        val outbox = database.syncOutboxDao()

        val initial = outbox.getPendingSyncChanges("test-account").single()
        assertEquals(1L, initial.revision)

        repository.recordAction(
            matchId,
            InningsAction.Ball(Delivery(runsOffBat = 1))
        )
        val updated = outbox.getPendingSyncChanges("test-account").single()
        assertEquals(2L, updated.revision)

        assertEquals(0, outbox.acknowledgeSyncedRevision(matchId, initial.revision))
        assertEquals(2L, outbox.getPendingSyncChanges("test-account").single().revision)

        assertEquals(1, outbox.acknowledgeSyncedRevision(matchId, updated.revision))
        assertFalse(outbox.hasPendingChanges("test-account"))
    }


    @Test
    fun offlineMatchRemainsUnassignedUntilExplicitlyClaimed() = runBlocking {
        currentAccountId = null
        val matchId = createMatch()
        assertNull(database.matchDao().getMatch(matchId)?.ownerUid)
        assertFalse(database.syncOutboxDao().hasPendingChanges("test-account"))

        currentAccountId = "account-b"
        repository.claimUnassignedMatch(matchId)

        assertEquals("account-b", database.matchDao().getMatch(matchId)?.ownerUid)
        assertEquals(1L, database.syncOutboxDao()
            .getPendingSyncChanges("account-b").single().revision)
        assertFalse(database.syncOutboxDao().hasPendingChanges("account-a"))
    }

    @Test
    fun matchOwnedByAccountAIsNotPendingForAccountB() = runBlocking {
        currentAccountId = "account-a"
        val matchId = createMatch()
        repository.recordAction(matchId, InningsAction.Ball(Delivery(runsOffBat = 1)))

        assertEquals("account-a", database.matchDao().getMatch(matchId)?.ownerUid)
        assertEquals(1, database.syncOutboxDao().getPendingSyncChanges("account-a").size)
        assertTrue(database.syncOutboxDao().getPendingSyncChanges("account-b").isEmpty())

        currentAccountId = "account-b"
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.claimUnassignedMatch(matchId) }
        }
        Unit
    }

    @Test
    fun remoteMatchRowUpdatePreservesPendingRevision() = runBlocking {
        val matchId = createMatch()
        repository.recordAction(matchId, InningsAction.Ball(Delivery(runsOffBat = 1)))
        val outbox = database.syncOutboxDao()
        val pending = outbox.getPendingSyncChanges("test-account").single()
        val match = requireNotNull(database.matchDao().getMatch(matchId))
        assertEquals(1, database.matchDao().updateMatch(match.copy(venue = "Updated ground")))
        assertEquals(pending, outbox.getPendingSyncChanges("test-account").single())
        assertEquals(true, repository.observeMatchBackupPending(matchId).first())
        repository.recordAction(matchId, InningsAction.Ball(Delivery(runsOffBat = 1)))
        assertEquals(0, outbox.acknowledgeSyncedRevision(matchId, pending.revision))
        val latest = outbox.getPendingSyncChanges("test-account").single()
        assertEquals(1, outbox.acknowledgeSyncedRevision(matchId, latest.revision))
        assertEquals(false, repository.observeMatchBackupPending(matchId).first())
    }

    @Test
    fun linkingFixtureStartsLiveStatusAndRetainsMatchId() = runBlocking {
        val matchId = createMatch()
        val dao = database.tournamentDao()
        dao.insertTournament(com.fegc.gullycricket.data.local.TournamentEntity("league-id", "League", 1L))
        dao.upsertFixtures(listOf(com.fegc.gullycricket.data.local.TournamentFixtureEntity(
            "fixture-id", "league-id", 1, 1, "team-a", "Tigers", "team-b", "Hawks",
            "SCHEDULED", null, "", 5, null
        )))
        assertEquals(1, dao.linkFixtureMatch("fixture-id", matchId))
        val fixture = dao.getFixtures("league-id").single()
        assertEquals(matchId, fixture.matchId)
        assertEquals("LIVE", fixture.status)
        assertEquals(0, dao.linkFixtureMatch("fixture-id", "different-match"))
    }

    private suspend fun createMatch(overs: Int = 5): String =
        repository.createMatch(
            NewMatch(
                homeTeam = "Tigers",
                awayTeam = "Hawks",
                overs = overs,
                wicketLimit = 10,
                striker = "Batter A",
                nonStriker = "Batter B",
                openingBowler = "Bowler A",
                tossWinner = "Tigers",
                tossDecision = TossDecision.BAT
            )
        )
}
