# Getting started

This page shows how to add the jEAP Spring Boot DB RHOS Starter to a service so its HikariCP data
sources become resilient to PostgreSQL BCP/RHOS failovers and switchovers.

## 1. Add the dependency

```xml
<dependency>
    <groupId>ch.admin.bit.jeap</groupId>
    <artifactId>jeap-spring-boot-db-rhos-starter</artifactId>
</dependency>
```

The version is managed by the jEAP Spring Boot parent. The starter only depends on
`spring-boot-autoconfigure` and HikariCP; it does **not** pull in Flyway, Spring Data JPA or the
PostgreSQL driver. Add those yourself as usual (e.g. `spring-boot-starter-data-jpa`, `postgresql`),
or add `jeap-spring-boot-db-migration-starter` separately if you also want managed Flyway
migrations — the two starters are independent and can be used together or on their own.

## 2. That's it

No further configuration is needed. As soon as the starter is on the classpath, every
auto-configured `HikariDataSource` bean is given an `EvictReadOnlyTransaction` exception override
(see [How it works](how-it-works.md)). Configure your data source (`spring.datasource.*`) as usual;
on the BIT container platform the credentials are injected as a separate properties file.

## 3. Verify (optional)

At startup, enable debug logging for `ch.admin.bit.jeap.starter.db.rhos` to see a log line
confirming the override was installed on your data source bean.

## Related

- [How it works](how-it-works.md)
- [Configuration reference](configuration.md)
- [jeap-spring-boot-db-rhos-starter](../../README.md)
