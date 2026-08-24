# Configuration reference

The starter adds the properties under the `database-rhos` prefix, bound by
`DatabaseRhosProperties`. They sit on top of the standard Spring Boot datasource properties
(`spring.datasource.*`, including `spring.datasource.hikari.*`), which the starter does not change.

## `database-rhos.*`

| Name                                          | Type      | Default | Description                                                                                                                                        |
|------------------------------------------------|-----------|---------|------------------------------------------------------------------------------------------------------------------------------------------------------|
| `read-only-transaction-eviction-enabled`       | `boolean` | `true`  | Whether every auto-configured `HikariDataSource` bean without an explicit `SQLExceptionOverride` is automatically given an `EvictReadOnlyTransaction` override. Set to `false` to opt out, e.g. to configure a custom override. |

## Relevant Spring Boot / HikariCP properties

These are standard Spring Boot / HikariCP properties (not defined by this starter):

| Name                                                     | Description                                                                                                     |
|-----------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------|
| `spring.datasource.hikari.exception-override-class-name`  | Alternative, class-name-based way to register a `SQLExceptionOverride`. Not used by this starter (see [How it works](how-it-works.md)) but still honoured: if set, this starter's automatic wiring backs off for that data source. |

## Related

- [Getting started](getting-started.md)
- [How it works](how-it-works.md)
- [jeap-spring-boot-db-rhos-starter](../../README.md)
