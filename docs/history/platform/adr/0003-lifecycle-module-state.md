# ADR-0003 · Deterministic module DAG and schema-versioned local state

Status: ACCEPTED · 2026-11-30

Decision: core modules register names and explicit prerequisite IDs before runtime start. A cycle or missing prerequisite rejects planning without launching a partial graph. Start/foreground run in dependency order and stop/background in reverse order. Optional module exceptions are isolated, with dependents skipped. RuntimeEvents keeps only 32 diagnostic events and isolates observers.

StateEnvelope is immutable, versioned, bounded (512 KiB) with SHA-256. StateMigrations requires contiguous forward steps, rejects malformed results and downgrade. InMemoryStateStore is strictly a test/offline mock, not a claim of durable Android user-data migration. Production Android and Windows persistence require genuine atomic adapters, rollback and tests in subsequent phases.

Boundary: no background polling, OS processes, game memory snapshots or persistent cloud sync is created by Phase 02.
