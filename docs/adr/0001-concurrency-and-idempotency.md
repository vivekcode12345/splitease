# ADR 0001: Concurrency and idempotency

## Context

Expense and settlement writes change the balances used to validate later money
operations. Concurrent settlements can otherwise validate against the same
stale balances and overpay a debt.

## Decision

Acquire a pessimistic write lock on the group's database row at the start of
expense creation, editing, deletion, and settlement creation. Keep the lock in
the operation's database transaction and request a 1,000 ms lock timeout.
Lock contention is returned as `503 GROUP_BUSY`.

The group-level lock is simple and correct for the current scale. Its trade-off
is that writes within one group are serialized; writes to different groups can
proceed independently.

## Alternatives considered

- **Optimistic locking only:** detects conflicting updates to versioned rows,
  but balance validation and inserting a settlement do not update a shared
  versioned balance row.
- **`SERIALIZABLE` isolation:** can prevent these anomalies but increases
  database-wide contention and can require transaction retries.
- **Per-user row locks:** require consistent lock ordering for every participant
  and still make group-wide balance validation harder to reason about.
- **Redis locks:** add an external service and distributed-lock failure modes
  when the database already owns the state being protected.

## Consequences

Money-changing writes in a group wait for the preceding transaction to finish.
If a lock cannot be acquired within the configured timeout, the caller receives
a retryable `GROUP_BUSY` response. This deliberately favors correctness and a
small operational footprint over parallel writes inside the same group.

## Idempotency decision

Expense and settlement creation accept an optional UUID `Idempotency-Key`.
The server hashes a canonicalized request body with SHA-256 and stores the key,
hash, response status, and JSON response in MySQL in the same transaction as the
money operation. A matching retry replays the saved response; a changed body
returns `422 IDEMPOTENCY_KEY_REUSED`. A duplicate still racing the first insert
may receive `409 IDEMPOTENCY_IN_PROGRESS`. Stored keys are deleted after 24
hours.

MySQL was chosen over a Redis key store because the key reservation and money
write must commit or roll back together. The unique constraint is the final
guard against concurrent requests; same-group requests are additionally
serialized by the group lock.
