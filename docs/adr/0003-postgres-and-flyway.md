# 3. PostgreSQL as the system of record, schema managed by Flyway

- **Status:** Accepted
- **Date:** 2026-12-21

## Context

Rentora stores money (rent, deposits, refunds) and evidence (inspections, claims). Both need strong consistency, constraints enforced by the database, and an auditable history of schema changes.

## Decision

- PostgreSQL 17 is the single system of record.
- Every schema change is a numbered Flyway migration in `api/src/main/resources/db/migration`. Applied migrations are never edited.
- Hibernate runs with `ddl-auto: validate`: it checks entities against the schema but never changes it.
- Integration tests run against real PostgreSQL through Testcontainers, not an in-memory substitute, so tests exercise the same SQL and constraints as production.
- Vector search for the AI features (M8) will use the `pgvector` extension in the same database rather than a separate vector store.

## Consequences

- Schema history is reviewable in Git, and every environment is built the same way.
- Integration tests need Docker. Fast unit tests (`mvn test`) do not.
