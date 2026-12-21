# 1. Record architecture decisions

- **Status:** Accepted
- **Date:** 2026-12-21

## Context

Rentora is built in milestones over several months. Decisions made early (how money is modelled, how evidence is stored) shape everything after them, and the reasons are easy to forget.

## Decision

Record each significant decision as a short, numbered Markdown file in `docs/adr/`, using the format: context, decision, consequences. A decision is changed by adding a new ADR that supersedes the old one, never by rewriting history.

## Consequences

- Anyone reading the repository, including interviewers, can see *why* the system looks the way it does.
- Small overhead per decision; only decisions that are hard to reverse get an ADR.
