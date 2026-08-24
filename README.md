# jEAP Spring Boot DB Starters

This repository hosts jEAP's PostgreSQL-focused Spring Boot starters:

| Starter                                                              | What it does                                                                                                                                    | Docs                                                             |
|-----------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------|
| [`jeap-spring-boot-db-migration-starter`](jeap-spring-boot-db-migration-starter) | Runs Flyway database migrations, with dedicated init-container support on Kubernetes-based platforms.                                             | [docs/db-migration-starter](docs/db-migration-starter/getting-started.md) |
| [`jeap-spring-boot-db-rhos-starter`](jeap-spring-boot-db-rhos-starter)           | Makes services resilient to PostgreSQL BCP/RHOS failovers by evicting HikariCP connections that became read-only (SQLSTATE `25006`).               | [docs/db-rhos-starter](docs/db-rhos-starter/getting-started.md)           |

`jeap-spring-boot-db-rhos-starter` and `jeap-spring-boot-db-migration-starter` are independent of
each other — add whichever one(s) you need. Add both if you want managed Flyway migrations and
BCP/RHOS failover resilience together.

## Documentation

* [jeap-spring-boot-db-migration-starter: Getting started](docs/db-migration-starter/getting-started.md)
* [jeap-spring-boot-db-migration-starter: Migration modes](docs/db-migration-starter/migration-modes.md)
* [jeap-spring-boot-db-migration-starter: Configuration reference](docs/db-migration-starter/configuration.md)
* [jeap-spring-boot-db-migration-starter: Kubernetes deployment](docs/db-migration-starter/kubernetes-deployment.md)
* [jeap-spring-boot-db-rhos-starter: Getting started](docs/db-rhos-starter/getting-started.md)
* [jeap-spring-boot-db-rhos-starter: How it works](docs/db-rhos-starter/how-it-works.md)
* [jeap-spring-boot-db-rhos-starter: Configuration reference](docs/db-rhos-starter/configuration.md)

## Changes

This library is versioned using [Semantic Versioning](http://semver.org/) and all changes are documented in
[CHANGELOG.md](./CHANGELOG.md) following the format defined in [Keep a Changelog](http://keepachangelog.com/).

## Note

This repository is part the open source distribution of jEAP. See [github.com/jeap-admin-ch/jeap](https://github.com/jeap-admin-ch/jeap)
for more information.

## License

This repository is Open Source Software licensed under the [Apache License 2.0](./LICENSE).
