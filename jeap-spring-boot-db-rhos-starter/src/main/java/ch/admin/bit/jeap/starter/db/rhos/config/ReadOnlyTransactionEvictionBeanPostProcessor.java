package ch.admin.bit.jeap.starter.db.rhos.config;

import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;

/**
 * Installs an {@link EvictReadOnlyTransaction} on every {@link HikariDataSource} bean, unless the
 * data source already has an explicit {@code SQLExceptionOverride} (e.g. configured via
 * {@code spring.datasource.hikari.exception-override-class-name} - which HikariCP resolves into an
 * override instance as soon as the property is set - or via a programmatic
 * {@link HikariDataSource#setExceptionOverride(com.zaxxer.hikari.SQLExceptionOverride)} call).
 * <p>
 * Registering the override this way, i.e. by calling
 * {@code setExceptionOverride(SQLExceptionOverride)} directly on the bean instance, is preferred
 * over the class-name-based {@code exception-override-class-name} property: it is type-safe,
 * requires no reflection or classpath lookup by HikariCP, cannot fail at runtime because of a
 * typo, and needs no extra configuration in consuming services - adding this starter as a
 * dependency is enough.
 */
@Slf4j
public class ReadOnlyTransactionEvictionBeanPostProcessor implements BeanPostProcessor {

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof HikariDataSource hikariDataSource && hikariDataSource.getExceptionOverride() == null) {
            log.debug("Registering {} on HikariDataSource bean '{}' to evict connections that became " +
                    "read-only after a PostgreSQL failover", EvictReadOnlyTransaction.class.getSimpleName(), beanName);
            hikariDataSource.setExceptionOverride(new EvictReadOnlyTransaction());
        }
        return bean;
    }
}
