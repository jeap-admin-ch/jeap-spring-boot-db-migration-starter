package ch.admin.bit.jeap.starter.db.rhos.config;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.SQLExceptionOverride;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReadOnlyTransactionEvictionBeanPostProcessorTest {

    private final ReadOnlyTransactionEvictionBeanPostProcessor postProcessor =
            new ReadOnlyTransactionEvictionBeanPostProcessor();

    @Test
    void postProcessBeforeInitialization_hikariDataSourceWithoutOverride_installsOverride() {
        HikariDataSource dataSource = new HikariDataSource();

        Object result = postProcessor.postProcessBeforeInitialization(dataSource, "dataSource");

        assertThat(result).isSameAs(dataSource);
        assertThat(dataSource.getExceptionOverride()).isInstanceOf(EvictReadOnlyTransaction.class);
    }

    @Test
    void postProcessBeforeInitialization_hikariDataSourceWithCustomOverride_keepsCustomOverride() {
        HikariDataSource dataSource = new HikariDataSource();
        SQLExceptionOverride customOverride = new SQLExceptionOverride() {
        };
        dataSource.setExceptionOverride(customOverride);

        postProcessor.postProcessBeforeInitialization(dataSource, "dataSource");

        assertThat(dataSource.getExceptionOverride()).isSameAs(customOverride);
    }

    @Test
    void postProcessBeforeInitialization_hikariDataSourceWithConfiguredOverrideClassName_doesNotOverride() {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setExceptionOverrideClassName(EvictReadOnlyTransaction.class.getName());
        // HikariConfig#setExceptionOverrideClassName eagerly instantiates the class, so a fresh
        // instance is already present before our post processor runs.
        SQLExceptionOverride configuredOverride = dataSource.getExceptionOverride();

        postProcessor.postProcessBeforeInitialization(dataSource, "dataSource");

        assertThat(dataSource.getExceptionOverride()).isSameAs(configuredOverride);
    }

    @Test
    void postProcessBeforeInitialization_otherBean_returnsUnchanged() {
        Object bean = new Object();

        Object result = postProcessor.postProcessBeforeInitialization(bean, "someBean");

        assertThat(result).isSameAs(bean);
    }
}
