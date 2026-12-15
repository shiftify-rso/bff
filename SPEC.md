# `bff` — Service Spec

## Purpose
- **Tier:** Shiftify-specific (general SPEC §10)
- **Responsibility:** GraphQL backend-for-frontend for the Shiftify web app. Phase 1 serves employees by calling `staff`; Phase 2 adds weekly availability from `availability`; Phase 3 adds schedule drafts, shifts and assignments from `schedule`.

## Resolved open decisions
| ID | Choice | Why |
|---|---|---|
| O-api (Phase 1 part) | GraphQL schema in [`contracts/schema.graphql`](contracts/schema.graphql): Relay cursor connections for lists; errors as GraphQL errors with `extensions.classification`, plus `field` and `code` for input validation; upper-case enums mapped to the general SPEC's lower-case values; optional `idempotencyKey` on creates, forwarded to the service as `Idempotency-Key` | Cursor pagination and idempotent creates follow general SPEC §12; per-field error codes let the web app show validation errors next to the input |
| O-proto (bff → staff, availability, schedule) | REST, `RestClient`, shared setup in `downstream/` (timeouts, problem+json → GraphQL errors) | Default (general SPEC §12); all three APIs are REST |
| O-reads (employees, availability, schedules) | Sync call on every request; no replica | Screens need current data and there is no load that would justify a replica |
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
| `myAvailability` | the caller's weekly availability | admin, manager, employee (token with `employee_id`) | availability `GET /v1/availability/me` |
| `employeeAvailability(employeeId)` | an employee's weekly availability | admin, manager | availability `GET /v1/availability/employees/{id}` |
| `setMyAvailability(slots, expectedVersion)` | replace the caller's week; `expectedVersion` is sent as `If-Match` | admin, manager, employee | availability `PUT /v1/availability/me` |
| `Employee.availability` | the employee's week, null with an error if availability fails (the employees still load); a batch loader reads every employee in the response at once, 100 ids per call | admin, manager | availability `GET /v1/availability/employees?ids=…` |
| `schedules` | schedules the caller may see (employees: published only) | admin, manager, employee | schedule `GET /v1/schedules` |
| `schedule(id)` | one schedule, or null if not visible; `shifts` and `assignments` are fetched only when selected | admin, manager, employee | schedule `GET /v1/schedules/{id}` (+ `/shifts`, `/assignments`) |
| `createSchedule(input)` | new draft | admin, manager | schedule `POST /v1/schedules` |
| `addShift(scheduleId, input)` | add a shift; answers version + validation | admin, manager | schedule `POST /v1/schedules/{id}/shifts` |
| `assignEmployee(scheduleId, shiftId, positionId, employeeId)` | assign; answers version + validation | admin, manager | schedule `POST …/shifts/{shift}/assignments` |
| `unassignEmployee(scheduleId, assignmentId)` | unassign; answers version + validation | admin, manager | schedule `DELETE …/assignments/{id}` |

Errors: a service's 400, 409 and 412 become `BAD_REQUEST` with its `code` and its `field` renamed to the GraphQL input name (staff: `contract_hours_per_week` → `contractHoursPerWeek`, `cursor` → `after`, `limit` → `first`; availability: `slots[1].start` stays; schedule: `starts_at` → `startsAt`); schedule's 409s (`SLOTS_FULL`, `ALREADY_ASSIGNED`, `NOT_DRAFT`) are `BAD_REQUEST` with their code; availability's `STALE_VERSION` also carries `extensions.currentVersion`. 401 `UNAUTHORIZED`; 403 `FORBIDDEN` (with the service's code, e.g. `EMPLOYEE_REQUIRED`); 404 `NOT_FOUND`. A failed role check in bff is `FORBIDDEN` without calling the service. A service unavailable (5xx, timeout, open circuit, full bulkhead) is `INTERNAL_ERROR` with a generic message naming it.

Schema changes go in a PR here first; `web` then syncs its copy (`npm run schema:sync` in the web repo).

## Events
None.

## Dependencies
| Needs | From | Mechanism | Protocol |
|---|---|---|---|
| Employees | staff | sync call with the caller's token | REST |
| Weekly availability | availability | sync call with the caller's token | REST |
| Schedules | schedule | sync call with the caller's token | REST |
| Token signature and issuer | Keycloak | local verification, cached public keys | OIDC / JWT |

