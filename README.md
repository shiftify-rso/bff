# bff

GraphQL backend-for-frontend for the Shiftify web app.

Part of [Shiftify](https://github.com/shiftify-rso/shiftify). See the [general spec](https://github.com/shiftify-rso/shiftify/blob/main/docs/SPEC.md).

| | |
|---|---|
| Tier | Shiftify-specific |
| Owns | SavedView (later phases) |
| Spec | [SPEC.md](SPEC.md) |

## What it does
Serves [`contracts/schema.graphql`](contracts/schema.graphql) at `POST /graphql`. Phase 1: `employees`, `employee(id)` and `createEmployee`, backed by `staff`. Phase 2: `myAvailability`, `employeeAvailability(employeeId)`, `setMyAvailability` and `Employee.availability` (a whole page of employees in one call), backed by `availability`. Phase 3: `schedules`, `schedule(id)`, `createSchedule`, `addShift`, `assignEmployee` and `unassignEmployee`, backed by `schedule`. bff checks the JWT and the caller's role, then calls the service with the caller's own token, so the service enforces the organization (`org_id`) and the employee itself. Errors follow the contract (`extensions.classification`, plus `field` and `code` for invalid input).

Stack: Java 25, Spring Boot 4, Spring for GraphQL, Spring Security (resource server), `RestClient` with Resilience4j (timeouts, retry for reads, circuit breaker, bulkhead).

## Run and test
Gradle downloads JDK 25 if it isn't installed.

```sh
./gradlew test       # unit tests + GraphQL over HTTP against fake staff, availability and schedule services
./gradlew bootRun    # http://localhost:8080/graphql; staff expected at http://localhost:8081, availability at :8082, schedule at :8083
```

Settings and defaults: [SPEC.md → Config](SPEC.md#config--secrets).

## Local Kubernetes
From `infra`: `make up PROFILE=all SERVICES="staff auth availability rules schedule bff web"` for the whole app, or `PROFILE=core SERVICES=bff` for bff alone. Tilt builds the JAR with the local JDK 25, packages it into an image and deploys [the chart](chart). The gateway routes `http://localhost/graphql` to bff and checks the JWT there.

Try it with a token from the dev realm (`make creds` in `infra` prints the `admin` password):

```sh
TOKEN=$(curl -s localhost/auth/realms/shiftify-dev/protocol/openid-connect/token \
  -d grant_type=password -d client_id=dev-cli -d username=admin --data-urlencode password='<admin password>' \
  | sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p')
curl -s localhost/graphql -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"query":"mutation { createEmployee(input: {name: \"Ana Novak\", email: \"ana@example.test\", role: EMPLOYEE, seniority: JUNIOR, contractHoursPerWeek: 40}) { id name } }"}'
```

## CI
[`.github/workflows/ci.yml`](.github/workflows/ci.yml): every PR runs `./gradlew test bootJar`. On `main` and `vX.Y.Z` tags it then builds the image, stops if Trivy finds a critical vulnerability with a fix available, pushes `ghcr.io/shiftify-rso/bff:<commit sha>` (plus the version on tags), and attaches an SPDX SBOM (Syft); image and SBOM are signed with cosign (keyless, GitHub OIDC). Dependabot opens weekly grouped update PRs. Nothing deploys from CI: Argo CD will pull new `main` images (AGENTS.md → CI).

## License
[Apache-2.0](LICENSE)
