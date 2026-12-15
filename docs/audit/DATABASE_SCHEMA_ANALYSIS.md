# Database Schema Analysis

Repository: YeragorlaChandrababu/fe-gc  
Audited ref: main  
Audited commit: a07358fe91e38dd6b9a11fda6a8a0f7646663d0d

## Scope and confidence
The application uses Room for local persistence and Firestore for cloud account/match-sharing workflows. The inspected Room database is version 1. Firestore usage includes private/owner match backup and public/shared summary patterns.

This audit did not establish a complete verified inventory of every Room entity, column, index, DAO query or every deployed Firestore document shape. The target schema below is a proposal, not a claim about existing deployed collections. Complete the inventory against all Room entities/DAOs and the live Firebase project before destructive migration or collection rename.

## Current data responsibilities
| Store | Observed responsibility |
|---|---|
| Room | Local match and related application data; offline workflow |
| Firestore | Account-associated cloud records, match backups, public summaries, tournament standings snapshots and shared summaries |
| Firebase Auth | User identity/authentication |
| Firebase Storage | Not established as configured |

## Proposed domain relationships
- User has profile data and memberships/role assignments.
- Tournament has organizer, format, rules, registration window, status and teams.
- TournamentTeam links a team to a tournament with registration/approval/seed/group.
- Team has managers, squad membership, captain/vice-captain and media metadata.
- Player has a profile and time-bounded team registrations.
- Venue may host many matches.
- Match belongs optionally to a tournament and references teams, venue and officials.
- Innings belongs to a match and records batting/bowling sides, target and status.
- DeliveryEvent belongs to an innings and records one accepted scoring event.
- ScoreSnapshot is a derived read model, not canonical event history.
- AuditEvent records sensitive changes and corrections.
- Statistics are derived from verified completed match data.

## Suggested Firestore layout
    users/{uid}
    tournaments/{tournamentId}
      members/{uid}
      registrations/{registrationId}
      groups/{groupId}
    teams/{teamId}
      members/{uid}
      players/{playerId}
    players/{playerId}
    venues/{venueId}
    matches/{matchId}
      innings/{inningsId}
      events/{eventId}
      audit/{auditId}
      score/current
      commentary/{entryId}
      subscriptions/{subscriptionId}

Validate this layout against query patterns, rule expressiveness, document limits, fan-out cost and expected scale. Denormalized read models are acceptable when written by trusted code and rebuildable.

## Event and snapshot model
An accepted delivery event should include:
- eventId and idempotency key;
- matchId and inningsId;
- sequence number / expected prior version;
- striker, non-striker and bowler identifiers;
- batter runs and typed extras;
- dismissal kind and dismissed player(s), if applicable;
- legal-delivery result;
- scorer UID and server timestamp;
- correction/reversal reference where applicable.

A trusted command handler validates caller role, match status, innings state, bowler eligibility, delivery semantics and expected version. It atomically appends the event, advances match version and updates/rebuilds the snapshot. Corrections should be compensating events, not silent edits to history.

## Room evolution
1. Inventory every Room entity, primary key, foreign key, index, type converter and DAO.
2. Export current schema and commit it to version control.
3. Add explicit migration objects for every version transition.
4. Test migrations from a real version-1 fixture/database.
5. Preserve IDs and relationships; avoid destructive fallback migrations.
6. Define conflict handling between pending local events and server sequence numbers.
7. Add integrity checks and backup/restore tests.

## Index and query planning
Plan indexes for actual query patterns: tournaments by status/start date; tournament matches by scheduled start; matches by status/start; memberships by user/role; player statistics by tournament/metric; public score feeds by update time. Use cursor pagination, not unbounded reads. Avoid high-frequency writes to a single hot document if traffic warrants a different projection strategy.

## Privacy and retention
- Keep profile PII minimal and restrict access.
- Do not expose email/phone or membership records in public score documents.
- Define deletion/retention behavior for account data, audit records and tournament history.
- Store media in object storage and metadata in Firestore.
- Document backup, restore, export and deletion semantics.

## Verification tasks
- Enumerate exact Room entities/DAOs and capture schema JSON.
- Confirm deployed Firestore collection paths and document formats.
- Confirm Firebase project products, indexes and deployed rules.
- Check old-client dependencies on legacy fields.
- Validate data volumes and query costs.
