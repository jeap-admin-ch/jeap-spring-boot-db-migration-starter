# AGENTS.md

Guidance for AI coding agents working **in this repository**. For how to *use* either starter in a
consuming service, read [README.md](README.md) and the [docs/](docs/) folder instead.

## Project

This repository hosts two related, PostgreSQL-focused jEAP Spring Boot starters in one Maven
reactor, sharing a single parent POM and version:

- **jeap-spring-boot-db-migration-starter**: runs Flyway database migrations in jEAP Spring Boot
  services. Its core is a Spring Boot auto-configured `FlywayMigrationStrategy` that selects one of
  three behaviours depending on the runtime platform and the `database-migration.*` properties:
  migrate-on-startup (outside Kubernetes / local development), a dedicated init-container migration
  job, or an application-container check that refuses to start if migrations are still pending.
- **jeap-spring-boot-db-rhos-starter**: makes services resilient to PostgreSQL BCP/RHOS failovers
  and switchovers. Its core is `EvictReadOnlyTransaction`, a `com.zaxxer.hikari.SQLExceptionOverride`
  that flags HikariCP connections which became read-only (SQLSTATE `25006`) for eviction, installed
  automatically on every `HikariDataSource` bean by a `BeanPostProcessor` registered through
  `@AutoConfiguration`. It is independent of `jeap-spring-boot-db-migration-starter` — no compile
  dependency between the two — and a consuming service adds either or both separately.

## Repository layout

```
pom.xml                                        # Parent POM (packaging=pom); declares all modules below
jeap-spring-boot-db-migration-starter/         # The migration starter
  src/main/java/ch/admin/bit/jeap/starter/db/config/
    FlywayMigrationConfiguration.java          # @AutoConfiguration; registers the FlywayMigrationStrategy bean
    FlywayMigrationStrategyResolver.java        # Picks the strategy from platform + properties; handles shutdown/rethrow
    FlywayMigrationStrategyService.java         # The three concrete strategies (startup / init-container / app-container)
    DatabaseMigrationProperties.java            # @ConfigurationProperties(prefix = "database-migration")
    ShutdownService.java                        # Wraps SpringApplication.exit + System.exit
  src/main/resources/META-INF/spring/...AutoConfiguration.imports
jeap-spring-boot-db-migration-starter-it/      # Integration tests against a PostgreSQL Testcontainer
jeap-spring-boot-db-rhos-starter/               # The RHOS resilience starter
  src/main/java/ch/admin/bit/jeap/starter/db/rhos/config/
    EvictReadOnlyTransaction.java               # SQLExceptionOverride: MUST_EVICT on SQLSTATE 25006
    ReadOnlyTransactionEvictionBeanPostProcessor.java  # Installs it on HikariDataSource beans
    DatabaseRhosAutoConfiguration.java          # @AutoConfiguration; registers the BeanPostProcessor
    DatabaseRhosProperties.java                 # @ConfigurationProperties(prefix = "database-rhos")
  src/main/resources/META-INF/spring/...AutoConfiguration.imports
jeap-spring-boot-db-rhos-starter-it/            # Integration tests against a PostgreSQL Testcontainer
jeap-spring-boot-db-rhos-starter-platform-it/   # Opt-in IT: real Patroni (Spilo) cluster in Docker Compose + HAProxy, app run via spring-boot:run
docs/db-migration-starter/, docs/db-rhos-starter/  # One topic-focused doc set per starter
Jenkinsfile, publiccode.yml, CHANGELOG.md, LICENSE
```

`jeap-spring-boot-db-rhos-starter` and `jeap-spring-boot-db-migration-starter` are independent
Maven modules with no dependency between them; each declares its own direct dependencies
(`spring-boot-autoconfigure`, HikariCP, ...) rather than relying on the other for anything
transitive.

## Build & test

```bash
./mvnw verify                                                    # full build, both starters, incl. integration tests
./mvnw -pl jeap-spring-boot-db-migration-starter test
./mvnw -pl jeap-spring-boot-db-rhos-starter test
```

- Parent: `ch.admin.bit.jeap:jeap-internal-spring-boot-parent` (Spring Boot 4 aligned).
- Both `-it` modules start a real PostgreSQL via Testcontainers (needs Docker).
  - `jeap-spring-boot-db-migration-starter-it` exercises each Flyway migration mode with
    `@TestPropertySource`, mocking `ShutdownService` so the JVM is not actually terminated.
  - `jeap-spring-boot-db-rhos-starter-it` manufactures SQLSTATE `25006` directly
    (`SET SESSION CHARACTERISTICS AS TRANSACTION READ ONLY` followed by a write) and asserts
    HikariCP evicts that physical connection (a different `pg_backend_pid()` on the next borrow).
- `jeap-spring-boot-db-rhos-starter-platform-it` is skipped by default (heavy; uses `jme-spring-boot-integration-test`).
  Run it with `./mvnw install -DskipTests && ./mvnw -Pplatform-it verify -pl jeap-spring-boot-db-rhos-starter-platform-it`
  (the services under test are started via `spring-boot:run` and resolve the starter from `~/.m2`). It runs a Patroni
  switchover behind an HAProxy endpoint that is updated late, and compares a service with and without the starter.
- Spring Boot 3 maintenance happens on the `release/springboot3` branch; `master` targets Spring Boot 4.

## jEAP conventions

- `jeap-spring-boot-db-migration-starter` packages live under `ch.admin.bit.jeap.starter.db.config`;
  properties use the prefix `database-migration.*`.
- `jeap-spring-boot-db-rhos-starter` packages live under
  `ch.admin.bit.jeap.starter.db.rhos.config`; properties use the prefix `database-rhos.*`.
- Prefer registering Spring-managed behaviour via typed Spring mechanisms (`BeanPostProcessor`,
  direct setter calls) over HikariCP's string/reflection-based `exception-override-class-name`
  property; see [docs/db-rhos-starter/how-it-works.md](docs/db-rhos-starter/how-it-works.md) for the
  rationale.
- The platform is detected with Spring Boot's `CloudPlatform.KUBERNETES.isActive(environment)`
  (driven by `spring.main.cloud-platform`). Outside Kubernetes, startup-migrate mode is used.
- Init-container mode terminates the JVM via `ShutdownService` with the migration result as exit code
  (0 = success, 1 = failure); never call `System.exit` directly elsewhere.

## Docs

When changing public behaviour, update the matching focused file under `docs/db-migration-starter/`
or `docs/db-rhos-starter/` (one topic per file) and the documentation index in the README.

## Versioning

- Semantic Versioning; all changes documented in [CHANGELOG.md](./CHANGELOG.md) (Keep a Changelog format).
- Both starters share one version (the parent POM version); a release publishes both artifacts at
  that version, even if only one of them changed.
- `setPomVersions.sh` updates the version across all module POMs.
- When working on a feature branch, increase the version to `x.y.z-SNAPSHOT` in the POMs.
- Always keep the -SNAPSHOT postfix in the POMs; CI removes it when releasing. Do not use the SNAPSHOT
  postfix elsewhere (CHANGELOG, publiccode.yml etc).
- Keep changelog entries concise; follow existing patterns.
- Keep commit messages short, use the JIRA ID from the branch name as a prefix, do not use conventional
  commits (for example: "JEAP-1234 Added feature X").
- When bumping the version, also update the changelog and the version/date in `publiccode.yml`.
