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
