# How it works

## The problem

On a BCP/RHOS PostgreSQL cluster, a failover or switchover moves the primary role to a different
pod. The binding-provided `jdbcUrl`/`uri` always targets the *current* primary, but that only
affects **new** connections — it does not move connections that are already open. A connection
pool such as HikariCP keeps connections open and reuses them, so after a failover some pooled
connections may still be physically attached to the pod that is now a read-only replica.

Those connections often still look healthy: a plain `SELECT 1` validation query succeeds, because
reads still work. Only a write fails, with PostgreSQL SQLSTATE `25006`
(`read_only_sql_transaction`, e.g. "cannot execute INSERT in a read-only transaction"). If the pool
keeps handing out the same stale connection, a naive retry fails again with the same error.

## The fix: `SQLExceptionOverride`

HikariCP calls a configured `com.zaxxer.hikari.SQLExceptionOverride` for every `SQLException`
raised on a pooled connection, letting the application tell the pool whether to evict
(physically close and discard) the connection instead of returning it to the pool. This starter
provides `EvictReadOnlyTransaction`, which returns `MUST_EVICT` for SQLSTATE `25006` (checking the
whole `SQLException.getNextException()` chain, since a driver may report it on a chained
exception) and `CONTINUE_EVICT` (defer to HikariCP's own default handling) for anything else.

Evicting the connection means the *next* borrow from the pool creates a fresh physical connection,
which goes through the binding-provided `jdbcUrl`/`uri` again and therefore reaches the current
primary.

## Wiring: a `BeanPostProcessor`, not a class-name property

HikariCP also supports registering an override purely by class name, via
`spring.datasource.hikari.exception-override-class-name`, which HikariCP loads with
`Class.forName(...).getDeclaredConstructor().newInstance()`. This starter does **not** rely on
that property. Instead, `DatabaseRhosAutoConfiguration` registers a `BeanPostProcessor`
(`ReadOnlyTransactionEvictionBeanPostProcessor`) that calls
`HikariDataSource#setExceptionOverride(SQLExceptionOverride)` directly on every `HikariDataSource`
bean that does not already have one configured. Compared to the class-name property, this is:

- **Type-safe**: the compiler verifies the override at build time; there is no risk of a typo in a
  fully-qualified class name only discovered when HikariCP tries to instantiate it at runtime.
- **Reflection-free**: no `Class.forName` lookup, no requirement for a public no-arg constructor to
  be found on the classpath at runtime.
- **Zero configuration**: a consuming service only needs to add the Maven dependency; it does not
  need to add any `spring.datasource.hikari.*` property to get the resilience behaviour.

If a `HikariDataSource` bean already has an explicit `exceptionOverride` (configured via the
class-name property, or set programmatically), the bean post processor leaves it untouched.

## Retrying the write

Evicting the connection only fixes connection reuse; it does not retry the failed operation. Your
application still needs to retry the **whole** write transaction — not just the single statement
that failed — using a fresh connection borrowed after the eviction. A partially completed business
operation must not be resumed mid-way.

## Opting out

Set `database-rhos.read-only-transaction-eviction-enabled=false` to disable the automatic wiring
entirely, e.g. if you want to configure your own `SQLExceptionOverride` through
`spring.datasource.hikari.exception-override-class-name` or a custom `HikariDataSource` bean
definition instead.

## Related

- [Getting started](getting-started.md)
- [Configuration reference](configuration.md)
- [jeap-spring-boot-db-rhos-starter](../../README.md)
