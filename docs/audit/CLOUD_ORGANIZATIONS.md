# Cloud organizations

## Firestore structure

- `teams/{teamId}`: team identity and presentation metadata.
- `teams/{teamId}/members/{uid}`: scoped team role and invitation status.
- `teams/{teamId}/players/{playerId}`: cricket-specific player profile.
- `tournaments/{tournamentId}`: tournament identity, visibility and lifecycle.
- `tournaments/{tournamentId}/members/{uid}`: scoped tournament role and invitation status.
- `tournaments/{tournamentId}/registrations/{teamId}`: team application and organizer decision.

## Role model

Team roles: OWNER, MANAGER, CAPTAIN, PLAYER.

Tournament roles: OWNER, ORGANIZER, SCORER, PLAYER, SPECTATOR.

Membership lifecycle: INVITED -> ACTIVE; managers may also suspend or re-invite non-active memberships. A user accepting an invitation can only change its status to ACTIVE; the assigned role remains immutable to that user.

## Registration lifecycle

A team manager may apply a team to a public tournament while its status is REGISTRATION. The tournament owner or organizer reviews the pending application and sets APPROVED or REJECTED. The applicant may withdraw a pending application.

## Security boundaries

- Team and tournament owner memberships are created atomically with their parent documents.
- Owners cannot be assigned by invitation.
- Team player profiles are readable by active team members and writable by team managers.
- Private team/tournament documents are not enumerable by arbitrary users.
- Membership documents reject unknown fields and self-service role escalation.
- Firestore rules are the authority; client-side validation is for usability only.

## Current integration boundary

The cloud repository and domain use cases are available through Hilt. Existing team and tournament screens still use Room repositories for their offline-first local workflows. A later UI integration should explicitly link local records to cloud IDs and queue offline organization changes; it must not silently create duplicate cloud organizations.


## Android publishing workflow

The Teams screen can publish a local Room team and its roster to Firestore using the existing local IDs. Team, owner membership, and player documents are written in a single batch. Existing cloud documents are never intentionally overwritten: update rules require the original creation timestamp to remain unchanged, while publishing sends a new server timestamp.

The Tournaments screen can publish a local tournament after its teams have been published to the same account. The tournament, owner membership, and pending registrations are created together. To stay within Firestore's batched-write security-rule document-access limits, this client-side atomic publish currently supports up to eight teams. Larger tournament creation should move to a trusted backend workflow rather than relaxing client-side rules.

Team and tournament member invitations are available from their respective management screens. Recipients can discover pending invitations in their private invitation inbox and accept only their own invitation; roles cannot be changed by the invitee.


## Invitation inbox

Team and tournament invitations are mirrored into the recipient's user-scoped invitation inbox in the same Firestore transaction as the membership invitation. Users can list only their own pending invitations. Accepting an invitation updates both the membership and inbox entry; the invitee cannot alter the assigned role or organization. Both management screens expose the live inbox.


## Offline organization sync worker

A dedicated account-scoped WorkManager worker drains the Room organization outbox on network availability and periodically. Team roster and leadership edits are queued transactionally only when the local team is linked to the currently signed-in owner. The worker checks the Firebase UID before each drain pass, uploads local team/player snapshots or tournament metadata, and revision-safely acknowledges completed work. A newer edit made during upload remains queued. Sign-out cancels both one-time and periodic organization work without deleting the durable outbox.


The worker also restores owner-owned cloud teams (including player rosters) and public tournaments with their registered teams into Room on another device. It skips a remote snapshot when a local edit is pending, when a same-name local record would collide, or when the organization link belongs to a different account. Organization sync is currently owner-scoped; mirroring organizations for invited non-owner members and explicit multi-device conflict resolution remain follow-up work. Concurrent owner edits currently use a latest-successful-upload-wins policy.

Direct cloud player additions and removals also increment the parent team's sync version in the same Firestore transaction. A stale client therefore detects roster changes made through either the offline-first local workflow or the direct cloud-management workflow. The v4-to-v5 Room migration backfills stable operation tokens for any pre-existing outbox rows.

The Teams and Tournaments screens now show a conflict banner when automatic synchronization is paused. Explicit user actions to keep the local snapshot or replace it with the cloud snapshot are the next UI milestone; until then, conflicted local data and its outbox row remain preserved.


## Cloud tournament fixture schedules

Tournament fixtures are stored in the `tournaments/{tournamentId}/fixtures` subcollection. The account-scoped organization worker uploads owner-managed local fixture changes through the durable Room outbox and restores the cloud schedule to linked owner devices. Shared tournament screens subscribe to Firestore fixture snapshots so active members see schedule changes without waiting for the next periodic sync.

Firestore rules allow active tournament members to read fixtures. Only the tournament owner and active organizers can create, edit, regenerate, or remove unlinked fixtures. Once a fixture is linked to a match, its team pairing and match link are immutable and the fixture cannot be deleted. Shared organizer edits increment the parent tournament sync version so a stale owner device detects concurrent cloud changes rather than silently overwriting them.
