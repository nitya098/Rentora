# 2. One Spring Boot service, organised as a modular monolith

- **Status:** Accepted
- **Date:** 2026-12-21

## Context

The domain has clear areas: accounts, tenancies, inspections, payments, claims and AI. These could be separate microservices. But the core flows cross areas in one transaction. For example, agreeing a settlement updates claims, writes ledger entries and records an audit event, and these must succeed or fail together.

The team is one developer, and the first deployment runs on free hosting tiers.

## Decision

Build one deployable Spring Boot application. Code is grouped **by feature** (`com.rentora.tenancy`, `com.rentora.inspection`, ...), not by layer. A feature exposes a small public API to other features and keeps its entities and repositories internal.

Shared plumbing lives in `com.rentora.common`; configuration in `com.rentora.config`.

## Consequences

- Cross-feature operations use ordinary database transactions instead of sagas.
- One thing to deploy, monitor and debug.
- Boundaries are kept by convention and review. If a module later needs to scale on its own (the AI service is the likely candidate), it can be extracted along an existing boundary.