The endpoints are in staff's, availability's and schedule's `contracts/openapi.yaml`.

## Failure behaviour
Every call has a 2 s connect and a 5 s read timeout (schedule 8 s, since an edit waits for rules' 5 s validation), and each service gets its own bulkhead (20 concurrent calls) and circuit breaker (opens at 50% failures over 20 calls, half-open after 10 s), from Resilience4j's `default` config. Reads are retried up to 3 times with backoff on 5xx and connection errors. Writes are not retried by bff: resubmitting web's employee form sends the same idempotency key, a retried availability save with `If-Match` would report its own earlier save as stale, and a retried schedule edit could assign twice. 4xx answers never count as failures. With a service down, its operations fail fast with `INTERNAL_ERROR` while the other service's keep working; bff itself stays ready, since readiness doesn't depend on them.

## Config & secrets
No secrets.

| Parameter | Purpose | Default | Source | Live reload |
|---|---|---|---|---|
| `BFF_STAFF_URL` | staff base URL | `http://localhost:8081`; chart `http://staff` | env | Restart |
| `BFF_AVAILABILITY_URL` | availability base URL | `http://localhost:8082`; chart `http://availability` | env | Restart |
| `BFF_SCHEDULE_URL` | schedule base URL | `http://localhost:8083`; chart `http://schedule` | env | Restart |
| `BFF_JWT_ISSUER_URI` | JWT issuer to check | `http://localhost/auth/realms/shiftify-dev` | env | Restart |
| `BFF_JWT_JWK_SET_URI` | signing keys endpoint | dev issuer + `/protocol/openid-connect/certs` | env | Restart |
| `BFF_GRAPHQL_INTROSPECTION` | schema introspection | `true`; chart dev `true`, prod `false` | env | Restart |
| `shiftify.staff.*`, `shiftify.availability.*`, `shiftify.schedule.*` `connect-timeout`, `read-timeout` | call timeouts | `2s`, `5s` (schedule `8s`) | YAML | Restart |
| `shiftify.graphql.max-depth`, `max-complexity` | query limits | `10`, `200` | YAML | Restart |
| `resilience4j.*.configs.default` | circuit breaker, retry, bulkhead for each service (instances `staff`, `availability`, `schedule`) | see `application.yaml` | YAML | Restart |

Helm values (`chart/`): `image.repository`/`tag`/`digest`, `replicas` (dev 1, prod 2), `staffUrl`, `availabilityUrl`, `scheduleUrl`, `introspection`, `oidc.issuer` (required), `oidc.jwkSetUri`, `gateway.*`, `resources`. The JVM uses at most 75% of the container's memory limit.

## Acceptance tests
- General SPEC §15 **Staff** (API part): an admin creates an employee through GraphQL; staff receives the admin's own token and the idempotency key.
- [`EmployeeGraphQlTest`](src/test/java/org/shiftify/bff/employee/EmployeeGraphQlTest.java) runs bff over HTTP against a scripted fake staff: create, list as connection, role checks (employee and manager), staff validation errors keep `code` and get the input's `field` name, retries then `INTERNAL_ERROR`, page-size limit, missing employee, 401 without a token.
- [`AvailabilityGraphQlTest`](src/test/java/org/shiftify/bff/availability/AvailabilityGraphQlTest.java) against a scripted fake availability: the caller's token, enum mapping, `If-Match`, a stale save that isn't retried and reports `currentVersion`, slot errors keep field and code, the manager-only query, the unavailable service named in the error, and `Employee.availability` for a page of employees in one call (with employees still loading when availability fails).
- [`ScheduleGraphQlTest`](src/test/java/org/shiftify/bff/schedule/ScheduleGraphQlTest.java) against a scripted fake schedule: a schedule with its shifts and assignments, null for an invisible one, field and code of a shift error, an assignment that isn't retried and carries its validation, and employees refused on edits.
- [`StaffClientTest`](src/test/java/org/shiftify/bff/staff/StaffClientTest.java): request shape (token, idempotency key, snake_case body, paging parameters) error mapping and field renaming.
