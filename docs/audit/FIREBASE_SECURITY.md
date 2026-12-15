# Firebase Security Model

Status: partial client-side Firestore rules are implemented. The rules currently protect account-scoped match backups, public match/tournament documents, and match-sharing records. Role-scoped administration, trusted scoring commands, Storage rules, and Emulator Suite verification remain outstanding.

## Objectives
- Authentication proves identity, not authorization.
- Every privileged operation validates scoped role and resource relationship.
- Users cannot grant themselves roles or memberships.
- Scoring writes are validated by trusted backend code.
- Public score views expose no private profile/membership data.
- Default access is deny; grant only required operations.

## Roles and scope
| Role | Scope | Intended permissions |
|---|---|---|
| Super Admin | Global | Platform administration and global role grants |
| Tournament Organizer | Owned tournament(s) | Manage assigned tournaments and appoint tournament admins |
| Tournament Admin | Assigned tournament | Registrations, teams, fixtures and match administration |
| Team Manager | Assigned team(s) | Team profile, squad and registration requests |
| Scorer | Assigned match(es) | Submit scoring commands for assigned live match |
| Umpire | Assigned match(es) | Permitted match-official workflow |
| Player | Own profile/team membership | Maintain allowed profile fields and view authorized data |
| Spectator | Public resources/subscriptions | Read public tournaments, teams, matches and score snapshots |

A role name alone is insufficient. A Team Manager for Team A must not manage Team B. A Scorer assigned to Match A must not score Match B.

## Trust boundaries
- Android client is untrusted; requests can be modified or replayed.
- Firebase Auth provides identity; claims alone do not replace resource-scope checks.
- Firestore Rules enforce document-level read/write restrictions and field constraints.
- Cloud Functions/Admin SDK are trusted server environments but must validate caller, input and state.
- Storage Rules validate uploader, resource path, content type and size.
- FCM topic membership is not authorization for private data.

## Currently enforced Firestore paths

| Path | Current enforcement |
|---|---|
| `users/{uid}/matches/{matchId}` | Only the matching signed-in UID can read, create, update or delete. Writes require schema version 1, matching embedded match ID and a non-empty checksum. |
| `publicMatches/{matchId}` | Public reads are allowed; writes require the authenticated owner, matching document ID and public state. |
| `publicTournaments/{tournamentId}` | Public reads are allowed; writes/deletes require the authenticated owner. |
| `matchShares/{matchId}` | Only the owner can inspect or modify the ACL. Recipient list is capped at 500 and cannot include the owner. |
| `sharedMatches/{recipientId}/matches/{matchId}` | Only the recipient can read. Owner writes require a matching post-transaction ACL; owner deletes require the recipient to have been removed. |

The Android client now performs share grants and revocations as Firestore transactions so concurrent ACL edits do not silently overwrite each other's recipient lists. These rules are a baseline, not a complete authorization system. In particular, they do not yet implement tournament/team/match roles or trusted scoring operations.

## Required rule behavior
1. Deny unauthenticated private reads/writes.
2. Public reads expose only intentionally public documents.
3. Users update only allowlisted profile fields, never role/status/admin flags.
4. Role and membership documents are not client-writable.
5. Tournament/team/match writes require matching scoped membership and allowed state transition.
6. Clients cannot write authoritative score snapshots, accepted sequence numbers or audit records.
7. Scoring commands go through trusted backend validation.
8. Storage uploads require authorized resource paths, allowed image MIME types and size limits.
9. Protect private contact details and profile data.
10. Use backend validation for operations too complex to express safely in rules.

## Scoring command validation
Backend must verify ID token/account status, resolve scorer assignment, confirm match/innings state, validate delivery/dismissal semantics, check expected version/idempotency, enforce bowler limits, atomically append event and update snapshot/audit, reject stale/duplicate/unauthorized commands with stable error codes, and rate-limit suspicious clients.

## Account lifecycle
Role assignment/revocation requires trusted administrator authorization. Account deletion requires recent reauthentication where required and a documented cleanup/anonymization policy. Historical match/audit integrity must not be blindly cascade-deleted. Phone/email changes follow Firebase verification flows.

## Testing and deployment
- Firebase Emulator Suite Firestore rules tests are implemented in `firestore.rules.test.mjs` and run through `npm run test:rules`.
- The automated suite covers account-scoped backups, public match and tournament ownership, match-share grants/revocations, recipient isolation, and the 500-recipient limit.
- A dedicated GitHub Actions workflow runs these tests when security-rule files change. The first execution result still needs review; adding the workflow does not itself prove the rules pass.
- Extend the suite as scoped roles, Storage rules, and trusted scoring endpoints are introduced.
- Test every role against each resource scope, including denied operations.
- Test unauthenticated, suspended, revoked, stale-token and cross-resource requests.
- Review rule/index diffs before production.
- Never deploy permissive allow-all rules.
- Enable App Check after validating supported clients and rollout behavior.

## Incident response
Document how to revoke compromised users, remove memberships, disable scoring commands, inspect audit logs, rebuild score projections and notify organizers. Maintain tested backup/restore and rollback procedures.
