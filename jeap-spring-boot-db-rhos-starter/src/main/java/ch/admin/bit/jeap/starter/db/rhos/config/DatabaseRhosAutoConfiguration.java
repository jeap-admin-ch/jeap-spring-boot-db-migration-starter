package ch.admin.bit.jeap.starter.db.rhos.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configures resilience against PostgreSQL BCP/RHOS failovers and switchovers for every
 * HikariCP-backed data source in the application: connections that ended up read-only on the old
 * primary are evicted from the pool as soon as a write against them fails with SQLSTATE
 * {@code 25006}, so the next borrow gets a connection to the new primary. See
 * {@link EvictReadOnlyTransaction} and {@link ReadOnlyTransactionEvictionBeanPostProcessor} for
 * the mechanics.
 * <p>
 * Disable with {@code database-rhos.read-only-transaction-eviction-enabled=false}, e.g. to
 * register a custom {@code com.zaxxer.hikari.SQLExceptionOverride} instead.
 */
@AutoConfiguration
@ConditionalOnClass(HikariDataSource.class)
@ConditionalOnProperty(prefix = "database-rhos", name = "read-only-transaction-eviction-enabled",
        havingValue = "true", matchIfMissing = true)
public class DatabaseRhosAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public static ReadOnlyTransactionEvictionBeanPostProcessor readOnlyTransactionEvictionBeanPostProcessor() {
        return new ReadOnlyTransactionEvictionBeanPostProcessor();
    }
}
