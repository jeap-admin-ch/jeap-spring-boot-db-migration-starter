package ch.admin.bit.jeap.starter.db.rhos.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseRhosAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DatabaseRhosAutoConfiguration.class));

    @Test
    void whenDefault_beanPostProcessorIsRegistered() {
        contextRunner.run(context ->
                assertThat(context).hasSingleBean(ReadOnlyTransactionEvictionBeanPostProcessor.class));
    }

    @Test
    void whenDisabled_beanPostProcessorIsNotRegistered() {
        contextRunner
                .withPropertyValues("database-rhos.read-only-transaction-eviction-enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(ReadOnlyTransactionEvictionBeanPostProcessor.class));
    }

    @Test
    void whenCustomBeanPostProcessorAlreadyPresent_backsOff() {
        contextRunner
                .withBean(ReadOnlyTransactionEvictionBeanPostProcessor.class, ReadOnlyTransactionEvictionBeanPostProcessor::new)
                .run(context -> assertThat(context).hasSingleBean(ReadOnlyTransactionEvictionBeanPostProcessor.class));
    }
}
