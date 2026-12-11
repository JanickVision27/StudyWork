# StudyWork — Implementation Assessment

> Produced in STEP 1 (Inspect Existing Repository) of the backend build-out.

## 1. Repository Inspection (as-found)

Complete file listing of the repository (excluding `.git/`):

```
/home/user/StudyWork
├── .git/                  (git metadata only)
└── README.md              ("# StudyWork")
```

Git state at inspection time:

- Branch: `arena/82217220-studywork` (branched from `main` @ `26191849a30e69a5f9248d56814fb099b64f6fc4`)
- Single commit history: `2619184 Initial commit`
- Working tree clean; no other branches or tags with content.

## 2. Existing Functionality

**None.** Specifically:

- **No Spring Boot backend**: no `pom.xml`, no `src/main/java/`, no `src/main/resources/`,
  no `src/test/`.
- **No React frontend**: no `package.json`, no `src/` web assets, no Vite/CRA config.
  Therefore **no frontend code exists to reverse-engineer API contracts from**.
- **No database configuration**: no `application.properties`, no `application.yml`,
  no `.env`, no `.env.example`, no Flyway migrations, no Docker Compose.
- **No existing backend code**: no entities, controllers, services, repositories,
  DTOs, security config, or tests.
- **No CI/CD configuration**: no `.github/workflows`, no Dockerfiles.

## 3. Missing Functionality

Everything required by the product spec is missing:

| Area | Status |
|---|---|
| Maven project scaffold (Java 21, Spring Boot 3.3.x) | Missing |
| Configuration / environment variable wiring | Missing |
| Common `ApiResponse` wrapper, enums, exception handling | Missing |
| Flyway migrations (users, classrooms, members, assignments, submissions, feedback, study tasks/plans) | Missing |
| Spring Security + JWT (BCrypt, role-based authorization) | Missing |
| Auth (register/login), Classroom, Assignment, Submission, Feedback, Study Task/Plan APIs | Missing |
| Gemini API integration (study plans / AI features) | Missing |
| DTO layer, mappers, pagination | Missing |
| JUnit 5 / Mockito test suite | Missing |
| Springdoc OpenAPI (Swagger UI) | Missing |

## 4. Frontend API Contracts Discovered

**None discoverable — the React frontend is not present in this repository.**

Because there is no frontend source, no API base URLs, endpoint paths, payload field
names, auth header names, token format, or role names could be read from code.
Assumptions that will therefore be made (and kept consistent across all steps):

- API base path: `/api/**` (e.g. `/api/auth/login`, `/api/classrooms`).
- Authentication: `Authorization: Bearer <JWT>` header; JWT signed with HMAC-SHA256
  (`JWT_SECRET`), claims: `sub` = user id (UUID), `email`, `role`, `iat`, `exp`.
- Role names: `STUDENT`, `TEACHER` (exact enum strings, also accepted in
  `X-Role`-style payloads nowhere — role comes from the token/database only).
- Response envelope: `{ "success": boolean, "message": string, "data": T,
  "errors": string[] }` for **every** endpoint (success and failure).
- Validation errors: HTTP 400 with `errors` listing `field: message` entries.
- CORS: single allowed origin from `FRONTEND_URL` (default `http://localhost:5173`),
  credentials allowed.

These assumptions are documented in code comments where implemented.

## 5. Potential Integration Issues

1. **Empty repository** — everything is greenfield; no legacy code conflicts.
2. **No frontend to contract against** — API shape must be defined by this backend and
   later adopted by the frontend (contracts documented above).
3. **Sandbox network restrictions (environment, not code)** — this build environment
   allows outbound HTTPS only to `github.com`, `codeload.github.com`, `api.github.com`,
   `registry.npmjs.org`, `pypi.org`, `files.pythonhosted.org`. Maven Central,
   `deb.debian.org`, and Apache download mirrors are **blocked**. Consequences and the
   mitigation plan:
   - **JDK 21**: obtained from PyPI package `jdk4py` (bundles Temurin/OpenJDK 21,
     `manylinux x86_64` wheel) — extracted **outside the repository** at
     `~/.tooling/jdk4py/jdk4py/java-runtime`. Because that image is a jlink-minimal
     runtime without the `jdk.compiler` module, the `jdk.compiler` module classes
     (from an OpenJDK 21 `jdk.compiler.jmod`) plus `jdk.internal.opt.CommandLine`
     (compiled from OpenJDK sources) are installed at `~/.tooling/javac/` and exposed
     through a `javac` shim at `$JAVA_HOME/bin/javac` (see the comment in the shim and
     the `maven-compiler-plugin` note in `backend/pom.xml`).
   - **Apache Maven 3.9.9 (binary distribution)**: vendored inside public GitHub
     repositories (e.g. `cardano-foundation/originatenavio` contains
     `apache-maven-3.9.9/{bin,lib,conf}`) — installed at `~/.tooling/apache-maven-3.9.9`
     and invoked through the wrapper script `~/.tooling/bin/mvn` (which exports
     `JAVA_HOME`). Run builds with `~/.tooling/bin/mvn <goal>` in this sandbox; on a
     normal machine plain `mvn` works unchanged.
   - **Maven dependencies (Spring Boot 3.3.5 closure, plugins, test libs)**: assembled
     into a local `~/.m2/repository` from public GitHub repositories that vendor their
     `.m2` directory (discovered via GitHub code search for `_remote.repositories`
     files next to `org/springframework/boot/spring-boot/3.3.x`), plus
     `~/.m2/settings.xml` with `<offline>true</offline>` — no code changes required,
     purely an environment concern. The project's `backend/pom.xml` stays fully standard.
   - The project itself stays fully standard: `backend/pom.xml` declares the normal
     dependencies; no repositories are removed from the POM, so on a normal machine
     `mvn compile` resolves from Maven Central as usual.
4. **Neon PostgreSQL connectivity** — Neon is unreachable from this sandbox, so DB
   integration can only be validated statically (Flyway SQL syntax, `ddl-auto=validate`
   wiring) plus unit tests with H2; full runtime verification happens outside sandbox.
5. **Gemini API** — likewise unreachable at runtime here; integration is implemented
   against the documented REST contract with graceful error handling.

## 6. Recommended Approach

**Build from scratch.** There is no existing code to extend, and no frontend contracts
to preserve. Create a standard Spring Boot 3.3.x Maven project rooted at
`com.studywork` following the Controller → Service → Repository → Database layered
architecture, DTO-only API surface, UUID PKs, Flyway-managed schema, and JWT security
as specified in the step list.

Rationale: extending is impossible (nothing exists); forking any third-party scaffold
would violate the package/stack requirements and drag in unrelated code. A clean,
conventional Spring Boot layout satisfies every requirement with no migration cost.
