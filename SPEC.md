# `bff` — Service Spec

## Purpose
- **Tier:** Shiftify-specific (general SPEC §10)
- **Responsibility:** GraphQL backend-for-frontend for the Shiftify web app. Phase 1 serves employees by calling `staff`.

## Resolved open decisions
| ID | Choice | Why |
|---|---|---|
| O-api (Phase 1 part) | GraphQL schema in [`contracts/schema.graphql`](contracts/schema.graphql): Relay cursor connections for lists; errors as GraphQL errors with `extensions.classification`, plus `field` and `code` for input validation; upper-case enums mapped to the general SPEC's lower-case values; optional `idempotencyKey` on creates, forwarded to the service as `Idempotency-Key` | Cursor pagination and idempotent creates follow general SPEC §12; per-field error codes let the web app show validation errors next to the input |
| O-proto (bff → staff) | REST, `RestClient` | Default (general SPEC §12); staff's API is REST |
| O-reads (employees) | Sync call to staff on every request; no replica | Phase 1 needs current data and has no load that would justify a replica |
| Calls to services | The caller's access token is forwarded unchanged | Services see the real user, role and `org_id` and enforce them themselves; bff needs no service account |

## Owned data
None yet. `SavedView` (general SPEC §7) arrives with the views.

## API
- Contract: [`contracts/schema.graphql`](contracts/schema.graphql), served at `POST /graphql` behind Envoy Gateway (JWT checked at the gateway and again in bff). `org_id` and roles come from the token.
- Limits: query depth 10, complexity 200; introspection on in dev, off in prod.

| Operation | Purpose | Roles | Backed by |
|---|---|---|---|
| `employees(first, after)` | the organization's employees, by name; `first` 1–100, default 50 | admin, manager | staff `GET /v1/employees` |
| `employee(id)` | one employee, or null | admin, manager | staff `GET /v1/employees/{id}` |
| `createEmployee(input)` | create an employee; the login follows via `employee.created` → auth | admin | staff `POST /v1/employees` |

Errors: staff's 400 and 409 become `BAD_REQUEST` with staff's `code` and its `field` renamed to the GraphQL input name (`contract_hours_per_week` → `contractHoursPerWeek`, `cursor` → `after`, `limit` → `first`); 401 `UNAUTHORIZED`; 403 `FORBIDDEN`; 404 `NOT_FOUND`. A failed role check in bff is `FORBIDDEN` without calling staff. staff unavailable (5xx, timeout, open circuit, full bulkhead) is `INTERNAL_ERROR` with a generic message.

Schema changes go in a PR here first; `web` then syncs its copy (`npm run schema:sync` in the web repo).

## Events
None.

## Dependencies
| Needs | From | Mechanism | Protocol |
|---|---|---|---|
| Employees | staff | sync call with the caller's token | REST |
| Token signature and issuer | Keycloak | local verification, cached public keys | OIDC / JWT |

staff serves the reads as `GET /v1/employees?limit=&cursor=` returning `{items: [{cursor, employee}], has_more}`, and `GET /v1/employees/{id}` (staff's `contracts/openapi.yaml`).

## Failure behaviour
Every staff call has a 2 s connect and 5 s read timeout, a bulkhead (20 concurrent calls) and a circuit breaker (opens at 50% failures over 20 calls, half-open after 10 s). Reads are retried up to 3 times with backoff on 5xx and connection errors; creates are not retried by bff (resubmitting web's form sends the same idempotency key, so staff creates the employee once). 4xx answers never count as failures. With staff down, employee operations fail fast with `INTERNAL_ERROR`; bff itself stays ready, since readiness doesn't depend on staff.

## Config & secrets
No secrets.

| Parameter | Purpose | Default | Source | Live reload |
|---|---|---|---|---|
| `BFF_STAFF_URL` | staff base URL | `http://localhost:8081`; chart `http://staff` | env | Restart |
| `BFF_JWT_ISSUER_URI` | JWT issuer to check | `http://localhost/auth/realms/shiftify-dev` | env | Restart |
| `BFF_JWT_JWK_SET_URI` | signing keys endpoint | dev issuer + `/protocol/openid-connect/certs` | env | Restart |
| `BFF_GRAPHQL_INTROSPECTION` | schema introspection | `true`; chart dev `true`, prod `false` | env | Restart |
| `shiftify.staff.connect-timeout`, `read-timeout` | staff call timeouts | `2s`, `5s` | YAML | Restart |
| `shiftify.graphql.max-depth`, `max-complexity` | query limits | `10`, `200` | YAML | Restart |
| `resilience4j.*.instances.staff` | circuit breaker, retry, bulkhead | see `application.yaml` | YAML | Restart |

Helm values (`chart/`): `image.repository`/`tag`/`digest`, `replicas` (dev 1, prod 2), `staffUrl`, `introspection`, `oidc.issuer` (required), `oidc.jwkSetUri`, `gateway.*`, `resources`. The JVM uses at most 75% of the container's memory limit.

## Acceptance tests
- General SPEC §15 **Staff** (API part): an admin creates an employee through GraphQL; staff receives the admin's own token and the idempotency key.
- [`EmployeeGraphQlTest`](src/test/java/org/shiftify/bff/employee/EmployeeGraphQlTest.java) runs bff over HTTP against a scripted fake staff: create, list as connection, role checks (employee and manager), staff validation errors keep `code` and get the input's `field` name, retries then `INTERNAL_ERROR`, page-size limit, missing employee, 401 without a token.
- [`StaffClientTest`](src/test/java/org/shiftify/bff/staff/StaffClientTest.java): request shape (token, idempotency key, snake_case body, paging parameters) error mapping and field renaming.
