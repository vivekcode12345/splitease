# ADR 0002: Member lifecycle and activity log

## Context

Groups need a way for members to leave, for admins to remove members and
change roles, and for members to see who did what. These operations touch
money state: a departing member's historical expenses and settlements must
stay visible and reconcilable, and a membership change must not race with an
expense or settlement that would change the departing member's balance.

## Decision

### Member lifecycle rules

`GroupMemberLifecycleService` enforces, in order:

1. The group row is locked with the existing pessimistic group lock
   (ADR 0001), so lifecycle changes are serialized with expense and
   settlement writes in the same group.
2. The member's net balance must be settled: `abs(netBalance) <= 0.01`,
   otherwise `409 BALANCE_NOT_SETTLED`.
3. The last remaining member cannot leave or be removed
   (`409 LAST_MEMBER`); the group is kept, never implicitly deleted.
4. While other members exist, the last remaining `ADMIN` cannot leave, be
   removed, or be demoted (`409 LAST_ADMIN`). A single-member group may
   demote its only admin, because there is nobody left to administer.
5. Only admins may remove others or change roles (`403 NOT_ALLOWED` for
   non-admin members, `403 NOT_MEMBER` for non-members).

Membership rows are hard-deleted. Historical expenses, splits, and
settlements keep their user foreign keys, so names still resolve. Editing
an old expense that involves a removed user fails with the existing
`400 INVALID_PARTICIPANT` validation error rather than a 500.

### Why the balance must be zero

Balances are derived from the full expense/settlement history. If a member
with a non-zero balance were deleted, their share of past expenses would
have no owner: the remaining members' balances would silently stop summing
to zero, debt simplification would produce transfers that do not reconcile
to the ledger, and there would be no in-group debtor left to settle with.
Requiring settlement first keeps the invariant that every group's balances
sum to exactly zero at all times, and makes "leave" a clean, auditable
state transition instead of a ledger rewrite.

### Activity log in the same transaction

Every business change (expense created/edited/deleted, settlement created,
member joined/left/removed, role changed) records one `activity_log` row in
the **same database transaction** as the change itself, via
`ActivityLogService.record(...)` inside the owning `@Transactional` method. Summaries are fixed server-side
templates and never contain email addresses or other personal data.

Writing the log in the same transaction gives atomicity for free: a
rolled-back operation leaves no phantom feed entry, and a committed
operation never loses its audit entry. There is no outbox, polling job, or
dual-write inconsistency window to reason about.

## Alternatives considered

- **Soft-deleting members** (`left_at` timestamp, row kept): preserves
  membership history and would let a removed member keep a non-zero balance
  on the books. Rejected for now because every membership query, balance
  computation, invite/join path, and permission check would need to filter
  "active" members forever, the balance invariant above still breaks, and
  re-joining semantics get complicated. Hard delete is safe precisely
  because the zero-balance rule guarantees nothing is owed to or by the
  departed member. This is the first thing to revisit if "show former
  members" becomes a product requirement.
- **Event sourcing**: rebuilding state from an append-only event stream.
  Rejected as disproportionate: the current derived-balance model is simple
  and tested, the activity log already captures the audit trail members
  asked for, and event sourcing would be a rewrite of every read path for
  no user-visible gain at this scale.
- **Separate audit-table writes after commit** (e.g. `@TransactionalEventListener`
  AFTER_COMMIT or a fire-and-forget insert): rejected because a crash
  between commit and the audit write loses history silently, and a failed
  audit write after a successful money write would need its own retry
  machinery. Same-transaction writes trade a slightly larger transaction
  for exactness.
- **Per-member locks instead of the group lock**: rejected for the same
  reasons as in ADR 0001; balance validation is group-wide.

## Consequences

- Leaving/removing is impossible until balances settle, which the API
  surfaces as `409 BALANCE_NOT_SETTLED`; clients must tell the user to
  settle up first.
- Groups can become single-member and admin-less by demotion only when the
  sole member demotes themselves; the group row always survives.
- The activity feed is a faithful audit trail: one row per committed
  business change, none for rolled-back work. Feed growth is linear in
  group activity; pagination (`page`/`size`, newest first) bounds reads,
  and a retention/archival policy can be added later without changing the
  write path.
- Historical names keep resolving after removal because user rows are never
  deleted, only membership rows.
