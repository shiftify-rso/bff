# `bff` — Service Spec

## Purpose
- **Tier:** Shiftify-specific (general SPEC §10)
- **Responsibility:** GraphQL backend-for-frontend for the Shiftify web app.

## Resolved open decisions
| ID | Choice | Why |
|---|---|---|
| O-api (Phase 1 part) | GraphQL schema in [`contracts/schema.graphql`](contracts/schema.graphql): Relay cursor connections for lists; errors as GraphQL errors with `extensions.classification`, plus `field` and `code` for input validation; upper-case enums mapped to the general SPEC's lower-case values; optional `idempotencyKey` on creates, forwarded to the service as `Idempotency-Key` | Cursor pagination and idempotent creates follow general SPEC §12; per-field error codes let the web app show validation errors next to the input |

## Owned data
The entities this service writes (it is their only writer) and their schema. Note indexes and constraints that matter.

## API
- Contract: [`contracts/schema.graphql`](contracts/schema.graphql), served at `POST /graphql` behind Envoy Gateway. Every operation needs a JWT; `org_id` and roles come from the token.

| Operation | Purpose | Roles | Backed by |
|---|---|---|---|
| `employees(first, after)` | list the organization's employees, by name | admin, manager | staff `GET /v1/employees` |
| `employee(id)` | one employee | admin, manager | staff `GET /v1/employees/{id}` |
| `createEmployee(input)` | create an employee; the login follows via `employee.created` → auth | admin | staff `POST /v1/employees` |

The schema is written before the implementation so `web` can build against it (it runs an in-browser mock of this schema until bff is deployed). Changes to it go in a PR here first; `web` then syncs its copy (`npm run schema:sync` in the web repo).

## Events
| Direction | Event | Schema (Apicurio ID) | Notes |
|---|---|---|---|
| produces | | | |
| consumes | | | idempotency key, ordering |

## Tasks (RabbitMQ)
Queues produced or consumed, retries, DLQ. Omit if none.

## Dependencies
| Needs | From | Mechanism (sync call / replica) | Protocol |
|---|---|---|---|

## Failure behaviour
What still works when each dependency (DB, Kafka, RabbitMQ, each service) is down; timeouts and fallbacks.

## Config & secrets
Env vars, secret names (no values), and the Helm values that differ per environment.

## Acceptance tests
Which general SPEC §15 criteria this service covers, plus service-level tests.
